#!/usr/bin/env bash
# Renova os certificados que estão perto de vencer (o Certbot só age a menos de 30 dias do vencimento) e recarrega o
# Nginx quando houve renovação. Agende 2x ao dia (veja o guia: systemd timer ou cron). Seguro de rodar sempre.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/_common.sh"
# -T: sem TTY (o systemd e o SSH não têm). DRY_RUN=1 ensaia a renovação contra o staging do Let's Encrypt, sem gastar limite real
# e sem executar o deploy-hook (não altera o certificado instalado).
DRY=(); [ "${DRY_RUN:-0}" = 1 ] && DRY=(--dry-run)
dc run --rm -T certbot renew --non-interactive "${DRY[@]}"
# Recarregar é barato e idempotente: garante que o Nginx leia o arquivo atual mesmo se o hook rodou antes.
dc exec -T web nexora-tls-reload
