@echo off
rem Sobe o ambiente local completo do ArenaCode (Windows).
rem Uso: start.bat
setlocal EnableExtensions

cd /d "%~dp0"

if not defined WAIT_TIMEOUT set "WAIT_TIMEOUT=300"

where docker >nul 2>&1
if errorlevel 1 (
  echo ERRO: Docker nao encontrado. Instale o Docker Desktop.
  exit /b 1
)
docker compose version >nul 2>&1
if errorlevel 1 (
  echo ERRO: Docker Compose ^(docker compose^) nao encontrado.
  exit /b 1
)
docker info >nul 2>&1
if errorlevel 1 (
  echo ERRO: Docker nao esta em execucao. Inicie o Docker Desktop.
  exit /b 1
)

if not exist .env (
  copy /y .env.example .env >nul
  echo Arquivo .env criado a partir do .env.example.
)

echo Subindo app, PostgreSQL, Redis e RabbitMQ (aguardando ate %WAIT_TIMEOUT%s pelos health checks)...
docker compose up -d --build --wait --wait-timeout %WAIT_TIMEOUT%
if errorlevel 1 (
  echo.
  docker compose ps
  echo.
  echo Ultimas linhas do log da aplicacao:
  docker compose logs --tail 40 app
  echo ERRO: Algum servico nao ficou saudavel. Veja docs\operations\local-development.md ^(Troubleshooting^).
  exit /b 1
)

rem Le portas do .env sem executar o arquivo; vazio usa o padrao.
set "APP_PORT="
set "RABBITMQ_MANAGEMENT_PORT="
set "POSTGRES_PORT="
set "REDIS_PORT="
for /f "usebackq tokens=1,* delims==" %%A in (`findstr /b /c:"APP_PORT=" /c:"RABBITMQ_MANAGEMENT_PORT=" /c:"POSTGRES_PORT=" /c:"REDIS_PORT=" .env`) do set "%%A=%%B"
if not defined APP_PORT set "APP_PORT=8080"
if not defined RABBITMQ_MANAGEMENT_PORT set "RABBITMQ_MANAGEMENT_PORT=15672"
if not defined POSTGRES_PORT set "POSTGRES_PORT=5432"
if not defined REDIS_PORT set "REDIS_PORT=6379"

echo.
echo ArenaCode pronto. Migrations Flyway aplicadas na inicializacao da aplicacao.
echo.
echo   Health tecnico ...... http://localhost:%APP_PORT%/api/v1/health
echo   Actuator ............ http://localhost:%APP_PORT%/actuator/health
echo   Swagger UI .......... http://localhost:%APP_PORT%/swagger-ui.html
echo   RabbitMQ Management . http://localhost:%RABBITMQ_MANAGEMENT_PORT%
echo   PostgreSQL .......... localhost:%POSTGRES_PORT%
echo   Redis ............... localhost:%REDIS_PORT%
echo.
echo Logs:    docker compose logs -f app
echo Parar:   docker compose down

endlocal
