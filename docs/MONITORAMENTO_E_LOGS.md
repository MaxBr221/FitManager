# FitManager | Monitoramento e Logs (`DEP-05`)

Guia operacional de observabilidade a **custo zero**, reaproveitando os logs estruturados já implementados no backend (`INF-11` / `SEG-06`), os logs nativos de **Render Free** e **Vercel Free**, e um monitor externo gratuito de disponibilidade.

---

## 1. Arquitetura de observabilidade

| Camada | Recurso | Retenção / Custo | Uso principal |
| :--- | :--- | :--- | :--- |
| **Backend (Render Free)** | Logs nativos de `stdout`/`stderr` em JSON linha única (`FitManagerStructuredLogFormatter`) | Conforme plano Free do Render | Erros `5xx`, startup/Flyway, SMTP outbox, lembretes e correlação por `requestId` |
| **Frontend (Vercel Free)** | Logs de build e runtime/edge no painel da Vercel | Conforme plano Free da Vercel | Falhas de build `npm run build` e acesso às rotas |
| **Banco (Aiven Free)** | Métricas nativas no console do Aiven | Conforme plano Free do Aiven | Uso de disco (> `70%`), conexões ativas e CPU |
| **Uptime externo** | UptimeRobot ou Better Stack (plano gratuito) | Gratuito | Alertas por e-mail quando API ou frontend caírem |

---

## 2. Formato real dos logs JSON (backend)

Fora do perfil `dev`, o backend emite JSON estruturado em linha única via [FitManagerStructuredLogFormatter.java](../backend/src/main/java/com/fitmanager/common/logging/FitManagerStructuredLogFormatter.java) e [RequestLoggingFilter.java](../backend/src/main/java/com/fitmanager/common/logging/RequestLoggingFilter.java):

| Campo | Origem | Conteúdo |
| :--- | :--- | :--- |
| `timestamp` | Formatter | Instantâneo UTC ISO-8601 |
| `level` | Formatter | `INFO`, `WARN`, `ERROR`, `DEBUG` |
| `service` | Formatter | `fitmanager-backend` (`spring.application.name`) |
| `logger` / `thread` | Formatter | Classe de log e thread |
| `message` | Formatter | Mensagem sanitizada via `SensitiveDataMasker` |
| `requestId` | `RequestLoggingFilter` (MDC) | Cabeçalho `X-Request-Id` sanitizado (`^[A-Za-z0-9._-]{1,64}$`) ou UUID gerado |
| `method` / `path` | `RequestLoggingFilter` | Método HTTP e URI **sem query string, cookies ou payload** |
| `status` / `durationMs` | `RequestLoggingFilter` | Código HTTP e duração em milissegundos |
| `error` | Formatter (quando há exceção) | `type`, `message` (mascarada) e stacktrace sanitizado |

- **`/actuator/health`:** logado em nível `DEBUG` (como `logging.level.root: INFO`, não polui os logs de produção).
- **Privacidade (`SEG-06`):** senhas, tokens, JWTs, e-mails, telefones, endereços e observações clínicas são mascarados por `SensitiveDataMasker` e pelos `toString()` customizados dos `record`s. Nunca ative `DEBUG` global em produção.

---

## 3. Configuração do monitor gratuito de uptime

Crie 2 monitores HTTP no **UptimeRobot** ou **Better Stack** (plano gratuito):

1. **Backend API:**
   - URL: `https://<seu-servico>.onrender.com/actuator/health` (ou `https://api.<dominio>/actuator/health` na Fase 2 de [DOMINIO_E_HTTPS.md](./DOMINIO_E_HTTPS.md))
   - Esperado: HTTP `200` contendo `"UP"`
   - Timeout recomendado: **60s** (tolerância para cold start da JVM no Render Free!)
   - Notificação: e-mail do operador após 2 falhas consecutivas (reduz falso positivo).
2. **Frontend SPA:**
   - URL: `https://<seu-app>.vercel.app/login`
   - Esperado: HTTP `200`

> [!WARNING]
> **Trade-off de ping no Render Free:** monitores que disparam a cada `5` min mantêm o serviço acordado continuamente, evitando cold start, **mas consomem rapidamente a cota mensal gratuita de horas** do Render Free. Verifique o saldo de horas no painel do Render; caso use mais de um serviço ou queira economizar horas, aumente o intervalo ou monitore apenas durante horários de uso esperado.

> [!WARNING]
> **Risco de `MailHealthIndicator`:** com `MAIL_ENABLED=true`, `management.health.mail.enabled` também fica `true` em [application.yml](../backend/src/main/resources/application.yml). Uma indisponibilidade ou limite do SMTP fará `/actuator/health` retornar `503`/`DOWN`, disparando o monitor de uptime da API. Se isso gerar falsos alertas de "API fora do ar", avalie desabilitar o probe de mail em favor de monitoramento direto da tabela `notification_email_outbox`.

---

## 4. Sinais operacionais e rotina de verificação

Sem ferramentas pagas, combine os logs do Render com uma conferência periódica rápida no banco (sem expor PII):

| Sinal | Onde verificar | Ação |
| :--- | :--- | :--- |
| Picos de `status=500` ou `level=ERROR` | Logs do Render (filtrar `requestId` devolvido no header `X-Request-Id`) | Correlacionar erro exato pelo `requestId` sem expor dados do aluno |
| Falhas na outbox de e-mail (`NOT-03`) | `SELECT status, last_error_code, COUNT(*) FROM notification_email_outbox GROUP BY 1, 2;` | Se houver `FAILED`, revisar credenciais/SPF/DKIM/limites do provedor SMTP |
| Lembretes falhando (`NOT-04`) | Logs do Render filtrando `Failed to dispatch reminderId=` | Investigar `errorType` sem logar título/mensagem |
| Saturação do Aiven Free | Console Aiven + `SELECT count(*) FROM pg_stat_activity;` | Gatilho de upgrade acima de `70%` de disco ou conexões saturadas ([POSTGRESQL_PRODUCAO.md](./POSTGRESQL_PRODUCAO.md)) |
| Saúde de backups (`SEG-09`) | Checar data/SHA-256 do último `pg_dump` externo | Garantir **RPO ≤ 24h** e executar teste mensal de restauração |

---

## 5. Checklist de ativação pós-deploy (`DEP-06`)

- [ ] Logs JSON aparecem legíveis e sem PII no painel do Render após o startup.
- [ ] Resposta HTTP inclui o header `X-Request-Id` para correlação de suporte.
- [ ] Monitor de uptime ativo para `/actuator/health` (timeout `60s`) e `/login`, com alerta de e-mail testado.
- [ ] Conferência inicial de disco/conexões no console do Aiven registrada.
