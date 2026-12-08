#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
HEALTH_URL="http://127.0.0.1:3000/api/v1/health"

if curl -sf "$HEALTH_URL" >/dev/null 2>&1; then
  echo "Server sudah berjalan di port 3000."
  exit 0
fi

echo "Menyalakan Kontenin server..."
cd "$SCRIPT_DIR"
nohup npm start > "$SCRIPT_DIR/server.log" 2>&1 &

for _ in {1..20}; do
  if curl -sf "$HEALTH_URL" >/dev/null 2>&1; then
    echo "Server siap di port 3000."
    exit 0
  fi
  sleep 0.3
done

echo "Server gagal merespons. Cek $SCRIPT_DIR/server.log" >&2
exit 1

