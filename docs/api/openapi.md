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

## Salas 1v1 (`/api/v1/matches`)

Exigem `Authorization: Bearer <token>`; usuários cadastrados e convidados (`POST /api/v1/auth/guest`) podem usar. Regras em `docs/requirements.md` (RF03).

| Método e rota | Descrição | Sucesso |
|---|---|---|
| `POST /api/v1/matches` | Cria sala `PUBLIC` ou `PRIVATE`; o criador entra como `PLAYER_ONE`. | `201` + `Location` |
| `GET /api/v1/matches/{id}` | Estado da sala. Sala privada só é visível aos seus jogadores. | `200` |
| `POST /api/v1/matches/{id}/join` | Entra na sala como `PLAYER_TWO`. Sala privada exige `{"inviteToken": "..."}`. Repetir a entrada de quem já é jogador devolve a sala sem mudanças. | `200` |
| `POST /api/v1/matches/{id}/invitations` | Revoga o convite pendente e gera outro (só jogadores de sala privada aguardando oponente). | `201` |
| `POST /api/v1/matches/{id}/ready` | Confirma que o jogador está pronto. Com os dois prontos, a partida inicia (`ACTIVE`). Repetir a confirmação devolve a partida sem mudanças. | `200` |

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
    "players": [{"userId": "a1b2...", "side": "PLAYER_ONE", "ready": false, "result": "PENDING"}]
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
- Até a issue #38 (submissões), nenhuma partida tem submissões e o fim do tempo termina empatado.

**Erros:**

| Código | Quando |
|---|---|
| `400` | `visibility` ausente ou diferente de `PUBLIC`/`PRIVATE`. |
| `401` | Sem token ou token inválido. |
| `404` | Sala inexistente; sala privada acessada por quem não é jogador ou com convite inválido, usado, expirado ou de outra sala. A resposta não revela se a sala existe. |
| `409` | Sala cheia ou fora de `WAITING_FOR_PLAYERS`; usuário já está em outra partida em andamento; alteração concorrente da sala; `ready` antes de haver oponente, depois do início da partida ou por quem não é jogador de sala pública. |
| `422` | Não há problema publicado disponível para partidas. |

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
