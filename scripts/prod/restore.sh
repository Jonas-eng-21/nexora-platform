#!/usr/bin/env bash
# restore.sh — RESTAURAÇÃO REAL da produção a partir de um backup (DESTRUTIVA: substitui banco e PDFs atuais).
# Só para desastre. Para apenas conferir um backup use restore-check.sh (ambiente descartável, não toca na produção).
# Uso: scripts/prod/restore.sh /var/backups/nexora/nexora-AAAAMMDD-HHMMSS
# Proteções: banner de ambiente, checksums obrigatórios, backup de segurança do estado atual antes de substituir,
# confirmação digitada ("nexora-prod:restore") e recusa fora da VPS.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
DIR="${1:?informe a pasta do backup}"
[ -f "$DIR/db.dump" ] && [ -f "$DIR/resumes.tar.gz" ] && [ -f "$DIR/SHA256SUMS" ] || die "backup incompleto em $DIR."
( cd "$DIR" && sha256sum -c SHA256SUMS >/dev/null ) || die "checksums do backup não conferem; abortando."
VOL="$(prod_volume resumes_data)"; [ -n "$VOL" ] || die "volume resumes_data de produção não encontrado."
confirm_destructive "restore" "banco '$(envval POSTGRES_DB)' (volume ${PROJECT}_postgres_data) e volume $VOL, a partir de $DIR"

echo ">> Backup de segurança do estado atual antes de substituir..." >&2
BACKUP_DIR="${BACKUP_DIR:-/var/backups/nexora}" "$(dirname "${BASH_SOURCE[0]}")/backup.sh"
echo ">> Parando backend e web..." >&2
dc stop backend web >/dev/null
dc exec -T postgres sh -c 'dropdb -U "$POSTGRES_USER" --if-exists "$POSTGRES_DB" && createdb -U "$POSTGRES_USER" "$POSTGRES_DB"'
dc exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner --exit-on-error' < "$DIR/db.dump"
docker run --rm -v "$VOL":/data -v "$(cd "$DIR" && pwd)":/in:ro alpine:3 \
  sh -c 'find /data -mindepth 1 -delete && tar -C /data -xzf /in/resumes.tar.gz && chown -R 10001:999 /data'
dc up -d >/dev/null
echo ">> Restauração concluída. Confira: scripts/prod/dcp.sh ps" >&2
