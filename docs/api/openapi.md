# OpenAPI (Swagger) - ArenaCode Backend

## Visao geral

O backend expoe sua documentacao de API no formato OpenAPI 3.0, gerada automaticamente pelo **Springdoc OpenAPI**.

| Recurso | URL |
|---------|-----|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| OpenAPI YAML | http://localhost:8080/v3/api-docs.yaml |

## Configuracao

A configuracao esta em `application.yaml` (`springdoc.*`) e no bean `OpenApiConfig`.

- **Titulo**: ArenaCode API
- **Versao**: 0.1.0
- **Descricao**: API REST do backend do ArenaCode, uma plataforma competitiva de programacao.
- **Licenca**: A definir (MIT provavel)
- **Servidor local**: http://localhost:8080
- **Esquema de seguranca**: Bearer JWT (documentado, mas **nao exigido** nos endpoints tecnicos atuais)

## Endpoints tecnicos documentados

### GET /api/v1/health

Endpoint tecnico de saude. Retorna um DTO simples com `application`, `status` e `timestamp`.

**Respostas**:
- `200 OK`: Saude da aplicacao.

### POST /api/v1/validation-example

Endpoint de demonstracao de validacao de entrada.

**Requisicao**:
```json
{
  "name": "exemplo",
  "quantity": 10
}
```

**Respostas**:
- `204 No Content`: Payload valido.
- `400 Bad Request` (Problem Details): Payload invalido.

## Administração de problemas (`/api/v1/admin/problems`)

Só `ADMIN` e `MODERATOR` (RF02). Sem token: `401`; convidado ou `USER`: `403`. O primeiro administrador vem de `APP_ADMIN_EMAILS` ([configuration.md](../operations/configuration.md#administradores)). As respostas trazem os casos de teste privados e nunca vão a jogadores.

| Método e rota | Descrição | Sucesso |
|---|---|---|
| `POST /api/v1/admin/problems` | Cria o problema em `DRAFT`. | `201` + `Location` |
| `GET /api/v1/admin/problems?status=&page=&size=` | Lista resumida (sem enunciado nem casos), da alteração mais recente para a mais antiga. `size` de 1 a 100, padrão 20. | `200` |
| `GET /api/v1/admin/problems/{id}` | Problema completo, com todos os casos de teste. | `200` |
| `PUT /api/v1/admin/problems/{id}` | Substitui detalhes, especificações, limites e tags. Exige a `version` lida. O slug não muda. | `200` |
| `POST /api/v1/admin/problems/{id}/test-cases` | Acrescenta um caso habilitado no fim da ordem. | `201` |
| `PUT /api/v1/admin/problems/{id}/test-cases/{testCaseId}` | Altera o caso; `enabled` opcional habilita ou desabilita. | `200` |
| `DELETE /api/v1/admin/problems/{id}/test-cases/{testCaseId}` | Remove o caso e renumera os seguintes. | `200` |
| `POST /api/v1/admin/problems/{id}/publish` | `DRAFT` → `PUBLISHED`: entra no sorteio de partidas. | `200` |
| `POST /api/v1/admin/problems/{id}/archive` | Arquiva: sai do sorteio e não pode mais ser alterado. | `200` |

Toda operação de escrita devolve o problema completo, como o `GET /{id}`.

**Criação:**

```json
// POST /api/v1/admin/problems
{
  "slug": "soma-de-dois",
  "title": "Soma de dois",
  "statement": "Some dois inteiros.",
  "inputSpecification": "Dois inteiros a e b.",
  "outputSpecification": "A soma a + b.",
  "constraintsDescription": "-10^9 <= a, b <= 10^9",
  "difficulty": "EASY",
  "timeLimitMs": 1000,
  "memoryLimitKb": 131072,
  "tags": ["math"]
}
```

- `slug`: kebab-case minúsculo, único, até 120 caracteres. `title` até 150. `difficulty`: `EASY`, `MEDIUM`, `HARD` ou `EXPERT`.
- Limites opcionais na criação: padrão 2000 ms e 262144 KB; aceitos de 100 a 60000 ms e de 16384 a 2097152 KB.
- `tags`: até 20 nomes; as que não existem são criadas. Nomes iguais sem diferença de maiúsculas contam como um só.
- **Caso de teste:** `{"input", "expectedOutput", "visibility", "weight", "enabled"}`. `visibility` `PUBLIC` vira exemplo para o jogador; `PRIVATE` só é usado no julgamento. `weight` de 1 a 100, padrão 1. Entrada e saída esperada até 1 MiB cada.
- **Edição concorrente:** o `PUT` do problema leva a `version` do último `GET`; se outra pessoa alterou o problema depois, `409`.

**Regras:**

- Publicar exige ao menos um caso `PUBLIC` e um `PRIVATE` habilitados.
- Problema publicado continua editável, mas sempre com ao menos um caso privado habilitado. A mudança vale para as avaliações seguintes, inclusive em partidas em andamento.
- Problema arquivado não muda mais. Não há exclusão de problema: partidas e submissões o referenciam.

**Erros:**

| Código | Quando |
|---|---|
| `400` | Corpo inválido: campo obrigatório ausente, slug fora do formato, `page`/`size` fora da faixa. |
| `401` / `403` | Sem token / sem papel `ADMIN` ou `MODERATOR`. |
| `404` | Problema ou caso de teste inexistente. |
| `409` | Slug já usado; problema arquivado; publicar o que não é `DRAFT`; `version` desatualizada. |
| `422` | Regra violada: limites fora da faixa, publicar sem os casos exigidos, deixar um problema publicado sem caso privado habilitado. |

## Salas 1v1 (`/api/v1/matches`)

Exigem `Authorization: Bearer <token>`; usuários cadastrados e convidados (`POST /api/v1/auth/guest`) podem usar. Regras em `docs/requirements.md` (RF03).

| Método e rota | Descrição | Sucesso |
|---|---|---|
| `POST /api/v1/matches` | Cria sala `PUBLIC` ou `PRIVATE`; o criador entra como `PLAYER_ONE`. | `201` + `Location` |
| `GET /api/v1/matches/{id}` | Estado da sala; também é o snapshot para reconexão ao WebSocket. Sala privada só é visível aos seus jogadores. | `200` |
| `POST /api/v1/matches/{id}/join` | Entra na sala como `PLAYER_TWO`. Sala privada exige `{"inviteToken": "..."}`. Repetir a entrada de quem já é jogador devolve a sala sem mudanças. | `200` |
| `POST /api/v1/matches/{id}/invitations` | Revoga o convite pendente e gera outro (só jogadores de sala privada aguardando oponente). | `201` |
| `POST /api/v1/matches/{id}/ready` | Confirma que o jogador está pronto. Com os dois prontos, a partida inicia (`ACTIVE`). Repetir a confirmação devolve a partida sem mudanças. | `200` |
| `GET /api/v1/matches/{id}/problem` | Enunciado do problema da partida, a partir do início (`ACTIVE`, `FINISHING` ou `FINISHED`). Mesma regra de acesso do `GET /api/v1/matches/{id}`. | `200` |
| `GET /api/v1/matches/{id}/result` | Resultado final da partida `FINISHED`: vencedor ou empate e o desempenho de cada jogador. Mesma regra de acesso do `GET /api/v1/matches/{id}`. | `200` |

**Criação de sala privada:**

```json
// POST /api/v1/matches  {"visibility": "PRIVATE"}
{
  "match": {
    "id": "6f1c...",
    "visibility": "PRIVATE",
    "status": "WAITING_FOR_PLAYERS",
    "problemId": null,
    "durationSeconds": 1800,
    "createdAt": "2026-12-09T12:00:00Z",
    "startedAt": null,
    "endsAt": null,
    "finishedAt": null,
    "serverTime": "2026-12-09T12:00:00.120Z",
    "lastEventSequence": 1,
    "players": [{"userId": "a1b2...", "side": "PLAYER_ONE", "ready": false, "result": "PENDING", "testsPassed": null, "testsTotal": null, "bestPassedAt": null, "lastVerdict": null, "evaluating": null}]
  },
  "invitation": {"inviteToken": "Q2h...43 caracteres", "expiresAt": "2026-12-10T12:00:00Z"}
}
```

- **Convite:** o `inviteToken` aparece só nesta resposta e na renovação; o banco guarda apenas o hash SHA-256. O frontend monta o link de convite com o id da sala e o token. Cada convite vale para uma entrada e expira em 24 horas.
- **Problema:** é sorteado na criação entre os problemas publicados com caso de teste privado habilitado, e `problemId` só é revelado quando a partida inicia (`ACTIVE`). Assim, os dois jogadores recebem o mesmo problema ao mesmo tempo, quando o tempo começa a correr.

**Ciclo da partida** (regras em `docs/requirements.md`, RF03):

- **Início:** a sala fica `READY` quando o segundo jogador entra. Cada jogador chama `POST /{id}/ready`; quando os dois confirmam, a partida passa a `ACTIVE` e grava `startedAt`.
- **Timer:** o servidor é a fonte de verdade. Toda resposta traz `endsAt` (nulo antes do início) e `serverTime`; o tempo restante é `endsAt - serverTime`, sem depender do relógio do cliente.
- **Fim:** quando o tempo acaba, ou na primeira solução aceita, a partida passa a `FINISHING`, aguarda as submissões pendentes e termina em `FINISHED`, com `result` de cada jogador `WIN`, `LOSS` ou `DRAW`. Um job no servidor verifica os prazos a cada poucos segundos (`app.match.scheduler.interval`, padrão 5 s), então a mudança de status pode chegar até esse intervalo depois de `endsAt`.
- **Expiração:** sala aguardando oponente por 24 h (`app.match.waiting-timeout`) ou completa sem os dois "pronto" por 5 min (`app.match.ready-timeout`) passa a `EXPIRED`, e o convite pendente é revogado.
- O resultado segue a regra de vitória a partir das submissões (seção abaixo). Partida sem teste aprovado termina empatada.
- **Placar agregado** (RF12.3): depois do início, cada item de `players` traz o placar do jogador. Antes do início, esses campos são nulos. Nada de código-fonte nem dados de casos de teste.
  - `testsPassed`: melhor número de testes aprovados numa submissão (o mesmo cálculo da regra de vitória).
  - `testsTotal`: total de testes do problema; nulo até a primeira submissão avaliada do jogador.
  - `bestPassedAt`: envio da primeira submissão que atingiu `testsPassed`, base do desempate; nulo enquanto nenhum teste passou. O tempo do jogador é `bestPassedAt - startedAt`.
  - `lastVerdict`: veredito da última submissão avaliada; nulo antes da primeira.
  - `evaluating`: `true` enquanto o jogador tem submissão na fila ou em execução.
- **`lastEventSequence`:** sequência do último evento da partida já refletido na resposta (veja "Tempo real").

**Erros:**

| Código | Quando |
|---|---|
| `400` | `visibility` ausente ou diferente de `PUBLIC`/`PRIVATE`. |
| `401` | Sem token ou token inválido. |
| `404` | Sala inexistente; sala privada acessada por quem não é jogador ou com convite inválido, usado, expirado ou de outra sala. A resposta não revela se a sala existe. |
| `409` | Sala cheia ou fora de `WAITING_FOR_PLAYERS`; usuário já está em outra partida em andamento; alteração concorrente da sala; `ready` antes de haver oponente, depois do início da partida ou por quem não é jogador de sala pública; `problem` antes do início; `result` de partida que não está `FINISHED`. |
| `422` | Não há problema publicado disponível para partidas. |

**Enunciado do problema:**

```json
// GET /api/v1/matches/{id}/problem
{
  "problemId": "b7a0...",
  "title": "Soma de dois",
  "statement": "Some dois inteiros.",
  "inputSpecification": "Dois inteiros a e b.",
  "outputSpecification": "A soma a + b.",
  "constraintsDescription": "-10^9 <= a, b <= 10^9",
  "difficulty": "EASY",
  "timeLimitMs": 1000,
  "memoryLimitKb": 131072,
  "examples": [{"input": "1 2", "output": "3"}]
}
```

- Antes do início, e em salas `CANCELLED` ou `EXPIRED`, responde `409`: os dois jogadores recebem o problema ao mesmo tempo, quando o tempo começa a correr (RF03.2). Continua disponível depois do fim, para a tela de resultado.
- `examples`: só os casos `PUBLIC` habilitados, na ordem do problema. Casos privados e desabilitados nunca aparecem.
- Sem tags: elas poderiam entregar a técnica da solução.
- Não há catálogo público de problemas: com poucos problemas na Fase 1, os jogadores poderiam estudá-los antes da partida.
- Se o problema for arquivado durante a partida, ele continua disponível para ela; arquivar só o tira de sorteios futuros.

**Resultado final:**

```json
// GET /api/v1/matches/{id}/result
{
  "matchId": "6f1c...",
  "problemId": "b7a0...",
  "startedAt": "2026-12-09T12:01:10Z",
  "finishedAt": "2026-12-09T12:06:12Z",
  "winnerUserId": "a1b2...",
  "draw": false,
  "players": [
    {
      "userId": "a1b2...", "side": "PLAYER_ONE", "result": "WIN",
      "testsPassed": 10, "testsTotal": 10, "timeMillis": 300000,
      "submissions": [
        {"status": "WRONG_ANSWER", "submittedAt": "2026-12-09T12:03:10Z", "elapsedMillis": 120000, "testsPassed": 7, "testsTotal": 10},
        {"status": "ACCEPTED", "submittedAt": "2026-12-09T12:06:10Z", "elapsedMillis": 300000, "testsPassed": 10, "testsTotal": 10}
      ]
    },
    {
      "userId": "c3d4...", "side": "PLAYER_TWO", "result": "LOSS",
      "testsPassed": 0, "testsTotal": null, "timeMillis": null, "submissions": []
    }
  ]
}
```

- `winnerUserId` é nulo no empate (`draw: true`).
- `timeMillis`: do início da partida ao envio da submissão que atingiu `testsPassed`. Para quem resolveu, é o tempo de solução; nulo quando nenhum teste passou.
- `submissions`: todas as submissões do jogador, em ordem de envio, com o veredito (`status`). Em `SYSTEM_ERROR` ou `CANCELLED`, `testsPassed` e `testsTotal` são nulos.
- Não traz código-fonte, saída do compilador nem dados de casos de teste. O dono vê os detalhes de cada submissão em `GET /api/v1/submissions/{id}`.

## Tempo real (WebSocket)

Eventos da partida ao vivo por STOMP sobre WebSocket (RF08). Na Fase 1 o broker roda dentro da API.

**Conexão:**

1. `POST /api/v1/auth/websocket-token` com o access token comum devolve `{"token", "expiresAt"}`. O token vale 60 s e só serve para o handshake ([authentication.md](authentication.md#token-de-handshake-websocket)).
2. Conecte em `ws://<host>/ws?token=<token>` (`wss://` em produção). Sem token válido, ou com o access token comum, o handshake responde `401`. Origens aceitas: `app.realtime.allowed-origins`.
3. Envie `CONNECT` e assine `/topic/matches/{matchId}`.

**Quem assina:** a mesma regra do `GET /api/v1/matches/{id}`. Sala privada: só os jogadores. Sala pública: qualquer usuário autenticado, como espectador. Qualquer outro destino, assinatura negada ou frame `SEND` recebe `ERROR` (`message: Access denied`) e a conexão é encerrada. O cliente só recebe; as ações continuam pela API HTTP.

**Mensagem:**

```json
{
  "matchId": "6f1c...",
  "sequence": 5,
  "type": "MATCH_STARTED",
  "occurredAt": "2026-12-09T12:01:10Z",
  "payload": {"problemId": "b7a0...", "startedAt": "2026-12-09T12:01:10Z", "endsAt": "2026-12-09T12:31:10Z"}
}
```

| `type` | `payload` |
|---|---|
| `PLAYER_JOINED` | `{"userId", "side"}`: um jogador entrou (desafio aceito). |
| `PLAYER_READY` | `{"userId"}`: um jogador confirmou que está pronto. |
| `MATCH_STARTED` | `{"problemId", "startedAt", "endsAt"}`: o problema é revelado e o tempo começa. |
| `SUBMISSION_RECEIVED` | `{"userId"}`: o jogador enviou código, que aguarda avaliação. O horário de envio é o `occurredAt`. |
| `SUBMISSION_EVALUATED` | `{"userId", "verdict", "testsPassed", "testsTotal", "submittedAt"}`: resultado agregado de uma submissão avaliada pelo worker. `verdict` é o status terminal; em `SYSTEM_ERROR`, `testsPassed` e `testsTotal` são `0`. `submittedAt` é o envio, base dos desempates, igual ao `occurredAt` do `SUBMISSION_RECEIVED` da mesma submissão. Chega enquanto a partida está `ACTIVE` ou `FINISHING`. |
| `MATCH_FINISHED` | `{"players": [{"userId", "result"}]}`: resultado final (`WIN`, `LOSS`, `DRAW`). |
| `MATCH_EXPIRED` | `{"reason"}`: `NO_OPPONENT` ou `NOT_READY`. |

Nenhuma mensagem leva código-fonte nem dados de casos de teste. O oponente e os espectadores veem só o progresso agregado; os detalhes da própria submissão ficam em `GET /api/v1/submissions/{id}`.

**Sequência e reconexão:**

- `sequence` começa em 1 e cresce de 1 em 1 por partida. Os eventos ficam gravados em `match_events`.
- A entrega é feita depois do commit e não é garantida (conexão caindo, por exemplo).
- Ao conectar ou reconectar: assine o tópico, guarde os eventos que chegarem, busque o snapshot (`GET /api/v1/matches/{id}`) e descarte os eventos com `sequence <= lastEventSequence`.
- Se chegar um evento com `sequence` maior que a última recebida mais 1, houve lacuna: busque o snapshot de novo.
- Heartbeat STOMP de 10 s nos dois sentidos (`app.realtime.heartbeat`).

## Submissões (`/api/v1/submissions`)

Exigem `Authorization: Bearer <token>`. A avaliação é assíncrona: a API grava a submissão na fila e um worker separado a executa no sandbox ([ADR 0006](../architecture/adr/0006-phase1-async-submission-execution.md)). Regras em `docs/requirements.md` (RF04).

| Método e rota | Descrição | Sucesso |
|---|---|---|
| `POST /api/v1/submissions` | Envia código para a partida em andamento. Corpo: `{"matchId", "language", "sourceCode"}`. Cabeçalho opcional `Idempotency-Key`. | `202` + `Location`; `200` ao repetir a chave |
| `GET /api/v1/submissions/{id}` | Estado e resultado da submissão. Só o dono a vê. | `200` |

**Resposta:**

```json
// POST /api/v1/submissions  {"matchId": "6f1c...", "language": "JAVA_21", "sourceCode": "class Main {...}"}
{
  "id": "9d2e...",
  "matchId": "6f1c...",
  "problemId": "b7a0...",
  "language": "JAVA_21",
  "status": "QUEUED",
  "submittedAt": "2026-12-09T12:05:00Z",
  "evaluatedAt": null,
  "result": null,
  "compilerOutput": null
}
```

Depois de avaliada, `status` passa ao veredito e `result` traz `{"verdict", "testsPassed", "testsTotal", "executionMs", "memoryKb"}`. `compilerOutput` traz a saída do compilador (até 64 KiB), só em `GET /api/v1/submissions/{id}`, só para o dono e só quando o compilador escreveu algo, como em `COMPILATION_ERROR`. A resposta nunca inclui o código-fonte nem dados de casos de teste privados.

- **Quem pode enviar:** jogadores da partida `ACTIVE`, antes de `endsAt`. O problema é o da partida.
- **Código Java:** uma classe `Main` no pacote padrão, com `public static void main(String[] args)`, lendo de `System.in` e escrevendo em `System.out`. Sem ela, a submissão termina em `COMPILATION_ERROR`. Limites e veredictos em [sandbox.md](../operations/sandbox.md).
- **Linguagens:** só `JAVA_21` na Fase 1. `PYTHON_3`, `JAVASCRIPT_NODE` e `C_17` são reconhecidas e recusadas com `422`; outro valor dá `400`.
- **Limites** (`app.submission.*`): código de até 64 KiB (`max-source-size`) e intervalo mínimo de 5 s entre envios do mesmo jogador na partida (`min-interval`).
- **Idempotência (RF04.7):** `Idempotency-Key` tem de 1 a 100 caracteres ASCII visíveis. A mesma chave do mesmo usuário devolve a submissão já criada, com `200`, sem criar outra.
- **Estados:** `QUEUED` → `RUNNING` → `ACCEPTED`, `WRONG_ANSWER`, `COMPILATION_ERROR`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `MEMORY_LIMIT_EXCEEDED`, `OUTPUT_LIMIT_EXCEEDED` ou `SYSTEM_ERROR`. Estado terminal não muda.
- **Avaliação:** o worker avalia na ordem de envio. Se a avaliação falha por infraestrutura (sandbox indisponível, por exemplo), a submissão volta a `QUEUED` e é tentada de novo; depois de 3 tentativas (`app.worker.max-attempts`) termina em `SYSTEM_ERROR`, que conta como zero testes aprovados.
- **Na partida:** a primeira submissão `ACCEPTED` encerra o envio de novas submissões (`ACTIVE` → `FINISHING`); a partida termina quando as pendentes forem avaliadas. Cada resultado vira um evento `SUBMISSION_EVALUATED` no WebSocket.

**Erros:**

| Código | Quando |
|---|---|
| `400` | Corpo inválido, linguagem desconhecida, código vazio ou `Idempotency-Key` malformado. |
| `401` | Sem token ou token inválido. |
| `404` | Partida inexistente ou privada sem o usuário como jogador; submissão inexistente ou de outro usuário. |
| `409` | Partida fora de `ACTIVE` ou com o tempo esgotado; usuário não é jogador da partida pública; `Idempotency-Key` já usado para outra partida. |
| `422` | Linguagem fora da Fase 1; código acima do limite. |
| `429` | Envio antes do intervalo mínimo; o cabeçalho `Retry-After` diz quantos segundos esperar. |

## Respostas de erro (Problem Details, RFC 9457)

Todos os erros da API seguem o formato `application/problem+json`, com os seguintes campos:

| Campo | Tipo | Descricao |
|-------|------|------------|
| `type` | URI | Identificador do tipo de problema (ex.: `https://arenacode.dev/problems/validation-error`). |
| `title` | string | Titulo curto do problema. |
| `status` | number | Codigo HTTP correspondente. |
| `detail` | string | Descricao legivel do erro. |
| `timestamp` | string (ISO-8601) | Instante do erro. |
| `violations` | array (opcional) | Lista de violacoes de campo (para erros de validacao). |

### Codigos de erro padronizados

| Codigo | Cenario | Tipo de problema |
|--------|---------|------------------|
| 400 | Payload invalido (Bean Validation) | `validation-error` |
| 404 | Recurso nao encontrado | `resource-not-found` |
| 409 | Conflito de estado | `conflict` |
| 422 | Violacao de regra de negocio | `business-rule-violation` |
| 429 | Limite de frequencia (com `Retry-After`) | `too-many-requests` |
| 500 | Erro interno inesperado | `internal-server-error` |

### Exemplo de resposta 400

```json
{
  "type": "https://arenacode.dev/problems/validation-error",
  "title": "Validation Error",
  "status": 400,
  "detail": "Falha de validacao de entrada",
  "timestamp": "2026-09-16T19:15:00.123456Z",
  "violations": [
    {
      "field": "name",
      "message": "name e obrigatorio"
    }
  ]
}
```

## Proximos passos

- Adicionar endpoints de dominio (usuarios, problemas, partidas, submissoes) com documentacao OpenAPI.
- Implementar autenticacao JWT e exigir o esquema `Bearer Authentication` nos endpoints protegidos.
- Refinar tipos de problema e mensagens conforme a evolucao da API.
