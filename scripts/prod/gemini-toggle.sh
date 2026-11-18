#!/usr/bin/env bash
# gemini-toggle.sh — liga/desliga o matching híbrido (Gemini) em PRODUÇÃO de forma reversível, recriando SÓ o backend.
#   scripts/prod/gemini-toggle.sh status
#   scripts/prod/gemini-toggle.sh enable  --allow-from-creds /opt/nexora/demo-creds.json
#   scripts/prod/gemini-toggle.sh disable
# enable: exige GEMINI_API_KEY já preenchida no .env.prod (você a insere; este script NUNCA a lê nem imprime), mantém a restrição
# ligada e grava GEMINI_ALLOWED_USER_IDS (IDs imutáveis do estudante e da empresa fictícios; só a contagem é impressa). Não faz nenhuma chamada ao Gemini.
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
    echo "GEMINI_MATCHING_ENABLED=$(envval GEMINI_MATCHING_ENABLED) | restrição=$(envval GEMINI_RESTRICT_TO_ALLOWLIST) | contas autorizadas=$(envval GEMINI_ALLOWED_USER_IDS | tr ',' '\n' | grep -c . || true) | chave preenchida=$([ -n "$(envval GEMINI_API_KEY)" ] && echo sim || echo não)" ;;
  enable)
    [ -n "$(envval GEMINI_API_KEY)" ] || die "GEMINI_API_KEY está vazia no .env.prod: insira a chave primeiro (procedimento do guia)."
    ids=""
    while [ $# -gt 0 ]; do case "$1" in
      --allow-from-creds)
        # Só contas FICTÍCIAS do demo-seed: confere o domínio do e-mail e usa o ID imutável (nunca o e-mail, que o titular pode trocar).
        ids="$(python3 - "$2" <<'PY'
import json, re, sys
c = json.load(open(sys.argv[1]))["accounts"]; out = []
for r in ("student", "company"):
    a = c[r]
    if not a["email"].endswith("@ficticio.invalid"): sys.exit(f"conta {r} não é @ficticio.invalid")
    if not re.fullmatch(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", a["userId"]): sys.exit(f"userId inválido ({r})")
    out.append(a["userId"])
print(",".join(out))
PY
)" || die "arquivo de credenciais fictícias inválido."; shift 2;;
      *) die "argumento desconhecido: $1 (use --allow-from-creds ARQUIVO)";; esac; done
    [ -n "$ids" ] || ids="$(envval GEMINI_ALLOWED_USER_IDS)"
    [ -n "$ids" ] || die "informe --allow-from-creds ARQUIVO: sem contas autorizadas, ninguém recebe o híbrido."
    echo ">> $(echo "$ids" | tr ',' '\n' | grep -c .) conta(s) autorizada(s) por ID; restrição LIGADA; recriando SOMENTE o backend..." >&2
    setv GEMINI_RESTRICT_TO_ALLOWLIST true; setv GEMINI_ALLOWED_USER_IDS "$ids"; setv GEMINI_MATCHING_ENABLED true
    dc up -d --no-deps backend >/dev/null 2>&1 || die "falha ao recriar o backend."
    wait_healthy && echo ">> backend saudável com o matching híbrido restrito." >&2 || die "o backend não ficou saudável (veja: scripts/prod/dcp.sh logs backend); use 'disable' para reverter." ;;
  disable)
    setv GEMINI_MATCHING_ENABLED false
    dc up -d --no-deps backend >/dev/null 2>&1 || die "falha ao recriar o backend."
    wait_healthy && echo ">> matching híbrido DESLIGADO (estruturado para todos)." >&2 || die "backend não ficou saudável." ;;
  *) die "uso: gemini-toggle.sh status|enable|disable" ;;
esac
