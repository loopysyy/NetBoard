# Start the packaged backend jar with the isolated local environment.
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"

$runTmp = Join-Path $Root '.tmp-run'
New-Item -ItemType Directory -Force -Path $runTmp | Out-Null
$env:TEMP = $runTmp
$env:TMP = $runTmp

$jar = Join-Path $Root 'backend\target\netboard.jar'
if (-not (Test-Path $jar)) {
  throw "Backend jar not found: $jar (run 'mvn -q -DskipTests package' in backend first)."
}

Push-Location (Join-Path $Root 'backend')
try {
  & (Join-Path $JdkHome 'bin\java.exe') -jar $jar
} finally {
  Pop-Location
}