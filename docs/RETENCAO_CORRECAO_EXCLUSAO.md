# FitManager | Política de Retenção, Correção e Exclusão de Dados

> [!IMPORTANT]
> **Status do documento:** Diretriz técnico-operacional pré-produção complementar a [PRIVACIDADE_E_DADOS.md](PRIVACIDADE_E_DADOS.md).
> **Sem prazos legais inventados:** os prazos definitivos de guarda de dados de negócio, histórico de treino, avaliações físicas e auditoria estão marcados como **A definir com jurídico** antes da entrada em produção (alinhado à LGPD, Lei nº 13.709/2018).

Nenhuma exclusão física automática de dados de negócio existe hoje no MVP (`REGRAS_DE_NEGOCIO.md` §2.5, §3.4 e §10.1). A desativação apenas bloqueia imediatamente o acesso (`401`/`403`) preservando histórico e integridade referencial.

---

## 1. Matriz de retenção, correção e exclusão (19 tabelas, `V1`–`V20`)

| Tabela | Natureza | Retenção | Correção no MVP (API real) | Exclusão / Anonimização |
| :--- | :--- | :--- | :--- | :--- |
| `revoked_access_tokens` (`V15`) | Token efêmero (`jti` de JWT) | Técnica: descartável assim que `expires_at <= now()` (já possui `RevokedAccessTokenRepository.deleteExpired`) | Imutável (metadado de segurança) | Exclusão física segura após expiração. |
| `activation_tokens` (`V3`) | Hash `SHA-256` de convite | Técnica: elegível a expurgo após expiração ou encerramento (`used_at`/`revoked_at`) — janela exata **A definir** | Não editável (reemissão revoga o anterior) | Exclusão física após expiração; em anonimização do titular, excluir linhas do `user_id`. |
| `password_reset_tokens` (`V14`) | Hash `SHA-256` de reset | Técnica: elegível a expurgo após expiração ou encerramento (`used_at`/`revoked_at`) — janela exata **A definir** | Não editável (novo pedido revoga o anterior) | Exclusão física após expiração; em anonimização do titular, excluir linhas do `user_id`. |
| `notification_email_outbox` (`V18`, `V20`) | Fila transacional SMTP (sem corpo salvo) | Operacional: **A definir** (diferenciar `PENDING`/`PROCESSING` de `SENT`/`FAILED`/`SKIPPED`) | Não editável via API | Exclusão física antes de `notifications` (devido a `fk_notif_email_outbox_notification_scope` `ON DELETE RESTRICT`, `V20`). |
| `notifications` (`V17`, `V19`, `V20`) | Comunicação interna privada | **A definir com jurídico** | Apenas `read_at` via `PATCH /api/v1/notifications/{notificationId}/read` e `/read-all` | Exclusão física sob demanda (após `notification_email_outbox`). |
| `reminders` (`V19`) | Preferência do **Usuário** | Enquanto **Usuário** ativo / até exclusão pelo titular | `PUT /api/v1/reminders/{reminderId}` e `PATCH /api/v1/reminders/{reminderId}/toggle` | Exclusão física já suportada via `DELETE /api/v1/reminders/{reminderId}`. |
| `users` (`V2`, `V15`) | Identidade global + `BCrypt` | Enquanto houver vínculo/finalidade; pós-desativação: **A definir com jurídico** | Apenas `status` (`PATCH /api/v1/admin/users/{userId}/{deactivate\|reactivate}`), senha (`/api/v1/auth/change-password` e `/password-reset/confirm`) e `name` (via `PUT` de profissional — no escopo de academia apenas se sem vínculo em outra academia; `PUT /api/v1/students/{studentId}` atualiza apenas `students.name`, não `users.name`). `email` hoje é imutável via API. | Sem `DELETE` físico enquanto referenciado (`RESTRICT`/padrão). Usar **anonimização** (Seção 3). |
| `academies` (`V2`, `V4`) | Cadastro da **Academia** | Enquanto contrato ativo; pós-encerramento: **A definir com jurídico** | `PUT /api/v1/admin/academies/{academyId}` e `PATCH .../{deactivate\|reactivate}` | Sem `DELETE` físico enquanto houver filhos. |
| `academy_memberships` (`V2`) | **Vínculo** e papel | Preserva histórico na desativação; guarda final: **A definir com jurídico** | `PATCH .../{deactivate\|reactivate}` (profissional ou aluno) | Mantida para preservar FKs e trilha; desvincular/anonimizar apenas via `users`/`students`. |
| `students` (`V6`, `V8`, `V9`, `V12`) | Cadastro e contexto do **Aluno** (`observations` sensível) | Enquanto vínculo ativo; pós-desativação: **A definir com jurídico** | `PUT /api/v1/students/{studentId}` e `PATCH .../{training-goal\|training-context}` (nota: `PATCH /api/v1/students/{studentId}/{deactivate\|reactivate}` altera `academy_memberships`, não colunas de `students`) | Anonimizar `name`/`email`/`phone`/`training_goal`/`experience_level`/`availability`/`observations` (preservando FK para fichas/execuções/avaliações). |
| `assessments` (`V16`) | **Potencial dado sensível** (biometria, medidas e `observations`) | **A definir com jurídico** (avaliar base legal art. 11 e guarda mínima) | `PATCH /api/v1/assessments/{assessmentId}/{biometrics\|measurements\|observations}` (somente **Profissional**) | Em pedido de eliminação validado pela controladora: limpeza de `observations` (`NULL`) ou exclusão física seletiva (`ON DELETE RESTRICT` nas FKs de saída não impede deletar linhas de `assessments`). |
| `exercises` (`V10`, `V11`) | Catálogo técnico (sem PII) | Permanente enquanto referenciado por fichas/execuções | **Padrão:** `PUT /api/v1/admin/exercises/{exerciseId}`, `PATCH .../{video\|deactivate\|reactivate}`. **Personalizado:** `PUT /api/v1/exercises/{exerciseId}`, `PATCH .../{deactivate\|reactivate}` (sem `PATCH /video`). | Desativação lógica (`deactivate`). Não contém PII. |
| `workout_plans` (`V12`, `V13`) | **Ficha de Treino** (`notes` até 2000 chars) | **A definir com jurídico** (preserva histórico após `ARCHIVED`) | `PUT /api/v1/workout-plans/{workoutPlanId}`, `PATCH .../release`, `PATCH .../archive` | Mantida vinculada ao `student_id` anonimizado; revisar `notes` se contiverem PII textual livre. |
| `workout_days` (`V12`, `V13`) | **Divisão de Treino** (`notes` até 500 chars) | Acompanha `workout_plans` | `PUT`/`DELETE` em `/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}` e `PATCH .../days/reorder` (exclusão bloqueada com `422` se houver `prescribed_exercises`, além de `workout_sessions` `ON DELETE RESTRICT`) | Revisar `notes` se contiverem PII; exclusão física só sem prescrições nem sessões vinculadas. |
| `prescribed_exercises` (`V12`) | Prescrição detalhada | Acompanha `workout_days` | `PUT`/`DELETE` em `.../exercises/{prescribedExerciseId}`, `PATCH .../exercises/reorder` e `PATCH .../exercises/{prescribedExerciseId}/move` (`ON DELETE SET NULL` em `executed_exercises.prescribed_exercise_id`) | Revisar `notes` se contiverem PII. |
| `workout_sessions` (`V13`) | Execução real (imutável após `COMPLETED`/`CANCELLED`) | **A definir com jurídico** | Imutável após encerramento (`EVO-02`); em `IN_PROGRESS`, apenas `complete`/`cancel` | Em anonimização, permanece vinculada ao `student_id` anonimizado; revisar `notes` se contiverem PII. |
| `executed_exercises` (`V13`) | Exercício executado | Acompanha `workout_sessions` | Apenas em sessão `IN_PROGRESS` (`PATCH .../exercises/{executedExerciseId}`; `DELETE` apenas para exercícios avulsos — prescritos retornam `422` e devem usar `SKIPPED`) | Revisar `notes` se contiverem PII. |
| `executed_sets` (`V13`) | Série executada | Acompanha `executed_exercises` | Apenas em sessão `IN_PROGRESS` (`PUT`/`DELETE` em `.../sets/{setId}`) | Revisar `notes` se contiverem PII. |
| `administrative_audit_events` (`V5`, `V7`) | Auditoria *append-only* (`@Immutable`) sem PII direta | **A definir com jurídico** | Imutável na camada de aplicação (nunca editável) | **Não apagar** em anonimização comum (contém apenas UUIDs, `occurred_at`, origem, `target_type` e ação). |

---

## 2. Correção de dados: o que já existe vs lacunas

### Já suportado no MVP
- **Profissional (no Escopo de Academia):**
  - Corrige cadastro e contexto de treino do **Aluno** (`PUT /api/v1/students/{studentId}`, `PATCH .../training-goal`, `PATCH .../training-context`).
  - Corrige métricas e observações de **Avaliações Físicas** (`PATCH /api/v1/assessments/{assessmentId}/{biometrics|measurements|observations}`).
  - Corrige fichas/divisões/prescrições (`PUT`/`PATCH`/`DELETE` conforme regras de estado) e dados de outros **Profissionais** (`PUT /api/v1/professionals/{membershipId}`).
- **Aluno / Usuário autenticado:**
  - Altera a própria senha (`/api/v1/auth/change-password`, `/password-reset/request` + `/confirm`).
  - Gerencia seus próprios lembretes (`PUT`/`PATCH toggle`/`DELETE /api/v1/reminders/{reminderId}`).
  - Marca suas notificações como lidas (`/api/v1/notifications/{notificationId}/read`, `/read-all`).
  - Corrige/remove exercícios extras e séries apenas enquanto a sessão está `IN_PROGRESS`.
- **Administrador da Plataforma:**
  - Atualiza dados da **Academia** (`PUT /api/v1/admin/academies/{academyId}`), **Exercícios Padrão** (`/api/v1/admin/exercises/{exerciseId}`), **Profissionais** e estado de contas globais (`deactivate`/`reactivate`).

### Lacunas conhecidas (evoluções futuras antes ou após MVP)
- Não existe endpoint de **alteração de `email`** (hoje `users.email` é imutável via API; exige fluxo com revalidação de posse).
- Não existe **autoedição cadastral pelo Aluno** (hoje solicita correção ao **Profissional** da **Academia**).
- Não existe endpoint de **exportação / portabilidade** dos dados do titular.
- Não existe endpoint de **anonimização / eliminação automatizada** nem job agendado de limpeza para `revoked_access_tokens`, `activation_tokens` e `password_reset_tokens` (atualmente apenas o método `RevokedAccessTokenRepository.deleteExpired` existe no código).

---

## 3. Estratégia de exclusão e anonimização (compatível com `V1`–`V20`)

Como praticamente todas as foreign keys do banco usam `ON DELETE RESTRICT` (ou padrão PostgreSQL `NO ACTION`), o **padrão recomendado** para solicitações de eliminação de titular (LGPD, art. 18, VI) quando houver necessidade de preservar integridade histórica ou obrigação legal da **Academia** é a **anonimização irreversível in-place** — e **não** `DELETE FROM users`.

### Regras de integridade obrigatórias ao anonimizar
1. **`users` (`V2`, `V15`):**
   - `uq_users_email_lower` exige unicidade case-insensitive: usar `'anonymized-' || id || '@deleted.invalid'`.
   - `chk_users_active_password` exige `password_hash IS NOT NULL` quando `status = 'ACTIVE'`: definir `status = 'INACTIVE'`, `password_hash = NULL` e `token_version = token_version + 1` (revoga imediatamente todos os JWTs emitidos).
   - **Guarda obrigatória:** aplicar `AND platform_admin = FALSE` para impedir anonimização acidental de contas **Administrador da Plataforma** (que exigem procedimento governado separado).
2. **`students` (`V6`, `V8`, `V9`, `V12`):**
   - Sobrescrever `name = 'Aluno anonimizado'`, `email = 'anonymized-' || user_id || '@deleted.invalid'` e anular `phone`, `training_goal`, `experience_level`, `availability`, `observations` (`NULL`).
   - *Atenção:* não gravar strings vazias em `observations` (boa prática operacional; `students.observations` não possui `CHECK` no banco, ao contrário de `assessments.observations`).
3. **`assessments` (`V16`):**
   - `chk_assessments_observations_not_blank` proíbe string vazia/em branco: se optar por manter métricas numéricas anonimizadas, definir `observations = NULL`.
   - Se a controladora ordenar eliminação integral da avaliação, `DELETE FROM assessments` é permitido porque nenhuma tabela referencia `assessments(id)`.
4. **Tokens e comunicações privadas (`V3`, `V14`, `V15`, `V17`–`V20`):**
   - Excluir `notification_email_outbox` **antes** de `notifications` (`fk_notif_email_outbox_notification_scope` `ON DELETE RESTRICT` em `V20`).
   - Excluir `reminders`, `activation_tokens`, `password_reset_tokens` e `revoked_access_tokens` do `user_id`.
5. **Textos livres residuais (`notes`):**
   - Inspecionar manualmente `workout_plans.notes`, `workout_days.notes`, `prescribed_exercises.notes`, `workout_sessions.notes`, `executed_exercises.notes` e `executed_sets.notes` caso o titular ou o profissional tenha inserido dados identificáveis ou de saúde fora dos campos estruturados.
6. **Auditoria (`administrative_audit_events`):**
   - Preservar intacta (`actor_user_id` e `target_id` tornam-se UUIDs opacos após anonimização de `users`).
7. **Backups (`SEG-09` / `DEP-03`):**
   - Registros anonimizados/excluídos podem persistir temporariamente em cópias de backup até o vencimento do ciclo de rotação (**A definir em `DEP-03`**). Em eventual *restore*, reaplicar solicitações pendentes conforme [BACKUPS_E_RESTAURACAO.md](BACKUPS_E_RESTAURACAO.md).

---

## 4. Runbook operacional manual (PostgreSQL)

> [!CAUTION]
> **Uso restrito a operadores autorizados após validação formal da identidade e aprovação da Controladora.**
> Sempre faça backup/verificação prévia, teste com `ROLLBACK` antes de `COMMIT` e **nunca** execute com PII em texto claro em logs de auditoria ou chamados.

### 4.1 Limpeza técnica de tokens efêmeros expirados (sem impacto de negócio)

```sql
BEGIN;

DELETE FROM revoked_access_tokens
WHERE expires_at <= NOW();

-- Expurgo apenas de tokens já expirados (independente de used_at/revoked_at).
-- Se após definir janela mínima também desejar incluir tokens encerrados antes da expiração:
--   WHERE expires_at <= NOW() OR used_at IS NOT NULL OR revoked_at IS NOT NULL
DELETE FROM activation_tokens
WHERE expires_at <= NOW();

DELETE FROM password_reset_tokens
WHERE expires_at <= NOW();

-- Conferir contagens antes de confirmar:
-- COMMIT;
ROLLBACK;
```

### 4.2 Anonimização irreversível de um **Usuário** (`:target_user_id`)

```sql
BEGIN;

-- 1. Desativar vínculos (preserva FKs)
UPDATE academy_memberships
SET active = FALSE,
    deactivated_at = COALESCE(deactivated_at, NOW()),
    updated_at = GREATEST(updated_at, NOW())
WHERE user_id = :'target_user_id'
  AND active = TRUE;

-- 2. Remover tokens efêmeros, lembretes e notificações (ordem respeitando FK composta V20)
-- Se MAIL_ENABLED=true, verificar/aguardar linhas PENDING/PROCESSING antes do DELETE na outbox.
DELETE FROM activation_tokens WHERE user_id = :'target_user_id';
DELETE FROM password_reset_tokens WHERE user_id = :'target_user_id';
DELETE FROM revoked_access_tokens WHERE user_id = :'target_user_id';
DELETE FROM reminders WHERE user_id = :'target_user_id';
DELETE FROM notification_email_outbox WHERE recipient_user_id = :'target_user_id';
DELETE FROM notifications WHERE recipient_user_id = :'target_user_id';

-- 3. Limpar dados pessoais e sensíveis de alunos vinculados (respeita chk_assessments_timestamps)
UPDATE assessments
SET observations = NULL,
    updated_at = GREATEST(created_at, updated_at, NOW())
WHERE student_id IN (SELECT id FROM students WHERE user_id = :'target_user_id')
  AND observations IS NOT NULL;

UPDATE students
SET name = 'Aluno anonimizado',
    email = 'anonymized-' || user_id::text || '@deleted.invalid',
    phone = NULL,
    training_goal = NULL,
    experience_level = NULL,
    availability = NULL,
    observations = NULL,
    updated_at = GREATEST(updated_at, NOW())
WHERE user_id = :'target_user_id';

-- 4. Anonimizar identidade global e invalidar JWTs imediatamente (guarda contra platform_admin)
UPDATE users
SET name = 'Usuário anonimizado',
    email = 'anonymized-' || id::text || '@deleted.invalid',
    password_hash = NULL,
    status = 'INACTIVE',
    token_version = token_version + 1,
    updated_at = GREATEST(updated_at, NOW())
WHERE id = :'target_user_id'
  AND platform_admin = FALSE;

-- Opcional (somente se a Controladora solicitar eliminação integral das avaliações):
-- DELETE FROM assessments WHERE student_id IN (SELECT id FROM students WHERE user_id = :'target_user_id');

-- Conferir linhas afetadas e revisar campos `notes` livres antes de confirmar:
-- COMMIT;
ROLLBACK;
```

---

## 5. Checklist antes de entrar em produção

- [ ] Definir prazos numéricos de retenção com assessoria jurídica para `students`, `assessments`, `workout_plans`, `workout_sessions`, `notifications`, `notification_email_outbox` e `administrative_audit_events`.
- [ ] Formalizar canal e SLA de atendimento ao titular (alinhado ao Encarregado/DPO em `PRIVACIDADE_E_DADOS.md`).
- [ ] Definir política de rotação e restauração de backups ([BACKUPS_E_RESTAURACAO.md](BACKUPS_E_RESTAURACAO.md) / `DEP-03`) e procedimento de reaplicação de anonimizações pós-*restore*.
- [ ] Avaliar implementação futura de job agendado *fail-closed* para limpeza de `revoked_access_tokens` (reaproveitando `RevokedAccessTokenRepository.deleteExpired`), `activation_tokens` e `password_reset_tokens`.
- [ ] Avaliar fluxo futuro de alteração de e-mail, exportação/portabilidade e anonimização auditada via API.
