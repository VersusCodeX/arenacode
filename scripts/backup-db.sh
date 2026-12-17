#!/usr/bin/env sh
# Backup do PostgreSQL de producao (ADR 0007, #43). Roda na VM, a partir do repositorio clonado.
# Uso: scripts/backup-db.sh
#
# Grava um dump (pg_dump -Fc) em BACKUP_DIR e mantem os BACKUP_KEEP mais recentes. Feito para o
# cron diario descrito em docs/operations/deploy.md, que tambem mostra como restaurar.
set -eu

cd "$(dirname "$0")/.."

BACKUP_DIR="${BACKUP_DIR:-$HOME/backups/arenacode}"
BACKUP_KEEP="${BACKUP_KEEP:-7}"

mkdir -p "$BACKUP_DIR"
file="$BACKUP_DIR/arenacode-$(date -u +%Y%m%dT%H%M%SZ).dump"

# Grava num arquivo temporario: um dump interrompido nunca fica com nome de backup valido.
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T postgres \
  pg_dump -U arenacode -d arenacode -Fc > "$file.partial"
mv "$file.partial" "$file"

# Apaga os mais antigos, mantendo os BACKUP_KEEP mais recentes.
ls -1t "$BACKUP_DIR"/arenacode-*.dump | tail -n +"$((BACKUP_KEEP + 1))" | while read -r old; do
  rm -f -- "$old"
done

echo "Backup gravado: $file ($(du -h "$file" | cut -f 1))"
