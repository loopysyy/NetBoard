# 运行后端集成测试：使用 netboard_test 库，避免污染演示数据。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\backend-test.ps1 [-Test <类名或方法>]
param(
    [string]$Test = ''
)

. "$PSScriptRoot\env.ps1"

# 受限环境下 %TEMP% 不可写时，Maven/Surefire/Tomcat 需要项目内的临时目录。
$testTemp = Join-Path $Root '.tmp-test'
New-Item -ItemType Directory -Force $testTemp | Out-Null
$env:TEMP = $testTemp
$env:TMP = $testTemp

if (-not (Test-Path (Join-Path $MySqlData 'ibdata1'))) {
    throw "MySQL 数据目录尚未初始化，请先运行 scripts/db-init.ps1。"
}

$probe = Test-NetConnection -ComputerName 127.0.0.1 -Port 3307 -InformationLevel Quiet -WarningAction SilentlyContinue
if (-not $probe) {
    throw "MySQL 未运行。请先执行 scripts/db-start.ps1（或在新终端运行 scripts/db-init.ps1）。"
}

Push-Location (Join-Path $Root 'backend')
try {
    if ($Test) {
        & mvn -q -Dtest=$Test test
    } else {
        & mvn -q test
    }
    $code = $LASTEXITCODE
} finally {
    Pop-Location
}
exit $code