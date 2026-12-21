param(
    [Parameter(Mandatory=$true)][string]$BackupPath,
    [string]$DatabaseName = ('hms_restore_' + [guid]::NewGuid().ToString('N'))
)
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$backup = [IO.Path]::GetFullPath($BackupPath)
if (-not $backup.StartsWith($projectRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Select a backup inside HMS-Backend.'
}
if ($DatabaseName -notmatch '^hms_restore_[a-z0-9_]+$' -or $DatabaseName.Length -gt 63) {
    throw 'Restore verification requires a new database named hms_restore_...'
}
if (-not (Test-Path -LiteralPath $backup -PathType Leaf)) { throw 'Backup file not found.' }
$temporaryDump = '/tmp/hms-restore-' + [guid]::NewGuid().ToString('N') + '.dump'
Push-Location -LiteralPath $projectRoot
try {
    docker compose --env-file .env -f compose.yaml exec -T db createdb --username=hms_owner --template=template0 --owner=hms_migrator $DatabaseName
    if ($LASTEXITCODE -ne 0) { throw 'A new restore database could not be created. Existing databases will not be overwritten.' }
    docker compose --env-file .env -f compose.yaml cp $backup ('db:' + $temporaryDump)
    if ($LASTEXITCODE -ne 0) { throw 'Copying the backup failed.' }
    docker compose --env-file .env -f compose.yaml exec -T db pg_restore --username=hms_owner --role=hms_migrator --dbname=$DatabaseName --no-owner --no-privileges --single-transaction --exit-on-error $temporaryDump
    if ($LASTEXITCODE -ne 0) { throw 'Restore verification failed.' }
    docker compose --env-file .env -f compose.yaml exec -T db psql --username=hms_owner --dbname=$DatabaseName --set=ON_ERROR_STOP=1 --command='REVOKE ALL ON flyway_schema_history FROM appuser; REVOKE UPDATE, DELETE ON audit_events FROM appuser; SELECT version, success FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank; SELECT count(*) AS roles FROM roles; SELECT count(*) AS users FROM users;'
    if ($LASTEXITCODE -ne 0) { throw 'Restored database checks failed.' }
    docker compose --env-file .env -f compose.yaml exec -T db rm -- $temporaryDump
    if ($LASTEXITCODE -ne 0) { throw 'Temporary restore cleanup failed.' }
    Write-Output ('Restored to separate database: ' + $DatabaseName)
} finally { Pop-Location }
