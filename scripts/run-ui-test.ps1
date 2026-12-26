# Starts the Alumni Network Spring Boot app with seeded UI test data (embedded H2).
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")
mvn spring-boot:run "-Dspring-boot.run.profiles=ui-test"
