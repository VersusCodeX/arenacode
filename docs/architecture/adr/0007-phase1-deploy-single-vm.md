# ADR 0007: Deploy da Fase 1 numa VM com Docker

- **Status:** Accepted
- **Data:** 2026-12-17
- **Relacionados:** [ADR 0004](0004-separate-frontend-repository.md), [ADR 0005](0005-untrusted-code-sandbox-boundary.md), [ADR 0006](0006-phase1-async-submission-execution.md), issues #2 (Fase 1), #43 (deploy)

## Contexto

A Fase 1 precisa de uma demo pública com HTTPS e WSS (#43). O orçamento é zero: o deploy precisa caber num plano gratuito.

O worker roda cada compilação e cada caso de teste num container descartável e, para isso, usa o Docker do host pelo socket (ADR 0005). Isso exclui as plataformas que só executam containers (Render, Railway, Fly.io e parecidas), porque elas não dão acesso a um daemon Docker.

A stack parada usa cerca de 1,2 GB de RAM (API e worker com cerca de 480 MB cada, mais PostgreSQL e Redis), e cada submissão sobe um container de sandbox com limite próprio. Uma máquina de 1 GB não comporta isso.

O frontend é uma aplicação Next.js num repositório separado (ADR 0004), `VersusCodeX/FrontEndArenacode`.

## Decisão

- **Backend:** uma VM ARM do plano Always Free da Oracle Cloud (Ampere A1, Ubuntu 24.04), com API, worker, PostgreSQL e Redis no Docker Compose (`docker-compose.prod.yml`).
- **HTTPS e WSS:** o Caddy fica na frente da API, emite e renova o certificado (Let's Encrypt) e repassa o WebSocket. Só as portas 80 e 443 ficam abertas para a internet, além do SSH.
- **Frontend:** plano Hobby da Vercel. O Next.js repassa `/api/*` à API pelo próprio servidor, então a API não precisa liberar CORS. O navegador só fala direto com a API no WebSocket, cuja origem é aceita por `APP_REALTIME_ALLOWED_ORIGINS`.
- **Build:** as imagens são construídas na própria VM a partir do repositório (`scripts/deploy.sh`), o que produz imagens arm64 sem registro de imagens nem mudança na CI.
- **Backup:** `pg_dump` diário por cron na VM, mantendo os 7 mais recentes (`scripts/backup-db.sh`).
- **RabbitMQ** fica fora da produção enquanto a aplicação não o usa (Fase 2, ADR 0006).

## Consequências positivas

- Custo zero, sem prazo para acabar.
- A produção usa o mesmo Docker Compose e as mesmas imagens do ambiente local; o que roda localmente roda na VM.
- O plano gratuito da Oracle tem RAM de sobra para a stack e os containers de sandbox.
- Nenhum segredo fica no repositório: o `.env.prod` existe só na VM, e o compose recusa subir sem ele.

## Consequências negativas

- **Capacidade:** a criação da VM ARM gratuita falha com frequência por falta de capacidade na região.
- **Instabilidade do plano:** a Oracle reduziu o limite gratuito em 2026 sem anúncio público e pode recuperar instâncias gratuitas ociosas. Migrar a conta para Pay As You Go evita a recuperação, mas abre a possibilidade de cobrança fora dos limites.
- **Ponto único de falha:** uma VM, sem réplica; o backup fica na mesma máquina até existir uma cópia externa.
- **Socket do Docker:** o worker com o socket equivale a acesso de root à VM (ADR 0005). Aceito na Fase 1 por ser uma VM dedicada ao projeto.
- **Build na VM:** cada atualização compila o projeto na própria VM, o que leva alguns minutos.
- **Vercel Hobby:** é restrito a uso não comercial.

## Alternativas consideradas

- **Plataformas só de containers (Render, Railway, Fly.io):** rejeitadas porque não dão acesso a um daemon Docker para o sandbox.
- **Google Cloud e2-micro (Always Free):** rejeitada por ter 1 GB de RAM, menos do que a stack parada usa, e por cobrar o IPv4 público.
- **Azure (conta gratuita):** rejeitada pelas VMs gratuitas de cerca de 1 GB e pela gratuidade de 12 meses.
- **AWS (créditos de conta nova):** mantida como plano B, caso a Oracle recuse o cadastro ou não tenha capacidade. Os créditos duram meses, não indefinidamente.
- **Imagens construídas na CI e publicadas num registro:** adiada. Exigiria build multiplataforma (arm64) na CI e credenciais de registro, sem ganho para uma única VM.

## Relação com requisitos do projeto

Atende ao deploy público com HTTPS e WSS da Fase 1 (#43, RNF04.7) com build em containers (RNF08.1), mantendo a fronteira do sandbox do ADR 0005.
