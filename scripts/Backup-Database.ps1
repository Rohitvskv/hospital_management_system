param([string]$OutputPath)
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if (-not $OutputPath) {
    $OutputPath = Join-Path $projectRoot ('backups\hospitaldb-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.dump')
}
$destination = [IO.Path]::GetFullPath($OutputPath)
if (-not $destination.StartsWith($projectRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Backups must stay inside HMS-Backend.'
}
if (Test-Path -LiteralPath $destination) { throw 'The backup destination already exists.' }
$temporaryDump = '/tmp/hms-backup-' + [guid]::NewGuid().ToString('N') + '.dump'
Push-Location -LiteralPath $projectRoot
try {
    New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
    docker compose --env-file .env -f compose.yaml exec -T db pg_dump --username=hms_owner --dbname=hospitaldb --format=custom --file=$temporaryDump
    if ($LASTEXITCODE -ne 0) { throw 'Database backup failed.' }
    docker compose --env-file .env -f compose.yaml cp ('db:' + $temporaryDump) $destination
    if ($LASTEXITCODE -ne 0) { throw 'Copying the database backup failed.' }
    docker compose --env-file .env -f compose.yaml exec -T db rm -- $temporaryDump
    if ($LASTEXITCODE -ne 0) { throw 'Temporary backup cleanup failed.' }
    Write-Output $destination
} finally { Pop-Location }
