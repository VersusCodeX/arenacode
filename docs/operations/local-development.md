# Desenvolvimento local

Este guia permite iniciar o backend ArenaCode localmente a partir de um clone limpo do repositório. O épico Fundação entrega infraestrutura, migrations, health checks, OpenAPI, qualidade e CI; autenticação, problemas, partidas, submissões/julgamento e sandbox ainda pertencem aos próximos épicos.

## Pré-requisitos

Instale ou tenha acesso a:

- JDK 21.
- Docker Engine em execução.
- Docker Compose (`docker compose`).
- Git.
- IntelliJ IDEA ou VS Code, opcionalmente com suporte a Java/Gradle.
- DBeaver, opcional, para inspecionar o PostgreSQL.
- Bruno ou Postman, opcionais, para testar endpoints HTTP.

Verifique o ambiente:

```bash
java -version
docker --version
docker compose version
git --version
```

## Início rápido

1. Clone o repositório e entre no diretório:

```bash
git clone git@github.com:VersusCodeX/arenacode.git
cd arenacode
```

2. Crie o arquivo de ambiente local a partir do exemplo:

```bash
cp .env.example .env
```

3. Escolha um dos dois modos abaixo.

### Modo A — ambiente completo em containers

Sobe a aplicação (imagem do `Dockerfile`, perfil `dev`), o worker de execução (estágio `worker`, perfis `dev,worker`), PostgreSQL 16, Redis 7 e RabbitMQ 3.

Com os scripts de start (recomendado):

```bash
./start.sh        # Linux/macOS
start.bat         # Windows
```

Os scripts verificam se o Docker está disponível, criam o `.env` a partir do `.env.example` quando ele não existe (nunca sobrescrevem), constroem a imagem do sandbox (`arenacode-sandbox-java21:1`), detectam o grupo do socket do Docker para o worker (`DOCKER_GID`, só no `start.sh`), sobem os serviços com `docker compose up -d --build --wait`, aguardam os health checks (padrão de 300 s, ajustável com a variável `WAIT_TIMEOUT`) e exibem as URLs. As migrations Flyway são aplicadas na inicialização da aplicação, que só fica saudável depois delas. Se algum serviço não ficar saudável, o script mostra o estado dos containers e as últimas linhas do log da aplicação e termina com erro.

Ou manualmente (no Linux, informe o grupo do socket do Docker para o worker):

```bash
docker build -t arenacode-sandbox-java21:1 sandbox/java21
DOCKER_GID=$(stat -c %g /var/run/docker.sock) docker compose up -d
docker compose ps
```

Aguarde os cinco serviços ficarem `healthy` e valide:

```bash
curl http://localhost:8080/api/v1/health
curl http://localhost:8080/actuator/health
```

| Serviço | Endereço local |
|---|---|
| Aplicação | <http://localhost:8080> |
| PostgreSQL | `localhost:5432` |
| Redis | `localhost:6379` |
| RabbitMQ (AMQP) | `localhost:5672` |
| RabbitMQ Management | <http://localhost:15672> |

As portas podem ser alteradas no `.env` (`APP_PORT`, `POSTGRES_PORT`, `REDIS_PORT`, `RABBITMQ_PORT`, `RABBITMQ_MANAGEMENT_PORT`). Valores vazios usam os padrões acima. Credenciais locais padrão do PostgreSQL e do RabbitMQ: `arenacode` / `local-dev-password`, sobrescrevíveis no `.env`.

O worker não publica porta: ele consome a fila de submissões no PostgreSQL, executa o código no sandbox pelo Docker do host e avisa a API pelo Redis ([sandbox.md](sandbox.md#worker-em-container)). O RabbitMQ ainda não é usado (Fase 2).

Depois de alterar o código, reconstrua as imagens da aplicação e do worker:

```bash
docker compose up -d --build app worker
docker compose logs -f app worker
```

### Modo A com hot reload e debug — `docker-compose.dev.yml`

Para desenvolver sem JDK local e sem reconstruir a imagem a cada mudança, use o override de desenvolvimento:

```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d
docker compose -f docker-compose.yml -f docker-compose.dev.yml logs -f app
```

- `src/` é montado no container. Um Gradle em modo contínuo recompila a cada alteração e o Spring Boot DevTools reinicia a aplicação em poucos segundos.
- Debug remoto (JDWP) em `localhost:5005` (porta alterável com `APP_DEBUG_PORT`). Na IDE, crie uma configuração "Remote JVM Debug" apontando para essa porta.
- O primeiro start é mais lento (o Gradle compila dentro do container). As dependências ficam em cache no volume `gradle_cache`.
- Alterações em `build.gradle.kts` exigem reiniciar o serviço: `docker compose -f docker-compose.yml -f docker-compose.dev.yml restart app`.
- O DevTools é `developmentOnly`: não entra no `bootJar` nem na imagem de produção.

Para voltar ao modo A normal (imagem de produção), rode `docker compose up -d --build app`.

### Modo B — aplicação no Gradle, dependências em containers

Se o modo A estiver rodando, pare antes o container da aplicação para liberar a porta 8080:

```bash
docker compose stop app
```

Inicie o PostgreSQL e o Redis (os testes de integração usam os dois):

```bash
docker compose up -d postgres redis
docker compose ps
```

4. Execute os testes:

```bash
./gradlew test
```

5. Inicie a aplicação:

```bash
./gradlew bootRun
```

6. Em outro terminal, valide os endpoints:

```bash
curl http://localhost:8080/api/v1/health
curl http://localhost:8080/actuator/health
```

Abra também o Swagger UI em <http://localhost:8080/swagger-ui.html>.

Para avaliar submissões, rode também o worker num terceiro terminal (precisa de Docker e da imagem do sandbox):

```bash
docker build -t arenacode-sandbox-java21:1 sandbox/java21
SPRING_PROFILES_ACTIVE=dev,worker ./gradlew bootRun
```

## Banco de problemas

Uma instância nova não tem problemas, e partidas precisam de pelo menos um publicado. Para carregar os problemas de [`problems/`](../../problems/README.md), cadastre uma conta, liste o e-mail dela em `APP_ADMIN_EMAILS`, reinicie a API e rode:

```bash
ADMIN_EMAIL=ana@exemplo.com ADMIN_PASSWORD='...' scripts/import-problems.sh http://localhost:8080
```

## Encerramento

Pare a aplicação iniciada com `bootRun` usando `Ctrl+C`. No modo A, a aplicação para junto com os demais containers.

Para parar containers e preservar os dados:

```bash
docker compose down
```

Para remover containers e volumes/dados locais:

```bash
docker compose down -v
```

Use `down -v` somente quando quiser reinicializar completamente o banco local.

## DBeaver

Com o PostgreSQL iniciado, crie uma conexão PostgreSQL usando os valores definidos no `.env` e no `docker-compose.yml`. Em uma configuração local comum:

- Host: `localhost`
- Porta: `5432`
- Database, usuário e senha: valores do `.env`

No DBeaver:

1. Abra **Database > New Database Connection > PostgreSQL**.
2. Informe os dados da configuração local.
3. Clique em **Test Connection**.
4. Expanda o database e os schemas para visualizar tabelas e a tabela de histórico do Flyway.

O DBeaver deve ser usado para inspeção e consulta. Não crie mudanças permanentes de schema manualmente: toda mudança deve ser uma migration Flyway versionada.

## Validar Flyway

O Flyway executa migrations pendentes durante a inicialização da aplicação.

1. Inicie o PostgreSQL:

```bash
docker compose up -d postgres
```

2. Execute:

```bash
./gradlew bootRun
```

3. Confirme no log que o Flyway concluiu sem erros.
4. Consulte `GET /actuator/health`.
5. Opcionalmente, no DBeaver, consulte a tabela `flyway_schema_history`.

Após `docker compose down -v`, o próximo `bootRun` cria novamente o banco local e reaplica as migrations.

## Qualidade e testes

Execute os checks usados pelo CI:

```bash
./gradlew spotlessCheck
./gradlew spotbugsMain
./gradlew test
./gradlew check
```

Caso o Spotless aponte formatação inválida, corrija automaticamente:

```bash
./gradlew spotlessApply
```

Os relatórios ficam em `build/reports/`.

## Troubleshooting

### Porta 5432 ocupada

Verifique qual processo ou container usa a porta:

```bash
ss -ltnp | grep 5432
docker ps
```

Pare o serviço concorrente ou ajuste sua configuração local.

### Docker sem permissão

Confirme que o Docker está em execução e que seu usuário pode acessar o socket. Em Linux:

```bash
sudo usermod -aG docker "$USER"
```

Saia da sessão e entre novamente após executar o comando. Evite usar `sudo` como solução permanente para Gradle ou Docker.

### Java errado

Confirme as versões:

```bash
java -version
./gradlew -version
```

O projeto requer JDK 21. Ajuste `JAVA_HOME` ou a SDK configurada na IDE.

### Flyway falhando

Leia a primeira mensagem de erro do Flyway. Confirme que o PostgreSQL está disponível, que `.env` corresponde à configuração local e que não houve alterações manuais no schema.

Para reinicializar dados locais descartáveis:

```bash
docker compose down -v
docker compose up -d postgres
./gradlew bootRun
```

### Banco indisponível

Verifique estado e logs:

```bash
docker compose ps
docker compose logs postgres
```

Confirme host, porta, database, usuário e senha antes de reiniciar a aplicação.

### Gradle Wrapper sem permissão

Em sistemas Unix:

```bash
chmod +x gradlew
./gradlew --version
```

No Windows, use `gradlew.bat`.
