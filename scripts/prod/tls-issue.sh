#!/usr/bin/env bash
# Emite o certificado Let's Encrypt (desafio HTTP-01 via webroot) para DOMAIN e www.DOMAIN e o grava em TLS_CERT_DIR.
# Pré-requisitos: DNS de DOMAIN e www.DOMAIN (A/CNAME) apontando para esta VPS, portas 80/443 liberadas e a stack no ar (o Nginx
# responde o desafio). Rode UMA vez; a renovação é o scripts/prod/tls-renew.sh.
# Ao usar este script você aceita os termos do Let's Encrypt (--agree-tos): leia-os antes.
# Teste antes com certificado de homologação (sem limite de emissão, mas não confiável): STAGING=1 scripts/prod/tls-issue.sh
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
DOMAIN="$(envval DOMAIN)"; EMAIL="$(envval LETSENCRYPT_EMAIL)"
[ -n "$DOMAIN" ] && [ -n "$EMAIL" ] || { echo "Defina DOMAIN e LETSENCRYPT_EMAIL no .env.prod." >&2; exit 2; }
# Staging usa uma linhagem própria (${DOMAIN}-staging) para nunca colidir com a real; ao emitir a real, a de staging é removida
# (senão o timer de renovação a renovaria e o hook sobrescreveria o certificado real com o de teste).
STAGING_FLAG=(); CERT_NAME="$DOMAIN"
if [ "${STAGING:-0}" = 1 ]; then STAGING_FLAG=(--staging); CERT_NAME="${DOMAIN}-staging"; fi
# O deploy-hook copia o certificado para /tls (TLS_CERT_DIR) e fica gravado na configuração de renovação.
HOOK='cp -L "$RENEWED_LINEAGE/fullchain.pem" /tls/fullchain.pem && cp -L "$RENEWED_LINEAGE/privkey.pem" /tls/privkey.pem && chmod 644 /tls/fullchain.pem && chmod 600 /tls/privkey.pem'
if [ "${STAGING:-0}" != 1 ]; then
  dc run --rm -T certbot delete --cert-name "${DOMAIN}-staging" --non-interactive >/dev/null 2>&1 || true
fi
dc run --rm -T certbot certonly --webroot -w /var/www/certbot -d "$DOMAIN" -d "www.$DOMAIN" --cert-name "$CERT_NAME" \
  --email "$EMAIL" --agree-tos --no-eff-email --non-interactive "${STAGING_FLAG[@]}" --deploy-hook "$HOOK"
dc exec -T web nexora-tls-reload
echo "Certificado instalado e Nginx recarregado. Confira: curl -vI https://$DOMAIN/ e https://www.$DOMAIN/ (não use -k; staging NÃO é confiável)."
