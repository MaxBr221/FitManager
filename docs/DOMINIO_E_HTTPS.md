# FitManager | Domínio, DNS e HTTPS (`DEP-04`)

Guia operacional para operação HTTPS segura na stack **Vercel Free (frontend) + Render Free (backend) + SMTP transacional** ([AMBIENTE_DE_PRODUCAO.md](./AMBIENTE_DE_PRODUCAO.md), [DEPLOY.md](./DEPLOY.md)).

> [!IMPORTANT]
> Todos os registros DNS e certificados TLS são gerenciados nos painéis da Vercel, do Render, do provedor SMTP e do seu registrador de domínio. Nenhum domínio real é assumido neste documento.

---

## 1. Fase 1 — Go-live com domínios HTTPS gratuitos

No lançamento inicial, ambos os provedores já oferecem certificados TLS válidos e redirecionamento automático HTTP → HTTPS na borda:

- **Frontend:** `https://<seu-app>.vercel.app`
- **Backend API:** `https://<seu-servico>.onrender.com`

Variáveis sincronizadas nessa fase:

| Onde | Variável | Valor |
| :--- | :--- | :--- |
| Vercel (build-time) | `VITE_API_BASE_URL` | `https://<seu-servico>.onrender.com` *(sem barra final)* |
| Render (runtime) | `CORS_ALLOWED_ORIGINS` | `https://<seu-app>.vercel.app` *(exata, sem `*`)* |
| Render (runtime) | `APP_PUBLIC_URL` | `https://<seu-app>.vercel.app` |

> [!WARNING]
> **E-mail transacional (`MAIL_ENABLED=true`):** provedores SMTP profissionais (Resend, Brevo, Postmark, Amazon SES) normalmente **exigem um domínio remetente verificado** via DNS (`SPF`, `DKIM` e `DMARC`) para entrega confiável fora de sandbox. Se ainda não houver domínio próprio no go-live, confirme a regra/modo sandbox do provedor escolhido em `DEP-06` (ou configure um domínio dedicado apenas para `MAIL_FROM_ADDRESS`).

---

## 2. Fase 2 — Migração para domínio próprio

Quando adquirir um domínio (ex.: `<dominio>`), recomenda-se separar aplicação e API em subdomínios distintos:

- **Frontend:** `https://app.<dominio>` → Vercel
- **Backend API:** `https://api.<dominio>` → Render

### 2.1 Registros DNS (referência — use os alvos exatos exibidos em cada painel)

| Tipo | Nome (Host) | Destino | Finalidade |
| :--- | :--- | :--- | :--- |
| `CNAME` | `app` | `<alvo-fornecido-pela-vercel>` | Frontend SPA na Vercel |
| `CNAME` | `api` | `<seu-servico>.onrender.com` | Backend API no Render |
| `TXT` | `@` *(ou subdomínio de envio)* | *Valor SPF do provedor SMTP* | Autorização de envio de e-mail (`SPF`) |
| `CNAME`/`TXT` | *conforme provedor SMTP* | *Chave pública DKIM* | Assinatura criptográfica (`DKIM`) |
| `TXT` | `_dmarc` | `v=DMARC1; p=none; rua=mailto:<contato-dmarc>` *(endurecer para `quarantine`/`reject` após validar)* | Política `DMARC` |

> [!TIP]
> Se utilizar Cloudflare como DNS, mantenha os registros `CNAME` de validação de certificado (Vercel/Render/DKIM) em modo **DNS only** (nuvem cinza) até a emissão inicial do TLS para evitar falhas de desafio ACME.

### 2.2 Atualização simultânea de variáveis após propagação DNS + TLS

1. Na **Vercel → Environment Variables**, atualize `VITE_API_BASE_URL` para `https://api.<dominio>` e execute **redeploy** (pois o Vite embute `VITE_*` em build-time).
2. No **Render → Environment**, atualize:
   - `CORS_ALLOWED_ORIGINS` para `https://app.<dominio>` (durante a transição curta, pode incluir ambas separadas por vírgula: `https://app.<dominio>,https://<seu-app>.vercel.app`, removendo a URL antiga ao concluir).
   - `APP_PUBLIC_URL` para `https://app.<dominio>`.
3. Atualize `MAIL_FROM_ADDRESS` caso passe a usar endereço do novo domínio (ex.: `no-reply@<dominio>`).

---

## 3. Cabeçalhos de segurança e HSTS

- [frontend/vercel.json](../frontend/vercel.json) já define `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `X-Frame-Options: DENY` e `Permissions-Policy: camera=(), microphone=(), geolocation=()`.
- `Strict-Transport-Security` (HSTS) já é gerenciado na borda pela Vercel/Render em HTTPS. Só adicione `includeSubDomains; preload` após confirmar que **todos** os subdomínios ativos operam exclusivamente em HTTPS.
- `CORS_ALLOWED_ORIGINS` permanece *fail-closed* no backend (sem wildcard `*`).

---

## 4. Checklist de validação

- **Bash / Linux / macOS:**
  ```bash
  curl -sS -o /dev/null -w "%{http_code}\n" https://<api-host>/actuator/health
  curl -sSI https://<app-host>/login | grep -iE 'HTTP/|x-content-type-options|x-frame-options|referrer-policy|strict-transport-security'
  curl -sS -o /dev/null -w "%{http_code}\n" -H "Origin: https://evil.example" -H "Access-Control-Request-Method: POST" -X OPTIONS https://<api-host>/api/v1/auth/login
  ```
- **Windows PowerShell 5.1:**
  ```powershell
  (Invoke-WebRequest -Uri "https://<api-host>/actuator/health" -UseBasicParsing).StatusCode
  (Invoke-WebRequest -Uri "https://<app-host>/login" -Method Head -UseBasicParsing).Headers
  ```
- Confirmar:
  - [ ] `/actuator/health` retorna `200` com HTTPS válido.
  - [ ] Preflight CORS com origem não autorizada (`https://evil.example`) **não** retorna `Access-Control-Allow-Origin`.
  - [ ] Links gerados em e-mails (`APP_PUBLIC_URL`) abrem em `https://`.
  - [ ] Nenhum aviso de certificado ou conteúdo misto no DevTools.
