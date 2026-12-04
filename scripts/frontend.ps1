# 启动前端开发服务器（Vite，http://localhost:5173）。
. "$PSScriptRoot\env.ps1"
Push-Location (Join-Path $Root 'frontend')
try {
    npm run dev
} finally {
    Pop-Location
}