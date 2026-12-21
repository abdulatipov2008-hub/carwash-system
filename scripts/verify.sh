#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
base=http://127.0.0.1:8080
./scripts/check.sh
python3 scripts/scenario.py
docker compose exec -T redis redis-cli TTL washes:all
docker compose logs notify | grep УВЕДОМЛЕНИЕ | tail -2
docker compose exec -T drivers whoami | grep -w app
docker network inspect carwash-system_backend --format '{{.Internal}}' | grep true
curl -sI "$base/health" | tr -d '\r' | grep -ix 'Server: nginx'
test "$(curl -s -o /dev/null -w '%{http_code}' "$base/admin")" = 404
codes=$(for i in {1..25}; do curl -s -o /dev/null -w '%{http_code} ' "$base/api/washes"; done)
echo "$codes"
grep -q 429 <<< "$codes"
docker compose up -d --wait --scale washes=2
docker compose restart gateway
curl -fsS --retry 8 --retry-connrefused "$base/health"
addresses=$(for i in {1..6}; do curl -fsS -D - -o /dev/null "$base/health/washes" | tr -d '\r' | grep -i '^X-Upstream:'; done)
echo "$addresses"
test "$(sort -u <<< "$addresses" | wc -l)" -eq 2
docker compose ps
echo "Проверка сохранности уникальной записи"
stamp=Test-$(date +%s)
id=$(curl -fsS -H 'Content-Type: application/json' -d "{\"fullName\":\"$stamp\",\"phone\":\"000\"}" "$base/api/drivers" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
docker compose down
docker compose up -d --wait
curl -fsS "$base/api/drivers/$id" | grep "$stamp"
curl -fsS -X DELETE "$base/api/drivers/$id"
./scripts/check.sh
