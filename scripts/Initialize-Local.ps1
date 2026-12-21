param([string]$AdminEmail = 'admin@hms.test', [int]$AppPort = 58080, [int]$PostgresPort = 55432)
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$settingsPath = Join-Path $projectRoot '.env'
if (Test-Path -LiteralPath $settingsPath) { throw 'Local settings already exist; they will not be overwritten.' }
if ($AppPort -lt 1024 -or $AppPort -gt 65535 -or $PostgresPort -lt 1024 -or $PostgresPort -gt 65535 -or $AppPort -eq $PostgresPort) {
    throw 'Choose different application and database ports between 1024 and 65535.'
}
foreach ($port in @($AppPort, $PostgresPort)) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $port)
    try { $listener.Start() } finally { $listener.Stop() }
}
function New-LocalSecret([int]$Bytes) {
    return [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes($Bytes))
}
$settings = [ordered]@{
    SPRING_DATASOURCE_PASSWORD = New-LocalSecret 32
    POSTGRES_OWNER_PASSWORD = New-LocalSecret 32
    SPRING_FLYWAY_PASSWORD = New-LocalSecret 32
    APP_JWT_SECRET = New-LocalSecret 64
    APP_BOOTSTRAP_ADMIN_EMAIL = $AdminEmail
    APP_BOOTSTRAP_ADMIN_PASSWORD = New-LocalSecret 24
    POSTGRES_PORT = $PostgresPort
    APP_PORT = $AppPort
}
$lines = foreach ($setting in $settings.GetEnumerator()) { $setting.Key + '=' + $setting.Value }
[IO.File]::WriteAllText($settingsPath, ($lines -join "`n") + "`n", [Text.UTF8Encoding]::new($false))
Write-Output 'Private local settings created in .env. Credentials were not printed.'
