# ADR 0006: Execução assíncrona de submissões na Fase 1

- **Status:** Accepted
- **Data:** 2026-12-09
- **Relacionados:** [ADR 0005](0005-untrusted-code-sandbox-boundary.md), issues #2 (Fase 1), #4 (Fase 2)

## Contexto

O ADR 0005 proíbe executar código submetido dentro do processo da API. O RF04 exige que a criação de submissão retorne `202 Accepted` e que o processamento seja assíncrono.

A arquitetura-alvo do C4 usa RabbitMQ, transactional outbox, retry e DLQ entre a API e o worker de submissão. Esse conjunto pertence à Fase 2 (#4). A Fase 1 precisa de uma partida jogável de ponta a ponta, com um caminho assíncrono que:

- mantenha código não confiável fora da API;
- não exija broker nem outbox ainda;
- possa ser trocado pelo desenho da Fase 2 sem mudar o contrato HTTP.

O estado da submissão segue o enum `SubmissionStatus` do [diagrama de classes](../arenacode-class-diagram.md): `QUEUED`, `RUNNING` e os estados terminais (`ACCEPTED`, `WRONG_ANSWER`, `COMPILATION_ERROR`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, `MEMORY_LIMIT_EXCEEDED`, `SYSTEM_ERROR`, `CANCELLED`).

## Decisão

### Processos

- O worker de submissão é um **processo separado**, gerado a partir do mesmo código e artefato da API e ativado pelo perfil Spring `worker`. Ele não expõe endpoints públicos; só expõe o health check para orquestração.
- Somente o worker fala com o executor do sandbox. **A API não recebe acesso ao socket do Docker**, porque esse acesso equivale a root no host.
- O worker usa uma identidade de banco limitada à leitura de submissões e casos de teste e à gravação do resultado de execução, conforme o papel `WORKER` do C4.

### Fila no PostgreSQL

- A API grava a submissão já como `QUEUED` e responde `202 Accepted` com o `submissionId`. Na Fase 1 a própria tabela `submissions` é a fila.
- O worker reivindica uma submissão por vez, por ordem de `submitted_at`, numa transação curta:

  ```sql
  UPDATE submissions
     SET status = 'RUNNING', claimed_at = now(), execution_attempts = execution_attempts + 1
   WHERE id = (SELECT id FROM submissions
                WHERE status = 'QUEUED'
                ORDER BY submitted_at
                LIMIT 1
                FOR UPDATE SKIP LOCKED)
  RETURNING id;
  ```

- A execução no sandbox ocorre **fora** de transação.
- O resultado terminal, o `execution_result` e os resultados por caso de teste são gravados numa única transação. Essa gravação só tem efeito se a submissão ainda estiver `RUNNING`; um estado terminal nunca é sobrescrito (RF04).
- O worker consulta a fila periodicamente; o intervalo é configurável. Vários workers podem rodar em paralelo, e o `SKIP LOCKED` impede que dois processem a mesma submissão.
- **Recuperação:** uma submissão `RUNNING` cujo `claimed_at` passou do tempo-limite de reivindicação volta a `QUEUED`. Ao atingir o número máximo de tentativas, ela vai para `SYSTEM_ERROR`. As duas regras são configuráveis, e o tempo-limite deve ser maior que o tempo máximo de execução no sandbox. Assim, toda submissão chega a um estado terminal.

### Notificação

- Depois do commit do resultado, o worker publica um evento no **Redis pub/sub**. O evento contém `submissionId`, `matchId`, `userId`, estado, `testsPassed`, `testsTotal` e `evaluatedAt`. **Nunca contém** código-fonte, entradas ou saídas de casos de teste privados.
- A API assina o canal, aplica as regras da partida e repassa o progresso aos clientes pelo WebSocket.
- O Redis pub/sub não garante entrega. O PostgreSQL é a fonte de verdade:
  - um job de reconciliação na API revisa periodicamente as partidas em andamento e cobre eventos perdidos;
  - o cliente recupera o estado por snapshot ao reconectar.

### Encerramento da partida

- Quem decide vencedor e encerramento é o módulo de partidas, **na API**; o worker só grava resultados de execução.
- O encerramento bloqueia a linha da partida (`SELECT ... FOR UPDATE`) e grava o status final e o resultado dos dois jogadores na mesma transação. Por isso pode ser acionado tanto pelo evento quanto pela reconciliação sem duplicar efeitos.
- A regra de vitória e a duração da partida estão em [requirements.md, RF03](../../requirements.md#rf03--sistema-de-batalhas).

### Evolução para a Fase 2 (#4)

- A criação de submissão passa a gravar `outbox_event` na mesma transação, e o worker passa a consumir do RabbitMQ, com retry e DLQ.
- Os eventos de resultado passam a trafegar pelo broker em vez do Redis pub/sub.
- O contrato HTTP (`POST /api/v1/submissions` → `202`, `GET /api/v1/submissions/{id}`) e o modelo de estados não mudam.

### Implementação (#40)

- Worker: `SubmissionWorker` e os laços de `SubmissionWorkerRunner`, perfil `worker`, imagem do estágio `worker` do `Dockerfile`. Configuração em `app.worker.*` ([configuration.md](../../operations/configuration.md#worker-de-execução)).
- Canal Redis `arenacode:submission-evaluated`; na API, `SubmissionEvaluatedListener` chama `MatchLifecycleService.onSubmissionEvaluated` e depois `finishIfSettled`.
- A gravação do resultado confere também o número da tentativa da reivindicação, para que um worker atrasado não grave sobre uma tentativa nova.
- Cada instância da API que assina o canal registra o evento `SUBMISSION_EVALUATED`. Na Fase 1 a API roda numa instância só, como a reconciliação e o broker STOMP em memória; com mais instâncias, o evento sairia repetido.

## Consequências positivas

- Código não confiável continua fora da API desde a primeira entrega, como exige o ADR 0005.
- Nenhum componente novo além dos que o `docker-compose.yml` já sobe (PostgreSQL e Redis).
- A reivindicação com `SKIP LOCKED` é transacional, permite vários workers e dispensa locks distribuídos.
- A troca pela fila da Fase 2 fica restrita ao worker e à publicação de eventos.

## Consequências negativas

- A consulta periódica adiciona latência de até um intervalo e carga leve no banco.
- O Redis pub/sub perde mensagens quando a API está desconectada; a reconciliação e o snapshot compensam com algum atraso.
- Não há DLQ nem histórico de reprocessamento; uma submissão que esgota as tentativas vai para `SYSTEM_ERROR` e o jogador precisa reenviar.
- A tabela `submissions` acumula o papel de fila, o que exige índice adequado para a busca por `QUEUED`.

## Alternativas consideradas

- **RabbitMQ e outbox já na Fase 1:** rejeitada; antecipa o escopo da Fase 2 (#4) e atrasa a partida jogável.
- **Worker dentro do processo da API (`@Async` ou executor interno):** rejeitada; a API precisaria de acesso ao Docker e passaria a disputar CPU com as execuções, o que viola o espírito do ADR 0005.
- **`LISTEN/NOTIFY` do PostgreSQL para acordar o worker:** adiada; reduz latência, mas a consulta periódica basta para a Fase 1.
- **Worker decidir o vencedor:** rejeitada; ampliaria as permissões do papel `WORKER` além de atualização de execução e espalharia a regra da partida por dois processos.
