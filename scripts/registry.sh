#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
user=$(sed -n 's/^DOCKERHUB_USER=//p' .env | tr -d '\r')
[[ "$user" =~ ^[a-z0-9][a-z0-9_-]+$ && "$user" != local ]] || { echo "Укажите DOCKERHUB_USER в .env"; exit 1; }
docker login -u "$user"
docker compose build
docker compose push drivers washes notify
docker compose pull drivers washes notify
docker compose up -d --no-build --force-recreate --wait
docker compose ps
./scripts/check.sh
