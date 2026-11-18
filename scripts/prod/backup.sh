#!/usr/bin/env bash
# Backup consistente: dump do PostgreSQL + arquivo dos PDFs, com o backend PARADO (único escritor) entre os dois.
#
# Consistência (não presumida: verificada em cada execução):
#  1. "stop -t 45": o backend termina as requisições em andamento (encerramento gracioso do Spring, 30 s) antes de parar;
#     a API responde 503 JSON pelo proxy durante a janela (alguns segundos).
#  2. Confirma que o container realmente NÃO está rodando e que não há sessão de aplicação no banco antes de copiar.
#  3. Depois de copiar, compara as chaves de PDF do banco com os arquivos do tar: candidatura SEM arquivo = backup
#     INCONSISTENTE (aborta com erro); arquivo sem candidatura (órfão de um upload interrompido) = aviso, inofensivo.
# A gravação é "arquivo primeiro, banco depois": uma falha no meio gera no máximo um órfão, nunca candidatura sem PDF.
# Falhas: o trap EXIT religa o backend em erro, SIGINT e SIGTERM; contra SIGKILL/queda, o serviço systemd tem ExecStopPost e há o
# nexora-stack-up.service no boot (restart: unless-stopped NÃO religa um container parado de propósito).
# Saída: $BACKUP_DIR/nexora-AAAAMMDD-HHMMSS/{db.dump,resumes.tar.gz,SHA256SUMS,MANIFEST.txt}. Cópia FORA da VPS: veja o guia.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/nexora}"
KEEP="${KEEP:-14}"            # quantos backups locais manter
STAMP="$(date +%Y%m%d-%H%M%S)"
FINAL="$BACKUP_DIR/nexora-$STAMP"
OUT="$BACKUP_DIR/.nexora-$STAMP.partial"   # só vira nexora-* no fim: um backup interrompido nunca parece completo
umask 077
mkdir -p "$BACKUP_DIR"
# Uma única instância por vez (timer diário + execução manual + restore.sh): a segunda recusa em vez de esperar.
exec 9>"$BACKUP_DIR/.lock"
flock -n 9 || die "já existe um backup em execução (lock $BACKUP_DIR/.lock); nada foi feito."
# Espaço livre ANTES de parar o backend: uma falta de disco não pode causar indisponibilidade.
MIN_FREE_MB="${MIN_FREE_MB:-2048}"
FREE_MB="$(df --output=avail -m "$BACKUP_DIR" | tail -n 1 | tr -d ' ')"
[ "$FREE_MB" -ge "$MIN_FREE_MB" ] || die "pouco espaço livre em $BACKUP_DIR (${FREE_MB} MB < ${MIN_FREE_MB} MB); backup abortado sem parar o backend."
rm -rf -- "$BACKUP_DIR"/.nexora-*.partial   # restos de execução interrompida (temos o lock)
mkdir -p "$OUT"
psql_q() { dc exec -T postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tA'; }
restart_backend() { dc start backend >/dev/null; }
# Confirma que o backend VOLTOU (não basta "start"): a indisponibilidade real é até ele ficar saudável (~20 a 30 s).
wait_backend_healthy() {
  for _ in $(seq 1 60); do
    [ "$(docker inspect -f '{{.State.Health.Status}}' "$(dc ps -aq backend)" 2>/dev/null || true)" = "healthy" ] && return 0
    sleep 2
  done
  return 1
}
trap restart_backend EXIT
T0=$(date +%s)
echo ">> Parando o backend (até 45 s para as requisições em andamento terminarem)..." >&2
dc stop -t 45 backend >/dev/null
RUNNING="$(docker inspect -f '{{.State.Running}}' "$(dc ps -aq backend)" 2>/dev/null || echo unknown)"
[ "$RUNNING" = "false" ] || die "o backend ainda está em execução ($RUNNING); backup abortado, nada foi copiado."
SESS="$(echo "select count(*) from pg_stat_activity where datname = current_database() and pid <> pg_backend_pid() and backend_type = 'client backend'" | psql_q)"
[ "$SESS" = "0" ] || die "há $SESS sessão(ões) ativa(s) no banco; backup abortado."
echo ">> Dump do PostgreSQL..." >&2
dc exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$OUT/db.dump"
echo ">> Arquivo dos PDFs..." >&2
VOL="$(prod_volume resumes_data)"
[ -n "$VOL" ] || die "volume resumes_data não encontrado."
# O tar roda como root no container (lê arquivos do usuário da API); o resultado volta para o seu usuário, modo 600.
docker run --rm -e HOST_UID="$(id -u)" -e HOST_GID="$(id -g)" -v "$VOL":/data:ro -v "$OUT":/out alpine:3 \
  sh -c 'tar -C /data -czf /out/resumes.tar.gz . && chown "$HOST_UID:$HOST_GID" /out/resumes.tar.gz && chmod 600 /out/resumes.tar.gz'
echo "select storage_key from applications where storage_key is not null order by 1" | psql_q > "$OUT/.db_keys"
tar -tzf "$OUT/resumes.tar.gz" | sed 's|^\./||' | grep -E '\.pdf$' | sort > "$OUT/.file_keys" || true
MISSING="$(comm -23 "$OUT/.db_keys" "$OUT/.file_keys" | wc -l)"
ORPHANS="$(comm -13 "$OUT/.db_keys" "$OUT/.file_keys" | wc -l)"
REFS="$(wc -l < "$OUT/.db_keys")"; FILES="$(wc -l < "$OUT/.file_keys")"
USERS="$(echo "select count(*) from users" | psql_q)"; APPS="$(echo "select count(*) from applications" | psql_q)"
restart_backend; trap - EXIT
WINDOW=$(( $(date +%s) - T0 ))
wait_backend_healthy || echo "ERRO: o backend não ficou saudável em 120 s depois do backup; verifique 'scripts/prod/dcp.sh logs backend'." >&2
UNAVAILABLE=$(( $(date +%s) - T0 ))
rm -f "$OUT/.db_keys" "$OUT/.file_keys"
{ echo "criado_em=$(date -Is)"; echo "janela_backend_parado_s=$WINDOW"; echo "api_indisponivel_total_s=$UNAVAILABLE"; echo "usuarios=$USERS"; echo "candidaturas=$APPS"
  echo "pdfs_referenciados_no_banco=$REFS"; echo "pdfs_no_arquivo=$FILES"; echo "candidaturas_sem_arquivo=$MISSING"; echo "arquivos_orfaos=$ORPHANS"; } > "$OUT/MANIFEST.txt"
( cd "$OUT" && sha256sum db.dump resumes.tar.gz MANIFEST.txt > SHA256SUMS )
mv "$OUT" "$FINAL"; OUT="$FINAL"
if [ "$MISSING" != "0" ]; then
  touch "$OUT/INCONSISTENTE"; die "backup INCONSISTENTE: $MISSING candidatura(s) sem o PDF no arquivo. Não use este backup como único; investigue ($OUT)."
fi
[ "$ORPHANS" = "0" ] || echo "AVISO: $ORPHANS arquivo(s) órfão(s) (upload interrompido); inofensivo." >&2
# Retenção local (as cópias fora da VPS têm a própria retenção).
ls -1dt "$BACKUP_DIR"/nexora-* | tail -n +"$((KEEP + 1))" | while read -r old; do rm -rf -- "$old"; done
echo ">> Backup consistente em $OUT (backend parado por ${WINDOW}s, API indisponível por ~${UNAVAILABLE}s; $USERS usuários, $APPS candidaturas, $REFS PDFs). Copie para FORA da VPS." >&2
echo "$OUT"
