# 启动后端（Spring Boot，127.0.0.1:8080）。会先确保内嵌 MySQL 已启动。
. "$PSScriptRoot\env.ps1"
& "$PSScriptRoot\db-start.ps1"

& (Join-Path $MavenHome 'bin\mvn.cmd') -f (Join-Path $Root 'backend\pom.xml') spring-boot:run