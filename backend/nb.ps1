#Requires -Version 5.1
<#
.SYNOPSIS
  NetBoard 一键启动 / 停止 / 查看状态（后端 8081 + 前端 5174）。

.DESCRIPTION
  单独的后端工程脚本，不修改 scripts/、frontend/、docs/。
  - start   : 启动后端 jar；默认同时启动前端 Vite dev（已占用则跳过）
  - stop    : 停止本脚本启动的进程（后端 + 前端）
  - restart : 先 stop 再 start
  - status  : 显示端口/健康/boardSeq
  - open    : start 之后用默认浏览器打开前端
  - logs    : 打印后端日志尾部

.EXAMPLE
  .\nb.ps1 start
  .\nb.ps1 start -BackendOnly
  .\nb.ps1 open
  .\nb.ps1 status
  .\nb.ps1 stop
#>
[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet('start', 'stop', 'restart', 'status', 'open', 'logs')]
    [string]$Action = 'start',

    [switch]$BackendOnly,
    [switch]$FrontendOnly,
    [switch]$NoBrowser
)

$ErrorActionPreference = 'Stop'

$BackendDir = $PSScriptRoot
$Root = Split-Path -Parent $BackendDir
$FrontendDir = Join-Path $Root 'frontend'
$RunDir = Join-Path $BackendDir '.run'
New-Item -ItemType Directory -Force -Path $RunDir | Out-Null

# 载入 .env（DB_* / NETBOARD_* / SERVER_PORT）并准备 JDK、Maven PATH。
$envScript = Join-Path $Root 'scripts\env.ps1'
if (-not (Test-Path $envScript)) { throw "缺少 $envScript" }
. $envScript

$ServerPort = if ($env:SERVER_PORT) { [int]$env:SERVER_PORT } else { 8081 }
$DevPort = if ($env:NETBOARD_DEV_PORT) { [int]$env:NETBOARD_DEV_PORT } else { 5174 }
$BaseUrl = "http://127.0.0.1:$ServerPort"
$DevUrl = "http://127.0.0.1:$DevPort"

$Jar = Join-Path $BackendDir 'target\netboard.jar'
$BackendPidFile = Join-Path $RunDir 'backend.pid'
$FrontendPidFile = Join-Path $RunDir 'frontend.pid'
$BackendLog = Join-Path $RunDir 'backend.log'
$BackendErr = Join-Path $RunDir 'backend.err.log'
$FrontendLog = Join-Path $RunDir 'frontend.log'
$FrontendErr = Join-Path $RunDir 'frontend.err.log'

function Get-PortOwner {
    param([int]$Port)
    $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($conn) { return [int]$conn.OwningProcess }
    return 0
}

function Test-Port {
    param([int]$Port)
    return (Get-PortOwner -Port $Port) -ne 0
}

function Test-Health {
    try {
        $resp = Invoke-RestMethod -Uri "$BaseUrl/api/health" -TimeoutSec 3
        return $resp.status -eq 'UP'
    } catch {
        return $false
    }
}

function Stop-Tree {
    param([int]$ProcessId)
    & taskkill /F /T /PID $ProcessId 2>$null | Out-Null
}

function Read-TrackedPid {
    param([string]$File)
    if (-not (Test-Path $File)) { return 0 }
    $value = (Get-Content $File -First 1).Trim()
    if ($value -match '^\d+$' -and (Get-Process -Id ([int]$value) -ErrorAction SilentlyContinue)) {
        return [int]$value
    }
    Remove-Item $File -Force -ErrorAction SilentlyContinue
    return 0
}

function Start-Backend {
    $owner = Get-PortOwner -Port $ServerPort
    if ($owner -ne 0) {
        Write-Host "[backend] 端口 $ServerPort 已被进程 $owner 占用，跳过启动。" -ForegroundColor Yellow
        return
    }
    if (-not (Test-Path $Jar)) {
        throw "找不到 $Jar 。请先构建：cd `"$BackendDir`"; mvn -q -DskipTests package"
    }
    $javaExe = Join-Path $env:JAVA_HOME 'bin\java.exe'
    if (-not (Test-Path $javaExe)) { $javaExe = 'java' }

    Write-Host "[backend] 启动中（$Jar）..."
    $proc = Start-Process -FilePath $javaExe `
        -ArgumentList @('-jar', $Jar) `
        -WorkingDirectory $BackendDir `
        -RedirectStandardOutput $BackendLog `
        -RedirectStandardError $BackendErr `
        -WindowStyle Hidden -PassThru
    Set-Content -Path $BackendPidFile -Value $proc.Id -Encoding Ascii

    $deadline = (Get-Date).AddSeconds(90)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 800
        if ($proc.HasExited) {
            $tail = if (Test-Path $BackendErr) { Get-Content $BackendErr -Tail 15 | Out-String } else { '' }
            throw "后端启动失败（退出码 $($proc.ExitCode)）。`n$tail`n日志: $BackendLog"
        }
        if (Test-Health) {
            Write-Host "[backend] 已就绪 : $BaseUrl  (pid $($proc.Id))" -ForegroundColor Green
            return
        }
    }
    throw "后端 90 秒内未就绪，请查看日志：$BackendLog / $BackendErr"
}

function Start-Frontend {
    $owner = Get-PortOwner -Port $DevPort
    if ($owner -ne 0) {
        Write-Host "[frontend] 端口 $DevPort 已被进程 $owner 占用，跳过启动。" -ForegroundColor Yellow
        return
    }
    if (-not (Test-Path (Join-Path $FrontendDir 'node_modules'))) {
        throw "缺少 frontend\node_modules，请先执行：cd `"$FrontendDir`"; npm install"
    }
    Write-Host "[frontend] 启动中（npm run dev）..."
    # 经 cmd 解析 npm.cmd，避免 PowerShell 脚本 npm.ps1 无法被 Start-Process 直接执行。
    $proc = Start-Process -FilePath 'cmd.exe' `
        -ArgumentList @('/c', 'npm run dev') `
        -WorkingDirectory $FrontendDir `
        -RedirectStandardOutput $FrontendLog `
        -RedirectStandardError $FrontendErr `
        -WindowStyle Hidden -PassThru
    Set-Content -Path $FrontendPidFile -Value $proc.Id -Encoding Ascii

    $deadline = (Get-Date).AddSeconds(60)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 600
        if (Test-Port -Port $DevPort) {
            Write-Host "[frontend] 已就绪 : $DevUrl  (pid $($proc.Id))" -ForegroundColor Green
            return
        }
        if ($proc.HasExited) {
            $tail = if (Test-Path $FrontendErr) { Get-Content $FrontendErr -Tail 15 | Out-String } else { '' }
            throw "前端启动失败（退出码 $($proc.ExitCode)）。`n$tail`n日志: $FrontendLog"
        }
    }
    throw "前端 60 秒内未就绪，请查看日志：$FrontendErr"
}

function Stop-Backend {
    $tracked = Read-TrackedPid -File $BackendPidFile
    if ($tracked -ne 0) {
        Stop-Tree -ProcessId $tracked
        Remove-Item $BackendPidFile -Force -ErrorAction SilentlyContinue
        Write-Host "[backend] 已停止 (pid $tracked)" -ForegroundColor Green
        return
    }
    $owner = Get-PortOwner -Port $ServerPort
    if ($owner -ne 0) {
        Write-Host "[backend] 端口 $ServerPort 被非本脚本启动的进程 $owner 占用，未自动结束（避免误杀）。" -ForegroundColor Yellow
    } elseif ($Action -eq 'stop') {
        Write-Host "[backend] 未在运行。"
    }
}

function Stop-Frontend {
    $tracked = Read-TrackedPid -File $FrontendPidFile
    if ($tracked -ne 0) {
        Stop-Tree -ProcessId $tracked
        Remove-Item $FrontendPidFile -Force -ErrorAction SilentlyContinue
        Write-Host "[frontend] 已停止 (pid $tracked)" -ForegroundColor Green
        return
    }
    $owner = Get-PortOwner -Port $DevPort
    if ($owner -ne 0) {
        Write-Host "[frontend] 端口 $DevPort 被非本脚本启动的进程 $owner 占用，未自动结束（避免误杀）。" -ForegroundColor Yellow
    }
}

function Show-Status {
    $bOwner = Get-PortOwner -Port $ServerPort
    $fOwner = Get-PortOwner -Port $DevPort
    $healthy = if ($bOwner -ne 0) { Test-Health } else { $false }

    if ($bOwner -ne 0) {
        $color = if ($healthy) { 'Green' } else { 'Yellow' }
        Write-Host ("后端 : 运行中 (pid {0}, 健康={1})  {2}" -f $bOwner, $healthy, $BaseUrl) -ForegroundColor $color
    } else {
        Write-Host ("后端 : 未运行  {0}" -f $BaseUrl) -ForegroundColor DarkGray
    }
    if ($fOwner -ne 0) {
        Write-Host ("前端 : 运行中 (pid {0})  {1}" -f $fOwner, $DevUrl) -ForegroundColor Green
    } else {
        Write-Host ("前端 : 未运行  {0}" -f $DevUrl) -ForegroundColor DarkGray
    }
    if ($healthy) {
        try {
            $health = Invoke-RestMethod -Uri "$BaseUrl/api/health" -TimeoutSec 3
            Write-Host ("boardSeq={0}  database={1}" -f $health.boardSeq, $health.database) -ForegroundColor DarkGray
        } catch { }
    }
}

function Show-Logs {
    if (Test-Path $BackendLog) {
        Write-Host "=== backend.log (tail 40) ===" -ForegroundColor Cyan
        Get-Content $BackendLog -Tail 40
    } else {
        Write-Host "暂无后端日志：$BackendLog" -ForegroundColor Yellow
    }
    if (Test-Path $FrontendErr) {
        Write-Host "=== frontend.err.log (tail 20) ===" -ForegroundColor Cyan
        Get-Content $FrontendErr -Tail 20
    }
}

function Open-Browser {
    $url = if (Test-Port -Port $DevPort) { $DevUrl } else { $BaseUrl }
    Write-Host "[open] 打开 $url" -ForegroundColor Cyan
    Start-Process $url
}

switch ($Action) {
    'start' {
        if (-not $FrontendOnly) { Start-Backend }
        if (-not $BackendOnly) { Start-Frontend }
        Write-Host ""
        Show-Status
        $admin = $env:NETBOARD_ADMIN_USERNAME
        if ($admin) { Write-Host ("提示：管理员账号 {0}（密码见 .env 的 NETBOARD_ADMIN_PASSWORD）" -f $admin) -ForegroundColor DarkGray }
        Write-Host "停止：.\nb.ps1 stop    日志：.\nb.ps1 logs" -ForegroundColor DarkGray
    }
    'stop' {
        if (-not $FrontendOnly) { Stop-Backend }
        if (-not $BackendOnly) { Stop-Frontend }
    }
    'restart' {
        if (-not $FrontendOnly) { Stop-Backend }
        if (-not $BackendOnly) { Stop-Frontend }
        Start-Sleep -Milliseconds 500
        if (-not $FrontendOnly) { Start-Backend }
        if (-not $BackendOnly) { Start-Frontend }
        Write-Host ""
        Show-Status
    }
    'status' { Show-Status }
    'open' {
        if (-not $FrontendOnly) { Start-Backend }
        if (-not $BackendOnly) { Start-Frontend }
        if (-not $NoBrowser) { Open-Browser }
    }
    'logs' { Show-Logs }
}