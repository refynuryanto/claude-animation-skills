#!/usr/bin/env bash
# Uji migrasi pada database sementara. Butuh PostgreSQL 15+ dan user yang boleh membuat DB & role.
set -euo pipefail
cd "$(dirname "$0")/.."
db="tebakbola_test_$$"
createdb "$db"
trap 'dropdb --force "$db"' EXIT
run() { psql -X -q -v ON_ERROR_STOP=1 -d "$db" "$@"; }
run -f tests/stub_supabase.sql
for f in migrations/*.sql; do run -1 -f "$f"; done
run -v seed=seed.sql -f tests/test.sql -f tests/campaign.sql -f tests/sync.sql -f tests/league.sql -f tests/products.sql -f <(grep -v "^create extension" setup/cron.sql) -f tests/cron.sql -f setup/cek.sql 2>&1 >/dev/null | sed -E 's/^psql:[^ ]+ //; s/^NOTICE:  //'
echo "SEMUA TEST LULUS"
