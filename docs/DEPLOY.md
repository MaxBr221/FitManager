# FitManager | Guia de Publicação (`DEP-02`)

Roteiro objetivo para publicar a stack definida em [AMBIENTE_DE_PRODUCAO.md](./AMBIENTE_DE_PRODUCAO.md):

- **Banco:** Aiven for PostgreSQL (plano Free)
- **Backend:** Render (plano Free, Docker via [render.yaml](../render.yaml))
- **Frontend:** Vercel (plano Free, Vite via [frontend/vercel.json](../frontend/vercel.json))

> [!IMPORTANT]
> **Nenhum segredo fica no Git.** Todos os valores sensíveis (`DB_*`, `JWT_SECRET`, `MAIL_*`, `CORS_ALLOWED_ORIGINS`, `APP_PUBLIC_URL`) estão declarados com `sync: false` no `render.yaml` e devem ser preenchidos diretamente no painel do Render.

---

## 1. Banco de dados — Aiven for PostgreSQL (Free)

1. Crie um serviço **PostgreSQL 16** no plano **Free** no console do Aiven (detalhes de endurecimento, backups e limites ficam em `DEP-03`).
2. Anote: `Host`, `Port`, `Database name` (ex.: `defaultdb`), `User` e `Password`.
3. Baixe o certificado **CA certificate** (`ca.pem`).
4. Monte a URL JDBC para o Render:
   ```text
   jdbc:postgresql://<host>:<port>/<db>?sslmode=verify-full&sslrootcert=/etc/secrets/aiven-ca.pem
   ```

---

## 2. Backend — Render (Free, Docker)

1. No painel do Render, clique em **New → Blueprint** e conecte o repositório GitHub (`main`).
2. O Render detectará automaticamente [render.yaml](../render.yaml) (`fitmanager-backend`, `rootDir: backend`, `dockerfilePath: ./Dockerfile`, `healthCheckPath: /actuator/health`, `SERVER_PORT=10000`, `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5`).
3. Em **Environment → Secret Files**, adicione um arquivo secreto com nome exato `aiven-ca.pem` contendo o conteúdo do `ca.pem` baixado do Aiven (o Render o monta em `/etc/secrets/aiven-ca.pem`). Como `backend/Dockerfile` roda a JVM com usuário não-root (`USER fitmanager`), confirme que o arquivo montado possui permissão de leitura (`Permission denied` impediria o handshake TLS; alternativa: copiar/injetar o CA via configuração suportada no `DEP-03`).
4. Preencha as variáveis `sync: false` em **Environment**:
   - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (do passo 1)
   - `JWT_SECRET`: gere com `openssl rand -base64 48` (mínimo 32 bytes UTF-8)
   - `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM_ADDRESS` (SMTP transacional autenticado com SPF/DKIM/DMARC)
   - `CORS_ALLOWED_ORIGINS` e `APP_PUBLIC_URL`: preencha provisoriamente ou atualize no passo 4 após obter a URL da Vercel
5. Aguarde o build Docker e o startup do Spring Boot (Flyway executará `V1`–`V21` automaticamente).
6. Confirme `GET https://<seu-servico>.onrender.com/actuator/health` retornando `200` com `{"status":"UP"}`.

> [!NOTE]
> **Cold start (Render Free):** serviços gratuitos hibernam após período de inatividade (~15 min). A primeira requisição após hibernação pode levar **30–60s** para responder (Startup da JVM/Spring Boot).

> [!WARNING]
> **Healthcheck com SMTP ativo (`MAIL_ENABLED=true`):** `management.health.mail.enabled` acompanha `MAIL_ENABLED` em [application.yml](../backend/src/main/resources/application.yml). Se o provedor SMTP estiver inacessível ou recusando autenticação, `/actuator/health` retornará `503`/`DOWN` e o Render pode manter o deploy como *unhealthy*. Confira as credenciais SMTP antes de investigar erros de código.

---

## 3. Frontend — Vercel (Free, Vite)

1. No painel da Vercel, clique em **Add New → Project** e importe o mesmo repositório GitHub.
2. Configure:
   - **Root Directory:** `frontend`
   - **Framework Preset:** `Vite` (já reforçado em [frontend/vercel.json](../frontend/vercel.json))
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`
3. Em **Environment Variables**, adicione:
   - `VITE_API_BASE_URL` = `https://<seu-servico>.onrender.com` *(sem barra final; embutida em build-time)*
4. Execute **Deploy** e anote a URL HTTPS final gerada pela Vercel (ex.: `https://<seu-app>.vercel.app`).

---

## 4. Conectar origens e links (`CORS` + e-mail)

1. Volte ao serviço `fitmanager-backend` no **Render → Environment** e atualize:
   - `CORS_ALLOWED_ORIGINS` = `https://<seu-app>.vercel.app` *(exata, sem `*` e sem barra final)*
   - `APP_PUBLIC_URL` = `https://<seu-app>.vercel.app`
2. Salve e aguarde o redeploy automático do Render.
3. *(Opcional)* Após validar a entrega de e-mail em produção, altere `REMINDERS_ENABLED` de `"false"` para `"true"` caso deseje ativar o agendador de lembretes (`NOT-04`).

---

## 5. Checklist de verificação pós-deploy

- [ ] `GET https://<seu-servico>.onrender.com/actuator/health` → `200 {"status":"UP"}`.
- [ ] `GET https://<seu-servico>.onrender.com/swagger-ui.html` → `404` (`OPENAPI_ENABLED=false`).
- [ ] Acessar `https://<seu-app>.vercel.app/login` e recarregar diretamente uma rota SPA como `/aluno` (valida o rewrite em `vercel.json`).
- [ ] Login funciona sem erro de CORS no DevTools.
- [ ] Próximos passos: endurecimento/backups do Aiven (`DEP-03`), domínio próprio HTTPS (`DEP-04`), monitoramento/logs (`DEP-05`) e validação ponta a ponta em produção (`DEP-06`).
