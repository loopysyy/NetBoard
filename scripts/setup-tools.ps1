# 一键准备隔离工具链（JDK 21 / Maven 3.9.9 / MySQL 8.4），解压到 .tools，不写系统 PATH、不装服务。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\setup-tools.ps1 [-Force]
param(
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
$Tools = Join-Path $Root '.tools'
$Downloads = Join-Path $Tools 'downloads'
$Downloader = Join-Path $PSScriptRoot 'download.mjs'
New-Item -ItemType Directory -Force $Tools, $Downloads | Out-Null

$node = Get-Command node -ErrorAction SilentlyContinue
if (-not $node) {
    throw "未找到 Node.js（下载器依赖 Node 18+ 的 fetch）。请先安装 Node.js，或手动下载工具链到 .tools 目录。"
}

function Get-ToolZip {
    param([string]$Name, [string]$Url, [string]$ZipName)
    $dest = Join-Path $Downloads $ZipName
    if ((-not $Force) -and (Test-Path $dest) -and ((Get-Item $dest).Length -gt 1MB)) {
        Write-Host "[setup] $Name 压缩包已存在，跳过下载。"
        return $dest
    }
    & $node $Downloader $Url $dest
    if ($LASTEXITCODE -ne 0) {
        throw "$Name 下载失败。可手动下载 $Url 并保存为 $dest。"
    }
    return $dest
}

function Expand-ToolZip {
    param([string]$Name, [string]$Zip, [string]$ProbePath)
    if ((-not $Force) -and (Test-Path $ProbePath)) {
        Write-Host "[setup] $Name 已解压，跳过。"
        return
    }
    Write-Host "[setup] 正在解压 $Name ..."
    & tar -xf $Zip -C $Tools
    if ($LASTEXITCODE -ne 0) {
        throw "$Name 解压失败（需要 Windows 10+ 自带的 tar.exe）。"
    }
}

$jdkZip = Get-ToolZip -Name 'JDK 21 (Temurin)' `
    -Url 'https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse' `
    -ZipName 'jdk21.zip'
$mavenZip = Get-ToolZip -Name 'Maven 3.9.9' `
    -Url 'https://dlcdn.apache.org/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip' `
    -ZipName 'maven-3.9.9.zip'
$mysqlZip = Get-ToolZip -Name 'MySQL 8.4.0' `
    -Url 'https://cdn.mysql.com/Downloads/MySQL-8.4/mysql-8.4.0-winx64.zip' `
    -ZipName 'mysql-8.4.0-winx64.zip'

Expand-ToolZip -Name 'JDK 21' -Zip $jdkZip -ProbePath (Join-Path $Tools 'jdk21\bin\java.exe')
if ((-not (Test-Path (Join-Path $Tools 'jdk21\bin\java.exe'))) -and (Test-Path (Join-Path $Tools 'jdk-21.0.13.1+2\bin\java.exe'))) {
    # 历史版本目录名不再重命名，env.ps1 会自动探测 jdk-21* 目录。
}
Expand-ToolZip -Name 'Maven' -Zip $mavenZip -ProbePath (Join-Path $Tools 'apache-maven-3.9.9\bin\mvn.cmd')
Expand-ToolZip -Name 'MySQL' -Zip $mysqlZip -ProbePath (Join-Path $Tools 'mysql-8.4.0-winx64\bin\mysqld.exe')

. "$PSScriptRoot\env.ps1"
& (Join-Path $JdkHome 'bin\java.exe') -version
if ($LASTEXITCODE -ne 0) {
    throw "JDK 校验失败，请检查 .tools 目录。"
}
Write-Host "[setup] 工具链已就绪：" -ForegroundColor Green
Write-Host "  JDK   : $JdkHome"
Write-Host "  Maven : $MavenHome"
Write-Host "  MySQL : $MySqlHome"
Write-Host "下一步：复制 .env.example 为 .env 并填写密码/加入码，然后运行 scripts\db-init.ps1、scripts\backend.ps1。"