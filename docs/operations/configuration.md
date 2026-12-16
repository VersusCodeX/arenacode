# Configuração - Variáveis de Ambiente

## JWT

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `JWT_SECRET` | Chave secreta para assinar/verificar tokens JWT | `minha-chave-secreta-forte` | Sim (exceto dev) |
| `APP_JWT_ISSUER` | Issuer do token JWT | `arenacode.dev` | Não (padrão: arenacode.dev) |
| `app.jwt.access-token-ttl` | TTL do access token | `15m` | Não (padrão: 15 min) |

## Administradores

Gestão de problemas (`/api/v1/admin/**`) exige `ADMIN` ou `MODERATOR`. Para ter o primeiro administrador num ambiente novo, liste o e-mail em `APP_ADMIN_EMAILS`.

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `APP_ADMIN_EMAILS` | E-mails de contas já cadastradas que recebem `ADMIN` quando a API sobe, separados por vírgula | `ana@exemplo.com` | Não (padrão: vazio, nada é concedido) |

- A concessão roda a cada inicialização e é idempotente; nunca cria contas, nunca remove papéis e ignora convidados.
- Cadastre a conta antes (`POST /api/v1/auth/register`) e reinicie a API. O papel entra no token no login: entre de novo depois da concessão.
- O log mostra só quantas contas foram promovidas e quantos e-mails não têm conta, sem os e-mails.

## WebSocket

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `APP_REALTIME_ALLOWED_ORIGINS` | Origens aceitas no handshake `/ws`, separadas por vírgula (padrões com `*`) | `https://app.arenacode.dev` | Não (padrão: `http://localhost:*,http://127.0.0.1:*`) |
| `app.realtime.heartbeat` | Heartbeat STOMP nos dois sentidos | `10s` | Não (padrão: 10 s) |

## Redis

A API e o worker usam o Redis para o aviso de resultado de submissão (pub/sub, [ADR 0006](../architecture/adr/0006-phase1-async-submission-execution.md)). O health do Actuator inclui o Redis.

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `REDIS_HOST` | Host do Redis | `redis` | Não (padrão: localhost) |
| `REDIS_PORT` | Porta do Redis | `6379` | Não (padrão: 6379) |
| `REDIS_PASSWORD` | Senha do Redis | | Não (padrão: sem senha) |

## Worker de execução

O worker é o mesmo jar no perfil `worker`, combinado com o do ambiente (`SPRING_PROFILES_ACTIVE=prod,worker`). Ele não abre porta HTTP, não roda migrations e não roda a reconciliação de partidas, que ficam na API. Precisa de `DATABASE_*`, `JWT_SECRET`, `REDIS_*` e acesso ao Docker (ver [sandbox.md](sandbox.md)).

| Variável | Descrição | Exemplo | Obrigatório |
|-----------|------------|---------|------------|
| `APP_WORKER_CONCURRENCY` | Submissões avaliadas ao mesmo tempo por processo | `2` | Não (padrão: 2) |
| `APP_WORKER_CLAIM_TIMEOUT` | Reivindicação `RUNNING` mais antiga que isso volta à fila | `5m` | Não (padrão: 5 min) |
| `APP_WORKER_MAX_ATTEMPTS` | Tentativas antes de `SYSTEM_ERROR` | `3` | Não (padrão: 3) |
| `app.worker.poll-interval` | Espera depois de achar a fila vazia | `1s` | Não (padrão: 1 s) |
| `app.worker.recovery-interval` / `recovery-batch-size` | Busca por reivindicações expiradas | `30s` / `50` | Não |
| `app.worker.heartbeat-file` / `heartbeat-interval` | Arquivo tocado periodicamente, lido pelo healthcheck do container | `/tmp/arenacode-worker.alive` / `10s` | Não |
| `app.worker.shutdown-timeout` | Espera pelas avaliações em andamento ao encerrar | `30s` | Não (padrão: 30 s) |
| `app.worker.enabled` | Liga os laços de consumo (desligado no perfil de testes) | `true` | Não (padrão: true) |

O `claim-timeout` precisa ser maior que a avaliação mais longa possível (compilação mais todos os casos no limite de tempo); senão uma submissão ainda em avaliação volta à fila e é avaliada de novo.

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
