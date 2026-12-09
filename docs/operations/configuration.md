# Configuração - Variáveis de Ambiente

## JWT

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `JWT_SECRET` | Chave secreta para assinar/verificar tokens JWT | `minha-chave-secreta-forte` | Sim (exceto dev) |
| `APP_JWT_ISSUER` | Issuer do token JWT | `arenacode.dev` | Não (padrão: arenacode.dev) |
| `app.jwt.access-token-ttl` | TTL do access token | `15m` | Não (padrão: 15 min) |

## WebSocket

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `APP_REALTIME_ALLOWED_ORIGINS` | Origens aceitas no handshake `/ws`, separadas por vírgula (padrões com `*`) | `https://app.arenacode.dev` | Não (padrão: `http://localhost:*,http://127.0.0.1:*`) |
| `app.realtime.heartbeat` | Heartbeat STOMP nos dois sentidos | `10s` | Não (padrão: 10 s) |

## Sandbox (worker)

Lidas somente pelo worker (perfil `worker`). Lista completa em [sandbox.md](sandbox.md#configuração-appsandbox).

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `APP_SANDBOX_DOCKER_COMMAND` | Executável do CLI do Docker | `docker` | Não (padrão: docker) |
| `APP_SANDBOX_JAVA21_IMAGE` | Imagem pré-aprovada de Java 21 | `arenacode-sandbox-java21:1` | Não (padrão: arenacode-sandbox-java21:1) |

## Desenvolvimento

Em `dev`, se `JWT_SECRET` não for informado, será usado um valor fixo identificado como desenvolvimento. **Não use em produção**.

## Produção

Defina `JWT_SECRET` com um valor forte e único por ambiente.
