#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
base=http://127.0.0.1:8080
./scripts/check.sh
python3 scripts/scenario.py
ttl=$(docker compose exec -T redis redis-cli TTL washes:all)
echo "Redis TTL washes:all = $ttl"
test "$ttl" -gt 0 && test "$ttl" -le 30 || exit 1
docker compose exec -T redis redis-cli GET washes:all
docker compose logs notify | grep УВЕДОМЛЕНИЕ | tail -2
for service in drivers washes notify; do
  uid=$(docker compose exec -T "$service" whoami)
  echo "$service: $uid"
  test "$uid" = app
done
for service in drivers washes notify db redis; do
  count=$(docker inspect -f '{{len .HostConfig.PortBindings}}' "$(docker compose ps -q "$service")")
  echo "$service: published ports = $count"
  test "$count" = 0
done
echo "backend internal:"
docker network inspect carwash-system_backend --format '{{.Internal}}' | grep true
curl -sI "$base/health" | tr -d '\r' | grep -ix 'Server: nginx'
status=$(curl -s -o /dev/null -w '%{http_code}' "$base/admin")
echo "GET /admin $status"
test "$status" = 404
codes=$(for i in {1..25}; do curl -s -o /dev/null -w '%{http_code} ' "$base/api/washes"; done)
echo "$codes"
grep -q 429 <<< "$codes"
docker compose up -d --wait --scale washes=2
docker compose restart gateway
# После restart Docker может принять соединение до готовности nginx.
for attempt in {1..30}; do
  if curl -fsS -o /dev/null --max-time 3 "$base/health"; then break; fi
  sleep 1
done
curl -fsS --max-time 5 "$base/health"
echo
addresses=$(for i in {1..6}; do curl -fsS -D - -o /dev/null "$base/health/washes" | tr -d '\r' | grep -i '^X-Upstream:'; done)
echo "$addresses"
test "$(sort -u <<< "$addresses" | wc -l)" -eq 2
docker compose ps
echo "Проверка сохранности уникальной записи"
stamp=Test-$(date +%s)
id=$(curl -fsS -H 'Content-Type: application/json' -d "{\"fullName\":\"$stamp\",\"phone\":\"000\"}" "$base/api/drivers" | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')
curl -fsS "$base/api/drivers/$id" | grep "$stamp"
echo "docker compose down"
docker compose down
docker volume ls | grep carwash-system_db_data
echo "docker compose up -d --wait"
docker compose up -d --wait
curl -fsS "$base/api/drivers/$id" | grep "$stamp"
curl -fsS -X DELETE "$base/api/drivers/$id"
./scripts/check.sh
