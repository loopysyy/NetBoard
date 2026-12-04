# 载入项目根目录 .env，并暴露 $Root / 工具链路径给其它脚本。
# 说明：
#  1) 不修改系统 PATH、不注册 Windows 服务，所有运行时资产都在项目内或 ASCII 临时目录。
#  2) MySQL 8.4 的 Windows 版无法从包含非 ASCII 字符的 exe 路径启动（basedir 会被截断），
#     因此当项目路径含中文时，自动把 MySQL 发行版复制到 ASCII 路径（%LOCALAPPDATA% 或 %TEMP%）。
#  3) MySQL 按系统 ANSI 代码页解析选项文件，my.ini 必须以系统 ANSI 编码写出。
# 用法：. "$PSScriptRoot\env.ps1"
$Root = Split-Path -Parent $PSScriptRoot

$envFile = Join-Path $Root '.env'
if (-not (Test-Path $envFile)) {
    throw "缺少 .env 文件。请复制 .env.example 为 .env 并填写 DB_PASSWORD / NETBOARD_JOIN_CODE。"
}
Get-Content -Path $envFile -Encoding UTF8 | ForEach-Object {
    $line = $_.Trim()
    if ($line -eq '' -or $line.StartsWith('#')) { return }
    $idx = $line.IndexOf('=')
    if ($idx -lt 1) { return }
    $key = $line.Substring(0, $idx).Trim()
    $value = $line.Substring($idx + 1).Trim()
    if ($key -match '^[A-Za-z_][A-Za-z0-9_]*$') {
        Set-Item -Path "Env:$key" -Value $value
    }
}

function Test-AsciiPath {
    param([string]$Path)
    return -not ($Path -match '[^\x00-\x7F]')
}

function Test-WritableDirectory {
    param([string]$Path)
    try {
        New-Item -ItemType Directory -Force -Path $Path -ErrorAction Stop | Out-Null
        $probe = Join-Path $Path '.nb-write-probe'
        Set-Content -Path $probe -Value 'ok' -Encoding Ascii -ErrorAction Stop
        Remove-Item -Path $probe -Force -ErrorAction Stop
        return $true
    } catch {
        return $false
    }
}

function Resolve-AsciiRuntimeDir {
    $candidates = @(
        (Join-Path $env:LOCALAPPDATA 'NetBoardRuntime'),
        (Join-Path $env:TEMP 'NetBoardRuntime')
    )
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-AsciiPath $candidate) -and (Test-WritableDirectory $candidate)) {
            return $candidate
        }
    }
    throw "找不到可写的 ASCII 运行时目录，无法在该路径下启动 MySQL：$Root"
}

$Tools = Join-Path $Root '.tools'
$JdkHome = Join-Path $Tools 'jdk-21.0.13.1+2'
$MavenHome = Join-Path $Tools 'apache-maven-3.9.9'
$MySqlSourceHome = Join-Path $Tools 'mysql-8.4.0-winx64'

if (Test-AsciiPath $Root) {
    $MySqlHome = $MySqlSourceHome
    $RuntimeDir = $Tools
} else {
    # MySQL 二进制必须位于 ASCII 路径；数据目录可以留在项目内（.local/mysql-data）。
    $RuntimeDir = Resolve-AsciiRuntimeDir
    $MySqlHome = Join-Path $RuntimeDir 'mysql-8.4.0-winx64'
    if (-not (Test-Path (Join-Path $MySqlHome 'bin\mysqld.exe'))) {
        if (-not (Test-Path (Join-Path $MySqlSourceHome 'bin\mysqld.exe'))) {
            throw "缺少 MySQL 发行版：请先运行 scripts/setup-tools.ps1 下载并解压工具链。"
        }
        Write-Host "[env] 项目路径包含非 ASCII 字符，正在把 MySQL 复制到 $MySqlHome ..."
        $null = New-Item -ItemType Directory -Force -Path (Split-Path -Parent $MySqlHome)
        & robocopy $MySqlSourceHome $MySqlHome /E /NFL /NDL /NJH /NJS /NP | Out-Null
        if ($LASTEXITCODE -ge 8) {
            throw "复制 MySQL 到 ASCII 路径失败，robocopy 退出码 $LASTEXITCODE。"
        }
    }
}

$MySqlIni = Join-Path $RuntimeDir 'my.ini'
$MySqlData = Join-Path $Root '.local\mysql-data'
$LocalDir = Join-Path $Root '.local'

$env:JAVA_HOME = $JdkHome
$env:MAVEN_HOME = $MavenHome
$env:MYSQL_HOME = $MySqlHome
$env:PATH = "$JdkHome\bin;$MavenHome\bin;$MySqlHome\bin;$env:PATH"
# 受限账号可能无法写入 %USERPROFILE%\.m2，依赖仓库固定放项目内（已在 .gitignore 中）。
$env:MAVEN_OPTS = "-Dmaven.repo.local=$Tools\m2\repository"

function Write-NetBoardMySqlIni {
    $ansi = [System.Text.Encoding]::GetEncoding([System.Globalization.CultureInfo]::CurrentCulture.TextInfo.ANSICodePage)
    $base = $MySqlHome.Replace('\', '/')
    $data = $MySqlData.Replace('\', '/')
    $log = (Join-Path $LocalDir 'mysql-error.log').Replace('\', '/')
    $pidFile = (Join-Path $LocalDir 'mysqld.pid').Replace('\', '/')
    $content = @"
[mysqld]
basedir=$base
datadir=$data
port=3307
bind-address=127.0.0.1
mysqlx=0
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
log-error=$log
pid-file=$pidFile
secure-file-priv=
skip-log-bin
default-time-zone=+00:00

[client]
port=3307
host=127.0.0.1
"@
    New-Item -ItemType Directory -Force (Split-Path -Parent $MySqlIni) | Out-Null
    [System.IO.File]::WriteAllText($MySqlIni, $content, $ansi)
}