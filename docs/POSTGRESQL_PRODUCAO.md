# FitManager | PostgreSQL de Produção — Aiven Free (`DEP-03`)

Guia técnico-operacional para configurar, proteger e manter o **Aiven for PostgreSQL (plano Free)** em produção, integrado ao backend no Render ([render.yaml](../render.yaml)) e complementar ao plano de DR em [BACKUPS_E_RESTAURACAO.md](./BACKUPS_E_RESTAURACAO.md).

> [!IMPORTANT]
> **Nenhum segredo ou endpoint real é armazenado no Git.** Substitua os placeholders `<host>`, `<port>`, `<db>` e `<user>` diretamente no painel do Render. O provisionamento real na sua conta Aiven é uma etapa manual.

---

## 1. Provisionamento no Aiven (plano Free)

1. No console do Aiven, crie um serviço **PostgreSQL** (`16.x`, compatível com os testes de integração em `postgres:16-alpine`), plano **Free**, na região mais próxima do serviço **Render** (menor latência entre API e banco).
2. Na aba **Overview** do serviço:
   - Anote `Host`, `Port`, `Database name` e `User` (padrão Aiven: `avnadmin` — se disponível no plano, prefira criar usuário dedicado para a aplicação; caso contrário, restrinja o compartilhamento da credencial apenas ao secret store do Render).
   - Baixe o certificado **CA certificate** (`ca.pem`).
3. Em **Service settings → Allowed IP addresses** (se habilitado no plano): mantenha o acesso restrito quando possível (note que o plano Free do Render não fornece IP de saída estático dedicado; avalie as faixas documentadas pelo Render ou mantenha TLS obrigatório + senha forte rotacionada).

---

## 2. TLS e montagem do certificado no Render

1. No serviço `fitmanager-backend` do Render → **Environment → Secret Files**, crie o arquivo `aiven-ca.pem` com o conteúdo completo do `ca.pem` do Aiven (montado em `/etc/secrets/aiven-ca.pem`).
2. Configure `DB_URL` com verificação completa de certificado e hostname:
   ```text
   jdbc:postgresql://<host>:<port>/<db>?sslmode=verify-full&sslrootcert=/etc/secrets/aiven-ca.pem
   ```
3. **Atenção ao usuário não-root (`backend/Dockerfile`):** a JVM executa como `USER fitmanager`. No primeiro deploy (`DEP-06`), confirme que `/etc/secrets/aiven-ca.pem` é legível pelo processo. Nunca desative TLS (`sslmode=disable`).

---

## 3. Pool Hikari e Flyway (`V1`–`V21`)

- **Pool Hikari:** [render.yaml](../render.yaml) já define `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE="5"`. Antes do go-live, confira o `max_connections` real exibido no console do Aiven (via `SHOW max_connections;`) e ajuste se necessário mantendo folga para Flyway e `pg_dump` externo.
- **Migrations Flyway:** executam automaticamente no startup da API com `validate-on-migrate: true`, `baseline-on-migrate: false` e `spring.jpa.hibernate.ddl-auto: validate` ([application.yml](../backend/src/main/resources/application.yml)).
- **Checagem pós-startup (`V1`–`V21`):**
  ```sql
  SELECT version, description, success
  FROM flyway_schema_history
  ORDER BY installed_rank DESC
  LIMIT 5;
  ```
  Resultado esperado: última versão **`21`** (`extend audit events for workout plans and users`) e `success = TRUE` em todas as linhas; `20` tabelas base no schema `public` (`19` da aplicação + `flyway_schema_history`).

---

## 4. Backup externo e metas de DR (`SEG-09`)

Metas formalizadas para o **Aiven PostgreSQL Free** (detalhes completos e checklist pós-restore em [BACKUPS_E_RESTAURACAO.md](./BACKUPS_E_RESTAURACAO.md)):

| Parâmetro | Meta formalizada (`DEP-03`) |
| :--- | :--- |
| **Tipo** | Backup lógico externo `pg_dump -Fc` (além dos recursos nativos disponíveis no console do Aiven) |
| **Frequência** | **Diário** + backup manual obrigatório antes de migrations estruturais/deploys críticos |
| **RPO** *(perda máxima)* | **Até `24h`** |
| **RTO** *(recuperação)* | **`1h`–`4h`** em banco restaurado e validado |
| **Retenção e rotação** | **`7` cópias diárias + `4` semanais** (armazenamento externo criptografado fora do Git) |
| **Criptografia** | Em trânsito (`sslmode=verify-full`) e em repouso (provedor Aiven + cofre/bucket criptografado de backups) |
| **Teste de restauração** | **Mensal** em banco isolado (validando checklist da Seção 4 de `BACKUPS_E_RESTAURACAO.md`) |

### Dump lógico seguro (sem senha na linha de comando)

Use `PGPASSWORD` via variável de ambiente/cofre (ou `.pgpass` com `chmod 600`) — nunca passe senha como argumento CLI:

- **Bash / Linux / macOS:**
  ```bash
  export PGSSLMODE=verify-full
  export PGSSLROOTCERT=/caminho/seguro/aiven-ca.pem
  BACKUP_DIR="$HOME/fitmanager-backups"
  mkdir -p "$BACKUP_DIR" && chmod 700 "$BACKUP_DIR"
  OUT="$BACKUP_DIR/fitmanager-$(date -u +%Y%m%dT%H%M%SZ).dump"
  pg_dump -h "<host>" -p "<port>" -U "<user>" -d "<db>" -Fc --no-owner --no-acl -f "$OUT"
  sha256sum "$OUT" > "$OUT.sha256"
  ```
- **Windows PowerShell 5.1:**
  ```powershell
  $env:PGSSLMODE = "verify-full"
  $env:PGSSLROOTCERT = "$env:USERPROFILE\fitmanager-secrets\aiven-ca.pem"
  $backupDir = "$env:USERPROFILE\fitmanager-backups"
  New-Item -ItemType Directory -Force -Path $backupDir | Out-Null
  $ts = (Get-Date).ToUniversalTime().ToString("yyyyMMddTHHmmssZ")
  $out = "$backupDir\fitmanager-$ts.dump"
  pg_dump -h "<host>" -p "<port>" -U "<user>" -d "<db>" -Fc --no-owner --no-acl -f $out
  if ($LASTEXITCODE -ne 0) { throw "pg_dump falhou" }
  $hash = (Get-FileHash -Algorithm SHA256 -Path $out).Hash.ToLower()
  [IO.File]::WriteAllText("$out.sha256", "$hash  $(Split-Path $out -Leaf)`n", (New-Object Text.UTF8Encoding($false)))
  ```

---

## 5. Gatilhos de upgrade (sair do plano Free)

Planejar migração para plano pago (Aiven Startup/Business ou RDS/Cloud SQL) quando ocorrer qualquer um destes sinais:
- Uso de disco acima de **70%** do limite do plano.
- Erros recorrentes de conexão (`too many clients`) mesmo com `maximum-pool-size=5`.
- Necessidade de **HA/réplica**, **PITR contínuo** ou **RPO < 24h**.
- Restrições de inatividade/manutenção incompatíveis com os alunos ativos.
