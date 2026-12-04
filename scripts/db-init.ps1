# 初始化隔离的 MySQL 实例（仅首次需要）：
#  1) 依据项目实际路径生成 my.ini（系统 ANSI 编码，兼容中文目录）
#  2) 生成 .local/mysql-data 数据目录（root 无密码，仅监听 127.0.0.1）
#  3) 创建 netboard 数据库与最小权限应用账号（账号密码取自 .env）
# 用法：powershell -ExecutionPolicy Bypass -File scripts\db-init.ps1
. "$PSScriptRoot\env.ps1"

Write-NetBoardMySqlIni

if (-not (Test-Path (Join-Path $MySqlData 'ibdata1'))) {
    if (Test-Path $MySqlData) { Remove-Item -Recurse -Force $MySqlData }
    New-Item -ItemType Directory -Force $MySqlData | Out-Null
    Write-Host "正在初始化 MySQL 数据目录（首次约需 20 秒）..."
    & (Join-Path $MySqlHome 'bin\mysqld.exe') --defaults-file=$MySqlIni --initialize-insecure --console
    if ($LASTEXITCODE -ne 0) { throw "MySQL 数据目录初始化失败，退出码 $LASTEXITCODE。" }
} else {
    Write-Host "MySQL 数据目录已存在，跳过初始化。"
}

& "$PSScriptRoot\db-start.ps1"

if (-not $env:DB_PASSWORD) { throw ".env 中缺少 DB_PASSWORD。" }
$mysql = Join-Path $MySqlHome 'bin\mysql.exe'

# root 初始无密码，仅限本机回环连接。
$sql = @"
CREATE DATABASE IF NOT EXISTS netboard CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS netboard_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'netboard_app'@'127.0.0.1' IDENTIFIED BY '$($env:DB_PASSWORD)';
CREATE USER IF NOT EXISTS 'netboard_app'@'localhost' IDENTIFIED BY '$($env:DB_PASSWORD)';
ALTER USER 'netboard_app'@'127.0.0.1' IDENTIFIED BY '$($env:DB_PASSWORD)';
ALTER USER 'netboard_app'@'localhost' IDENTIFIED BY '$($env:DB_PASSWORD)';
GRANT ALL PRIVILEGES ON netboard.* TO 'netboard_app'@'127.0.0.1';
GRANT ALL PRIVILEGES ON netboard.* TO 'netboard_app'@'localhost';
GRANT ALL PRIVILEGES ON netboard_test.* TO 'netboard_app'@'127.0.0.1';
GRANT ALL PRIVILEGES ON netboard_test.* TO 'netboard_app'@'localhost';
FLUSH PRIVILEGES;
"@
$sql | & $mysql --defaults-file=$MySqlIni -uroot --protocol=tcp
if ($LASTEXITCODE -ne 0) { throw "创建数据库/账号失败，退出码 $LASTEXITCODE。" }
Write-Host "数据库 netboard / netboard_test 与应用账号 netboard_app 已就绪。"