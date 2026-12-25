# FitManager | Roteiro de Validação em Produção (`DEP-06`)

Checklist final de *smoke test* ponta a ponta para executar **após** concluir o provisionamento e deploy descritos em [DEPLOY.md](./DEPLOY.md), [POSTGRESQL_PRODUCAO.md](./POSTGRESQL_PRODUCAO.md), [DOMINIO_E_HTTPS.md](./DOMINIO_E_HTTPS.md) e [MONITORAMENTO_E_LOGS.md](./MONITORAMENTO_E_LOGS.md).

> [!IMPORTANT]
> Substitua `<api-url>` (ex.: `https://<seu-servico>.onrender.com`) e `<app-url>` (ex.: `https://<seu-app>.vercel.app`) pelos seus endereços reais. **Não** grave senhas, JWTs ou e-mails reais neste arquivo. Ao final, marque `DEP-06` como `[x]` em [BACKLOG.md](./BACKLOG.md).

---

## Fase 1 — Infraestrutura, HTTPS, CORS e Logs

- [ ] **Healthcheck:** `GET <api-url>/actuator/health` retorna `200` com `{"status":"UP"}` *(lembre-se do cold start de 30–60s do Render Free)*.
- [ ] **Swagger bloqueado:** `GET <api-url>/swagger-ui.html` e `GET <api-url>/v3/api-docs` retornam `404` (`OPENAPI_ENABLED=false`).
- [ ] **Cabeçalhos de segurança (Vercel):** `HEAD <app-url>/login` retorna `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin` e `X-Frame-Options: DENY`.
- [ ] **SPA Rewrite:** recarregar (`F5`) diretamente `<app-url>/aluno` e `<app-url>/login` responde `200` (sem `404` da Vercel).
- [ ] **CORS *fail-closed*:** preflight `OPTIONS <api-url>/api/v1/auth/login` com `Origin: https://evil.example` **não** retorna `Access-Control-Allow-Origin`.
- [ ] **Correlação e privacidade de logs:** resposta HTTP contém `X-Request-Id`; no painel de logs do Render, o JSON estruturado aparece sem senhas, tokens, JWTs ou PII em texto claro (`SEG-06`).

```powershell
# PowerShell 5.1 — smoke check rápido
(Invoke-WebRequest -Uri "<api-url>/actuator/health" -UseBasicParsing).Content
(Invoke-WebRequest -Uri "<app-url>/login" -Method Head -UseBasicParsing).Headers["X-Content-Type-Options"]
```

---

## Fase 2 — Banco de Dados Aiven PostgreSQL Free

- [ ] **Flyway `V1`–`V21`:** confirmar no Aiven:
  ```sql
  SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;
  SELECT COUNT(*) AS total_tables FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
  SHOW max_connections;
  ```
  Esperado: última versão **`21`**, todas com `success = TRUE` e `20` tabelas base (`19` da aplicação + `flyway_schema_history`).
- [ ] **TLS ativo:** confirmar `DB_URL` usando `sslmode=verify-full&sslrootcert=/etc/secrets/aiven-ca.pem` e ausência de erro `Permission denied` nos logs do Render (`USER fitmanager`).
- [ ] **Primeiro backup externo:** executar `pg_dump -Fc --no-owner --no-acl` + geração de `.sha256` conforme [POSTGRESQL_PRODUCAO.md](./POSTGRESQL_PRODUCAO.md).

---

## Fase 3 — Identidade, Papéis e Revogação de Sessão

- [ ] Login do **Administrador da Plataforma** funciona em `<app-url>/login` e redireciona para `/admin` (sem seletor de academia — `ADR-0001`).
- [ ] Admin cria uma academia de teste e vincula um profissional (ou via API autenticada).
- [ ] Ativação de acesso por convite (`POST /api/v1/auth/activate`) funciona e bloqueia reutilização do token.
- [ ] Login inválido exibe erro `401 ProblemDetail` sanitizado (sem stacktrace).
- [ ] Aluno tentando acessar `/admin` ou `/profissional` no frontend é redirecionado para `/acesso-negado`; no backend recebe `403`.
- [ ] Logout (`Sair`) invalida o token (`POST /api/v1/auth/logout` → `204`) e reutilizar o JWT antigo em `/api/v1/auth/me` retorna `401`.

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

- [ ] **Isolamento rápido:** confirmar que um segundo aluno (ou academia) **não** consegue acessar dados do primeiro pela API (`403`/`404`).
- [ ] **Monitor de uptime (`DEP-05`):** UptimeRobot/Better Stack ativo para `<api-url>/actuator/health` (timeout `60s`) e `<app-url>/login`, com alerta de e-mail recebido em teste.
- [ ] **Limpeza:** desativar/anonimizar contas e dados criados exclusivamente para o teste de fumaça (conforme [RETENCAO_CORRECAO_EXCLUSAO.md](./RETENCAO_CORRECAO_EXCLUSAO.md)).
- [ ] **Encerramento:** marcar `DEP-06` como `[x]` em [BACKLOG.md](./BACKLOG.md) registrando a data e eventuais observações.
