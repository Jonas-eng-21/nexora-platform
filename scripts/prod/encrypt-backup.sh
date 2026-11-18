#!/usr/bin/env bash
# encrypt-backup.sh — empacota e CRIPTOGRAFA (AES-256, gpg simétrico) uma pasta de backup para guardar fora do seu computador
# (nuvem, pendrive, outro disco). A frase-senha fica só com você (gerenciador de senhas): sem ela o arquivo é irrecuperável.
# Uso: scripts/prod/encrypt-backup.sh <pasta-do-backup> <arquivo-de-saída.tar.gpg>
#      (interativo; para automação consciente: NEXORA_GPG_PASSFILE=/caminho/arquivo-com-a-frase, modo 600)
# Restaurar: gpg -d arquivo.tar.gpg | tar -x   (depois: restore-check.sh na pasta extraída)
set -euo pipefail
SRC="${1:?informe a pasta do backup}"; OUT="${2:?informe o arquivo de saída (.tar.gpg)}"
[ -f "$SRC/SHA256SUMS" ] || { echo "ERRO: $SRC não parece um backup (sem SHA256SUMS)." >&2; exit 2; }
( cd "$SRC" && sha256sum -c SHA256SUMS >/dev/null ) || { echo "ERRO: checksums do backup não conferem; não vou criptografar." >&2; exit 3; }
GPG=(gpg --batch --yes --symmetric --cipher-algo AES256 --output "$OUT")
if [ -n "${NEXORA_GPG_PASSFILE:-}" ]; then
  [ "$(stat -c %a "$NEXORA_GPG_PASSFILE")" = "600" ] || { echo "ERRO: $NEXORA_GPG_PASSFILE deve ter modo 600." >&2; exit 2; }
  GPG+=(--pinentry-mode loopback --passphrase-file "$NEXORA_GPG_PASSFILE")
else
  GPG=(gpg --symmetric --cipher-algo AES256 --output "$OUT")   # pede a frase no terminal (duas vezes)
fi
umask 077
tar -C "$(dirname "$SRC")" -cf - "$(basename "$SRC")" | "${GPG[@]}"
( cd "$(dirname "$OUT")" && sha256sum "$(basename "$OUT")" > "$(basename "$OUT").sha256" )
echo ">> Criptografado: $OUT ($(du -h "$OUT" | cut -f1)) + $(basename "$OUT").sha256"
