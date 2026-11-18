#!/usr/bin/env bash
# gemini-toggle.sh — liga/desliga o matching híbrido (Gemini) em PRODUÇÃO de forma reversível, recriando SÓ o backend.
#   scripts/prod/gemini-toggle.sh status
#   scripts/prod/gemini-toggle.sh enable  [--allow-from-creds /opt/nexora/demo-creds.json | --allow e1@x,e2@y]
#   scripts/prod/gemini-toggle.sh disable
# enable: exige GEMINI_API_KEY já preenchida no .env.prod (você a insere; este script NUNCA a lê nem imprime), mantém a restrição
# ligada e grava GEMINI_ALLOWED_EMAILS (estudante e empresa fictícios; só contagem é impressa). Não faz nenhuma chamada ao Gemini.
# disable: GEMINI_MATCHING_ENABLED=false (a chave e a lista permanecem no arquivo; reversível).
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
cmd="${1:-status}"; shift || true
setv() { # setv CHAVE VALOR  (sem imprimir o valor)
  if grep -q "^$1=" "$ENV_FILE"; then sed -i "s|^$1=.*|$1=$2|" "$ENV_FILE"; else printf '%s=%s\n' "$1" "$2" >> "$ENV_FILE"; fi
}
wait_healthy() { for _ in $(seq 1 60); do [ "$(docker inspect -f '{{.State.Health.Status}}' "$(dc ps -aq backend)" 2>/dev/null || true)" = healthy ] && return 0; sleep 3; done; return 1; }
case "$cmd" in
  status)
    echo "GEMINI_MATCHING_ENABLED=$(envval GEMINI_MATCHING_ENABLED) | restrição=$(envval GEMINI_RESTRICT_TO_ALLOWLIST) | contas autorizadas=$(envval GEMINI_ALLOWED_EMAILS | tr ',' '\n' | grep -c . || true) | chave preenchida=$([ -n "$(envval GEMINI_API_KEY)" ] && echo sim || echo não)" ;;
  enable)
    [ -n "$(envval GEMINI_API_KEY)" ] || die "GEMINI_API_KEY está vazia no .env.prod: insira a chave primeiro (procedimento do guia)."
    emails=""
    while [ $# -gt 0 ]; do case "$1" in
      --allow) emails="$2"; shift 2;;
      --allow-from-creds) emails="$(python3 -c 'import json,sys; c=json.load(open(sys.argv[1]))["accounts"]; print(",".join(c[r]["email"] for r in ("student","company")))' "$2")"; shift 2;;
      *) die "argumento desconhecido: $1";; esac; done
    [ -n "$emails" ] || emails="$(envval GEMINI_ALLOWED_EMAILS)"
    [ -n "$emails" ] || die "informe as contas autorizadas (--allow-from-creds ARQUIVO ou --allow e1,e2): sem lista, ninguém recebe o híbrido."
    case "$emails" in *"@ficticio.invalid"*) ;; *) die "a lista não contém contas @ficticio.invalid: a camada gratuita só aceita dados fictícios.";; esac
    echo ">> $(echo "$emails" | tr ',' '\n' | grep -c .) conta(s) autorizada(s); restrição LIGADA; recriando SOMENTE o backend..." >&2
    setv GEMINI_RESTRICT_TO_ALLOWLIST true; setv GEMINI_ALLOWED_EMAILS "$emails"; setv GEMINI_MATCHING_ENABLED true
    dc up -d --no-deps backend >/dev/null 2>&1 || die "falha ao recriar o backend."
    wait_healthy && echo ">> backend saudável com o matching híbrido restrito." >&2 || die "o backend não ficou saudável (veja: scripts/prod/dcp.sh logs backend); use 'disable' para reverter." ;;
  disable)
    setv GEMINI_MATCHING_ENABLED false
    dc up -d --no-deps backend >/dev/null 2>&1 || die "falha ao recriar o backend."
    wait_healthy && echo ">> matching híbrido DESLIGADO (estruturado para todos)." >&2 || die "backend não ficou saudável." ;;
  *) die "uso: gemini-toggle.sh status|enable|disable" ;;
esac
