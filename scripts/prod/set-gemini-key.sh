#!/usr/bin/env bash
# set-gemini-key.sh — grava a GEMINI_API_KEY no .env.prod. Rode DENTRO de uma sessão SSH interativa na VPS:
#   ssh nexora-prod
#   cd /opt/nexora/app && scripts/prod/set-gemini-key.sh
# A chave é digitada/colada duas vezes, SEM eco, direto do terminal (/dev/tty): não passa por argumento de comando (não aparece
# em "ps"), não fica no histórico do shell, não vai para log nem para a tela. Recusa rodar sem terminal interativo. Não liga o
# Gemini e não reinicia nada: depois use "scripts/prod/gemini-toggle.sh status" (mostra só "chave preenchida=sim").
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
[ -t 0 ] && [ -t 2 ] && [ -r /dev/tty ] || die "este script exige um terminal interativo (use: ssh nexora-prod); nada foi alterado."
IFS= read -rs -p "Cole a GEMINI_API_KEY (não aparece na tela): " K1 </dev/tty; echo >&2
IFS= read -rs -p "Repita a chave para conferir:               " K2 </dev/tty; echo >&2
[ -n "$K1" ] && [ "$K1" = "$K2" ] || { unset K1 K2; die "as duas digitações não conferem (ou estão vazias); nada foi alterado."; }
if [[ "$K1" =~ [[:space:][:cntrl:]] ]] || [ "${#K1}" -lt 20 ] || [ "${#K1}" -gt 100 ]; then
  unset K1 K2; die "formato inesperado (espaços/quebras de linha, ou tamanho fora de 20 a 100 caracteres); nada foi alterado."
fi
umask 077
TMP="$(mktemp "$ENV_FILE.XXXXXX")"
trap 'rm -f "$TMP"' EXIT
grep -v '^GEMINI_API_KEY=' "$ENV_FILE" > "$TMP" || true
printf 'GEMINI_API_KEY=%s\n' "$K1" >> "$TMP"
N="${#K1}"; unset K1 K2
chmod 600 "$TMP"; chown --reference="$ENV_FILE" "$TMP" 2>/dev/null || true
mv "$TMP" "$ENV_FILE"; trap - EXIT
echo ">> Chave gravada em $ENV_FILE ($N caracteres; valor não exibido; arquivo $(stat -c %a "$ENV_FILE"))." >&2
echo ">> O Gemini continua DESLIGADO. Confira com: scripts/prod/gemini-toggle.sh status" >&2
