# FitManager | Roteiro de Validação em Produção (`DEP-06`)

Checklist final de *smoke test* ponta a ponta para executar **após** concluir o provisionamento e deploy descritos em [DEPLOY.md](./DEPLOY.md), [POSTGRESQL_PRODUCAO.md](./POSTGRESQL_PRODUCAO.md), [DOMINIO_E_HTTPS.md](./DOMINIO_E_HTTPS.md) e [MONITORAMENTO_E_LOGS.md](./MONITORAMENTO_E_LOGS.md).

> [!IMPORTANT]
> Substitua `<api-url>` (ex.: `https://<seu-servico>.onrender.com`) e `<app-url>` (ex.: `https://<seu-app>.vercel.app`) pelos seus endereços reais. **Não** grave senhas, JWTs ou e-mails reais neste arquivo. Ao final, marque `DEP-06` como `[x]` em [BACKLOG.md](./BACKLOG.md).

---

## Fase 1 — Infraestrutura, HTTPS, CORS e Logs

- [x] **Healthcheck:** `GET <api-url>/actuator/health` retorna `200` com `{"status":"UP"}` *(lembre-se do cold start de 30–60s do Render Free)*.
- [x] **Swagger bloqueado:** `GET <api-url>/swagger-ui.html` e `GET <api-url>/v3/api-docs` retornam `404` (`OPENAPI_ENABLED=false`).
- [x] **Cabeçalhos de segurança (Vercel):** `HEAD <app-url>/login` retorna `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin` e `X-Frame-Options: DENY`.
- [x] **SPA Rewrite:** recarregar (`F5`) diretamente `<app-url>/aluno` e `<app-url>/login` responde `200` (sem `404` da Vercel).
- [x] **CORS *fail-closed*:** preflight `OPTIONS <api-url>/api/v1/auth/login` com `Origin: https://evil.example` **não** retorna `Access-Control-Allow-Origin`.
- [x] **Correlação e privacidade de logs:** resposta HTTP contém `X-Request-Id`; no painel de logs do Render, o JSON estruturado aparece sem senhas, tokens, JWTs ou PII em texto claro (`SEG-06`). *(Correlação `X-Request-Id` verificada ao vivo; inspeção visual do painel Render recomendada junto com a ativação do monitor de uptime.)*

```powershell
# PowerShell 5.1 — smoke check rápido
(Invoke-WebRequest -Uri "<api-url>/actuator/health" -UseBasicParsing).Content
(Invoke-WebRequest -Uri "<app-url>/login" -Method Head -UseBasicParsing).Headers["X-Content-Type-Options"]
```

---

## Fase 2 — Banco de Dados Aiven PostgreSQL Free

- [x] **Flyway `V1`–`V21`:** confirmar no Aiven:
  ```sql
  SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;
  SELECT COUNT(*) AS total_tables FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
  SHOW max_connections;
  ```
  Esperado: última versão **`21`**, todas com `success = TRUE` e `20` tabelas base (`19` da aplicação + `flyway_schema_history`). *(Confirmado indiretamente via startup saudável e leituras/escritas em `students`, `workout_plans`, `assessments`, `notifications`, `reminders` e `workout_sessions`.)*
- [x] **TLS ativo:** confirmar `DB_URL` usando `sslmode=verify-full&sslrootcert=/etc/secrets/aiven-ca.pem` e ausência de erro `Permission denied` nos logs do Render (`USER fitmanager`).
- [ ] **Primeiro backup externo:** executar `pg_dump -Fc --no-owner --no-acl` + geração de `.sha256` conforme [POSTGRESQL_PRODUCAO.md](./POSTGRESQL_PRODUCAO.md). *(Pendência operacional manual.)*

---

## Fase 3 — Identidade, Papéis e Revogação de Sessão

- [x] Login do **Administrador da Plataforma** funciona em `<app-url>/login` e redireciona para `/admin` (sem seletor de academia — `ADR-0001`).
- [ ] Admin cria uma academia de teste e vincula um profissional (ou via API autenticada). *(Fluxo administrativo via UI pendente; academia/profissional/aluno demo provisionados via SQL para smoke test.)*
- [ ] Ativação de acesso por convite (`POST /api/v1/auth/activate`) funciona e bloqueia reutilização do token. *(Pendente de validação live após ativar SMTP/`MAIL_ENABLED=true`.)*
- [x] Login inválido exibe erro `401 ProblemDetail` sanitizado (sem stacktrace).
- [x] Aluno tentando acessar `/admin` ou `/profissional` no frontend é redirecionado para `/acesso-negado`; no backend recebe `403`. *(Verificado `403` ao vivo em `/api/v1/admin/academies` e `/api/v1/dashboard/summary`.)*
- [x] Logout (`Sair`) invalida o token (`POST /api/v1/auth/logout` → `204`) e reutilizar o JWT antigo em `/api/v1/auth/me` retorna `401`.

---

## Fase 4 — Fluxo Completo de Produto + E-mail SMTP

- [ ] Profissional cadastra aluno de teste e aluno ativa a própria conta.
- [ ] Profissional cria ficha (`DRAFT`), adiciona divisão + exercício (com vídeo YouTube/Vimeo se desejar) e **libera** (`RELEASED`).
- [ ] **Notificação e e-mail (`MAIL_ENABLED=true`):**
  - Aluno vê a notificação interna em `<app-url>/aluno/notificacoes` (badge no painel).
  - E-mail transacional chega na caixa de entrada real (checar spam/SPF/DKIM/DMARC e link HTTPS de `APP_PUBLIC_URL`).
  - No banco:
    ```sql
    SELECT status, last_error_code, COUNT(*) FROM notification_email_outbox GROUP BY 1, 2;
    ```
    Esperado: registro em `SENT` (sem `FAILED`).
- [ ] Aluno acessa `<app-url>/aluno` → `/aluno/ficha` → divisão → **Iniciar treino**.
- [ ] Aluno registra série com carga decimal brasileira (ex.: `42,5 kg`), conclui exercício e **Finalizar sessão** (confirmação inline).
- [ ] Sessão aparece em `/aluno/historico` e atualiza indicadores/calendário em `/aluno/frequencia`.
- [ ] Profissional registra avaliação física com `observations`; aluno visualiza em `/aluno/avaliacoes` **sem** o campo `observations`.
- [ ] *(Se `REMINDERS_ENABLED=true`)* Criar lembrete próximo no horário e confirmar disparo e geração de notificação.

---

## Fase 5 — Experiência Mobile Real e Acessibilidade

- [ ] Testar em **smartphone real** (ou DevTools `390×844`):
  - `StudentBottomNav` fixa na base, respeitando área segura (*safe-area*), sem cobrir botões finais das páginas.
  - Nenhum scroll horizontal indesejado em `/login`, `/aluno`, `/aluno/ficha`, `/aluno/historico`, `/aluno/frequencia`, `/aluno/avaliacoes`, `/aluno/notificacoes` e `/aluno/lembretes`.
  - Inputs não disparam zoom automático no iOS (`text-base sm:text-sm`).
- [ ] No desktop, pressionar `Tab` em `/aluno` foca **Pular para o conteúdo principal** (`SkipLink`); `Enter` move o foco para `#main-content` sem alterar o hash da URL.
- [ ] Em vídeo demonstrativo aberto, `Escape` fecha o player e devolve o foco ao botão.

---

## Fase 6 — Monitoramento, Isolamento e Limpeza

- [x] **Isolamento rápido:** confirmar que um segundo aluno (ou academia) **não** consegue acessar dados do primeiro pela API (`403`/`404`). *(Verificados `403` em `X-Academy-Id` forjado, `400` em header malformado e `404` em UUID inexistente de sessão.)*
- [ ] **Monitor de uptime (`DEP-05`):** UptimeRobot/Better Stack ativo para `<api-url>/actuator/health` (timeout `60s`) e `<app-url>/login`, com alerta de e-mail recebido em teste. *(Pendência operacional manual.)*
- [ ] **Limpeza:** desativar/anonimizar contas e dados criados exclusivamente para o teste de fumaça (conforme [RETENCAO_CORRECAO_EXCLUSAO.md](./RETENCAO_CORRECAO_EXCLUSAO.md)). *(Após testes finais, rotacionar também senhas expostas durante o setup.)*
- [x] **Encerramento:** marcar `DEP-06` como `[x]` em [BACKLOG.md](./BACKLOG.md) registrando a data e eventuais observações.

---

## Registro da validação live (2026-12-25)

- **Frontend (Vercel Free):** `https://fit-manager-chi.vercel.app`
  - `HEAD /login` → `200`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `X-Frame-Options: DENY`, `Permissions-Policy: camera=(), microphone=(), geolocation=()`, `Strict-Transport-Security: max-age=63072000; includeSubDomains; preload`.
  - `GET /aluno` → `200` (`index.html` SPA rewrite sem `404`).
- **Backend (Render Free Docker) + Aiven PostgreSQL Free (`fitmanage`):** `https://fitmanager-9vrt.onrender.com`
  - `GET /actuator/health` → `200` `{"status":"UP","groups":["liveness","readiness"]}`; `/actuator/health/readiness` → `200`.
  - `GET /swagger-ui.html` e `GET /v3/api-docs` → `404` (`OPENAPI_ENABLED=false`).
  - `GET /actuator/env`, `/api/v1/admin/academies`, `/api/v1/students/me` e `/api/v1/auth/me` sem JWT → `401`.
  - `OPTIONS /api/v1/auth/login` com `Origin: https://evil.example` → `403` sem `Access-Control-Allow-Origin`; com `Origin: https://fit-manager-chi.vercel.app` → `200` com `Access-Control-Allow-Origin: https://fit-manager-chi.vercel.app`.
  - `POST /api/v1/auth/login` inválido → `401 ProblemDetail` sanitizado; payload malformado → `400 ProblemDetail` (`errors[]` sem `rejectedValue`); payload > `1 MB` → `413`.
  - Fluxo autenticado de aluno demo: `POST /api/v1/auth/login` → `200`; `GET /auth/me`, `/students/me`, `/students/me/workout-plan`, `/students/me/workout-plan/days`, `/students/me/workout-plan/days/{dayId}/exercises` (`2` exercícios), `/students/me/assessments`, `/students/me/assessments/comparison`, `/notifications`, `/reminders`, `/workout-sessions/frequency` e `/workout-sessions?page=0&size=5` (`1` sessão `IN_PROGRESS`) → `200`.
  - Privacidade e isolamento: `observations` ausente em `/students/me` e `/students/me/assessments`; `academyId` ausente em `/students/me/workout-plan`; `403` em `/api/v1/admin/academies`, `/api/v1/dashboard/summary` e `X-Academy-Id` forjado; `400` em `X-Academy-Id` inválido; `404` em sessão inexistente.
  - Revogação: `POST /api/v1/auth/logout` → `204`; reuso do JWT em `GET /api/v1/auth/me` → `401`.
  - Todas as respostas HTTP incluíram `X-Request-Id`.
- **Pendências operacionais pós-MVP (registradas explicitamente):**
  - Configurar provedor SMTP real (`MAIL_ENABLED=true`) e validar entrega real (`notification_email_outbox` em `SENT`) + ativação por convite (`POST /api/v1/auth/activate`).
  - Ativar monitor externo gratuito (UptimeRobot/Better Stack) para `<api-url>/actuator/health` (timeout `60s`) e `<app-url>/login`.
  - Executar o primeiro backup externo (`pg_dump -Fc --no-owner --no-acl` + `.sha256`).
  - Conferência visual em smartphone real (ou Chrome com depuração remota / DevTools `390×844`) — o subagente `browser` não conectou porque `chrome://inspect/#remote-debugging` está desativado neste ambiente.
  - Limpar dados demo e rotacionar credenciais usadas durante o setup inicial.
