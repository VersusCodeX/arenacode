# Sandbox de execução

O sandbox compila e executa o código das submissões fora da API, como exigem o [ADR 0005](../architecture/adr/0005-untrusted-code-sandbox-boundary.md) e o RNF04.8. Quem usa o sandbox é o worker de submissão (perfil Spring `worker`, [ADR 0006](../architecture/adr/0006-phase1-async-submission-execution.md)). A API não tem acesso ao Docker.

## Como funciona

1. O worker compila o código num container descartável. O compilador não executa código do usuário (`javac -proc:none`).
2. Cada caso de teste habilitado roda num container novo, com o programa compilado e a entrada do caso. Um caso não interfere no seguinte.
3. A saída do programa é comparada **no worker**. A saída esperada, inclusive dos casos privados, nunca entra no container.
4. Todos os casos rodam, mesmo depois de uma falha (RF04.3), porque a regra de vitória usa o número de testes passados.

Os arquivos entram no container pelo `stdin`, como `tar`. Nada do worker é montado no container.

Código: porta `SandboxClient` e `SubmissionJudge` em `submission/application`, cliente Docker em `submission/adapter/out/sandbox`.

## Imagem

Cada linguagem tem uma imagem pré-aprovada, listada em `app.sandbox.languages`. O worker nunca usa outra imagem nem aceita comandos do cliente. Na Fase 1 só existe `arenacode-sandbox-java21:2` ([sandbox/java21](../../sandbox/java21)), baseada em `eclipse-temurin:21-jdk`, com usuário `10001` sem privilégios.

| Script | Entrada (`stdin`) | Saída |
|---|---|---|
| `/opt/judge/compile` | `tar` com `Main.java` | `stdout`: o programa (jar). Código 0 = compilou; 65 = erro de compilação, com o diagnóstico em `stderr`; outro = falha do sandbox |
| `/opt/judge/run <timeout_ms> <memory_kb> <stderr_limit>` | `tar` com `program.jar` e `input` | `stdout`: a saída do programa. `stderr`: o erro do programa, truncado, e uma última linha `ARENACODE-RESULT` com código de saída, tempo, memória, timeout e falta de memória |

Antes de escrever a linha `ARENACODE-RESULT`, o script mata qualquer processo deixado pelo programa. Um programa só conseguiria forjar essa linha contra si mesmo: o veredicto depende da saída comparada no worker e do prazo imposto por fora.

O erro de compilação usa o código 65, e não 1, porque o CLI do Docker também sai com 1 quando não alcança o daemon (socket sem permissão, por exemplo). Assim uma falha de infraestrutura não aparece para o jogador como erro de compilação.

Para montar a imagem: `./gradlew buildSandboxImage`. A tag precisa ser a mesma de `app.sandbox.languages.JAVA_21.image`.

## Isolamento de cada container

| Proteção | Opção |
|---|---|
| Sem rede | `--network none` |
| Filesystem somente leitura | `--read-only`; só `/sandbox` (64 MiB) e `/tmp` (16 MiB) são graváveis, em `tmpfs` com `noexec`, `nosuid` e `nodev` |
| Sem privilégios | `--user 10001:10001`, `--cap-drop ALL`, `--security-opt no-new-privileges` |
| Processos e threads | `--pids-limit 128` (contém fork bomb e criação de threads sem fim) |
| CPU e memória | `--cpus 1`; `--memory` e `--memory-swap` iguais (sem swap) |
| Sem efeitos fora do container | `--rm`, `--ipc none`, `--log-driver none` (a saída não vai para o disco do host), `--ulimit core=0`, `--pull never` |

## Limites e veredictos

| Situação | Veredicto |
|---|---|
| `javac` falha, o tempo de compilação acaba ou não há classe `Main` no pacote padrão | `COMPILATION_ERROR` (nenhum caso roda) |
| O programa passa de `time_limit_ms` mais a folga de inicialização da JVM (1 s) | `TIME_LIMIT_EXCEEDED` |
| `OutOfMemoryError` (heap `-Xmx` = `memory_limit_kb`) ou o container morto por falta de memória | `MEMORY_LIMIT_EXCEEDED` |
| A saída passa de 1 MiB; o container é derrubado na hora | `OUTPUT_LIMIT_EXCEEDED` |
| Código de saída diferente de 0 (exceção, `System.exit`, rede, escrita fora de `/sandbox`) | `RUNTIME_ERROR` |
| Saída diferente da esperada | `WRONG_ANSWER` |
| Saída igual à esperada | `ACCEPTED` |
| Falha do próprio sandbox (Docker inacessível, imagem ausente) | a submissão volta à fila; depois de 3 tentativas, `SYSTEM_ERROR` |

- **Comparação:** ignora espaços no fim de cada linha, `\r\n` versus `\n` e linhas vazias no fim. O resto precisa ser idêntico.
- **Veredicto da submissão:** o do primeiro caso que falhou, pela ordem, ou `ACCEPTED`. O tempo e a memória da submissão são os maiores entre os casos.
- **Tempo medido:** inclui a inicialização da JVM. **Memória medida:** pico do container (`memory.peak` do cgroup v2).
- **Prazo externo:** se o container não terminar em tempo-limite + 1 s + 10 s (`container-overhead`), o worker o derruba com `docker rm -f`.
- **Privacidade:** o resultado por caso guarda só veredicto, tempo e memória. A saída e o `stderr` do programa não são guardados, porque um programa pode ecoar a entrada de um caso privado.
- **Falhas do sandbox** (Docker indisponível, imagem ausente) lançam `SandboxException`. O worker trata como falha de infraestrutura: devolve a submissão à fila e, depois de `app.worker.max-attempts` tentativas, a encerra em `SYSTEM_ERROR` ([configuration.md](configuration.md#worker-de-execução)).
- **Saída do compilador:** gravada em `execution_results.compiler_output` (até 64 KiB) e mostrada só ao autor da submissão.

## Worker em container

No `docker-compose.yml`, o serviço `worker` (estágio `worker` do `Dockerfile`, com o CLI do Docker) usa o Docker do host pelo socket `/var/run/docker.sock` montado no container. Os containers do sandbox são irmãos do worker, criados pelo Docker do host, e recebem os arquivos pelo `stdin`; nenhum caminho do worker é montado neles.

- **Permissão:** o usuário da imagem não é root; o compose o põe no grupo dono do socket (`group_add: ${DOCKER_GID}`). O `start.sh` detecta esse grupo; sem ele, use `DOCKER_GID` no `.env` (`stat -c %g /var/run/docker.sock`).
- **Risco:** acesso ao socket do Docker equivale a root no host. Isso vale para o processo do worker, não para o código do usuário, que roda nos containers isolados descritos acima. Aceitável no ambiente local e na Fase 1; um host dedicado ao worker, ou um runtime como gVisor, fica para quando houver deploy (ADR 0005).
- **Imagem do sandbox:** precisa existir no Docker do host. O `start.sh` a constrói; manualmente: `docker build -t arenacode-sandbox-java21:2 sandbox/java21`.
- **Saúde:** o worker não tem HTTP. Ele toca `/tmp/arenacode-worker.alive` a cada 10 s, e o `HEALTHCHECK` da imagem falha se o arquivo ficar mais de 60 s sem mudar.

## Configuração (`app.sandbox.*`)

| Propriedade | Padrão | Descrição |
|---|---|---|
| `docker-command` (`APP_SANDBOX_DOCKER_COMMAND`) | `docker` | Executável do CLI do Docker |
| `languages.JAVA_21.image` (`APP_SANDBOX_JAVA21_IMAGE`) | `arenacode-sandbox-java21:2` | Imagem pré-aprovada |
| `languages.JAVA_21.startup-allowance` | `1s` | Folga somada ao tempo-limite do problema |
| `languages.JAVA_21.memory-overhead` | `256MB` | Memória do container além do heap |
| `cpus` / `pids-limit` | `1` / `128` | CPU e processos por container |
| `workspace-size` | `64MB` | `tmpfs` de `/sandbox` |
| `compile-timeout` / `compile-memory` | `15s` / `512MB` | Limites da compilação |
| `max-program-size` | `16MB` | Tamanho máximo do programa compilado |
| `max-output-size` | `1MB` | Saída máxima por caso; não pode ser menor que a maior saída esperada (1 MiB) |
| `max-diagnostics-size` | `64KB` | `stderr` lido (diagnóstico do compilador) |
| `container-overhead` | `10s` | Folga do prazo externo |

## Testes

```bash
./gradlew sandboxTest
```

Precisa de Docker. A task monta a imagem e roda os testes com a tag `sandbox`: cada veredicto, loop infinito, alocação excessiva, fork bomb, criação de threads sem fim, acesso à rede, escrita fora de `/sandbox`, saída enorme, `stderr` enorme, processo em segundo plano tentando forjar o relatório e a garantia de que a saída esperada não entra no container. Inclui também o caminho completo com Docker real: API → fila → worker → resultado → Redis → fim da partida (`SubmissionResultFlowIntegrationTest`, que precisa de PostgreSQL e Redis). O `./gradlew test` não roda esses testes; ele roda o mesmo caminho com um sandbox falso. O CI roda os dois.
