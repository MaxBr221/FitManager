# FitManager Backend

API REST do FitManager (monólito modular em Java 21 LTS + Spring Boot 3.5.7 + Maven).

## Versões adotadas

- Java: `21` LTS (ambiente verificado com `21.0.9`)
- Spring Boot: `3.5.7` (Web, Security `6.5.6`, OAuth2 Resource Server / Nimbus JWT, Validation, Data JPA, Actuator, Test)
- Banco de dados: PostgreSQL `16` (`postgres:16-alpine` em desenvolvimento, porta `5435`, banco `fitmanager`)
- Migrations: Flyway `11.7.2` (`flyway-core` + `flyway-database-postgresql` gerenciados pelo Spring Boot `3.5.7`)
- Maven: `3.9.12` (Maven Wrapper `3.3.4` em `./mvnw` e `.\mvnw.cmd`)
- OpenAPI / Swagger UI: `springdoc-openapi` `2.8.14` (`springdoc-openapi-starter-webmvc-ui`, alinhado ao Spring Boot `3.5.7`)
- Testes e cobertura: JUnit 5 + Mockito + Testcontainers `1.21.4` (`postgresql`, requer Docker em execução) + JaCoCo `0.8.14` (`jacoco-maven-plugin`)

## Configuração de ambiente e banco

- A configuração base (`application.yml`) é *fail-closed* e exige `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` e `JWT_SECRET` (mínimo de 32 bytes UTF-8 para HS256, com `JWT_EXPIRATION` padrão `1h` e `JWT_ISSUER` padrão `fitmanager-api`, além de `AUTH_BCRYPT_STRENGTH` padrão `10` na faixa `10..31` para `BCryptPasswordEncoder`), com suporte opcional a `.env` local (`spring.config.import` a partir da pasta atual ou da raiz `../.env`).
- O perfil `dev` (`application-dev.yml`) define os defaults locais para desenvolvimento; o template seguro das variáveis está em [../.env.example](../.env.example).
- Migrations SQL ficam em `src/main/resources/db/migration/` com `validate-on-migrate: true`, `baseline-on-migrate: false` e `ddl-auto: validate`. Após `V1__init.sql` (baseline), `V2__create_identity_schema.sql` (`AUT-01`), `V3__create_activation_tokens_schema.sql` (`AUT-02`), `V4__add_academy_profile_columns.sql` (`ACA-01`), `V5__create_administrative_audit_events.sql` (`ACA-06`), `V6__create_students_schema.sql` (`ALU-01`, tabela privada `students`), `V7__add_student_lifecycle_audit_actions.sql` (`ALU-05`, ações `STUDENT_DEACTIVATED`/`STUDENT_REACTIVATED`), `V8__add_student_training_goal.sql` (`ALU-06`, coluna opcional `training_goal`), `V9__add_student_training_context.sql` (`ALU-07`, colunas opcionais `experience_level`, `availability` e `observations`), `V10__create_exercises_schema.sql` (`EXE-01`, tabela `exercises` para catálogo global compartilhado e personalizado por academia), `V11__seed_standard_exercises.sql` (`EXE-02`, carga inicial idempotente de 28 exercícios padrão globais) e `V12__create_workout_plans_schema.sql` (`TRE-01`, tabelas privadas `workout_plans`, `workout_days` e `prescribed_exercises` com FKs compostas por `academy_id`, índice único parcial para ficha `RELEASED` e posições `DEFERRABLE`), timestamps seguem padrão `UTC` (`TIMESTAMPTZ` no PostgreSQL e `hibernate.jdbc.time_zone: UTC`).
- Tratamento de erros HTTP padronizado em RFC 9457 (`ProblemDetail` com `timestamp` em UTC e sem exposição de stacktraces ou `rejectedValue`) via `GlobalExceptionHandler` e exceções base em `com.fitmanager.common.exception` (`BadRequestException`, `ResourceNotFoundException`, `ConflictException`, `BusinessRuleException`, `ForbiddenException`, `UnauthorizedException`, além de `AccessDeniedException` para `@PreAuthorize`).
- Documentação OpenAPI 3 / Swagger UI (`OpenApiConfig` em `com.fitmanager.common.config`): metadados da `FitManager API` (`v1`) e esquema de segurança `bearerAuth` (`HTTP` `bearer` `JWT`). Os endpoints `/v3/api-docs` e `/swagger-ui.html` (`/swagger-ui/index.html`) ficam desabilitados por padrão (*fail-closed*, sobrescrita via `OPENAPI_ENABLED`) e habilitados automaticamente no perfil `dev`.
- Containerização local (`INF-09`): [Dockerfile](./Dockerfile) multi-estágio (`eclipse-temurin:21-jdk-alpine` compilando via `./mvnw` + `eclipse-temurin:21-jre-alpine`, usuário não-root `fitmanager`) orquestrado pelo perfil opcional `fullstack` do [../docker-compose.yml](../docker-compose.yml), conectando ao serviço `postgres:5432` na rede Compose com healthcheck em `/actuator/health`.
- Logs estruturados sem dados sensíveis (`INF-11`): [logback-spring.xml](./src/main/resources/logback-spring.xml) + `com.fitmanager.common.logging` emitem JSON estruturado nativo do Spring Boot `3.5` (`FitManagerStructuredLogFormatter`) fora do perfil `dev` e formato legível com `requestId` em `dev` (alternável via `LOG_FORMAT`). `SensitiveDataMasker` mascara tokens (`Bearer`/`Basic`), credenciais (`password`/`senha`/`secret`/`token`/`jwt`/`apiKey`/`cookie`), CPF e e-mails em mensagens, stacktraces e MDC/chaves; `RequestLoggingFilter` valida/propaga `X-Request-Id` e registra metadados seguros por requisição (`/actuator/health` em `DEBUG`).

## Execução local

Com Java `21` instalado e o PostgreSQL em execução (na raiz, `docker compose up -d --wait` exige `.env` ou `POSTGRES_PASSWORD` definida na sessão):

- **Com `.env` configurado na raiz** (`../.env` importado automaticamente):
  - Linux / macOS / Git Bash: `./mvnw spring-boot:run`
  - Windows PowerShell: `.\mvnw.cmd spring-boot:run`
- **Sem `.env` local** (apenas contra um PostgreSQL já inicializado na porta `5435` com usuário/senha padrão `fitmanager` — por exemplo, subindo o Compose com `POSTGRES_PASSWORD=fitmanager` na sessão; note que o exemplo `../.env.example` usa outro placeholder):
  - Linux / macOS / Git Bash: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
  - Windows PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`

Endpoints disponíveis após inicializar (`SERVER_PORT` padrão `8080`):

- Healthcheck: `http://localhost:8080/actuator/health`
- Swagger UI (perfil `dev` ou `OPENAPI_ENABLED=true`): `http://localhost:8080/swagger-ui.html`
- OpenAPI 3 JSON: `http://localhost:8080/v3/api-docs`

## Testes e empacotamento

Os testes de integração usam Testcontainers e exigem Docker em execução. O roteiro completo da raiz está em [../README.md](../README.md).

- **Executar suíte completa:**
  - Linux / macOS / Git Bash: `./mvnw test` (ou `./mvnw clean test`)
  - Windows PowerShell: `.\mvnw.cmd test` (ou `.\mvnw.cmd clean test`)
- **Executar somente testes unitários/slice sem Docker (`@Tag("unit")`):**
  - Linux / macOS / Git Bash: `./mvnw test -Dgroups=unit`
  - Windows PowerShell: `.\mvnw.cmd test "-Dgroups=unit"`
- **Executar verificação completa com relatório JaCoCo (`target/site/jacoco/`):**
  - Linux / macOS / Git Bash: `./mvnw -B verify`
  - Windows PowerShell: `.\mvnw.cmd -B verify`
- **Gerar JAR executável (sem executar a suíte de testes):**
  - Linux / macOS / Git Bash: `./mvnw package -DskipTests`
  - Windows PowerShell: `.\mvnw.cmd package -DskipTests`

Os testes de integração com banco usam a meta-anotação `@IntegrationTest` (`com.fitmanager.support`) com `FITMANAGER_DOTENV_IMPORT=""`, evitando interferência de arquivos `.env` locais.

## Estado atual

Projeto base configurado (`INF-02` a `INF-13`), estratégia multi-academia definida (`SAAS-01` em [../GLOSSARY.md](../GLOSSARY.md), [../docs/adr/0001-estrategia-isolamento-multi-academia.md](../docs/adr/0001-estrategia-isolamento-multi-academia.md) e `com.fitmanager.common.tenancy`), modelagem de identidade (`AUT-01`), ativação por convite (`AUT-02`), login/JWT HS256 (`AUT-03` e [../docs/adr/0002-autenticacao-jwt-hs256-e-carga-ativa.md](../docs/adr/0002-autenticacao-jwt-hs256-e-carga-ativa.md)), política/criptografia de senhas (`AUT-04`), autorização por papel e escopo (`AUT-05`), cadastro administrativo de academias (`ACA-01`), vínculo entre profissional e academia (`ACA-02`), gestão básica de profissionais (`ACA-03`), desativação/reativação sem exclusão (`ACA-04`), visão administrativa consolidada da academia (`ACA-05`), registro append-only de ações administrativas (`ACA-06` via `com.fitmanager.audit`), cadastro básico, edição cadastral, consulta unitária, pesquisa/filtragem paginada, ativação/desativação e objetivo e contexto de treino, perfil consolidado e autoatendimento de alunos (`ALU-01` a `ALU-09` via `com.fitmanager.student`) e modelagem, biblioteca padrão inicial, cadastro completo, URL de vídeo demonstrativo, catálogo pesquisável, exercícios personalizados e desativação/reativação preservando histórico (`EXE-01` a `EXE-07` via `com.fitmanager.exercise`, `V10`–`V11`, `/api/v1/admin/exercises/**` e `/api/v1/exercises/**`) e criação, edição de metadados, organização de divisões, vinculação, prescrição, reordenação, movimentação entre divisões e remoção de exercícios prescritos, consulta filtrada por estado, liberação explícita com substituição atômica, arquivamento preservando histórico, duplicação profunda e validação exclusiva da ficha atual liberada e vigente de fichas de treino vinculadas a alunos (`TRE-01` a `TRE-11` via `com.fitmanager.workout`, `WorkoutPlanController`, `WorkoutDayController`, `PrescribedExerciseController`, serviços correspondentes, `WorkoutAccessSupport` e `V12`) e modelagem do registro de execução de treino com sessões, exercícios e séries executadas, snapshot imutável da prescrição e no máximo uma sessão em andamento por aluno (`EVO-01` via `com.fitmanager.execution` e `V13`) e ciclo de vida REST das sessões de treino do aluno com snapshot inicial, conflito `409` concorrente e encerramento imutável (`EVO-02` via `WorkoutSessionController`, `WorkoutSessionService` e `UniqueConstraintSupport`) e registro de exercícios avulsos, status/observações e séries executadas com recompactação `1..N`, proteção de prescritos e carregamento em lote (`EVO-03` via `ExecutedExerciseController`, `ExecutedSetController`, `ExecutedExerciseService`, `ExecutedSetService` e `ExecutionAccessSupport`) e diferenciação explícita entre prescrição imutável e execução real com resumo planejado vs realizado (`EVO-04` com `ExecutedExerciseOrigin`, `PrescribedSnapshotResponse`, `PerformedSummaryResponse` e `WorkoutSessionSummaryResponse`) e histórico paginado/filtrável de sessões para aluno e profissional autorizado, incluindo detalhe e alunos desativados (`EVO-05` via `WorkoutSessionHistoryController`, `WorkoutSessionHistoryService`, `WorkoutSessionHistoryQuery` e JPQL dinâmico em `WorkoutSessionRepositoryImpl`): Spring Data JPA, Flyway `11.7.2` (`V1`–`V13`), `Spring Security 6.5.6` + Nimbus OAuth2 Resource Server (`PasswordPolicy`, `BCryptPasswordEncoder` com `AUTH_BCRYPT_STRENGTH`, `JwtTokenService`, `JwtToAuthenticatedUserConverter`, `@EnableMethodSecurity`, `SecurityAuthorizationService`, `@RequirePlatformAdmin`, `@RequireAcademyMember`, `@RequireAcademyProfessional`, `@RequireAcademyStudent`, endpoints `/api/v1/auth/**`, CRUD e auditoria paginada `/api/v1/admin/academies/**` e `/api/v1/admin/academies/{academyId}/audit-events`, curadoria e ciclo de vida da biblioteca padrão `/api/v1/admin/exercises/**` (`deactivate`/`reactivate`/`video`), catálogo paginado, consulta por ID e gestão/ciclo de vida de personalizados `/api/v1/exercises/**` (`GET` com `q`, `muscleGroup`, `equipment`, `origin`, `page`, `size`, e `POST`/`PUT`/`PATCH {deactivate|reactivate}` sob `@RequireAcademyProfessional`), visão consolidada `/api/v1/academy/overview` e `/api/v1/admin/academies/{academyId}/overview`, vínculos/gestão/ciclo de vida `/api/v1/admin/academies/{academyId}/professionals/**` e `/api/v1/professionals/**`, cadastro, pesquisa/listagem paginada (`q`, `active`, `userStatus`, `page`, `size`), autoatendimento (`/api/v1/students/me` sem `observations`), consulta, perfil consolidado, edição, objetivo de treino, contexto de treino (`experienceLevel`, `availability`, `observations`) e ativação/desativação de alunos `/api/v1/students`, `/api/v1/students/me`, `/api/v1/students/{studentId}`, `/api/v1/students/{studentId}/profile` e `/api/v1/students/{studentId}/{deactivate|reactivate|training-goal|training-context}`, cabeçalho opcional `X-Academy-Id`, `anyRequest().authenticated()` *fail-closed* e `401`/`403` em `ProblemDetail`), `GlobalExceptionHandler`, OpenAPI/Swagger, logs estruturados com mascaramento, Docker Compose e suíte validada via Testcontainers contra `postgres:16-alpine` + JaCoCo `0.8.14`.

Área do aluno (`ALP-01`+), casos de uso de evolução e alertas (`EVO-06`+), evolução da biblioteca de exercícios (`EXE-08`+), avaliação física (`AVA-01`+), frontend autenticado (`AUT-06`) e isolamento por aluno/profissional (`AUT-07`, `AUT-08`) entram nos próximos tickets. Endpoints de `TRE-02` a `TRE-11` publicados em `/api/v1/students/me/workout-plan` (`GET` sob `@RequireAcademyStudent`), `/api/v1/students/{studentId}/workout-plans` (`POST`, `GET` com filtro opcional `?status=`, `GET /current`), `/api/v1/workout-plans/{workoutPlanId}` (`GET`, `PUT`, `PATCH /release`, `PATCH /archive`, `POST /duplicate`), `/api/v1/workout-plans/{workoutPlanId}/days` (`GET`, `POST`, `PUT /{workoutDayId}`, `PATCH /reorder`, `DELETE /{workoutDayId}`) e `/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises` (`GET`, `POST`, `GET /{prescribedExerciseId}`, `PUT /{prescribedExerciseId}`, `PATCH /reorder`, `PATCH /{prescribedExerciseId}/move`, `DELETE /{prescribedExerciseId}`). Endpoints de `EVO-02` publicados em `/api/v1/workout-sessions` (`POST`, `GET /active`, `GET /{sessionId}`, `PATCH /{sessionId}/complete`, `PATCH /{sessionId}/cancel`, todos sob `@RequireAcademyStudent`), de `EVO-03` em `/api/v1/workout-sessions/{sessionId}/exercises` (`POST`, `PATCH /{executedExerciseId}`, `DELETE /{executedExerciseId}`) e `/api/v1/workout-sessions/{sessionId}/exercises/{executedExerciseId}/sets` (`POST`, `PUT /{setId}`, `DELETE /{setId}`), e de `EVO-05` em `GET /api/v1/workout-sessions` (`@RequireAcademyStudent`), `GET /api/v1/students/{studentId}/workout-sessions` e `GET /api/v1/students/{studentId}/workout-sessions/{sessionId}` (`@RequireAcademyProfessional`, com filtros opcionais `status`, `workoutPlanId`, `from`, `to` e paginação `page`/`size`).

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
