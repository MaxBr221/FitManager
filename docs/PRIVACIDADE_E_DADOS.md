# FitManager | Política de Privacidade e Tratamento de Dados

> [!IMPORTANT]
> **Status do documento:** Enquadramento técnico-operacional pré-produção alinhado à **LGPD (Lei nº 13.709/2018)**.
> **Não substitui assessoria jurídica.** Antes da entrada em produção ou abertura a **Academias** reais, os campos marcados como **A definir** devem ser preenchidos e o texto deve ser revisado por profissional jurídico responsável.

Este documento descreve, com base no código e no schema PostgreSQL atuais (migrations `V1`–`V20`), quais dados o **FitManager** coleta, com quais finalidades, quem pode acessá-los, quais salvaguardas técnicas já estão implementadas e quais decisões permanecem pendentes em `SEG-08`, `SEG-09`, `SEG-10` e `DEP-04`.

O vocabulário segue [GLOSSARY.md](../GLOSSARY.md).

---

## 1. Papéis no tratamento (LGPD)

| Papel LGPD | Definição prevista no FitManager | Dados de identificação |
| :--- | :--- | :--- |
| **Controlador** | Em regra, cada **Academia** em relação aos dados pessoais de seus **Alunos** e **Profissionais** geridos no respectivo **Escopo de Academia**; a operadora do FitManager atua como controladora apenas nos cadastros próprios da plataforma (ex.: gestão global de contas e **Academias**). | **A definir** (razão social, CNPJ e endereço antes de produção). |
| **Operador** | Operadora técnica da plataforma FitManager ao hospedar e processar **Recursos Privados de Academia** sob instrução de cada **Academia**. | **A definir** (contrato de operador/DPA antes de produção). |
| **Encarregado (DPO)** | Canal de atendimento aos titulares e à ANPD. | **A definir** (nome e e-mail do canal antes de produção). |
| **Titular** | **Aluno**, **Profissional** ou **Usuário** cuja identidade ou registro é tratado na plataforma. | — |

---

## 2. Inventário real de dados (19 tabelas PostgreSQL, `V1`–`V20`)

### 2.1 Identidade, autenticação e segurança de acesso

| Tabela | Dados relevantes | Natureza | Finalidade |
| :--- | :--- | :--- | :--- |
| `users` (`V2`, `V15`) | `id`, `name`, `email` (único `LOWER(email)`), `password_hash` (`BCrypt`), `status`, `platform_admin`, `token_version`, `created_at`, `updated_at` | Dado pessoal + credencial protegida | Autenticação, controle de estado da conta e revogação global de JWTs (`ADR-0002`). |
| `academies` (`V2`, `V4`) | `id`, `name`, `email`, `phone`, `address`, `active`, `created_at`, `updated_at` | Dado cadastral/contato organizacional | Identificação operacional de cada **Academia**. |
| `academy_memberships` (`V2`) | `id`, `user_id`, `academy_id`, `role` (`PROFESSIONAL`/`STUDENT`), `active`, `created_at`, `updated_at`, `deactivated_at` | Vínculo de autorização | Determinação do **Escopo de Academia** e do papel do **Usuário** (`ADR-0001`). |
| `activation_tokens` (`V3`) | `id`, `token_hash` (`SHA-256`, nunca token bruto), `user_id`, `expires_at`, `used_at`, `revoked_at`, `created_at` | Credencial temporária | Fluxo de **Convite de Ativação** de uso único (`AUT-02`). |
| `password_reset_tokens` (`V14`) | `id`, `token_hash` (`SHA-256`), `user_id`, `expires_at`, `used_at`, `revoked_at`, `created_at` | Credencial temporária | Recuperação de senha de uso único (`AUT-10`). |
| `revoked_access_tokens` (`V15`) | `jti`, `user_id`, `expires_at`, `revoked_at` | Metadado de segurança | Revogação individual de JWT no logout (`AUT-11`). |
| `administrative_audit_events` (`V5`, `V7`, `V21`) | `id`, `occurred_at`, `actor_user_id`, `origin`, `academy_id` (nulo apenas para `target_type = 'USER'`), `action`, `target_type` (`ACADEMY`/`MEMBERSHIP`/`WORKOUT_PLAN`/`USER`), `target_id` | Auditoria sem PII direta | Rastreabilidade *append-only* na camada de aplicação (`@Immutable`) de ações administrativas, fichas de treino e contas globais (`ACA-06`, `SEG-10`; sem trigger/REVOKE ou FK de `academy_id` em `V5`). |

### 2.2 Cadastro de alunos e acompanhamento físico

| Tabela | Dados relevantes | Natureza | Finalidade |
| :--- | :--- | :--- | :--- |
| `students` (`V6`, `V8`, `V9`) | `academy_id`, `membership_id`, `user_id`, `name`, `email`, `phone` (opcional), `training_goal` (opcional), `experience_level` (opcional), `availability` (opcional), `observations` (opcional, até 1000 chars), timestamps | Dado pessoal; `observations` pode conter informação sensível relacionada a saúde/restrições | Gestão cadastral e contexto de treino pelo **Profissional**. |
| `assessments` (`V16`) | `academy_id`, `student_id`, `author_user_id`, `assessed_on`, `weight_kg`, `height_cm`, `body_fat_percent`, circunferências corporais (`neck_cm`, `chest_cm`, `waist_cm`, `abdomen_cm`, `hip_cm`, braços, coxas, panturrilhas), `observations` (opcional, até 2000 chars), timestamps | **Potencial dado pessoal sensível** (biometria, medidas corporais e saúde — LGPD art. 5º, II) | Acompanhamento corporal opcional pelo **Profissional** e consulta de métricas pelo próprio **Aluno** (sem `observations`). |

### 2.3 Biblioteca, fichas e execução de treinos

| Tabela | Dados relevantes | Natureza | Finalidade |
| :--- | :--- | :--- | :--- |
| `exercises` (`V10`, `V11`) | `academy_id` (nulo para **Exercício Padrão**), nome, atributos técnicos, URL opcional YouTube/Vimeo | Dado técnico (sem PII) | Catálogo global ou **Exercício Personalizado** da **Academia**. |
| `workout_plans` (`V12`) | `academy_id`, `student_id`, `created_by_user_id`, metadados, objetivo, vigência, `notes` (opcional, até 2000 chars), status (`DRAFT`/`RELEASED`/`ARCHIVED`), `source_plan_id` | **Recurso Privado de Academia** | Prescrição individualizada e histórico de fichas. |
| `workout_days` (`V12`) | `academy_id`, `workout_plan_id`, `division_code`, título, ordem, `notes` (opcional, até 500 chars) | **Recurso Privado de Academia** | Organização das **Divisões de Treino**. |
| `prescribed_exercises` (`V12`) | `academy_id`, `workout_day_id`, `exercise_id`, séries, repetições, carga sugerida, descanso, observações | **Recurso Privado de Academia** | Prescrição detalhada do **Profissional**. |
| `workout_sessions` (`V13`) | `academy_id`, `student_id`, `workout_plan_id`, `workout_day_id`, status (`IN_PROGRESS`/`COMPLETED`/`CANCELLED`), horários e observações | Dado comportamental/atividade física vinculado ao **Aluno** | Registro histórico e imutável após encerramento (`EVO-02`). |
| `executed_exercises` (`V13`) | `academy_id`, `workout_session_id`, snapshot da prescrição, status, observações | Registro de treino do **Aluno** | Separação entre prescrição e execução real (`EVO-04`). |
| `executed_sets` (`V13`) | `academy_id`, `executed_exercise_id`, ordem, repetições, carga realizada, conclusão, observações | Registro de treino do **Aluno** | Evolução de cargas e séries (`EVO-06`). |

### 2.4 Notificações e lembretes

| Tabela | Dados relevantes | Natureza | Finalidade |
| :--- | :--- | :--- | :--- |
| `notifications` (`V17`, `V19`) | `academy_id`, `recipient_user_id`, `type`, referência, `title`, `message`, `read_at`, `created_at` | Comunicação interna privada | Avisos de ficha liberada/atualizada e lembretes configurados pelo **Usuário**. |
| `notification_email_outbox` (`V18`, `V20`) | `id`, `notification_id`, `academy_id`, `recipient_user_id`, `status`, `attempt_count`, `next_attempt_at`, `locked_at`, `sent_at`, `last_error_code`, `created_at`, `updated_at` | Fila transacional (sem corpo de e-mail salvo) | Entrega assíncrona de e-mail quando `MAIL_ENABLED=true` (`NOT-03`). |
| `reminders` (`V19`) | `academy_id`, `user_id`, `title`, `message`, `days_of_week_mask`, `time_of_day`, `timezone`, `enabled`, `send_email`, `next_trigger_at`, `last_triggered_at`, timestamps | Preferência do **Usuário** | Disparo recorrente de lembretes quando `REMINDERS_ENABLED=true` (`NOT-04`). |

> [!NOTE]
> Não são coletados no MVP: CPF, RG, endereço residencial do **Aluno**, dados bancários/cartão, geolocalização, arquivos de vídeo ou dados de *wearables*.

---

## 3. Bases legais e minimização (LGPD — revisão jurídica pendente)

| Categoria | Base legal sugerida para avaliação jurídica | Diretriz de minimização aplicada no produto |
| :--- | :--- | :--- |
| Identidade e acesso (`users`, `academy_memberships`, tokens) | Execução de contrato / procedimentos preliminares (art. 7º, V) e legítimo interesse de segurança (art. 7º, IX). | Sem autocadastro aberto; tokens gravados apenas como hash `SHA-256`; senhas apenas em `BCrypt`. |
| Cadastro e contexto do **Aluno** (`students`) | Execução de contrato de prestação de serviços da **Academia** (art. 7º, V). | `phone`, `training_goal`, `experience_level`, `availability` e `observations` são opcionais (`REGRAS_DE_NEGOCIO.md` §3.5). |
| **Avaliação Física** (`assessments`) e `students.observations` | **A definir com jurídico** — quando envolver dados de saúde/biometria, avaliar consentimento específico e destacado (art. 11, I) ou hipótese aplicável do art. 11, II. | Módulo opcional (`REGRAS_DE_NEGOCIO.md` §8.1); `observations` nunca é retornada ao **Aluno** em `/api/v1/students/me` nem `/api/v1/students/me/assessments` (`/comparison`). |
| Fichas e execuções de treino | Execução de contrato (art. 7º, V). | Separação estrutural entre prescrição e execução; histórico preservado em inativações. |
| Notificações e lembretes | Execução de contrato / solicitação do titular (art. 7º, V). | E-mail (`MAIL_ENABLED`) e lembretes (`REMINDERS_ENABLED`) nascem desligados por padrão (*fail-closed*). |
| Auditoria administrativa (`administrative_audit_events`) | Cumprimento de obrigação / exercício regular de direitos / segurança (art. 7º, VI e IX). | Registro *append-only* na camada de aplicação (`@Immutable`) apenas com UUIDs, origem e ação, **sem PII direta**. |

---

## 4. Matriz de acesso por papel

| Recurso | **Aluno** | **Profissional** (no **Escopo de Academia**) | **Administrador da Plataforma** |
| :--- | :--- | :--- | :--- |
| Próprios dados cadastrais (`/api/v1/students/me`) | Leitura (sem `observations`) | N/A | Sem acesso (`403`, `ADR-0001`) |
| Cadastro e `observations` de **Alunos** | Sem acesso (`403`) | Leitura e escrita apenas da própria **Academia** | Sem acesso (`403`) |
| **Avaliações Físicas** | Próprias métricas (`/api/v1/students/me/assessments` e `/comparison`, sem `observations`) | Leitura e escrita apenas da própria **Academia** | Sem acesso (`403`) |
| **Fichas de Treino** | Apenas ficha `RELEASED` vigente (somente leitura) | Criação, edição, liberação, arquivamento e histórico na própria **Academia** | Sem acesso (`403`) |
| **Sessões**, exercícios e séries executadas | Próprios registros | Leitura apenas dos **Alunos** da própria **Academia** | Sem acesso (`403`) |
| Notificações e lembretes | Próprios registros | Próprios registros no **Escopo de Academia** | Sem acesso (`403`) |
| **Exercícios Padrão** | Leitura | Leitura | Curadoria global (`/api/v1/admin/exercises`) |
| **Exercícios Personalizados** | Leitura apenas da própria **Academia** | Leitura e escrita apenas da própria **Academia** | Sem acesso (`403`) |
| **Academias** (cadastro e visão consolidada) | Sem acesso (`403`) | Visão consolidada da própria **Academia** (`/api/v1/academy/overview`, dados cadastrais e contadores agregados) | Gestão global (`/api/v1/admin/academies/**`) |
| Contas globais (`users`) e vínculos de **Profissionais** | Sem acesso (`403`) | Gestão de **Profissionais** da própria **Academia** (`/api/v1/professionals/**`) | Gestão global de contas (`/api/v1/admin/users/**`) e vínculos (`/api/v1/admin/academies/{academyId}/professionals/**`) |
| Auditoria administrativa (`administrative_audit_events`) | Sem acesso (`403`) | Sem acesso (`403`) | Leitura por **Academia** (`/api/v1/admin/academies/{academyId}/audit-events`) |

---

## 5. Compartilhamento e fluxos externos

- **Sem venda ou compartilhamento comercial de dados** com terceiros.
- **Servidor SMTP externo (opcional — `NOT-03`):** ativado apenas quando `MAIL_ENABLED=true`. Recebe destinatário (`users.email`), assunto (`"[FitManager] " + title`), mensagem completa da notificação/lembrete (`notifications.message`, até `500` chars em notificações de ficha e até `280` chars em lembretes) e, apenas quando `APP_PUBLIC_URL` está configurado, link para `/aluno/ficha` ou `/aluno/notificacoes`; STARTTLS obrigatório e verificação de identidade do servidor habilitados por padrão (`application.yml`).
- **Vídeos demonstrativos (YouTube / Vimeo — `EXE-04` / `ALP-04`):** apenas a URL validada (allowlist HTTPS) é armazenada no banco. Ao expandir um vídeo no navegador, o player incorporado é carregado diretamente do provedor externo (sujeito às políticas de privacidade do YouTube/Vimeo), **sem envio de dados do Aluno pelo backend**.
- **Persistência no navegador (`AUT-06`):** o frontend armazena apenas o JWT e o `selectedAcademyId` em `sessionStorage` (escopo da aba, limpo no logout ou ao encerrar a aba). Não utiliza cookies de rastreamento nem analytics de terceiros.

---

## 6. Medidas técnicas de segurança já implementadas

- **Isolamento multi-academia (`SAAS-01`..`SAAS-03`, `ADR-0001`):** `academy_id` em todas as tabelas privadas, FKs compostas (incluindo `notification_email_outbox` em `V20`), resolução server-side do **Escopo de Academia**, `404` anti-enumeração e suítes automatizadas (`AcademyScopingArchitectureTest`, `CrossAcademyDataIsolationIntegrationTest`).
- **Autenticação e revogação (`AUT-01`..`AUT-11`, `ADR-0002`):** senhas com `BCrypt` (`AUTH_BCRYPT_STRENGTH` configurável, `10..31`), tokens de ativação e reset armazenados somente em hash `SHA-256`, JWT HS256 *fail-closed*, logout individual por `jti` e invalidação global por `token_version`.
- **Autorização e propriedade (`SEG-01`, `SEG-02`):** `@EnableMethodSecurity`, `anyRequest().authenticated()` *fail-closed*, validação de propriedade horizontal/pai-filho no backend e cobertura em `BackendPermissionEnforcementIntegrationTest` e `ResourceOwnershipIntegrationTest`.
- **Validação e limites de entrada (`SEG-03`):** `@Valid` e `@Size` em DTOs, limites HTTP/multipart em `application.yml` e filtro `RequestSizeLimitFilter` (`413 Payload Too Large`).
- **Gestão de segredos e CORS (`SEG-04`, `SEG-05`):** configuração *fail-closed* fora de `dev`, `.gitignore`/`.dockerignore` endurecidos, `NoSecretsInRepositoryTest`, job `secrets` no CI e CORS restrito a origens explícitas (`CORS_ALLOWED_ORIGINS`).
- **Privacidade em logs (`INF-11`, `SEG-06`):** log estruturado JSON com `SensitiveDataMasker` (tokens, JWTs crus, senhas, CPF, contatos, observações e e-mails mascarados), `toString()` customizado em `record`s com PII/segredos e guarda ASM `LoggingPrivacyArchitectureTest`.

### Controles ainda pendentes antes de produção

- **Retenção, correção e exclusão/anonimização (`SEG-08`):** política operacional e runbook SQL definidos em [RETENCAO_CORRECAO_EXCLUSAO.md](RETENCAO_CORRECAO_EXCLUSAO.md); prazos finais de dados de negócio/saúde seguem **A definir com jurídico** antes de produção.
- **Backups e restauração (`SEG-09`):** plano operacional e runbook em [BACKUPS_E_RESTAURACAO.md](BACKUPS_E_RESTAURACAO.md); criptografia gerenciada, frequência e retenção final em produção ficam **A definir em `DEP-03`**.
- **Auditoria ampliada (`SEG-10`):** concluída com `V21` cobrindo ciclo de vida de **Fichas de Treino** (`WORKOUT_PLAN_*`) e contas globais (`USER_DEACTIVATED`/`USER_REACTIVATED`), consultáveis em `GET /api/v1/admin/audit-events` (sem PII nem conteúdo textual).
- **Transporte HTTPS/TLS e ambiente de produção (`DEP-01`..`DEP-04`):** encerramento TLS e proteção de rede em produção.

---

## 7. Direitos dos titulares (LGPD, art. 18)

O FitManager deverá viabilizar, sob validação de identidade e por meio da **Academia** controladora (ou diretamente pelo canal do Encarregado — **A definir**):

1. Confirmação da existência de tratamento e acesso aos dados (já parcialmente disponível em `/aluno` e `/aluno/avaliacoes`).
2. Correção de dados incompletos, inexatos ou desatualizados (já suportada para cadastro pelo **Profissional**).
3. Anonimização, bloqueio ou eliminação de dados desnecessários, excessivos ou tratados em desconformidade — estratégia operacional e runbook em [RETENCAO_CORRECAO_EXCLUSAO.md](RETENCAO_CORRECAO_EXCLUSAO.md); prazos finais **A definir com jurídico**.
4. Portabilidade, revogação de consentimento (quando aplicável) e informação sobre compartilhamento — lacunas mapeadas em [RETENCAO_CORRECAO_EXCLUSAO.md](RETENCAO_CORRECAO_EXCLUSAO.md).

No estado atual do MVP, a desativação de **Usuário**, **Vínculo** ou **Aluno** bloqueia imediatamente o acesso (`401`/`403`) sem apagar fisicamente registros históricos (`REGRAS_DE_NEGOCIO.md` §2.5, §3.4 e §10.1).

---

## 8. Governança e evolução deste documento

- **Versão:** `0.1` (pré-produção — `SEG-07`, `2026-12-24`).
- **Atualização obrigatória** sempre que:
  - novas colunas ou tabelas com dados pessoais/sensíveis forem criadas via migration Flyway;
  - integrações externas (SMTP, pagamentos em `SAAS-06`, IA em `IA-01`..`IA-06`) forem habilitadas;
  - prazos de retenção/exclusão (`SEG-08`) ou dados de Controlador/Encarregado forem formalizados.
