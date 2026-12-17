# CI/CD - ArenaCode Backend

## Visao geral

O pipeline de CI no GitHub Actions executa automaticamente build, testes, formatacao e analise estatica em cada push para `main` e em pull requests direcionados a `main`.

## Workflow

Arquivo: `.github/workflows/backend-ci.yml`

Badge de status no topo do [README.md](../../README.md).

## Gatilhos

| Evento | Condicao |
|--------|----------|
| `push` | Branch `main` |
| `pull_request` | Branch alvo `main` |

## Checks executados

1. **Spotless** (`./gradlew spotlessCheck`) — valida formatacao do codigo.
2. **Testes** (`./gradlew test`) — testes unitarios e de integracao (PostgreSQL do service container).
3. **Testes do sandbox** (`./gradlew sandboxTest`) — monta a imagem `arenacode-sandbox-java21` e roda os testes com Docker real (veja [sandbox.md](sandbox.md)).
4. **SpotBugs** (`./gradlew spotbugsMain`) — analise estatica de bugs.
5. **Build JAR** (`./gradlew bootJar`) — valida que o projeto compila e gera artefato executavel.

Esses passos rodam no job `build`. Se ele passar, o job `docker` executa:

6. **Build da imagem** — builda o `Dockerfile` multi-stage com Buildx (sem publicar), usando cache do GitHub Actions. O argumento `SECURITY_REFRESH` recebe a data do dia, para o `apk upgrade` rodar de novo pelo menos uma vez por dia em vez de vir do cache (#69).
7. **SBOM** — gera o inventario de componentes da imagem em formato CycloneDX com Trivy.
8. **Scan de vulnerabilidades** — Trivy varre a imagem (pacotes do Alpine e dependencias Java) e **falha o build** se houver vulnerabilidade `CRITICAL` ou `HIGH` com correcao disponivel (`ignore-unfixed`).

Actions de terceiros (`docker/*`, `aquasecurity/trivy-action`) sao fixadas pelo SHA completo do commit, com a versao em comentario, para evitar que uma tag reescrita altere o que roda no CI. Para atualizar, resolva o SHA da nova release e confirme que o commit pertence ao branch principal do repositorio da action.

### Quando o Trivy falhar

1. Leia a tabela no log do passo "Scan image for vulnerabilities (Trivy)": pacote, versao instalada e versao corrigida.
2. Dependencias Java: em geral a correcao vem de atualizar a versao do Spring Boot (patch), que gerencia Tomcat, Jackson etc.
3. Pacotes do Alpine: a imagem ja roda `apk upgrade` no stage de runtime, e o `SECURITY_REFRESH` faz essa etapa rodar de novo a cada dia. Se o Alpine publicou a correcao hoje, rode o job de novo no dia seguinte ou num build local com `--build-arg SECURITY_REFRESH=<valor novo>`.
4. Nao ignore vulnerabilidades (`.trivyignore`) sem registrar a justificativa e ter aprovacao no PR.

### Por que nao rodar `./gradlew check`?

O comando `check` executa internamente `spotlessCheck`, `spotbugsMain` e `test`. Como o workflow ja roda cada um separadamente, rodar `check` duplicaria trabalho sem beneficio. A estrategia atual:

- Mantem passos independentes para melhor visibilidade no GitHub Actions.
- Permite upload de artefatos especificos por tipo de falha.
- Evita execucao redundante de tarefas.

## Ambiente

- Runner: `ubuntu-latest`
- JDK: 21 (Temurin)
- Cache: Gradle (habilitado via `actions/setup-java`)
- PostgreSQL: service container `postgres:16-alpine` em `localhost:5432`
- Gradle Wrapper: validado com `gradle/actions/wrapper-validation@v4`
- Docker: Buildx com cache `type=gha`; Trivy na versao padrao do `trivy-action` fixado

## Banco de dados nos testes

Os testes de integracao usam o perfil `test`, que conecta em um PostgreSQL em `localhost:5432` com as credenciais de desenvolvimento do `docker-compose.yml`. No CI, esse banco e um service container declarado no workflow, com health check para os testes so comecarem quando ele estiver pronto. Localmente, use o PostgreSQL do `docker-compose.yml`.

## Artefatos (em caso de falha)

| Artefato | Caminho | Retencao |
|----------|---------|----------|
| Test reports | `build/reports/tests/` | 7 dias |
| SpotBugs report | `build/reports/spotbugs/main/` | 7 dias |
| Gradle build report | `build/reports/` | 7 dias |
| SBOM da imagem (CycloneDX), gerado em toda execucao do job `docker` | `sbom.cdx.json` | 30 dias |

Para baixar: acesse a execucao do workflow no GitHub → secao "Artifacts".

## Reproduzir localmente

Para validar antes de push (com o PostgreSQL do `docker-compose.yml` rodando, necessario para os testes):

```bash
# Formatacao
./gradlew spotlessCheck

# Testes
./gradlew test

# Analise estatica
./gradlew spotbugsMain

# Build
./gradlew bootJar
```

Imagem e scan de vulnerabilidades (mesma versao do Trivy usada no CI):

```bash
docker build -t arenacode:local .
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock aquasec/trivy:0.70.0 \
  image --scanners vuln --severity CRITICAL,HIGH --ignore-unfixed --exit-code 1 arenacode:local
```

Ou, para rodar os checks Gradle de uma vez (porem menos visibilidade):

```bash
./gradlew check
```

## Onde encontrar relatorios no GitHub Actions

1. Acesse https://github.com/VersusCodeX/arenacode/actions
2. Clique na execucao do workflow (ex.: "Backend CI #123")
3. Expanda o passo que falhou para ver o log completo
4. Se houver falha, baixe os artefatos na secao "Artifacts" no final da pagina

## Permissoes

O workflow usa permissoes minimas (`contents: read`). Nao ha tokens personalizados, secrets ou permissoes de escrita. Por isso o resultado do Trivy aparece no log do job, e nao na aba Security do GitHub (que exigiria `security-events: write`).

## Proximos passos (fora do escopo atual)

- Integrar relatorios SpotBugs com dashboard (ex.: SonarQube, Codecov).
- Adicionar cache de dependencias mais agressivo (Gradle `--build-cache`).
- Publicar imagem Docker em registry (CD).
- Deploy automatico em ambiente de staging/producao.
