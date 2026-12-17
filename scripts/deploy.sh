#!/usr/bin/env sh
# Sobe ou atualiza a producao (ADR 0007, #43). Roda na VM, a partir do repositorio clonado.
# Uso: scripts/deploy.sh
#
# Le o .env.prod, confere o grupo do socket do Docker, constroi a imagem do sandbox e as imagens
# da API e do worker, e sobe tudo esperando os health checks. Para atualizar: git pull e rodar de
# novo. Veja docs/operations/deploy.md.
set -eu

cd "$(dirname "$0")/.."

ENV_FILE=.env.prod
WAIT_TIMEOUT="${WAIT_TIMEOUT:-900}"
SANDBOX_IMAGE=arenacode-sandbox-java21:2

fail() {
  echo "ERRO: $1" >&2
  exit 1
}

compose() {
  docker compose -f docker-compose.prod.yml --env-file "$ENV_FILE" "$@"
}

command -v docker >/dev/null 2>&1 || fail "Docker nao encontrado."
docker compose version >/dev/null 2>&1 || fail "Docker Compose (docker compose) nao encontrado."
docker info >/dev/null 2>&1 || fail "Docker nao esta em execucao ou seu usuario nao esta no grupo docker."
[ -f "$ENV_FILE" ] || fail "Crie o $ENV_FILE a partir do .env.prod.example."

# O worker entra no grupo dono do socket; com o GID errado, toda submissao falha (#66).
configured_gid=$(grep -E '^DOCKER_GID=' "$ENV_FILE" | tail -n 1 | cut -d '=' -f 2- | tr -d '\r')
socket_gid=$(stat -c %g /var/run/docker.sock)
[ "$configured_gid" = "$socket_gid" ] \
  || fail "DOCKER_GID no $ENV_FILE e '$configured_gid', mas o socket do Docker e do grupo $socket_gid."

# Valida o .env.prod antes de construir: falta de variavel obrigatoria para aqui.
compose config --quiet

echo "Construindo a imagem do sandbox ($SANDBOX_IMAGE)..."
docker build -q -t "$SANDBOX_IMAGE" sandbox/java21 >/dev/null \
  || fail "Nao foi possivel construir a imagem do sandbox."

# Data do dia no SECURITY_REFRESH do Dockerfile: o apk upgrade roda de novo em vez de vir do
# cache, e as correcoes de seguranca do Alpine entram a cada deploy em dia novo (#69).
SECURITY_REFRESH=$(date -u +%Y-%m-%d)
export SECURITY_REFRESH

echo "Construindo e subindo a producao (aguardando ate ${WAIT_TIMEOUT}s pelos health checks)..."
if ! compose up -d --build --wait --wait-timeout "$WAIT_TIMEOUT"; then
  compose ps >&2
  compose logs --tail 40 app worker caddy >&2 || true
  fail "Algum servico nao ficou saudavel."
fi

# Remove imagens antigas que ficaram sem tag depois do build.
docker image prune -f >/dev/null

compose ps
domain=$(grep -E '^ARENACODE_DOMAIN=' "$ENV_FILE" | tail -n 1 | cut -d '=' -f 2- | tr -d '\r')
echo
echo "Producao no ar: https://${domain}/api/v1/health"
