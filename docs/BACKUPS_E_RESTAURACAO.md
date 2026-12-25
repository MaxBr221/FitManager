# FitManager | Plano de Backups e Restauração

> [!IMPORTANT]
> **Status do documento:** Plano técnico-operacional complementar a [PRIVACIDADE_E_DADOS.md](PRIVACIDADE_E_DADOS.md), [RETENCAO_CORRECAO_EXCLUSAO.md](RETENCAO_CORRECAO_EXCLUSAO.md) e [POSTGRESQL_PRODUCAO.md](POSTGRESQL_PRODUCAO.md).
> **Banco de produção (`DEP-03`):** **Aiven for PostgreSQL (plano Free)** — metas de RPO, RTO, frequência e retenção formalizadas na Seção 2. Criptografia gerenciada/destino de armazenamento externo final são provisionados na conta do operador.

---

## 1. Escopo do que deve ser protegido

No MVP atual, **todo o estado persistente** do FitManager reside no **PostgreSQL 16** (`postgres:16-alpine` em desenvolvimento local via `docker-compose.yml`, container `fitmanager-postgres`, volume `postgres_data`, porta local padrão `5435` via `${POSTGRES_PORT:-5435}:5432`).

- **Incluído no backup:**
  - Todas as `19` tabelas de domínio e segurança (`V1`–`V21`).
  - Tabela de controle `flyway_schema_history` (essencial porque o backend opera com `validate-on-migrate: true`, `baseline-on-migrate: false` e `ddl-auto: validate`).
- **Fora do banco (reproduzível via Git / cofre de segredos):**
  - Código-fonte, migrations Flyway e imagens Docker.
  - Segredos de ambiente (`POSTGRES_PASSWORD`, `DB_PASSWORD`, `JWT_SECRET`, `MAIL_PASSWORD`) e configurações sensíveis de ambiente (`CORS_ALLOWED_ORIGINS`) — **nunca** armazenados dentro do dump nem no repositório; devem residir em gerenciador de segredos separado (com backup/rotação próprios).
- **Vídeos demonstrativos:** apenas URLs YouTube/Vimeo estão no banco (`exercises`). Não há arquivos de vídeo hospedados pelo FitManager.

---

## 2. Estratégia e metas (RPO / RTO / retenção)

| Parâmetro | Decisão para produção (`DEP-03` — Aiven Free) | Referência / Observação |
| :--- | :--- | :--- |
| **Tipo de backup** | Backup lógico externo (`pg_dump -Fc --no-owner --no-acl`) + recursos nativos do console Aiven | Ver comandos seguros em [POSTGRESQL_PRODUCAO.md](POSTGRESQL_PRODUCAO.md). |
| **Frequência** | **Diário** + backup manual obrigatório antes de migrations estruturais/deploys críticos | Automatizar agendamento externo no destino escolhido pelo operador. |
| **RPO** *(perda máxima de dados)* | **Até `24h`** | Alinhado ao dump diário (upgrade de plano se exigir PITR/minutos). |
| **RTO** *(tempo máximo de recuperação)* | **`1h`–`4h`** | Em banco restaurado e validado pela Seção 4. |
| **Retenção e rotação** | **`7` diários + `4` semanais** *(alinhado a `SEG-08` e LGPD)* | Rotacionar automaticamente; não reter backups além do necessário. |
| **Criptografia** | Em trânsito (`sslmode=verify-full` + CA Aiven) e em repouso (Aiven + storage externo criptografado) | Chaves e segredos separados do armazenamento de backup. |
| **Isolamento / Imutabilidade** | Storage/conta externa separada do Aiven (regra 3-2-1), acesso mínimo e *versioning* | Nunca versionar dumps no Git. |
| **Teste de restauração** | **Mensal** em ambiente isolado + após mudanças relevantes de schema (ex.: `V21`) | Validar checklist completo da Seção 4. |

> [!WARNING]
> Backup **não testado** não é backup confiável. Um arquivo `.dump` só é considerado válido após restauração completa em banco isolado e aprovação do checklist da Seção 4.

---

## 3. Runbook manual local (`docker-compose.yml` — `fitmanager-postgres`)

> [!CAUTION]
> **Nunca grave dumps dentro do repositório Git** (eles contêm dados pessoais e potencialmente sensíveis). Use um diretório externo protegido (ex.: `$HOME/fitmanager-backups` ou `$env:USERPROFILE\fitmanager-backups`).
> **Nunca passe `POSTGRES_PASSWORD` em linha de comando** (visível em histórico do shell/processos). Os comandos abaixo reutilizam as variáveis já configuradas no ambiente do container `fitmanager-postgres`.

> [!NOTE]
> Os comandos abaixo assumem a configuração padrão local `postgres:16-alpine` (`local all all trust` via socket Unix). Se `POSTGRES_HOST_AUTH_METHOD=scram-sha-256`/`md5` for ativado no futuro, defina `PGPASSWORD="$POSTGRES_PASSWORD"` dentro do `sh -c` do container (ainda sem expor a senha em argumentos do host).

### 3.1 Gerar backup lógico (`pg_dump` formato custom `-Fc`)

Formato custom (`-Fc`) já é comprimido, permite restauração seletiva/paralela (`pg_restore`) e inspeção de catálogo (`pg_restore --list`) sem carregar tudo no banco.

- **Linux / macOS / Git Bash:**

  ```bash
  set -euo pipefail
  umask 077
  BACKUP_DIR="$HOME/fitmanager-backups"
  mkdir -p "$BACKUP_DIR"
  STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
  DUMP_NAME="fitmanager-${STAMP}.dump"
  DUMP_FILE="$BACKUP_DIR/$DUMP_NAME"
  TMP_FILE="${DUMP_FILE}.tmp"

  docker exec fitmanager-postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc --no-owner --no-acl' > "$TMP_FILE"
  mv "$TMP_FILE" "$DUMP_FILE"
  # No macOS sem sha256sum, substitua por: shasum -a 256 "$DUMP_NAME"
  (cd "$BACKUP_DIR" && sha256sum "$DUMP_NAME" > "${DUMP_NAME}.sha256")
  ```

- **Windows PowerShell:**

  ```powershell
  $BackupDir = Join-Path $env:USERPROFILE "fitmanager-backups"
  New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null
  $Stamp = (Get-Date).ToUniversalTime().ToString("yyyyMMddTHHmmssZ")
  $DumpName = "fitmanager-$Stamp.dump"
  $DumpFile = Join-Path $BackupDir $DumpName
  $TmpInContainer = "/tmp/fitmanager-$Stamp.dump"

  try {
    docker exec fitmanager-postgres sh -c 'umask 077 && pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc --no-owner --no-acl -f "$1"' sh $TmpInContainer
    if ($LASTEXITCODE -ne 0) { throw "Falha ao executar pg_dump (exit=$LASTEXITCODE)" }
    docker cp "fitmanager-postgres:$TmpInContainer" $DumpFile
    if ($LASTEXITCODE -ne 0) {
      Remove-Item -Path $DumpFile -Force -ErrorAction SilentlyContinue
      throw "Falha ao copiar dump do container (exit=$LASTEXITCODE)"
    }
    $Hash = (Get-FileHash -Algorithm SHA256 -Path $DumpFile).Hash.ToLowerInvariant()
    [System.IO.File]::WriteAllText("$DumpFile.sha256", "$Hash  $DumpName`n")
  } finally {
    docker exec fitmanager-postgres rm -f $TmpInContainer 2>$null | Out-Null
  }
  ```

### 3.2 Validar integridade do arquivo (sem restaurar)

- **Linux / macOS / Git Bash:**

  ```bash
  (cd "$BACKUP_DIR" && sha256sum -c "${DUMP_NAME}.sha256")
  CATALOG="$(docker exec -i fitmanager-postgres pg_restore --list < "$DUMP_FILE")"
  printf '%s\n' "$CATALOG" | head -n 30
  ```

- **Windows PowerShell:**

  ```powershell
  $ExpectedHash = ((Get-Content "$DumpFile.sha256" -Raw).Trim() -split '\s+')[0].ToLowerInvariant()
  $ActualHash = (Get-FileHash -Algorithm SHA256 -Path $DumpFile).Hash.ToLowerInvariant()
  if ($ActualHash -ne $ExpectedHash) { throw "Checksum SHA-256 divergente para $DumpFile" }

  $TmpInspect = "/tmp/fitmanager-inspect-$([guid]::NewGuid().ToString('N')).dump"
  try {
    docker cp $DumpFile "fitmanager-postgres:$TmpInspect"
    if ($LASTEXITCODE -ne 0) { throw "Falha ao copiar dump para inspeção (exit=$LASTEXITCODE)" }
    $Catalog = docker exec fitmanager-postgres sh -c 'chmod 600 "$1" && pg_restore --list "$1"' sh $TmpInspect
    if ($LASTEXITCODE -ne 0) { throw "Falha ao validar catálogo com pg_restore --list (exit=$LASTEXITCODE)" }
    $Catalog | Select-Object -First 30
  } finally {
    docker exec fitmanager-postgres rm -f $TmpInspect 2>$null | Out-Null
  }
  ```

### 3.3 Restaurar em banco limpo isolado (recomendado para testes / DR)

1. **Ambiente:** em **DR/produção**, suba uma **instância separada** da mesma major (`postgres:16-alpine`). **Nunca teste restore sobre o banco de produção.** Os comandos abaixo criam um database temporário `fitmanager_restore_test` no container local apenas para teste rápido.
2. **Criar database vazio (UTF-8) e restaurar:**

   - **Linux / macOS / Git Bash:**

     ```bash
     docker exec fitmanager-postgres sh -c 'createdb -U "$POSTGRES_USER" --encoding=UTF8 --template=template0 fitmanager_restore_test'
     docker exec -i fitmanager-postgres sh -c \
       'pg_restore -U "$POSTGRES_USER" -d fitmanager_restore_test --no-owner --no-acl --single-transaction --exit-on-error' \
       < "$DUMP_FILE"
     ```

   - **Windows PowerShell:**

     ```powershell
     $TmpRestore = "/tmp/fitmanager-restore-$([guid]::NewGuid().ToString('N')).dump"
     try {
       docker exec fitmanager-postgres sh -c 'createdb -U "$POSTGRES_USER" --encoding=UTF8 --template=template0 fitmanager_restore_test'
       if ($LASTEXITCODE -ne 0) { throw "Falha ao criar fitmanager_restore_test (exit=$LASTEXITCODE)" }
       docker cp $DumpFile "fitmanager-postgres:$TmpRestore"
       if ($LASTEXITCODE -ne 0) { throw "Falha ao copiar dump para restauração (exit=$LASTEXITCODE)" }
       docker exec fitmanager-postgres sh -c 'chmod 600 "$1" && pg_restore -U "$POSTGRES_USER" -d fitmanager_restore_test --no-owner --no-acl --single-transaction --exit-on-error "$1"' sh $TmpRestore
       if ($LASTEXITCODE -ne 0) { throw "Falha ao executar pg_restore (exit=$LASTEXITCODE)" }
     } finally {
       docker exec fitmanager-postgres rm -f $TmpRestore 2>$null | Out-Null
     }
     ```

3. **Remover database temporário após concluir o teste (somente em teste local):**

   ```bash
   docker exec fitmanager-postgres sh -c 'dropdb --if-exists -U "$POSTGRES_USER" fitmanager_restore_test'
   ```

   > Em produção/DR com `CREATE DATABASE` limpo, garanta que as extensões/encoding (`UTF8`) e timezone (`UTC`) correspondam à origem. Para evitar disparo acidental de e-mails ou lembretes durante a validação, mantenha **`MAIL_ENABLED=false`** e **`REMINDERS_ENABLED=false`** ao iniciar a aplicação contra o banco restaurado.

### 3.4 Restauração em caso de falha de migration Flyway

1. Pare o backend imediatamente para evitar novas gravações inconsistentes.
2. Preserve o banco corrompido (snapshot forense) se houver incidente de segurança ou auditoria.
3. Restaure o último backup **anterior** à migration problemática em banco limpo e aponte `DB_URL` para ele.
4. Faça **rollback da imagem/versão do backend** para a release compatível com a versão do schema restaurado (ou corrija a migration antes de reimplantar), evitando que o Flyway tente reaplicar a migration problemática no startup.
5. Execute integralmente o checklist da **Seção 4** (incluindo reaplicação de `SEG-08`) antes de reativar o tráfego.

---

## 4. Checklist de validação pós-restore

1. **Integridade e checksum:** hash `SHA-256` confere e `pg_restore` encerrou com exit code `0` (sem erros em FKs compostas nem `CHECK` constraints).
2. **Histórico Flyway íntegro:**

   ```sql
   SELECT installed_rank, version, description, success
   FROM flyway_schema_history
   ORDER BY installed_rank DESC
   LIMIT 5;
   ```

   Todas as linhas devem ter `success = TRUE` e a última `version` deve coincidir com a migration esperada (ex.: `21`).
3. **Presença das `19` tabelas de domínio/segurança + `flyway_schema_history`:**

   ```sql
   SELECT COUNT(*) AS total_tables
   FROM information_schema.tables
   WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
   ```

   Esperado no schema `V1`–`V21`: `20` tabelas (`19` da aplicação + `flyway_schema_history`).
4. **Conferência de contagens básicas (sem expor PII):**

   ```sql
   SELECT 'academies' AS tabela, COUNT(*) FROM academies
   UNION ALL SELECT 'users', COUNT(*) FROM users
   UNION ALL SELECT 'students', COUNT(*) FROM students
   UNION ALL SELECT 'workout_plans', COUNT(*) FROM workout_plans
   UNION ALL SELECT 'workout_sessions', COUNT(*) FROM workout_sessions
   UNION ALL SELECT 'assessments', COUNT(*) FROM assessments
   UNION ALL SELECT 'administrative_audit_events', COUNT(*) FROM administrative_audit_events;
   ```

5. **Reaplicação obrigatória de `SEG-08` (LGPD):**
   - Caso o backup seja anterior a pedidos já atendidos de **anonimização/exclusão** (registrados no controle interno da operadora), execute imediatamente o runbook da Seção 4.2 de [RETENCAO_CORRECAO_EXCLUSAO.md](RETENCAO_CORRECAO_EXCLUSAO.md) **antes** de liberar o acesso a usuários.
   - Em seguida, rode a limpeza de tokens expirados (`revoked_access_tokens`, `activation_tokens`, `password_reset_tokens`) conforme Seção 4.1.
6. **Rotação de segredos (se incidente de segurança) e subida controlada da aplicação:**
   - Se o incidente envolveu suspeita de vazamento ou comprometimento, **rotacione `JWT_SECRET`** (invalida todos os JWTs anteriores), **`DB_PASSWORD`** (invalida credenciais anteriores do banco) e **`MAIL_PASSWORD`** (se SMTP estiver em uso) **antes** de subir o backend.
   - Inicialize o backend com `MAIL_ENABLED=false` e `REMINDERS_ENABLED=false`.
   - Verifique `/actuator/health` (`200 {"status":"UP"}`) e que o Flyway validou o schema sem erro (`ddl-auto: validate` + `validate-on-migrate: true`).
   - Execute teste fumaça de login (`POST /api/v1/auth/login`), `/api/v1/auth/me` e leitura isolada em uma **Academia**.
   - Antes de reativar `MAIL_ENABLED` / `REMINDERS_ENABLED` em produção após DR, revise linhas `PENDING`/`PROCESSING` antigas em `notification_email_outbox` e `reminders` vencidos para evitar reenvio retroativo.

---

## 5. Monitoramento e alertas planejados (`DEP-03` / `DEP-05`)

- Alerta imediato se o backup agendado falhar, atrasar ou gerar arquivo com tamanho anômalo (ex.: queda brusca ou `0` bytes).
- Registro de data, duração, checksum, versão Flyway e responsável em cada teste periódico de *restore* (sem registrar PII nem senhas).
- Revisão deste plano sempre que houver nova categoria de armazenamento persistente (ex.: object storage para uploads futuros) ou troca de provedor de banco.
