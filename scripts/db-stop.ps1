# 停止项目内嵌 MySQL。
. "$PSScriptRoot\env.ps1"

$probe = Test-NetConnection -ComputerName 127.0.0.1 -Port 3307 -InformationLevel Quiet -WarningAction SilentlyContinue
if (-not $probe) {
    Write-Host "MySQL 未在运行。"
    return
}
& (Join-Path $MySqlHome 'bin\mysqladmin.exe') --defaults-file=$MySqlIni -uroot shutdown
Write-Host "MySQL 已停止。"