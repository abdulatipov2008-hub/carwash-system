#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
umask 077
if [[ ! -e .env ]]; then
  password=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
  printf 'DOCKERHUB_USER=%s\nDB_PASSWORD=%s\n' "${1:-local}" "$password" > .env
fi
chmod 600 .env
git check-ignore .env 2>/dev/null || true
ls -l .env
