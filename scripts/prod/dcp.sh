#!/usr/bin/env bash
# dcp.sh — "docker compose" SEMPRE da produção (projeto nexora-prod, .env.prod), com as travas de isolamento.
#   scripts/prod/dcp.sh ps | logs -f backend | up -d --build | stop backend | restart web ...
# Recusa comandos que apagam dados (down -v/--volumes, rm -v): volumes de produção só saem por decisão manual e consciente.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
for a in "$@"; do
  case "$a" in
    -v|--volumes) die "'$a' apagaria volumes (banco/PDFs de produção): bloqueado neste script." ;;
  esac
done
[ "$#" -gt 0 ] || die "informe o subcomando do docker compose (ex.: ps)."
dc "$@"
