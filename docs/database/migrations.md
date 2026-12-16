# ArenaCode - Database Migrations

Este documento lista todas as migrations do Flyway aplicadas ao banco de dados.

## Migrations

### V1__baseline.sql

**Descri o:** Migration inicial que estabelece a baseline do schema.

**M dulo:** foundation  
**Data:** 2026-09-08

### V2__identity_core.sql

**Descri o:** Cria a estrutura base do m dulo Identity.

**M dulo:** identity  
**Data:** 2026-09-16

**Tabelas criadas:**
- `users` - Armazena usurios com constraints de dom nio e trigger de `updated_at`.
- `roles` - Pap is de autorizao com 4 pap is iniciais (ADMIN, MODERATOR, USER, SPECTATOR).
- `user_roles` - Associao muitos-para-muitos entre usurios e pap is.

**Í«ndices criados:**
- `users_status_idx` em `users(status)`.
- `user_roles_role_id_idx` em `user_roles(role_id)`.

**Constraints:**
- `users_status_check` - Valida status permitido.
- `users_preferred_language_check` - Valida linguagem de programao.
- `users_current_rating_check` - Garante rating >= 0.
- `users_guest_status_consistency` - Garante consistncia entre status GUEST e is_guest.
- `users_guest_email_password_check` - Garante que guests tenham email/password nulos.
- `users_email_unique` - Unique em email case-insensitive via CITEXT.

**Dependncias:** Nenhuma (migration independente do m dulo identity).

### V3__problem_catalog.sql

**Descrição:** Cria a estrutura base do módulo Problem (catálogo de problemas e casos de teste).

**Módulo:** problem  
**Data:** 2026-09-23

**Tabelas criadas:**
- `problems` - Problemas de programação com slug único, dificuldade, status de publicação, limites de execução, locking otimista (`version`) e trigger de `updated_at`.
- `test_cases` - Casos de teste de cada problema, com visibilidade pública/privada, ordem, peso, flag de habilitação e trigger de `updated_at`.

**Índices criados:**
- `problems_status_difficulty_idx` em `problems(status, difficulty)`.
- `problems_created_by_idx` em `problems(created_by)`.
- Consultas por `test_cases(problem_id)` usam o índice da constraint `test_cases_problem_ordinal_unique`.

**Constraints:**
- `problems_slug_unique` / `problems_slug_format_check` - Slug único em kebab-case minúsculo (`^[a-z0-9]+(-[a-z0-9]+)*$`).
- `problems_title_not_blank_check` / `problems_statement_not_blank_check` - Título e enunciado não podem ser vazios.
- `problems_difficulty_check` - Valida dificuldade (EASY, MEDIUM, HARD, EXPERT).
- `problems_status_check` - Valida status (DRAFT, PUBLISHED, ARCHIVED).
- `problems_time_limit_check` - Limite de tempo entre 100 e 10000 ms.
- `problems_memory_limit_check` - Limite de memória entre 16384 e 1048576 KB.
- `problems_published_at_consistency` - `PUBLISHED` exige `published_at`; `ARCHIVED` exige `archived_at`.
- `test_cases_visibility_check` - Valida visibilidade (PUBLIC, PRIVATE).
- `test_cases_ordinal_check` - Ordinal >= 1.
- `test_cases_weight_check` - Peso entre 1 e 100.
- `test_cases_input_size_check` / `test_cases_expected_output_size_check` - Entrada e saída esperada com no máximo 1 MiB.
- `test_cases_problem_ordinal_unique` - Ordem única por problema; `DEFERRABLE INITIALLY DEFERRED` para permitir reordenação na mesma transação.

**Dependências:** V1 (`fn_set_updated_at`) e V2 (`users`, referenciada por `problems.created_by` com `ON DELETE SET NULL`).

### V7__match_core.sql

**Descrição:** Cria a estrutura base do módulo Match (partidas 1v1 e jogadores), conforme RF03 e o
modelo de dados do C4.

**Módulo:** match  
**Data:** 2026-12-09

**Tabelas criadas:**
- `matches` - Partida com problema, visibilidade, status, duração, horários de início e fim, locking otimista (`version`) e trigger de `updated_at`.
- `match_players` - Jogadores da partida, com lado, ratings, resultado e a coluna `in_progress` mantida por trigger.

**Índices criados:**
- `matches_problem_id_idx` em `matches(problem_id)`.
- `matches_created_by_idx` em `matches(created_by)`.
- `match_players_user_match_idx` em `match_players(user_id, match_id)`.
- `match_players_one_in_progress_per_user_idx` - único parcial em `match_players(user_id) WHERE in_progress`.

**Constraints:**
- `matches_visibility_check`, `matches_status_check` - Valores permitidos.
- `matches_duration_check` - Duração entre 60 e 10800 segundos.
- `matches_started_at_check` - `ACTIVE`, `FINISHING` e `FINISHED` exigem `started_at`.
- `matches_expired_not_started_check` - `EXPIRED` exige `started_at` nulo.
- `matches_finished_at_check` - `finished_at` preenchido se, e somente se, o status for terminal.
- `match_players_match_side_unique` - Um jogador por lado em cada partida.
- `match_players_side_check`, `match_players_result_check` - Valores permitidos.
- `match_players_rating_before_check`, `match_players_rating_after_check` - Ratings >= 0.

**Funções e triggers:**
- `fn_match_players_init_in_progress` / `match_players_init_in_progress` - Inicializa `in_progress` ao inserir jogador.
- `fn_matches_sync_players_in_progress` / `matches_sync_players_in_progress` - Sincroniza `in_progress` quando o status da partida muda.

**Dependências:** V1 (`fn_set_updated_at`), V2 (`users`) e V3 (`problems`).

### V8__match_invitations.sql

**Descrição:** Cria os convites por link para salas privadas (RF03.3).

**Módulo:** match  
**Data:** 2026-12-09

**Tabelas criadas:**
- `match_invitations` - Convite com hash SHA-256 do token, status, autor, quem aceitou, criação, expiração e aceite.

**Índices criados:**
- `match_invitations_match_id_idx` em `match_invitations(match_id)`.
- `match_invitations_one_pending_per_match_idx` - único parcial em `match_invitations(match_id) WHERE status = 'PENDING'`.

**Constraints:**
- `match_invitations_token_hash_unique` / `match_invitations_token_hash_format_check` - Hash único, hexadecimal de 64 caracteres.
- `match_invitations_status_check` - Valores permitidos.
- `match_invitations_expiry_check` - `expires_at` posterior a `created_at`.
- `match_invitations_accepted_at_check` - `accepted_at` preenchido se, e somente se, o status for `ACCEPTED`.

**Dependências:** V2 (`users`) e V7 (`matches`).

### V9__match_lifecycle.sql

**Descrição:** Confirmação de "pronto" dos jogadores e índice de apoio ao relógio das partidas (RF03, issue #36).

**Módulo:** match  
**Data:** 2026-12-09

**Colunas adicionadas:**
- `match_players.ready_at` - Momento em que o jogador confirmou estar pronto; nulo até confirmar.

**Índices criados:**
- `matches_open_status_idx` - parcial em `matches(status, created_at)` para os status não terminais, usado pelo job que encerra partidas e expira salas.

**Constraints:**
- `match_players_ready_at_check` - `ready_at` nulo ou não anterior a `joined_at`.

**Dependências:** V7 (`matches`, `match_players`).

### V10__submissions.sql

**Descrição:** Cria as submissões de código, que na Fase 1 são a fila do worker, e o resultado da execução (RF04, issue #38, ADR 0006).

**Módulo:** submission  
**Data:** 2026-12-09

**Tabelas criadas:**
- `submissions` - Código, linguagem, status, chave de idempotência, envio, reivindicação, tentativas e avaliação.
- `execution_results` - Veredito, testes aprovados e totais, tempo e memória; um por submissão.

**Índices criados:**
- `submissions_problem_language_status_idx` em `submissions(problem_id, language, status, submitted_at DESC)`.
- `submissions_queue_idx` - parcial em `submissions(submitted_at) WHERE status = 'QUEUED'`.
- `submissions_match_user_submitted_idx` em `submissions(match_id, user_id, submitted_at)`.
- `submissions_user_idempotency_key_idx` - único parcial em `submissions(user_id, idempotency_key) WHERE idempotency_key IS NOT NULL`.

**Constraints:**
- `submissions_language_check`, `submissions_status_check`, `execution_results_verdict_check` - Valores permitidos.
- `submissions_source_code_size_check` - Código entre 1 byte e 1 MiB.
- `submissions_idempotency_key_check` - Chave com 1 a 100 caracteres ASCII visíveis.
- `submissions_running_claimed_check` - `RUNNING` exige `claimed_at`.
- `submissions_evaluated_at_check` - `evaluated_at` preenchido se, e somente se, o status for terminal.
- `execution_results_submission_unique` - Um resultado por submissão.
- `execution_results_tests_check`, `execution_results_accepted_check`, `execution_results_metrics_check` - Contagens e métricas coerentes.

**Funções e triggers:**
- `fn_submissions_terminal_status_immutable` / `submissions_terminal_status_immutable` - Estado terminal não muda.

**Dependências:** V2 (`users`), V3 (`problems`) e V7 (`matches`).

## V11__match_events.sql

**Descrição:** Eventos da partida com sequência monotônica por partida, entregues por WebSocket (RF08, issue #37).

**Data:** 2026-12-09

**Tabelas criadas:**
- `match_events` - Tipo, ator, conteúdo (JSONB) e momento de cada evento, com sequência por partida.

**Colunas adicionadas:**
- `matches.last_event_sequence` - Sequência do último evento da partida (padrão 0).

**Constraints:**
- `matches_last_event_sequence_check` - Sequência não negativa.
- `match_events_match_sequence_unique` - Sequência única por partida.
- `match_events_sequence_check`, `match_events_type_check`, `match_events_payload_object_check` - Valores permitidos.

**Funções e triggers:**
- `fn_match_events_immutable` / `match_events_immutable` - Eventos não mudam.

**Dependências:** V2 (`users`) e V7 (`matches`).

## V12__test_case_results.sql

**Descrição:** Resultado por caso de teste e saída do compilador, gravados pelo worker (RF04.4, issue #40).

**Data:** 2026-12-09

**Tabelas criadas:**
- `test_case_results` - Veredito, tempo e memória de cada caso de teste de uma execução. Não guarda a saída do programa.

**Colunas adicionadas:**
- `execution_results.compiler_output` - Saída do compilador, mostrada só ao autor da submissão.

**Constraints:**
- `execution_results_compiler_output_size_check` - Até 65536 bytes.
- `test_case_results_result_ordinal_unique` - Um resultado por caso em cada execução.
- `test_case_results_ordinal_check`, `test_case_results_verdict_check`, `test_case_results_metrics_check` - Valores permitidos.

**Índices:**
- `submissions_running_claimed_idx` - Parcial em `submissions(claimed_at)` onde `status = 'RUNNING'`, para recuperar reivindicações expiradas.

**Dependências:** V3 (`test_cases`) e V10 (`submissions`, `execution_results`).

## V13__submission_received_event.sql

**Descrição:** Evento `SUBMISSION_RECEIVED`, para o placar mostrar que um jogador aguarda avaliação (RF12.3, issue #41).

**Data:** 2026-12-16

**Constraints alteradas:**
- `match_events_type_check` - Passa a aceitar `SUBMISSION_RECEIVED`.

**Dependências:** V11 (`match_events`).
