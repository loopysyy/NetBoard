# 一键启动 NetBoard：MySQL(3307) + 后端(8081) + 前端(5174)
# 用法：powershell -ExecutionPolicy Bypass -File scripts/start-all.ps1
#       或双击项目根目录的 “启动NetBoard.cmd”
# 说明：所有服务都以后台进程启动，日志在 .local/logs/，PID 记录在 .local/run/services.json。
param(
    [switch]$NoFrontend,
    [switch]$Build
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"

$BackendPort = if ($env:SERVER_PORT) { [int]$env:SERVER_PORT } else { 8081 }
$FrontendPort = if ($env:NETBOARD_DEV_PORT) { [int]$env:NETBOARD_DEV_PORT } else { 5173 }
$ListenHost = if ($env:SERVER_ADDRESS) { $env:SERVER_ADDRESS } else { '127.0.0.1' }

$LogDir = Join-Path $Root '.local\logs'
$RunDir = Join-Path $Root '.local\run'
$StateFile = Join-Path $RunDir 'services.json'
$TempDir = Join-Path $Root '.local\tmp-run'
foreach ($dir in @($LogDir, $RunDir, $TempDir)) {
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}

# 统一把 TEMP 指向项目内，避免沙箱/受限账号无法写系统临时目录。
$env:TEMP = $TempDir
$env:TMP = $TempDir

function Test-PortOpen {
    param([int]$Port)
    return (Test-NetConnection -ComputerName '127.0.0.1' -Port $Port -InformationLevel Quiet -WarningAction SilentlyContinue)
}

function Get-PortOwner {
    param([int]$Port)
    $line = netstat -ano | Select-String 'LISTENING' | Select-String ":$Port\s" | Select-Object -First 1
    if (-not $line) { return $null }
    $parts = ($line.ToString() -split '\s+') | Where-Object { $_ -ne '' }
    return [int]$parts[-1]
}

function Wait-Http {
    param([string]$Url, [int]$TimeoutSeconds = 90, [string]$Name)
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 -Uri $Url
            if ($response.StatusCode -ge 200 -and $response.StatusCode -lt 500) { return $true }
        } catch {
            # 服务尚未就绪，继续等待
        }
        Start-Sleep -Milliseconds 800
    }
    Write-Warning "$Name 在 $TimeoutSeconds 秒内未就绪，请查看日志：$LogDir"
    return $false
}

function Read-State {
    if (Test-Path $StateFile) {
        try { return Get-Content $StateFile -Raw | ConvertFrom-Json } catch { return [pscustomobject]@{} }
    }
    return [pscustomobject]@{}
}

function Save-State {
    param($State)
    $State | ConvertTo-Json -Depth 4 | Set-Content -Path $StateFile -Encoding UTF8
}

$state = Read-State

Write-Host ''
Write-Host '  NetBoard 一键启动' -ForegroundColor Cyan
Write-Host '  ------------------' -ForegroundColor DarkGray

# ---------- 1. MySQL ----------
if (Test-PortOpen 3307) {
    Write-Host '[1/3] MySQL 已在 127.0.0.1:3307 运行，跳过。' -ForegroundColor Green
} else {
    if (-not (Test-Path (Join-Path $MySqlData 'ibdata1'))) {
        throw "MySQL 数据目录未初始化，请先运行 scripts/db-init.ps1。"
    }
    Write-NetBoardMySqlIni
    Write-Host '[1/3] 启动 MySQL (127.0.0.1:3307)...' -ForegroundColor Yellow
    $mysqlLog = Join-Path $LogDir 'mysql-console.log'
    $mysqlProcess = Start-Process -FilePath (Join-Path $MySqlHome 'bin\mysqld.exe') `
        -ArgumentList "--defaults-file=$MySqlIni" `
        -WorkingDirectory $Root -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $mysqlLog -RedirectStandardError ($mysqlLog -replace '\.log$', '.err.log')
    $state | Add-Member -NotePropertyName mysql -NotePropertyValue $mysqlProcess.Id -Force
    $deadline = (Get-Date).AddSeconds(90)
    while ((Get-Date) -lt $deadline -and -not (Test-PortOpen 3307)) { Start-Sleep -Milliseconds 700 }
    if (-not (Test-PortOpen 3307)) {
        throw "MySQL 启动超时，请查看 $mysqlLog 与 .local\mysql-error.log"
    }
    Write-Host '      MySQL 就绪。' -ForegroundColor Green
}

# ---------- 2. 后端 ----------
$jar = Join-Path $Root 'backend\target\netboard.jar'
if ($Build -or -not (Test-Path $jar)) {
    Write-Host '[2/3] 打包后端（mvn -DskipTests package）...' -ForegroundColor Yellow
    Push-Location (Join-Path $Root 'backend')
    try {
        & (Join-Path $MavenHome 'bin\mvn.cmd') -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw "后端打包失败（mvn 退出码 $LASTEXITCODE）。" }
    } finally {
        Pop-Location
    }
}

if (Test-PortOpen $BackendPort) {
    Write-Host "[2/3] 后端已在 127.0.0.1:$BackendPort 运行，跳过。" -ForegroundColor Green
} else {
    Write-Host "[2/3] 启动后端 (127.0.0.1:$BackendPort)..." -ForegroundColor Yellow
    $outLog = Join-Path $LogDir 'backend.log'
    $errLog = Join-Path $LogDir 'backend.err.log'
    $backendProcess = Start-Process -FilePath (Join-Path $JdkHome 'bin\java.exe') `
        -ArgumentList @('-jar', $jar) `
        -WorkingDirectory (Join-Path $Root 'backend') -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $outLog -RedirectStandardError $errLog
    $state | Add-Member -NotePropertyName backend -NotePropertyValue $backendProcess.Id -Force
    $healthUrl = "http://127.0.0.1:$BackendPort/api/health"
    if (-not (Wait-Http -Url $healthUrl -TimeoutSeconds 120 -Name '后端')) {
        throw "后端启动失败，请查看 $errLog"
    }
    Write-Host "      后端就绪：$healthUrl" -ForegroundColor Green
}

# ---------- 3. 前端 ----------
$frontendDir = Join-Path $Root 'frontend'
if ($NoFrontend) {
    Write-Host '[3/3] 按要求跳过前端。' -ForegroundColor DarkGray
} elseif (-not (Test-Path (Join-Path $frontendDir 'node_modules'))) {
    Write-Warning '前端依赖未安装，请先在 frontend 目录执行：npm install --ignore-scripts --cache ..\.tools\npm-cache'
} elseif (Test-PortOpen $FrontendPort) {
    Write-Host "[3/3] 前端已在 http://127.0.0.1:$FrontendPort 运行，跳过。" -ForegroundColor Green
} else {
    Write-Host "[3/3] 启动前端 (http://127.0.0.1:$FrontendPort)..." -ForegroundColor Yellow
    $outLog = Join-Path $LogDir 'frontend.log'
    $errLog = Join-Path $LogDir 'frontend.err.log'
    $frontendProcess = Start-Process -FilePath 'cmd.exe' `
        -ArgumentList @('/c', 'npm', 'run', 'dev') `
        -WorkingDirectory $frontendDir -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $outLog -RedirectStandardError $errLog
    $state | Add-Member -NotePropertyName frontend -NotePropertyValue $frontendProcess.Id -Force
    if (-not (Wait-Http -Url "http://127.0.0.1:$FrontendPort/" -TimeoutSeconds 90 -Name '前端')) {
        throw "前端启动失败，请查看 $errLog"
    }
    Write-Host "      前端就绪：http://127.0.0.1:$FrontendPort/" -ForegroundColor Green
}

# 记录真正监听端口的进程，而不是可能已退出的启动器包装进程。
foreach ($entry in @(@{Name = 'mysql'; Port = 3307 }, @{Name = 'backend'; Port = $BackendPort })) {
    $owner = Get-PortOwner $entry.Port
    if ($owner) { $state | Add-Member -NotePropertyName $entry.Name -NotePropertyValue $owner -Force }
}
if (-not $NoFrontend) {
    $owner = Get-PortOwner $FrontendPort
    if ($owner) { $state | Add-Member -NotePropertyName frontend -NotePropertyValue $owner -Force }
}
Save-State $state

$adminUser = if ($env:NETBOARD_ADMIN_USERNAME) { $env:NETBOARD_ADMIN_USERNAME } else { 'admin' }
Write-Host ''
Write-Host '  启动完成' -ForegroundColor Cyan
if (-not $NoFrontend) {
    Write-Host "  前端入口   http://127.0.0.1:$FrontendPort/" -ForegroundColor White
}
Write-Host "  后端健康   http://127.0.0.1:$BackendPort/api/health" -ForegroundColor White
Write-Host "  管理员账号 $adminUser（密码见 .env 的 NETBOARD_ADMIN_PASSWORD）" -ForegroundColor DarkGray
Write-Host "  演示成员   zhangming / lihua / wangfang / zhaoqiang / chenlei / liuyang（密码 Member@2025）" -ForegroundColor DarkGray
Write-Host "  日志目录   $LogDir" -ForegroundColor DarkGray
Write-Host "  停止服务   powershell -ExecutionPolicy Bypass -File scripts/stop-all.ps1" -ForegroundColor DarkGray
Write-Host ''