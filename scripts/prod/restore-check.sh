#!/usr/bin/env bash
# Verifica um backup num ambiente ISOLADO e descartável (container Postgres temporário próprio, sem rede publicada e sem
# tocar em nenhuma stack): confere checksums, restaura o dump, e valida tabelas, migrações, usuários e a CONSISTÊNCIA
# banco x arquivos (cada candidatura com PDF tem o arquivo no tar e ele começa com %PDF-). Não imprime conteúdo nem nomes.
# (O teste de prontidão usa TCP: o servidor temporário da inicialização do Postgres só escuta no socket Unix.)
# Funciona em QUALQUER máquina com Docker (inclusive fora da VPS): é o teste de recuperação.
# Uso: scripts/prod/restore-check.sh /caminho/nexora-AAAAMMDD-HHMMSS
set -euo pipefail
DIR="${1:?informe a pasta do backup}"
( cd "$DIR" && sha256sum -c SHA256SUMS )
NAME="nexora-restore-check-$$"
trap 'docker rm -f "$NAME" >/dev/null 2>&1 || true' EXIT
docker run -d --name "$NAME" --network none -e POSTGRES_PASSWORD=restore-check -e POSTGRES_DB=restore postgres:18 >/dev/null
for _ in $(seq 1 60); do docker exec "$NAME" pg_isready -h 127.0.0.1 -U postgres -d restore >/dev/null 2>&1 && break; sleep 1; done
docker exec -i "$NAME" pg_restore -U postgres -d restore --no-owner --exit-on-error < "$DIR/db.dump"
q() { docker exec "$NAME" psql -U postgres -d restore -tAc "$1"; }
echo "Tabelas restauradas:   $(q "select count(*) from information_schema.tables where table_schema='public'")"
echo "Migrações Flyway:      $(q "select count(*) || ' (falhas: ' || count(*) filter (where not success) || ', última V' || max(version::int) || ')' from flyway_schema_history")"
echo "Usuários por papel:    $(q "select coalesce(string_agg(role || '=' || n, ', '), 'nenhum') from (select role, count(*) n from users group by role order by role) t")"
echo "Candidaturas:          $(q "select count(*) from applications")"
q "select storage_key from applications where storage_key is not null order by 1" > /tmp/.rc_db_$$
tar -tzf "$DIR/resumes.tar.gz" | sed 's|^\./||' | grep -E '\.pdf$' | sort > /tmp/.rc_files_$$ || true
MISSING="$(comm -23 /tmp/.rc_db_$$ /tmp/.rc_files_$$ | wc -l)"; ORPHANS="$(comm -13 /tmp/.rc_db_$$ /tmp/.rc_files_$$ | wc -l)"
BAD=0; N=0
while read -r key; do [ -n "$key" ] || continue; N=$((N+1))
  # "|| true": o head fecha o pipe cedo e o tar recebe SIGPIPE; com pipefail isso não pode contar como falha.
  sig="$(tar -xzOf "$DIR/resumes.tar.gz" "./$key" 2>/dev/null | head -c5 || true)"
  [ "$sig" = "%PDF-" ] || BAD=$((BAD+1)); done < /tmp/.rc_db_$$
rm -f /tmp/.rc_db_$$ /tmp/.rc_files_$$
echo "PDFs referenciados:    $N | sem arquivo: $MISSING | com assinatura inválida: $BAD | órfãos no tar: $ORPHANS"
if [ "$MISSING" != "0" ] || [ "$BAD" != "0" ]; then echo "FALHA: backup inconsistente." >&2; exit 3; fi
echo "OK: backup restaurável e consistente (ambiente descartável removido ao sair)."
