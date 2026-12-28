#!/usr/bin/env bash
# Menggabungkan setiap Edge Function menjadi satu berkas untuk ditempel di dashboard Supabase.
# Pakai: setup/bundle.sh <folder-hasil>
set -euo pipefail
cd "$(dirname "$0")/.."
for name in sync-matches admob-ssv product-info generate-quiz; do
    npx --yes esbuild "functions/$name/index.ts" --bundle "--external:npm:*" --format=esm --target=es2022 --charset=utf8 --outfile="$1/$name.js"
done
