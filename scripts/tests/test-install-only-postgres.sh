#!/usr/bin/env bash
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
repoRoot="$(cd "$script_dir/../.." && pwd -P)"

cd "$repoRoot"

# This test is intentionally minimal: install and start PostgreSQL.
# No firewall/network hardening here; just installation + service up.

export DB_NAME="${DB_NAME:-projeto}"
export DB_USER="${DB_USER:-server}"
export DB_PASS="${DB_PASS:-A23_projeto!}"
export DB_HOST="${DB_HOST:-localhost}"
export DB_PORT="${DB_PORT:-5432}"

if ! command -v sudo >/dev/null 2>&1; then
  echo "FAIL: sudo is required to install/start PostgreSQL." >&2
  exit 1
fi

if ! command -v psql >/dev/null 2>&1; then
  echo "Installing PostgreSQL..." >&2
  sudo apt-get update -y
  sudo apt-get install -y postgresql postgresql-contrib
fi

echo "Starting PostgreSQL service..." >&2
sudo systemctl enable --now postgresql

# Quick readiness check (best effort)
if command -v pg_isready >/dev/null 2>&1; then
  pg_isready -h "$DB_HOST" -p "$DB_PORT" >/dev/null 2>&1 || true
fi

# Optional: create DB + user expected by this repo.
echo "Ensuring database/user exist..." >&2
DB_PASS_ESC="${DB_PASS//\'/\'\'}"

if ! sudo -i -u postgres psql -tAc "SELECT 1 FROM pg_database WHERE datname='${DB_NAME}'" | grep -q 1; then
  sudo -i -u postgres createdb "${DB_NAME}"
fi

if ! sudo -i -u postgres psql -tAc "SELECT 1 FROM pg_roles WHERE rolname='${DB_USER}'" | grep -q 1; then
  sudo -i -u postgres psql -v ON_ERROR_STOP=1 -c "CREATE ROLE \"${DB_USER}\" LOGIN PASSWORD '${DB_PASS_ESC}';"
else
  sudo -i -u postgres psql -v ON_ERROR_STOP=1 -c "ALTER ROLE \"${DB_USER}\" WITH LOGIN PASSWORD '${DB_PASS_ESC}';"
fi

sudo -i -u postgres psql -v ON_ERROR_STOP=1 -c "GRANT ALL PRIVILEGES ON DATABASE \"${DB_NAME}\" TO \"${DB_USER}\";"

# Ensure the application role can create tables in the default schema.
# Newer Postgres setups (or hardened defaults) can remove CREATE on schema public.
sudo -i -u postgres psql -v ON_ERROR_STOP=1 -c "ALTER DATABASE \"${DB_NAME}\" OWNER TO \"${DB_USER}\";"
sudo -i -u postgres psql -v ON_ERROR_STOP=1 -d "${DB_NAME}" -c "ALTER SCHEMA public OWNER TO \"${DB_USER}\";"
sudo -i -u postgres psql -v ON_ERROR_STOP=1 -d "${DB_NAME}" -c "GRANT USAGE, CREATE ON SCHEMA public TO \"${DB_USER}\";"

echo "PASS: Postgres installed and running."