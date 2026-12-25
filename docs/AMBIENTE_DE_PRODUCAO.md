# FitManager | Definição do Ambiente de Produção (`DEP-01`)

Documento de referência operacional para o ambiente de produção do FitManager, alinhado à política *fail-closed* de [application.yml](../backend/src/main/resources/application.yml), [.env.example](../.env.example), [backend/Dockerfile](../backend/Dockerfile), [frontend/Dockerfile](../frontend/Dockerfile) e ao plano de DR em [docs/BACKUPS_E_RESTAURACAO.md](./BACKUPS_E_RESTAURACAO.md).

> [!IMPORTANT]
> Este documento **não** armazena segredos, senhas, hosts privados nem chaves reais. Itens ainda pendentes de provisionamento nos tickets seguintes (`DEP-02` a `DEP-06`) estão marcados explicitamente como *A definir*.

---

## 1. Arquitetura e topologia escolhida

- **Frontend (SPA React 19 + Vite):** **Vercel (plano Free)** com CDN e HTTPS nativo (configurado em [frontend/vercel.json](../frontend/vercel.json)), servindo o bundle gerado por `npm run build` (`dist/`) com fallback SPA (`/(.*) -> /index.html`). Alternativamente, o container [frontend/Dockerfile](../frontend/Dockerfile) (`nginx:1.31.6-alpine` não-root) pode ser usado caso o provedor opere em Docker.
- **Backend (API REST Java 21 + Spring Boot 3.5.7):** **Render (plano Free)** com Docker (Blueprint em [render.yaml](../render.yaml)), executando [backend/Dockerfile](../backend/Dockerfile) (`eclipse-temurin:21-jre-alpine`, usuário não-root `fitmanager`, `SERVER_PORT=10000` no Render / `8080` padrão), HTTPS terminado na borda do provedor e healthcheck em `GET /actuator/health`.
- **Banco de dados:** **Aiven for PostgreSQL — plano Free** (PostgreSQL 16 compatível com migrations Flyway `V1`–`V21` e `ddl-auto: validate`).
- **E-mail transacional (ativo no go-live):** provedor SMTP transacional gerenciado (ex.: Resend, Brevo, Postmark ou Amazon SES) com `MAIL_ENABLED=true`, STARTTLS obrigatório (`TLSv1.2`/`TLSv1.3`) e verificação de identidade do servidor.

```mermaid
flowchart LR
    U["Usuário (Navegador / Mobile)"] -->|HTTPS| FE["Frontend SPA (CDN / Static)"]
    U -->|HTTPS + Bearer JWT| API["Backend API (PaaS Docker)"]
    API -->|JDBC + TLS| DB["Aiven PostgreSQL (Free)"]
    API -->|SMTP + STARTTLS 587| MAIL["SMTP Transacional Gerenciado"]
```

### Decisões ainda em aberto (tickets seguintes)

| Item | Ticket responsável | Status |
| :--- | :--- | :--- |
| Provedor PaaS final (backend) e CDN (frontend) + região | `DEP-02` | Render Free (Docker) + Vercel Free (Vite) — região *A definir no painel* |
| Região, versão exata PostgreSQL, CA do Aiven e dimensionamento do pool Hikari | `DEP-03` | Definido em [POSTGRESQL_PRODUCAO.md](./POSTGRESQL_PRODUCAO.md) (`PostgreSQL 16`, `sslmode=verify-full`, pool `5`; região final *A definir no console*) |
| Provedor SMTP final, domínio remetente, SPF/DKIM/DMARC e domínio público HTTPS | `DEP-04` | Fase 1: `*.vercel.app` + `*.onrender.com` (HTTPS nativo); Fase 2 (domínio próprio + DNS SMTP) em [DOMINIO_E_HTTPS.md](./DOMINIO_E_HTTPS.md) |
| RPO, RTO, retenção de backups e destino externo de `pg_dump` | `DEP-03` / `SEG-09` | RPO ≤ `24h`, RTO `1h`–`4h`, `7` diários + `4` semanais, teste mensal ([BACKUPS_E_RESTAURACAO.md](./BACKUPS_E_RESTAURACAO.md)); bucket externo *A definir* |
| Destino centralizado de logs JSON e alertas de disponibilidade/latência | `DEP-05` | Logs nativos Render/Vercel + monitor gratuito UptimeRobot/Better Stack em `/actuator/health` ([MONITORAMENTO_E_LOGS.md](./MONITORAMENTO_E_LOGS.md)) |

---

## 2. Separação de ambientes

| Aspecto | Desenvolvimento local (`dev`) | Produção |
| :--- | :--- | :--- |
| Perfil Spring (`SPRING_PROFILES_ACTIVE`) | `dev` | **Vazio** (nunca `dev` em produção) |
| Importação `.env` (`FITMANAGER_DOTENV_IMPORT`) | `optional:file:.env[.properties],optional:file:../.env[.properties]` | Variáveis injetadas no painel/secret manager da PaaS (sem `.env` no repositório/imagem; opcionalmente definir `FITMANAGER_DOTENV_IMPORT=` vazio) |
| Swagger / OpenAPI (`OPENAPI_ENABLED`) | `true` (via `application-dev.yml`) | `false` (*fail-closed* padrão) |
| Formato de logs (`LOG_FORMAT`) | `console` | JSON estruturado padrão (`FitManagerStructuredLogFormatter`) com mascaramento `SEG-06` |
| CORS (`CORS_ALLOWED_ORIGINS`) | `http://localhost:5173` | Origem HTTPS exata do frontend (sem `*`) |
| Healthcheck (`/actuator/health`) | `show-details: never` | `show-details: never` (e `management.health.mail.enabled` acompanha `MAIL_ENABLED`) |
| E-mail (`MAIL_ENABLED`) | `false` | `true` (SMTP gerenciado validado no go-live) |
| Banco | Docker Compose `postgres:16-alpine` (`5435`) | Aiven PostgreSQL (plano Free) com TLS obrigatório |

---

## 3. Matriz de variáveis de ambiente

### 3.1 Frontend (build-time no Vite)

| Variável | Obrigatória | Valor em produção | Observação |
| :--- | :--- | :--- | :--- |
| `VITE_API_BASE_URL` | Sim (operacional) | `https://<api-domain>` | Embutida no build (`dist/`); sem segredos. `src/config/env.ts` remove barras finais automaticamente, aceita `http:`/`https:` e **não é *fail-closed*** (se ausente, cai para `http://localhost:8080`, assim como o `ARG` de `frontend/Dockerfile`) — obrigatória explicitamente no pipeline de build de produção. |

### 3.2 Backend (runtime na PaaS)

| Variável | Obrigatória | Padrão em `application.yml` | Política / valor em produção |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | Não | vazio | Manter **vazio** (desativa `application-dev.yml`). |
| `FITMANAGER_DOTENV_IMPORT` | Não | `optional:file:.env[.properties],optional:file:../.env[.properties]` | Em produção não há `.env`; pode ser deixada vazia (`FITMANAGER_DOTENV_IMPORT=`). |
| `SERVER_PORT` | Não | `8080` | Respeitar a porta exigida pela PaaS (ex.: `$PORT` mapeado para `SERVER_PORT`). |
| `DB_URL` | **Sim** | — | `jdbc:postgresql://<host>:<port>/<db>?sslmode=verify-full&sslrootcert=<ca-path>` (ou `sslmode=require` apenas se o provedor não suportar montagem de CA — preferir `verify-full` no Aiven). |
| `DB_USERNAME` | **Sim** | — | Usuário dedicado da aplicação no Aiven (sem uso desnecessário de credencial pessoal). |
| `DB_PASSWORD` | **Sim** (segredo) | — | Gerenciada no secret store da PaaS. |
| `JWT_SECRET` | **Sim** (segredo) | — | Mínimo **32 bytes** UTF-8 aleatórios (ex.: `openssl rand -base64 48`). |
| `JWT_EXPIRATION` | Não | `1h` | Manter `1h` ou ajustar conforme política de sessão (`AUT-03`/`AUT-11`). |
| `JWT_ISSUER` | Não | `fitmanager-api` | Identificador estável da API. |
| `AUTH_BCRYPT_STRENGTH` | Não | `10` | Faixa `10..31` (*fail-closed*). |
| `ACTIVATION_TOKEN_TTL` | Não | `48h` | Expiração dos convites de ativação (`AUT-02`). |
| `PASSWORD_RESET_TOKEN_TTL` | Não | `1h` | Expiração dos tokens de recuperação (`AUT-10`). |
| `CORS_ALLOWED_ORIGINS` | Sim (operacional) | vazio | Opcional no startup (padrão vazio bloqueia cross-origin, *fail-closed*). Em produção, definir a origem HTTPS exata do frontend (`https://<app-domain>`), múltiplas separadas por vírgula. |
| `OPENAPI_ENABLED` | Não | `false` | Manter **`false`** em produção. |
| `LOG_FORMAT` | Não | `com.fitmanager.common.logging.FitManagerStructuredLogFormatter` | Manter padrão (FQCN completo; JSON estruturado sem PII). |
| `MULTIPART_ENABLED` | Não | `false` | Manter **`false`** (nenhum endpoint exige upload). |
| `MULTIPART_MAX_FILE_SIZE` / `MULTIPART_MAX_REQUEST_SIZE` | Não | `1MB` / `1MB` | Mantidos restritos caso multipart venha a ser habilitado. |
| `HTTP_MAX_REQUEST_BODY_BYTES` | Não | `1048576` (`1 MiB`) | Limite enforced por `RequestSizeLimitFilter` (`413 ProblemDetail`). |
| `MAIL_ENABLED` | Sim (operacional) | `false` | Padrão *fail-closed* é `false`; definir **`true`** no go-live (decisão de `DEP-01`). |
| `MAIL_HOST` | Condicional (`MAIL_ENABLED=true`) | vazio | Host SMTP do provedor transacional escolhido. |
| `MAIL_PORT` | Não | `587` | `587` com STARTTLS obrigatório. |
| `MAIL_USERNAME` | Condicional (`MAIL_ENABLED=true` e `MAIL_SMTP_AUTH=true`) | vazio | Credencial SMTP (usuário/API key conforme provedor). |
| `MAIL_PASSWORD` | Condicional (`MAIL_ENABLED=true` e `MAIL_SMTP_AUTH=true`) | vazio | Senha/token SMTP no secret store da PaaS. |
| `MAIL_FROM_ADDRESS` | Condicional (`MAIL_ENABLED=true`) | vazio | Endereço remetente válido no domínio autenticado (SPF/DKIM/DMARC). |
| `MAIL_FROM_NAME` | Não | `FitManager` | Nome de exibição sem caracteres de controle. |
| `MAIL_SMTP_AUTH` | Não | `true` | Manter `true`. |
| `MAIL_SMTP_STARTTLS_ENABLE` | Não | `true` | Manter `true`. |
| `MAIL_SMTP_STARTTLS_REQUIRED` | Não | `true` | Manter `true` (*fail-closed*). |
| `MAIL_SMTP_SSL_CHECK_SERVER_IDENTITY` | Não | `true` | Manter `true` (*fail-closed*). |
| `MAIL_SMTP_SSL_PROTOCOLS` | Não | `TLSv1.2 TLSv1.3` | Manter apenas TLS 1.2/1.3. |
| `MAIL_SMTP_CONNECTION_TIMEOUT_MS` / `MAIL_SMTP_TIMEOUT_MS` / `MAIL_SMTP_WRITE_TIMEOUT_MS` | Não | `5000` / `5000` / `5000` | Timeouts SMTP em milissegundos. |
| `APP_PUBLIC_URL` | Sim (operacional) | vazio | Opcional no startup (se vazia, `NotificationEmailTemplate` apenas omite o link). Definir `https://<app-domain>` para incluir links nos e-mails `NOT-03`. |
| `MAIL_BATCH_SIZE` / `MAIL_MAX_ATTEMPTS` / `MAIL_INITIAL_BACKOFF` / `MAIL_MAX_BACKOFF` / `MAIL_POLL_INTERVAL_MS` / `MAIL_PROCESSING_TIMEOUT` | Não | `20` / `5` / `1m` / `1h` / `30000` / `5m` | Defaults seguros da outbox persistida (`NOT-03`). |
| `REMINDERS_ENABLED` | Não | `false` | Ativar (`true`) após validar entrega SMTP no staging/go-live ou já no go-live junto com `MAIL_ENABLED=true`. |
| `REMINDERS_BATCH_SIZE` / `REMINDERS_POLL_INTERVAL_MS` | Não | `20` / `60000` | Defaults do agendador de lembretes (`NOT-04`). |

---

## 4. Cuidados específicos do Aiven PostgreSQL (plano Free)

Por utilizar o **plano Free do Aiven** na fase inicial, os seguintes limites operacionais devem ser tratados em `DEP-03`:

1. **TLS e CA obrigatórios:** baixar o certificado CA do serviço Aiven e configurar `sslmode=verify-full` com `sslrootcert` na `DB_URL` (montado como arquivo seguro/secret na PaaS). Nunca desativar TLS (`sslmode=disable`) em produção.
2. **Orçamento de conexões:** planos gratuitos possuem limite reduzido de conexões simultâneas. Em `DEP-03`, confirmar o `max_connections` real exibido no console do Aiven e ajustar `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` (ex.: `5` para uma única instância backend) com folga para migrations Flyway e `pg_dump`.
3. **Sem alta disponibilidade nem réplica:** uma única instância significa indisponibilidade temporária durante manutenções ou reinícios. Serviços no plano Free também podem exigir atenção quanto a inatividade/energia — verificar a política vigente no console do Aiven antes do go-live.
4. **Backup e DR complementares (`SEG-09`):** manter rotina periódica externa de `pg_dump` (formato custom `-Fc`) com verificação de hash SHA-256 e teste de restauração documentado em [docs/BACKUPS_E_RESTAURACAO.md](./BACKUPS_E_RESTAURACAO.md), já que retenção e garantias de plano gratuito são limitadas.
5. **Escopo de migrations:** Flyway executa automaticamente no startup (`validate-on-migrate: true`, `baseline-on-migrate: false`). Validar contra um banco limpo antes do primeiro deploy (`DEP-03`/`DEP-06`).
6. **Gatilho de upgrade:** migrar para plano pago ao atingir ~70% do armazenamento, saturação recorrente de conexões, aumento de latência ou necessidade de HA/PITR garantido.

---

## 5. Checklist de SMTP no go-live (`MAIL_ENABLED=true`)

Como o envio de e-mail transacional será ativado já no go-live:

- [ ] Conta criada no provedor SMTP gerenciado e domínio remetente verificado (`SPF`, `DKIM` e `DMARC`).
- [ ] `MAIL_ENABLED=true`, `MAIL_HOST`, `MAIL_PORT=587`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM_ADDRESS` e `APP_PUBLIC_URL` (HTTPS) configurados no secret store da PaaS.
- [ ] `management.health.mail.enabled` acompanha `MAIL_ENABLED=true` em [application.yml](../backend/src/main/resources/application.yml) — validar que `/actuator/health` retorna `{"status":"UP"}` após o deploy. **Risco operacional:** com o indicador ativo, falhas ou throttling no SMTP fazem `/actuator/health` responder `503`/`DOWN`; em `DEP-05`/`DEP-06`, monitorar esse comportamento (e, se necessário, desabilitar o probe de mail ou separar liveness/readiness).
- [ ] Teste real de liberação de ficha (`NOT-01`/`NOT-03`) e lembrete (`NOT-04`, se `REMINDERS_ENABLED=true`) confirmando transição `PENDING -> SENT` em `notification_email_outbox` sem expor PII nos logs (`SEG-06`).

---

## 6. Postura de segurança no deploy

- **Zero segredos no Git ou em imagens Docker** (auditado por `NoSecretsInRepositoryTest` e job `secrets` no CI — `SEG-04`).
- **Containers não-root** (`fitmanager` no backend, `nginx` no frontend).
- **Erros HTTP sanitizados** (`ProblemDetail` RFC 9457 sem `stacktrace`, `exception` ou `binding-errors` em `application.yml`).
- **Rotação imediata** de `JWT_SECRET` (invalida sessões), `DB_PASSWORD` e `MAIL_PASSWORD` em caso de suspeita de exposição (`SEG-09`).
- **Privacidade e LGPD:** alinhar `docs/PRIVACIDADE_E_DADOS.md` (`SEG-07`) e `docs/RETENCAO_CORRECAO_EXCLUSAO.md` (`SEG-08`) antes de receber dados reais de alunos.
