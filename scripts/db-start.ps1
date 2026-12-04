# 启动项目内嵌的 MySQL 8.4（127.0.0.1:3307，数据目录 .local/mysql-data）。
. "$PSScriptRoot\env.ps1"

if (-not (Test-Path (Join-Path $MySqlData 'ibdata1'))) {
    throw "MySQL 数据目录尚未初始化，请先运行 scripts/db-init.ps1。"
}
Write-NetBoardMySqlIni

$probe = Test-NetConnection -ComputerName 127.0.0.1 -Port 3307 -InformationLevel Quiet -WarningAction SilentlyContinue
if ($probe) {
    Write-Host "MySQL 已在 127.0.0.1:3307 运行。"
    return
}

New-Item -ItemType Directory -Force $LocalDir | Out-Null
Write-Host "正在启动 MySQL (127.0.0.1:3307)..."
Start-Process -FilePath (Join-Path $MySqlHome 'bin\mysqld.exe') `
    -ArgumentList "--defaults-file=$MySqlIni" `
    -WindowStyle Hidden -WorkingDirectory $Root | Out-Null

$deadline = (Get-Date).AddSeconds(90)
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 700
    if (Test-NetConnection -ComputerName 127.0.0.1 -Port 3307 -InformationLevel Quiet -WarningAction SilentlyContinue) {
        Write-Host "MySQL 已就绪。"
        return
    }
}
throw "MySQL 启动超时，请查看 .local/mysql-error.log。"