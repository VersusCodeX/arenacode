#!/usr/bin/env sh
# Sobe o ambiente local completo do ArenaCode (Linux/macOS).
# Uso: ./start.sh
set -eu

cd "$(dirname "$0")"

WAIT_TIMEOUT="${WAIT_TIMEOUT:-300}"

fail() {
  echo "ERRO: $1" >&2
  exit 1
}

command -v docker >/dev/null 2>&1 || fail "Docker nao encontrado. Instale o Docker Engine."
docker compose version >/dev/null 2>&1 || fail "Docker Compose (docker compose) nao encontrado."
docker info >/dev/null 2>&1 || fail "Docker nao esta em execucao ou seu usuario nao tem permissao."

if [ ! -f .env ]; then
  cp .env.example .env
  echo "Arquivo .env criado a partir do .env.example."
fi

# Le uma variavel do .env sem executar o arquivo; vazio usa o padrao.
env_value() {
  value=$(grep -E "^$1=" .env 2>/dev/null | tail -n 1 | cut -d '=' -f 2- | tr -d '\r')
  if [ -n "$value" ]; then echo "$value"; else echo "$2"; fi
}

echo "Subindo app, PostgreSQL, Redis e RabbitMQ (aguardando ate ${WAIT_TIMEOUT}s pelos health checks)..."
if ! docker compose up -d --build --wait --wait-timeout "$WAIT_TIMEOUT"; then
  echo >&2
  docker compose ps >&2
  echo >&2
  echo "Ultimas linhas do log da aplicacao:" >&2
  docker compose logs --tail 40 app >&2 || true
  fail "Algum servico nao ficou saudavel. Veja docs/operations/local-development.md (Troubleshooting)."
fi

APP_PORT=$(env_value APP_PORT 8080)
RABBITMQ_MANAGEMENT_PORT=$(env_value RABBITMQ_MANAGEMENT_PORT 15672)
POSTGRES_PORT=$(env_value POSTGRES_PORT 5432)
REDIS_PORT=$(env_value REDIS_PORT 6379)

cat <<EOF

ArenaCode pronto. Migrations Flyway aplicadas na inicializacao da aplicacao.

  Health tecnico ...... http://localhost:${APP_PORT}/api/v1/health
  Actuator ............ http://localhost:${APP_PORT}/actuator/health
  Swagger UI .......... http://localhost:${APP_PORT}/swagger-ui.html
  RabbitMQ Management . http://localhost:${RABBITMQ_MANAGEMENT_PORT}
  PostgreSQL .......... localhost:${POSTGRES_PORT}
  Redis ............... localhost:${REDIS_PORT}

Logs:    docker compose logs -f app
Parar:   docker compose down
EOF
