# Funções comuns dos scripts de PRODUÇÃO (use com "source"). Nunca imprime segredos.
#
# Trava de isolamento dev/prod. Antes de qualquer comando este arquivo:
#   1. recusa o arquivo ".env" (é o de desenvolvimento) e exige um env file com NEXORA_ENV_PROD=1;
#   2. recusa rodar em outra máquina que não a VPS (NEXORA_EXPECTED_HOSTNAME), salvo ensaio local explícito
#      (ALLOW_NON_PROD_HOST=1, usado só na stack de teste da US-39/40);
#   3. recusa um Docker remoto (DOCKER_HOST) em produção;
#   4. REMOVE do ambiente do processo toda variável que o Compose usaria (POSTGRES_*, JWT_SECRET, SPRING_*, COMPOSE_*...):
#      no Compose, variáveis exportadas no shell vencem o --env-file, então um "set -a; . .env" do desenvolvimento
#      sobrescreveria silenciosamente os valores de produção;
#   5. fixa o projeto Compose (-p nexora-prod) e imprime um banner com ambiente, projeto, host e arquivo.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="${ENV_FILE:-$ROOT/.env.prod}"
PROJECT="nexora-prod"
export NEXORA_SCRIPT_ENV="production"

die() { echo "ERRO (isolamento): $*" >&2; exit 2; }

[ -f "$ENV_FILE" ] || die "arquivo $ENV_FILE não encontrado (copie de .env.prod.example)."
[ "$(basename "$ENV_FILE")" != ".env" ] || die "'.env' é o arquivo de DESENVOLVIMENTO; use o .env.prod."

# Lê UMA variável do env file sem exportar o arquivo inteiro (evita vazar segredos para subprocessos).
envval() { grep -E "^$1=" "$ENV_FILE" | head -n1 | cut -d= -f2- || true; }

[ "$(envval NEXORA_ENV_PROD)" = "1" ] || die "$ENV_FILE não é um arquivo de produção (falta NEXORA_ENV_PROD=1)."

HOST_NOW="$(hostname)"
EXPECTED="$(envval NEXORA_EXPECTED_HOSTNAME)"
MODE="PRODUÇÃO"
if [ -z "$EXPECTED" ] || [[ "$HOST_NOW" != "$EXPECTED"* ]]; then
  if [ "${ALLOW_NON_PROD_HOST:-0}" = "1" ]; then
    MODE="ENSAIO LOCAL (stack de teste, não é a VPS)"
  else
    die "esta máquina ('$HOST_NOW') não é a esperada para produção ('${EXPECTED:-não definida}'). Para um ensaio local use ALLOW_NON_PROD_HOST=1."
  fi
fi
if [ "$MODE" = "PRODUÇÃO" ] && [ -n "${DOCKER_HOST:-}" ]; then
  die "DOCKER_HOST definido ($DOCKER_HOST): recusado em produção (risco de operar um Docker remoto)."
fi

# Variáveis herdadas do shell nunca podem sobrepor o .env.prod.
SCRUB=(COMPOSE_FILE COMPOSE_PROJECT_NAME COMPOSE_PROFILES COMPOSE_ENV_FILES COMPOSE_PATH_SEPARATOR
       POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD POSTGRES_PORT POSTGRES_MAX_CONNECTIONS POSTGRES_SHARED_BUFFERS POSTGRES_MEM_LIMIT
       DB_POOL_SIZE JWT_SECRET JWT_EXPIRATION ADMIN_EMAIL ADMIN_PASSWORD SPRING_PROFILES_ACTIVE RESUMES_STORAGE_DIR MANAGEMENT_PORT
       GEMINI_API_KEY GEMINI_EMBEDDING_MODEL GEMINI_EMBEDDING_DIMENSIONS GEMINI_MATCHING_ENABLED
       DOMAIN TLS_CERT_DIR LETSENCRYPT_EMAIL HSTS_VALUE HTTP_PORT HTTPS_PORT WEB_BIND_ADDRESS AUTH_RATE_LIMIT PUBLIC_RATE_LIMIT
       BACKEND_PORT BACKEND_BIND_ADDRESS FRONTEND_PORT FRONTEND_BIND_ADDRESS API_PROXY_TARGET
       BACKEND_MEM_LIMIT WEB_MEM_LIMIT NEXORA_ENV NEXORA_ENV_PROD NEXORA_FORBIDDEN PGHOST PGPORT PGUSER PGPASSWORD PGDATABASE)
for v in "${SCRUB[@]}"; do unset "$v" 2>/dev/null || true; done
# Qualquer SPRING_*, JWT_* ou GEMINI_* restante também sai.
for v in $(compgen -e | grep -E '^(SPRING_|JWT_|GEMINI_|POSTGRES_|COMPOSE_)' || true); do unset "$v"; done

banner() {
  echo "================================================================" >&2
  echo " AMBIENTE : $MODE" >&2
  echo " PROJETO  : $PROJECT   (volumes: ${PROJECT}_postgres_data, ${PROJECT}_resumes_data)" >&2
  echo " MÁQUINA  : $HOST_NOW" >&2
  echo " ENV FILE : $ENV_FILE" >&2
  echo "================================================================" >&2
}
banner

dc() { docker compose -p "$PROJECT" -f "$ROOT/compose.prod.yaml" --env-file "$ENV_FILE" "$@"; }

# Volumes de dados da produção, achados pelos rótulos do Compose (nunca por nome digitado).
prod_volume() {
  docker volume ls -q --filter "label=com.docker.compose.project=$PROJECT" --filter "label=com.docker.compose.volume=$1"
}

# Operação destrutiva: mostra ambiente, projeto e recurso afetado e exige digitar a frase exata (ou NEXORA_CONFIRM,
# para automação consciente). Sem confirmação, aborta com segurança.
confirm_destructive() {
  local action="$1" resource="$2" phrase="$PROJECT:$1"
  echo "OPERAÇÃO DESTRUTIVA: $action" >&2
  echo "  ambiente: $MODE | projeto: $PROJECT | máquina: $HOST_NOW" >&2
  echo "  recurso afetado: $resource" >&2
  echo "  Para continuar digite exatamente: $phrase" >&2
  local typed="${NEXORA_CONFIRM:-}"
  if [ -z "$typed" ]; then read -r -p "> " typed </dev/tty || typed=""; fi
  [ "$typed" = "$phrase" ] || die "confirmação incorreta; nada foi alterado."
}
