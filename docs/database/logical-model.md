# ArenaCode - Logical Database Model

Este documento descreve o modelo lgico do banco de dados do ArenaCode.

## Identity Module

### users

Armazena usurios da plataforma, incluindo convidados e usurios registrados.

| Coluna             | Tipo          | Restries                                     |
|--------------------|---------------|--------------------------------------------------|
| id                 | UUID          | PRIMARY KEY, DEFAULT gen_random_uuid()         |
| email              | CITEXT        | UNIQUE (NULLs mltiplos permitidos)            |
| password_hash      | VARCHAR(255)  | NULL                                           |
| display_name       | VARCHAR(80)   | NOT NULL                                       |
| status             | VARCHAR(20)   | NOT NULL, CHECK (GUEST, ACTIVE, SUSPENDED, BANNED, DELETED) |
| is_guest           | BOOLEAN       | NOT NULL, DEFAULT FALSE                        |
| current_rating     | INTEGER       | NOT NULL, DEFAULT 1000, CHECK >= 0             |
| preferred_language | VARCHAR(30)   | NOT NULL, DEFAULT 'JAVA_21', CHECK (JAVA_21)   |
| created_at         | TIMESTAMPTZ   | NOT NULL, DEFAULT NOW()                        |
| updated_at         | TIMESTAMPTZ   | NOT NULL, DEFAULT NOW()                        |
| deleted_at         | TIMESTAMPTZ   | NULL                                           |

**Constraints adicionais:**
- Se `status = 'GUEST'`, ento `is_guest = TRUE`.
- Se `is_guest = TRUE`, ento `email` e `password_hash` devem ser NULL.
- `email` nico case-insensitive (via CITEXT).

### roles

Pap is de autorizao do sistema.

| Coluna      | Tipo          | Restries                             |
|-------------|---------------|----------------------------------------|
| id          | UUID          | PRIMARY KEY, DEFAULT gen_random_uuid() |
| code        | VARCHAR(40)   | NOT NULL, UNIQUE                       |
| description | VARCHAR(255)  | NOT NULL                               |
| created_at  | TIMESTAMPTZ   | NOT NULL, DEFAULT NOW()                |

**Roles iniciais:** ADMIN, MODERATOR, USER, SPECTATOR.

### user_roles

Associao muitos-para-muitos entre usurios e pap is.

| Coluna    | Tipo        | Restries                               |
|-----------|-------------|--------------------------------------------|
| user_id   | UUID        | NOT NULL, FK → users(id), ON DELETE CASCADE |
| role_id   | UUID        | NOT NULL, FK → roles(id), ON DELETE CASCADE |
| granted_at| TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                  |
| PRIMARY KEY | (user_id, role_id) |                                  |

**Í«ndices:**
- `user_roles_role_id_idx` em `role_id`.
- `users_status_idx` em `status`.

## Problem Module

### problems

Catálogo de problemas de programação usados nas partidas.

| Coluna                  | Tipo         | Restrições                                                  |
|-------------------------|--------------|-------------------------------------------------------------|
| id                      | UUID         | PRIMARY KEY, DEFAULT gen_random_uuid()                      |
| slug                    | VARCHAR(120) | NOT NULL, UNIQUE, CHECK kebab-case minúsculo                |
| title                   | VARCHAR(150) | NOT NULL, CHECK não vazio                                   |
| statement               | TEXT         | NOT NULL, CHECK não vazio                                   |
| input_specification     | TEXT         | NULL                                                        |
| output_specification    | TEXT         | NULL                                                        |
| constraints_description | TEXT         | NULL                                                        |
| difficulty              | VARCHAR(20)  | NOT NULL, CHECK (EASY, MEDIUM, HARD, EXPERT)                |
| status                  | VARCHAR(20)  | NOT NULL, DEFAULT 'DRAFT', CHECK (DRAFT, PUBLISHED, ARCHIVED) |
| time_limit_ms           | INTEGER      | NOT NULL, DEFAULT 2000, CHECK 100..60000 (ver V4)           |
| memory_limit_kb         | INTEGER      | NOT NULL, DEFAULT 262144, CHECK 16384..2097152 (ver V4)     |
| created_by              | UUID         | NULL, FK → users(id), ON DELETE SET NULL                    |
| version                 | BIGINT       | NOT NULL, DEFAULT 0 (locking otimista)                      |
| created_at              | TIMESTAMPTZ  | NOT NULL, DEFAULT NOW()                                     |
| updated_at              | TIMESTAMPTZ  | NOT NULL, DEFAULT NOW()                                     |
| published_at            | TIMESTAMPTZ  | NULL                                                        |
| archived_at             | TIMESTAMPTZ  | NULL                                                        |

**Constraints adicionais:**
- Se `status = 'PUBLISHED'`, então `published_at` é obrigatório.
- Se `status = 'ARCHIVED'`, então `archived_at` é obrigatório.
- `time_limit_ms` e `memory_limit_kb` tiveram seus limites máximos ampliados pela migration
  `V4__problem_tags.sql` (100..60000 ms e 16384..2097152 KB), acompanhando as constantes
  `Problem.MAX_TIME_LIMIT_MS` / `Problem.MAX_MEMORY_LIMIT_KB`. A `V3__problem_catalog.sql`
  original criou os limites mais estreitos (100..10000 / 16384..1048576) e permanece imutável.

**Índices:**
- `problems_status_difficulty_idx` em `(status, difficulty)`.
- `problems_created_by_idx` em `created_by`.
- `problems_published_difficulty_date_idx` em `(difficulty, published_at DESC)`, parcial
  (`WHERE status = 'PUBLISHED'`), para listar o catálogo público por dificuldade e data.

### test_cases

Casos de teste de um problema. `PUBLIC` são exemplos exibidos ao jogador; `PRIVATE` são usados apenas no julgamento e nunca expostos.

| Coluna          | Tipo        | Restrições                                             |
|-----------------|-------------|--------------------------------------------------------|
| id              | UUID        | PRIMARY KEY, DEFAULT gen_random_uuid()                 |
| problem_id      | UUID        | NOT NULL, FK → problems(id), ON DELETE CASCADE         |
| ordinal         | INTEGER     | NOT NULL, CHECK >= 1                                   |
| input           | TEXT        | NOT NULL, CHECK até 1 MiB                              |
| expected_output | TEXT        | NOT NULL, CHECK até 1 MiB                              |
| visibility      | VARCHAR(20) | NOT NULL, DEFAULT 'PRIVATE', CHECK (PUBLIC, PRIVATE)   |
| weight          | INTEGER     | NOT NULL, DEFAULT 1, CHECK 1..100                      |
| enabled         | BOOLEAN     | NOT NULL, DEFAULT TRUE                                 |
| created_at      | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                                |
| updated_at      | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                                |

**Constraints adicionais:**
- `(problem_id, ordinal)` único, `DEFERRABLE INITIALLY DEFERRED` para permitir reordenação na mesma transação.

**Índices:**
- `test_cases_problem_ordinal_unique` (constraint) cobre buscas por `problem_id`.
- `test_cases_problem_enabled_ordinal_idx` em `(problem_id, enabled, ordinal)`, usado pelo
  julgamento para buscar os casos habilitados de um problema em ordem.

### tags

Tags de classificação livre de problemas (ex.: "grafos", "programacao dinamica").

| Coluna          | Tipo        | Restrições                                       |
|-----------------|-------------|---------------------------------------------------|
| id              | UUID         | PRIMARY KEY, DEFAULT gen_random_uuid()             |
| name            | VARCHAR(80) | NOT NULL, CHECK não vazio                          |
| normalized_name | VARCHAR(80) | NOT NULL, UNIQUE                                   |
| created_at      | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                            |

`normalized_name` é derivado de `name` (lowercase, sem espaços nas pontas) pela entidade `Tag`, o
que garante que "Grafos", "grafos" e "GRAFOS" não possam coexistir como tags distintas.

### problem_tags

Associação muitos-para-muitos entre `problems` e `tags`.

| Coluna     | Tipo | Restrições                                          |
|------------|------|------------------------------------------------------|
| problem_id | UUID | NOT NULL, FK → problems(id), ON DELETE CASCADE        |
| tag_id     | UUID | NOT NULL, FK → tags(id), ON DELETE RESTRICT           |
| PRIMARY KEY | (problem_id, tag_id) |                                       |

`ON DELETE RESTRICT` em `tag_id` impede remover uma tag ainda associada a problemas — diferente de
`problems`, que ao ser removido apaga suas associações em cascata.

**Índices:**
- `problem_tags_tag_id_idx` em `tag_id`, para consultas "quais problemas têm esta tag".

**Regras de domínio (aplicadas na entidade `Problem`):**
- Apenas problemas `DRAFT` podem ser publicados, e somente com pelo menos um caso `PUBLIC`
  habilitado (exemplo para o jogador) **e** um caso `PRIVATE` habilitado (usado pelo julgamento) —
  ver `Problem.canBePublished()`, `hasEnabledPublicTestCase()` e `hasEnabledPrivateTestCase()`.
- Um problema `PUBLISHED` não pode ficar sem caso `PRIVATE` habilitado (remover, desabilitar ou
  tornar público o último é bloqueado).
- Problemas `ARCHIVED` não podem ser alterados (inclui tags e test cases).
- Apenas problemas `PUBLISHED` com caso `PRIVATE` habilitado podem ser usados em partidas
  (`canBeUsedInMatch()`).
- Conteúdo de test case `PRIVATE` nunca é exposto por esta camada — não há endpoint no módulo
  `problem` nesta versão (apenas domínio e persistência).

## Match Module

Criado pela `V7__match_core.sql`. O domínio (`match.domain.Match`, raiz do agregado) não depende de
JPA; o mapeamento fica em `match.adapter.out.persistence`.

### matches

Partidas 1v1 e seu ciclo de vida (RF03).

| Coluna           | Tipo        | Restrições                                                        |
|------------------|-------------|-------------------------------------------------------------------|
| id               | UUID        | PRIMARY KEY (gerado pelo domínio)                                 |
| problem_id       | UUID        | NOT NULL, FK → problems(id)                                       |
| visibility       | VARCHAR(20) | NOT NULL, CHECK (PUBLIC, PRIVATE, UNLISTED)                       |
| status           | VARCHAR(30) | NOT NULL, CHECK (WAITING_FOR_PLAYERS, READY, ACTIVE, FINISHING, FINISHED, CANCELLED, EXPIRED) |
| duration_seconds | INTEGER     | NOT NULL, CHECK 60..10800 (padrão da aplicação: 1800)             |
| created_by       | UUID        | NULL, FK → users(id), ON DELETE SET NULL                          |
| created_at       | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                                           |
| updated_at       | TIMESTAMPTZ | NOT NULL, DEFAULT NOW(), trigger `fn_set_updated_at`              |
| started_at       | TIMESTAMPTZ | NULL; obrigatório em ACTIVE, FINISHING e FINISHED                 |
| finished_at      | TIMESTAMPTZ | NULL; preenchido se, e somente se, o status for terminal          |
| version          | BIGINT      | NOT NULL, DEFAULT 0 (locking otimista)                            |
| last_event_sequence | BIGINT   | NOT NULL, DEFAULT 0, CHECK >= 0; sequência do último evento (V11) |

**Constraints adicionais:**
- `matches_expired_not_started_check`: `EXPIRED` é reservado a sala que não chegou a iniciar
  (`started_at` nulo).

**Índices:** `matches_problem_id_idx`, `matches_created_by_idx` e `matches_open_status_idx`
(V9, parcial em `(status, created_at)` para status não terminais, usado pelo relógio das partidas).

### match_players

Participação de cada usuário numa partida.

| Coluna        | Tipo        | Restrições                                                      |
|---------------|-------------|-----------------------------------------------------------------|
| match_id      | UUID        | NOT NULL, FK → matches(id), ON DELETE CASCADE                   |
| user_id       | UUID        | NOT NULL, FK → users(id)                                        |
| side          | VARCHAR(20) | NOT NULL, CHECK (PLAYER_ONE, PLAYER_TWO)                        |
| rating_before | INTEGER     | NULL, CHECK >= 0                                                |
| rating_after  | INTEGER     | NULL, CHECK >= 0                                                |
| result        | VARCHAR(20) | NOT NULL, DEFAULT 'PENDING', CHECK (PENDING, WIN, LOSS, DRAW, FORFEIT, DISCONNECTED) |
| joined_at     | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                                         |
| ready_at      | TIMESTAMPTZ | NULL; confirmação de "pronto" (V9), CHECK >= joined_at          |
| in_progress   | BOOLEAN     | NOT NULL; mantido por trigger, não mapeado pela aplicação       |
| PRIMARY KEY   | (match_id, user_id) |                                                         |

**Constraints e índices:**
- `match_players_match_side_unique` em `(match_id, side)`: lados distintos e, com dois lados
  possíveis, no máximo dois jogadores por partida.
- `match_players_user_match_idx` em `(user_id, match_id)`, para o histórico por usuário.
- `match_players_one_in_progress_per_user_idx`: índice único parcial em `user_id` onde
  `in_progress`. Garante no banco que um jogador participa de no máximo uma partida em andamento
  (status não terminal), inclusive sob concorrência.

**Triggers:**
- `match_players_init_in_progress` (BEFORE INSERT): copia para `in_progress` se a partida está em
  andamento.
- `matches_sync_players_in_progress` (AFTER UPDATE OF status em `matches`): atualiza
  `in_progress` dos jogadores quando o status muda.

**Regras de domínio (aplicadas em `Match`):**
- Transições permitidas em `MatchStatus.canTransitionTo`:
  `WAITING_FOR_PLAYERS → READY → ACTIVE → FINISHING → FINISHED`; `WAITING_FOR_PLAYERS`/`READY →
  CANCELLED`/`EXPIRED`; `ACTIVE → CANCELLED`. Estados terminais não mudam.
- A partida passa a `READY` quando o segundo jogador entra e inicia (`ACTIVE`, com `started_at`)
  quando os dois confirmam "pronto" (`confirmReady`).
- O encerramento grava status e resultado dos dois jogadores juntos (`finishWith`, a partir do
  resultado decidido por `MatchOutcome`).
- Sala aguardando oponente além de `app.match.waiting-timeout` ou completa sem os dois "pronto"
  além de `app.match.ready-timeout` expira (`isStale`). O job `MatchSweeper` aplica os prazos.

### match_invitations

Convites por link para salas privadas (RF03.3), criados pela `V8__match_invitations.sql`.

| Coluna      | Tipo        | Restrições                                                     |
|-------------|-------------|----------------------------------------------------------------|
| id          | UUID        | PRIMARY KEY (gerado pelo domínio)                              |
| match_id    | UUID        | NOT NULL, FK → matches(id), ON DELETE CASCADE                  |
| token_hash  | VARCHAR(64) | NOT NULL, UNIQUE, CHECK hexadecimal de 64 caracteres (SHA-256) |
| status      | VARCHAR(20) | NOT NULL, CHECK (PENDING, ACCEPTED, REVOKED, EXPIRED, DECLINED) |
| invited_by  | UUID        | NULL, FK → users(id), ON DELETE SET NULL                       |
| accepted_by | UUID        | NULL, FK → users(id), ON DELETE SET NULL                       |
| created_at  | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                                        |
| expires_at  | TIMESTAMPTZ | NOT NULL, CHECK > created_at                                   |
| accepted_at | TIMESTAMPTZ | NULL; preenchido se, e somente se, `status = 'ACCEPTED'`       |

**Índices:**
- `match_invitations_match_id_idx` em `match_id`.
- `match_invitations_one_pending_per_match_idx`: único parcial em `match_id` onde
  `status = 'PENDING'`; no máximo um convite pendente por partida.

**Regras de domínio (aplicadas em `MatchInvitation`):**
- O token bruto (256 bits, Base64 URL-safe) só existe na resposta a quem gera o convite; o banco
  guarda o hash.
- O convite é usável enquanto `PENDING` e antes de `expires_at` (24 horas); cada convite admite uma
  única entrada.

### match_events

Eventos da partida entregues por WebSocket (RF08), criados pela `V11__match_events.sql`. A V13
acrescenta o tipo `SUBMISSION_RECEIVED` (#41).

| Coluna          | Tipo        | Restrições                                                     |
|-----------------|-------------|----------------------------------------------------------------|
| id              | UUID        | PRIMARY KEY                                                    |
| match_id        | UUID        | NOT NULL, FK → matches(id), ON DELETE CASCADE                  |
| sequence_number | BIGINT      | NOT NULL, CHECK >= 1                                           |
| type            | VARCHAR(40) | NOT NULL, CHECK (PLAYER_JOINED, PLAYER_READY, MATCH_STARTED, SUBMISSION_RECEIVED, SUBMISSION_EVALUATED, MATCH_FINISHED, MATCH_EXPIRED) |
| actor_user_id   | UUID        | NULL, FK → users(id), ON DELETE SET NULL; nulo quando o evento é do sistema |
| payload         | JSONB       | NOT NULL, CHECK objeto JSON; nunca contém código-fonte nem casos de teste |
| occurred_at     | TIMESTAMPTZ | NOT NULL                                                       |

**Constraints e triggers:**
- `match_events_match_sequence_unique` em `(match_id, sequence_number)`: sequência única por
  partida (também serve de índice para ler os eventos em ordem).
- `fn_match_events_immutable` / `match_events_immutable`: eventos não mudam; só saem junto com a
  partida.

**Regras de domínio (aplicadas em `Match`):**
- Cada mudança que interessa aos clientes registra um `MatchEvent` com
  `last_event_sequence + 1`. A partida e os eventos são gravados na mesma transação, sob o
  `FOR UPDATE` da partida ou a sua versão otimista, então a sequência não se repete.
- Os eventos são entregues no tópico `/topic/matches/{id}` só depois do commit.

## Submission Module

Criado pela `V10__submissions.sql`. O domínio (`submission.domain.Submission`) não depende de JPA;
o mapeamento fica em `submission.adapter.out.persistence`. Na Fase 1, `submissions` é a própria
fila do worker ([ADR 0006](../architecture/adr/0006-phase1-async-submission-execution.md)).

### submissions

Código enviado por um jogador durante uma partida (RF04).

| Coluna             | Tipo         | Restrições                                                     |
|--------------------|--------------|----------------------------------------------------------------|
| id                 | UUID         | PRIMARY KEY (gerado pelo domínio)                              |
| match_id           | UUID         | NOT NULL, FK → matches(id), ON DELETE CASCADE                  |
| user_id            | UUID         | NOT NULL, FK → users(id)                                       |
| problem_id         | UUID         | NOT NULL, FK → problems(id)                                    |
| language           | VARCHAR(30)  | NOT NULL, CHECK (JAVA_21, PYTHON_3, JAVASCRIPT_NODE, C_17)     |
| source_code        | TEXT         | NOT NULL, CHECK 1 byte a 1 MiB (limite da aplicação: 64 KiB)   |
| idempotency_key    | VARCHAR(100) | NULL, CHECK ASCII visível; único por usuário                   |
| status             | VARCHAR(30)  | NOT NULL, CHECK (QUEUED, RUNNING, ACCEPTED, WRONG_ANSWER, COMPILATION_ERROR, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, OUTPUT_LIMIT_EXCEEDED, SYSTEM_ERROR, CANCELLED) |
| submitted_at       | TIMESTAMPTZ  | NOT NULL, DEFAULT NOW()                                        |
| claimed_at         | TIMESTAMPTZ  | NULL; obrigatório em RUNNING (reivindicação pelo worker)       |
| execution_attempts | INTEGER      | NOT NULL, DEFAULT 0, CHECK >= 0                                |
| evaluated_at       | TIMESTAMPTZ  | NULL; preenchido se, e somente se, o status for terminal       |

**Índices:**
- `submissions_problem_language_status_idx` em `(problem_id, language, status, submitted_at DESC)`
  (índice composto do C4).
- `submissions_queue_idx`: parcial em `submitted_at` onde `status = 'QUEUED'`, a fila do worker.
- `submissions_match_user_submitted_idx` em `(match_id, user_id, submitted_at)`: placar da partida
  e intervalo mínimo entre envios.
- `submissions_user_idempotency_key_idx`: único parcial em `(user_id, idempotency_key)` onde a chave
  existe (RF04.7).
- `submissions_running_claimed_idx` (V12): parcial em `claimed_at` onde `status = 'RUNNING'`, para o
  worker achar reivindicações expiradas.

**Triggers:**
- `submissions_terminal_status_immutable` (BEFORE UPDATE OF status): recusa mudar o status de uma
  submissão em estado terminal. Fica no banco porque o worker grava por SQL direto.

### execution_results

Resultado agregado da execução de uma submissão; no máximo um por submissão.

| Coluna        | Tipo        | Restrições                                                       |
|---------------|-------------|------------------------------------------------------------------|
| id            | UUID        | PRIMARY KEY                                                      |
| submission_id | UUID        | NOT NULL, UNIQUE, FK → submissions(id), ON DELETE CASCADE        |
| verdict       | VARCHAR(30) | NOT NULL, CHECK (ACCEPTED, WRONG_ANSWER, COMPILATION_ERROR, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, OUTPUT_LIMIT_EXCEEDED, SYSTEM_ERROR) |
| tests_total   | INTEGER     | NOT NULL, CHECK >= 0                                             |
| tests_passed  | INTEGER     | NOT NULL, CHECK entre 0 e tests_total                            |
| execution_ms  | INTEGER     | NULL, CHECK >= 0                                                 |
| memory_kb     | INTEGER     | NULL, CHECK >= 0                                                 |
| created_at    | TIMESTAMPTZ | NOT NULL, DEFAULT NOW()                                          |
| compiler_output | TEXT      | NULL, CHECK até 65536 bytes (V12); mostrada só ao autor          |

**Constraints adicionais:**
- `execution_results_accepted_check`: `ACCEPTED` aprova todos os testes (e há pelo menos um).

### test_case_results

Resultado de cada caso de teste de uma execução (V12, RF04.4). Guarda só veredito e métricas: a
saída do programa pode ecoar a entrada de um caso privado e não é gravada.

| Coluna              | Tipo        | Restrições                                                  |
|---------------------|-------------|-------------------------------------------------------------|
| id                  | UUID        | PRIMARY KEY                                                 |
| execution_result_id | UUID        | NOT NULL, FK → execution_results(id), ON DELETE CASCADE     |
| test_case_id        | UUID        | NULL, FK → test_cases(id), ON DELETE SET NULL               |
| ordinal             | INTEGER     | NOT NULL, CHECK >= 1; UNIQUE com execution_result_id        |
| verdict             | VARCHAR(30) | NOT NULL, CHECK (ACCEPTED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, OUTPUT_LIMIT_EXCEEDED, SYSTEM_ERROR) |
| execution_ms        | INTEGER     | NULL, CHECK >= 0                                            |
| memory_kb           | INTEGER     | NULL, CHECK >= 0                                            |

Em `COMPILATION_ERROR` nenhum caso roda e não há linhas.

**Regras de domínio (aplicadas em `Submission`):**
- Nasce `QUEUED`; o worker reivindica (`RUNNING`, mais uma tentativa) e grava o resultado, que leva
  ao estado do veredito. Falha de infraestrutura ou reivindicação expirada devolve a `QUEUED`; na
  última tentativa (`app.worker.max-attempts`) encerra em `SYSTEM_ERROR`. Estado terminal não muda.
- O resultado só é gravado se a submissão ainda estiver `RUNNING` com o mesmo número de tentativa
  da reivindicação: um worker atrasado não sobrescreve uma tentativa nova.
- Na Fase 1 só `JAVA_21` é aceita.
- Para o placar da partida, `SYSTEM_ERROR` conta como zero testes aprovados e só contam submissões
  anteriores ao fim da partida.
