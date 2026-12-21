#!/bin/sh
set -eu
psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --set=ON_ERROR_STOP=1 \
  --set=app_password="$APP_USER_PASSWORD" --set=migrator_password="$MIGRATOR_PASSWORD" <<'SQL'
CREATE ROLE hms_migrator LOGIN PASSWORD :'migrator_password';
CREATE ROLE appuser LOGIN PASSWORD :'app_password';
ALTER DATABASE hospitaldb OWNER TO hms_migrator;
GRANT USAGE ON SCHEMA public TO appuser;
ALTER DEFAULT PRIVILEGES FOR ROLE hms_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO appuser;
ALTER DEFAULT PRIVILEGES FOR ROLE hms_migrator IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO appuser;
SQL
