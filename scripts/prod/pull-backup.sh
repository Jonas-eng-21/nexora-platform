#!/usr/bin/env bash
# pull-backup.sh — roda na SUA MÁQUINA (não na VPS): traz o backup mais recente da VPS para um destino independente,
# confere os checksums, testa a restauração em ambiente descartável e mantém só os últimos KEEP backups.
# Uso: NEXORA_VPS=nexora-admin@IP_OU_DOMINIO scripts/prod/pull-backup.sh
# Requer chave SSH autorizada e Docker local. Os backups ficam em ~/nexora-backups/prod (700), fora do repositório e nunca publicados.
set -euo pipefail
VPS="${NEXORA_VPS:?defina NEXORA_VPS=usuario@host}"
DEST="${NEXORA_BACKUP_DEST:-$HOME/nexora-backups/prod}"
KEEP="${KEEP:-8}"
REMOTE_DIR="${REMOTE_BACKUP_DIR:-/var/backups/nexora}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
umask 077; mkdir -p "$DEST"; chmod 700 "$DEST"
LATEST="$(ssh -o BatchMode=yes "$VPS" "ls -1d $REMOTE_DIR/nexora-* 2>/dev/null | grep -v INCONSISTENTE | tail -n 1")"
[ -n "$LATEST" ] || { echo "ERRO: nenhum backup encontrado em $REMOTE_DIR na VPS." >&2; exit 2; }
NAME="$(basename "$LATEST")"
if [ -d "$DEST/$NAME" ]; then echo ">> $NAME já está em $DEST."; else
  ssh -o BatchMode=yes "$VPS" "test ! -e $LATEST/INCONSISTENTE" || { echo "ERRO: o backup $NAME está marcado INCONSISTENTE." >&2; exit 3; }
  scp -q -r -o BatchMode=yes "$VPS:$LATEST" "$DEST/"; echo ">> copiado: $DEST/$NAME"
fi
( cd "$DEST/$NAME" && sha256sum -c SHA256SUMS )
"$HERE/restore-check.sh" "$DEST/$NAME"
ls -1dt "$DEST"/nexora-* | tail -n +"$((KEEP + 1))" | while read -r old; do rm -rf -- "$old"; done
# Cópia MENSAL criptografada (1 por mês, 6 meses): só se houver frase-senha (NEXORA_GPG_PASSFILE) ou terminal interativo.
MONTHLY="${NEXORA_MONTHLY_DEST:-$(dirname "$DEST")/monthly}"; MONTH="$(date +%Y-%m)"
if ! ls "$MONTHLY"/nexora-"$MONTH"-*.tar.gpg >/dev/null 2>&1; then
  if [ -n "${NEXORA_GPG_PASSFILE:-}" ] || [ -t 0 ]; then
    mkdir -p "$MONTHLY"; chmod 700 "$MONTHLY"
    "$HERE/encrypt-backup.sh" "$DEST/$NAME" "$MONTHLY/nexora-$MONTH-$NAME.tar.gpg"
    ls -1dt "$MONTHLY"/nexora-*.tar.gpg | tail -n +7 | while read -r old; do rm -f -- "$old" "$old.sha256"; done
  else
    echo "AVISO: cópia mensal criptografada pulada (sem NEXORA_GPG_PASSFILE e sem terminal interativo)." >&2
  fi
fi
echo ">> Backup externo conferido e restaurável: $DEST/$NAME (mantidos os $KEEP mais recentes)."
