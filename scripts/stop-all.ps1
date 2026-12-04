# 一键停止 NetBoard：前端 -> 后端 -> MySQL
# 用法：powershell -ExecutionPolicy Bypass -File scripts/stop-all.ps1
#       或双击项目根目录的 “停止NetBoard.cmd”
# 只停止本项目启动的服务：优先使用 .local/run/services.json 中记录的 PID，
# 并核对监听端口的进程命令行，避免误杀其它程序。
param(
    [switch]$KeepDatabase
)

$ErrorActionPreference = 'Continue'
. "$PSScriptRoot\env.ps1"

$BackendPort = if ($env:SERVER_PORT) { [int]$env:SERVER_PORT } else { 8081 }
$FrontendPort = if ($env:NETBOARD_DEV_PORT) { [int]$env:NETBOARD_DEV_PORT } else { 5173 }
$RunDir = Join-Path $Root '.local\run'
$StateFile = Join-Path $RunDir 'services.json'

Write-Host ''
Write-Host '  NetBoard 一键停止' -ForegroundColor Cyan
Write-Host '  ------------------' -ForegroundColor DarkGray

function Stop-Tree {
    param([int]$ProcessId, [string]$Label)
    if (-not $ProcessId) { return }
    try {
        $proc = Get-Process -Id $ProcessId -ErrorAction Stop
        & taskkill.exe /PID $ProcessId /T /F 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) {
            Write-Host "      已停止 $Label（PID $ProcessId）" -ForegroundColor Green
        }
    } catch {
        Write-Host "      $Label（PID $ProcessId）已不在运行" -ForegroundColor DarkGray
    }
}

function Get-PortOwner {
    param([int]$Port)
    $line = netstat -ano | Select-String "LISTENING" | Select-String ":$Port\s" | Select-Object -First 1
    if (-not $line) { return $null }
    $parts = ($line.ToString() -split '\s+') | Where-Object { $_ -ne '' }
    return [int]$parts[-1]
}

function Test-OurProcess {
    param([int]$ProcessId, [string]$Pattern)
    if (-not $ProcessId) { return $false }
    try {
        $cmd = (Get-CimInstance Win32_Process -Filter "ProcessId=$ProcessId").CommandLine
        return ($cmd -and $cmd -match $Pattern)
    } catch {
        return $false
    }
}

function Stop-PortService {
    param([int]$Port, [string]$Pattern, [string]$Label)
    $owner = Get-PortOwner $Port
    if (-not $owner) {
        Write-Host "      $Label 未在 $Port 端口运行" -ForegroundColor DarkGray
        return
    }
    if (Test-OurProcess -ProcessId $owner -Pattern $Pattern) {
        Stop-Tree -ProcessId $owner -Label $Label
    } else {
        Write-Warning "端口 $Port 被其它进程占用（PID $owner），已跳过，避免误杀。"
    }
}

$state = $null
if (Test-Path $StateFile) {
    try { $state = Get-Content $StateFile -Raw | ConvertFrom-Json } catch { $state = $null }
}

# ---------- 1. 前端 ----------
Write-Host '[1/3] 停止前端...' -ForegroundColor Yellow
if ($state -and $state.frontend) {
    Stop-Tree -ProcessId ([int]$state.frontend) -Label '前端'
}
Stop-PortService -Port $FrontendPort -Pattern 'vite|npm|node' -Label '前端'

# ---------- 2. 后端 ----------
Write-Host '[2/3] 停止后端...' -ForegroundColor Yellow
if ($state -and $state.backend) {
    Stop-Tree -ProcessId ([int]$state.backend) -Label '后端'
}
Stop-PortService -Port $BackendPort -Pattern 'netboard\.jar|netboard' -Label '后端'

# ---------- 3. MySQL ----------
if ($KeepDatabase) {
    Write-Host '[3/3] 按要求保留 MySQL。' -ForegroundColor DarkGray
} elseif (-not (Test-NetConnection -ComputerName '127.0.0.1' -Port 3307 -InformationLevel Quiet -WarningAction SilentlyContinue)) {
    Write-Host '[3/3] MySQL 未运行。' -ForegroundColor DarkGray
} else {
    Write-Host '[3/3] 停止 MySQL...' -ForegroundColor Yellow
    $stopped = $false
    $mysqlAdmin = Join-Path $MySqlHome 'bin\mysqladmin.exe'
    if (Test-Path $mysqlAdmin) {
        try {
            & $mysqlAdmin --defaults-file="$MySqlIni" --protocol=tcp -uroot shutdown 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) { $stopped = $true }
        } catch {
            $stopped = $false
        }
    }
    if (-not $stopped) {
        $mysqlPid = Get-PortOwner 3307
        if ($mysqlPid -and (Test-OurProcess -ProcessId $mysqlPid -Pattern 'mysqld')) {
            Stop-Tree -ProcessId $mysqlPid -Label 'MySQL'
        }
    } else {
        Write-Host '      已通过 mysqladmin 优雅关闭 MySQL' -ForegroundColor Green
    }
}

if (Test-Path $StateFile) {
    Remove-Item $StateFile -Force -ErrorAction SilentlyContinue
}

Write-Host ''
$remaining = @()
foreach ($port in @($BackendPort, $FrontendPort, 3307)) {
    if (Test-NetConnection -ComputerName '127.0.0.1' -Port $port -InformationLevel Quiet -WarningAction SilentlyContinue) {
        $remaining += $port
    }
}
if ($remaining.Count -eq 0) {
    Write-Host '  已全部停止。' -ForegroundColor Green
} else {
    Write-Host "  仍在监听：$($remaining -join ', ')" -ForegroundColor Yellow
}
Write-Host ''