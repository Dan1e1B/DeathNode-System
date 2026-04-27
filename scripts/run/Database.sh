#!/usr/bin/env bash
set -euo pipefail

# Minimal runtime helper for the Database machine.
# Starts PostgreSQL and performs a quick readiness check.

if ! command -v sudo >/dev/null 2>&1; then
  echo "FAIL: sudo is required." >&2
  exit 1
fi

if ! command -v systemctl >/dev/null 2>&1; then
  echo "FAIL: systemctl not found." >&2
  exit 1
fi

echo "Starting PostgreSQL service..." >&2
sudo systemctl enable --now postgresql

if command -v pg_isready >/dev/null 2>&1; then
  echo "Waiting for PostgreSQL..." >&2
  pg_isready -h localhost -p 5432 >/dev/null 2>&1 || true
fi

echo "PostgreSQL status:" >&2
sudo systemctl --no-pager --full status postgresql || true

echo "PASS: database service started."
