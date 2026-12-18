# Deploy da Fase 1

A demo pública roda numa VM ARM do plano Always Free da Oracle Cloud, com o frontend na Vercel. A decisão e as alternativas estão no [ADR 0007](../architecture/adr/0007-phase1-deploy-single-vm.md).

```
Navegador ──HTTPS──▶ Vercel (Next.js) ──HTTPS /api/*──▶ Caddy :443 ──▶ API :8080
    └──────────────────────────WSS /ws─────────────────────▶ Caddy :443 ──▶ API :8080
                                                                    worker ──▶ Docker do host (sandbox)
                                                         PostgreSQL e Redis só na rede interna
```

- **Na VM:** `docker-compose.prod.yml` sobe o Caddy, a API, o worker, o PostgreSQL e o Redis. Só o Caddy publica portas (80 e 443).
- **Na Vercel:** o Next.js repassa `/api/*` à API pelo servidor dele, então a API não precisa liberar CORS. Só o WebSocket vai direto do navegador para a API.
- **Segredos:** ficam no `.env.prod`, que existe só na VM. Sem ele completo, o compose recusa subir.

## Pré-requisitos

- **VM:** Oracle Cloud, shape `VM.Standard.A1.Flex` (ARM), Ubuntu 24.04, pelo menos 1 OCPU e 6 GB de RAM, com IPv4 público e acesso SSH por chave.
- **Portas na Oracle:** na *Security List* da subnet, regras de entrada TCP `80` e `443` a partir de `0.0.0.0/0`. A `22` já vem aberta.
- **Domínio:** um nome apontando para o IP da VM, como um subdomínio grátis do [DuckDNS](https://www.duckdns.org). O certificado HTTPS só é emitido depois que o DNS responde com o IP da VM.
- **Vercel:** uma conta com acesso ao repositório `VersusCodeX/FrontEndArenacode`.

## 1. Preparar a VM

Entre na VM (`ssh -i ~/.ssh/<chave> ubuntu@<IP>`) e rode:

```bash
sudo apt update && sudo apt upgrade -y

# Docker Engine e Compose (script oficial), e o usuário no grupo docker.
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker "$USER"

# O Ubuntu da Oracle traz um firewall (iptables) que só libera o SSH: libera 80 e 443.
sudo iptables -I INPUT -p tcp -m multiport --dports 80,443 -m conntrack --ctstate NEW -j ACCEPT
sudo netfilter-persistent save

# 2 GB de swap: folga para o build do Gradle numa VM pequena.
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

Saia (`exit`) e entre de novo, para o grupo `docker` valer. `docker run --rm hello-world` deve funcionar sem `sudo`.

## 2. Configurar

```bash
git clone https://github.com/VersusCodeX/arenacode.git
cd arenacode
cp .env.prod.example .env.prod
```

Preencha o `.env.prod`. Cada variável tem o comando que gera o valor:

| Variável | Valor |
|---|---|
| `ARENACODE_DOMAIN` | Domínio da API, sem `https://` (ex.: `arenacode.duckdns.org`) |
| `FRONTEND_ORIGIN` | URL do frontend, com `https://` e sem barra no fim. Até ter a da Vercel, use `https://<ARENACODE_DOMAIN>` |
| `JWT_SECRET` | `openssl rand -base64 48` |
| `POSTGRES_PASSWORD` | `openssl rand -hex 24` |
| `DOCKER_GID` | `stat -c %g /var/run/docker.sock` |
| `APP_ADMIN_EMAILS` | Vazio por enquanto (veja o passo 4) |

```bash
chmod 600 .env.prod
```

O `JWT_SECRET` e o `POSTGRES_PASSWORD` não podem mudar depois: trocar o primeiro invalida as sessões, e o segundo já fica gravado no volume do banco.

## 3. Subir

```bash
scripts/deploy.sh
```

O script confere o `.env.prod` e o grupo do socket do Docker, constrói a imagem do sandbox, a API e o worker, sobe tudo e espera os health checks. O primeiro build leva bem mais tempo que os seguintes (o Gradle baixa as dependências).

No fim, `https://<ARENACODE_DOMAIN>/api/v1/health` deve responder `"status":"UP"`. A primeira requisição pode demorar alguns segundos enquanto o Caddy obtém o certificado.

## 4. Conta admin e problemas

Do seu computador, crie a conta que vai administrar os problemas (senha com pelo menos 12 caracteres):

```bash
curl -s -X POST https://<ARENACODE_DOMAIN>/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"voce@exemplo.com","password":"<senha-forte>","displayName":"Admin"}'
```

Na VM, coloque o e-mail em `APP_ADMIN_EMAILS` no `.env.prod` e rode `scripts/deploy.sh` de novo: a API concede ADMIN ao subir.

Do seu computador, importe o banco de problemas (precisa de `curl` e `jq`):

```bash
ADMIN_EMAIL=voce@exemplo.com ADMIN_PASSWORD='<senha-forte>' \
  scripts/import-problems.sh https://<ARENACODE_DOMAIN>
```

## 5. Frontend na Vercel

1. Na Vercel, **Add New → Project** e importe `VersusCodeX/FrontEndArenacode`. O framework é detectado como Next.js.
2. Em **Environment Variables**, defina:
   - `BACKEND_URL=https://<ARENACODE_DOMAIN>`: para onde o Next.js repassa `/api/*`;
   - `NEXT_PUBLIC_WS_URL=wss://<ARENACODE_DOMAIN>/ws`: o WebSocket da partida, que o navegador acessa direto, porque o proxy `/api/*` não repassa WebSocket.
3. **Deploy**. Anote a URL de produção (ex.: `https://arenacode.vercel.app`). As duas variáveis são lidas no build: se mudar alguma depois, faça um novo deploy.
4. Na VM, coloque essa URL em `FRONTEND_ORIGIN` no `.env.prod` e rode `scripts/deploy.sh`, para o WebSocket aceitar a origem do frontend.

O plano Hobby da Vercel é restrito a uso não comercial.

## 6. Backup

Agende o backup diário no `crontab -e` da VM:

```
30 3 * * * $HOME/arenacode/scripts/backup-db.sh >> $HOME/backups/arenacode.log 2>&1
```

O script grava `~/backups/arenacode/arenacode-<data>.dump` e mantém os 7 mais recentes (ajustáveis por `BACKUP_DIR` e `BACKUP_KEEP`). Os backups ficam na própria VM: para sobreviver à perda dela, copie-os de tempos em tempos para fora (por exemplo, `scp` para o seu computador).

Para restaurar um backup (apaga e recria os dados atuais):

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T postgres \
  pg_restore -U arenacode -d arenacode --clean --if-exists < ~/backups/arenacode/<arquivo>.dump
```

## Atualizar

```bash
cd ~/arenacode && git pull && scripts/deploy.sh
```

Num dia novo, o `deploy.sh` também reinstala as correções de segurança do Alpine nas imagens (`SECURITY_REFRESH`, #69). Para pegar só essas correções, sem código novo, basta rodar o `scripts/deploy.sh`.

As migrations Flyway rodam quando a API sobe. Faça um backup antes de atualizar quando a versão nova trouxer migrations.

## Operação

```bash
alias prod='docker compose -f ~/arenacode/docker-compose.prod.yml --env-file ~/arenacode/.env.prod'
prod ps                    # estado e saúde dos serviços
prod logs -f app worker    # logs da API e do worker
prod restart worker        # reinicia um serviço
docker stats --no-stream   # memória e CPU de cada container
```

## Problemas comuns

| Sintoma | Causa provável |
|---|---|
| O Caddy não obtém o certificado (erro de ACME no `prod logs caddy`) | O DNS ainda não aponta para o IP da VM, ou as portas 80/443 estão fechadas na Security List da Oracle ou no iptables da VM |
| Toda submissão termina em `SYSTEM_ERROR` | O worker não alcança o Docker: confira o `DOCKER_GID` (o `deploy.sh` recusa subir com o valor errado) e `prod logs worker` |
| A sala mostra "reconectando…" e não fica "ao vivo" | `NEXT_PUBLIC_WS_URL` ausente ou errado na Vercel (sem novo deploy depois de mudar), ou a URL da Vercel fora do `FRONTEND_ORIGIN` (o handshake responde `403`) |
| A API reinicia sozinha | Falta de memória: veja `docker stats` e o swap (`free -h`) |
| A Oracle desligou ou recuperou a VM | Instâncias gratuitas ociosas podem ser recuperadas; migrar a conta para Pay As You Go evita isso (ADR 0007) |

## Segurança

- Só as portas 22, 80 e 443 ficam abertas. O PostgreSQL e o Redis não são publicados.
- O SSH da imagem da Oracle aceita só chave, não senha.
- O worker usa o socket do Docker, o que equivale a acesso de root à VM. Isso é aceito na Fase 1 porque a VM é dedicada ao projeto ([sandbox](sandbox.md), ADR 0005).
- O `.env.prod` tem os segredos da produção: permissão `600`, nunca no repositório.
