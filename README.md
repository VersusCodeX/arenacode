# ArenaCode Backend

[![Backend CI](https://github.com/VersusCodeX/arenacode/actions/workflows/backend-ci.yml/badge.svg)](https://github.com/VersusCodeX/arenacode/actions/workflows/backend-ci.yml)

Backend Java do ArenaCode, uma plataforma competitiva de programação. Este repositório contém somente o backend; o frontend React/TypeScript será mantido em repositório separado.

## Estado atual

O épico **Fundação** está concluído: estrutura do backend, PostgreSQL/Flyway, validação de schema via JPA, health checks, OpenAPI, ferramentas de qualidade e CI estão documentados e configurados.

Autenticação, problemas, partidas, matchmaking, ranking, submissões, julgamento de código, worker/sandbox e frontend pertencem aos **próximos épicos**. Este README não promete essas funcionalidades como disponíveis agora.

## Tecnologias

- Java 21
- Spring Boot 4.1.1
- Gradle com Kotlin DSL e Gradle Wrapper
- PostgreSQL
- Flyway
- JPA/Hibernate com `ddl-auto=validate`
- OpenAPI 3.0 com Springdoc
- Spotless e SpotBugs
- GitHub Actions

## Como rodar

Pré-requisitos: JDK 21, Docker Engine, Docker Compose e Git. IntelliJ IDEA ou VS Code são recomendados; DBeaver e Bruno/Postman são opcionais.

Ambiente completo com um comando (aplicação, PostgreSQL, Redis e RabbitMQ):

```bash
git clone git@github.com:VersusCodeX/arenacode.git
cd arenacode
./start.sh        # Windows: start.bat
```

O script cria o `.env` a partir do `.env.example` (se ainda não existir), sobe os serviços, aguarda os health checks e exibe as URLs de acesso. Equivalente manual:

```bash
cp .env.example .env
docker compose up -d --wait
docker compose ps
```

Para desenvolver com hot reload e debug remoto na porta 5005, sem JDK local:

```bash
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d
```

Para desenvolver com a aplicação fora do Docker, suba só o banco e use o Gradle:

```bash
docker compose up -d postgres
./gradlew test
./gradlew bootRun
```

Com a aplicação em execução:

- Health técnico: <http://localhost:8080/api/v1/health>
- Actuator: <http://localhost:8080/actuator/health>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- RabbitMQ Management: <http://localhost:15672> (credenciais do `.env`; padrão local `arenacode` / `local-dev-password`)

Para encerrar:

```bash
docker compose down
# ou, para remover também os dados locais
docker compose down -v
```

Leia o guia completo em [Desenvolvimento local](docs/operations/local-development.md).

## Qualidade

```bash
./gradlew spotlessApply
./gradlew spotlessCheck
./gradlew spotbugsMain
./gradlew test
./gradlew check
./gradlew bootJar
```

Os relatórios são gerados em `build/reports/`. Veja [Qualidade de código](docs/operations/code-quality.md).

## CI

Todo push para `main` e todo pull request direcionado a `main` executa o workflow **Backend CI**. Todo pull request deve passar os checks de formatação, testes, análise estática e geração do JAR antes de ser integrado.

Veja [CI/CD](docs/operations/ci.md).

## Documentação

- [Banco de dados local com PostgreSQL](docs/operations/local-database.md)
- [Banco de problemas](problems/README.md)
- [Deploy da Fase 1](docs/operations/deploy.md)
