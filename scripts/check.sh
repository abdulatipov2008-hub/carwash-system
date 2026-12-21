#!/usr/bin/env bash
set -u
cd "$(dirname "$0")/.."
base=${BASE:-http://127.0.0.1:8080}
ok=0
fail=0
for s in drivers washes notify; do
  code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 8 "$base/health/$s")
  if [[ "$code" == 200 ]]; then
    echo "[OK] $s отвечает 200"
    ((ok+=1))
  else
    echo "[FAIL] $s отвечает $code"
    ((fail+=1))
  fi
done
if logs=$(docker compose logs --no-color 2>/dev/null); then
  echo "Строк с ERROR в логах: $(grep -c ERROR <<< "$logs")"
else
  echo "Журнал Docker недоступен"
fi
echo "Итого: OK=$ok, FAIL=$fail"
exit "$fail"
