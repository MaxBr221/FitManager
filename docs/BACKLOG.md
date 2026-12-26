# FitManager \| Backlog do Produto

## Como ler

-   **P0:** necessário para o MVP funcional e seguro.
-   **P1:** importante, mas pode entrar após o fluxo principal.
-   **P2:** evolução futura.

O backlog é uma lista viva. Antes de cada implementação, confirmar
critérios de aceite e dependências. Não implementar todos os itens de
uma vez.

## 1. Fundação e infraestrutura (INF)

-   [x] INF-01 (P0) Criar estrutura monorepo com `backend/`, `frontend/`
    e `docs/`. *(Concluído em 2026-12-01 — estrutura base do monorepo
    com `backend/`, `frontend/` e `docs/`, alinhamento para `docs/adr/`
    + `GLOSSARY.md` e `.scratch/` no `.gitignore`.)*
-   [x] INF-02 (P0) Criar projeto Spring Boot com Maven. *(Concluído em
    2026-12-01 — Java 21 LTS, Spring Boot 3.5.7, Maven Wrapper 3.3.4 /
    Maven 3.9.12, starters Web/Validation/Actuator/Test e validação
    HTTP em `/actuator/health`.)*
-   [x] INF-03 (P0) Criar projeto React + TypeScript. *(Concluído em
    2026-12-01 — React 19.3.1, TypeScript 6.0.3 `strict`, Vite 8.4.0,
    Tailwind CSS 4.3.5 aprovado e smoke test com Vitest 5.1.2 + React
    Testing Library em `<App />`.)*
-   [x] INF-04 (P0) Configurar PostgreSQL para desenvolvimento.
    *(Concluído em 2026-12-01 — container dedicado `fitmanager-postgres`
    `postgres:16-alpine` na porta `5435`, Spring Data JPA + driver
    PostgreSQL, `ddl-auto: validate`, `open-in-view: false` e testes de
    integração com Testcontainers `1.21.4`.)*
-   [x] INF-05 (P0) Configurar variáveis de ambiente e exemplos seguros.
    *(Concluído em 2026-12-01 — `application.yml` fail-closed com import
    opcional de `.env`, `application-dev.yml`, templates `.env.example`
    na raiz e em `frontend/`, tipagem e validação de
    `VITE_API_BASE_URL`.)*
-   [x] INF-06 (P0) Configurar Flyway e primeira migration. *(Concluído em
    2026-12-01 — Flyway `11.7.2` (`flyway-core` +
    `flyway-database-postgresql`), `V1__init.sql` baseline idempotente,
    `validate-on-migrate: true`, `baseline-on-migrate: false` e
    timestamps padronizados em `UTC`/`TIMESTAMPTZ`.)*
-   [x] INF-07 (P0) Configurar tratamento global de exceções. *(Concluído
    em 2026-12-02 — `ProblemDetail` RFC 9457 com `timestamp` UTC,
    `GlobalExceptionHandler`, hierarquia `DomainException`
    (`ResourceNotFoundException`, `ConflictException`,
    `BusinessRuleException`), validação sem `rejectedValue` e
    ocultação de detalhes/stacktraces em erros 500.)*
-   [x] INF-08 (P0) Configurar documentação OpenAPI/Swagger. *(Concluído em
    2026-12-02 — `springdoc-openapi-starter-webmvc-ui` `2.8.14`,
    `OpenApiConfig` com metadados da `FitManager API` (`v1`) e esquema
    `bearerAuth` HTTP Bearer JWT, exposição *fail-closed* desabilitada por
    padrão via `OPENAPI_ENABLED` e habilitada no perfil `dev`, e testes
    de integração `/v3/api-docs` e Swagger UI.)*
-   [x] INF-09 (P0) Configurar Docker Compose para serviços locais.
    *(Concluído em 2026-12-02 — `docker-compose.yml` com `postgres:16-alpine`
    padrão na porta `5435` e política *fail-closed* exigindo
    `POSTGRES_PASSWORD`, além do perfil opcional `fullstack` com builds
    multi-estágio sem `root` em `backend/Dockerfile` (`./mvnw` + Temurin 21
    JRE) e `frontend/Dockerfile` (`node:24-alpine` + `nginx:1.31.6-alpine`
    com fallback SPA).)*
-   [x] INF-10 (P0) Criar README com instruções de execução. *(Concluído em
    2026-12-02 — guia passo a passo consolidado em `README.md` com
    pré-requisitos, setup `.env` para Bash e PowerShell, execução híbrida
    e `--profile fullstack`, URLs/Swagger, testes e troubleshooting,
    complementado por `backend/README.md` e `frontend/README.md`, todos
    validados em execução real.)*
-   [x] INF-11 (P1) Configurar logs estruturados sem dados sensíveis.
    *(Concluído em 2026-12-02 — JSON estruturado nativo do Spring Boot
    `3.5` (`FitManagerStructuredLogFormatter`) fora do perfil `dev` e
    console legível com `requestId` em `dev` alternável via `LOG_FORMAT`,
    mascaramento centralizado em `SensitiveDataMasker` para tokens,
    credenciais, CPF, e-mails e exceções/MDC, e filtro
    `RequestLoggingFilter` com `X-Request-Id` sanitizado e
    `/actuator/health` em `DEBUG`.)*
-   [x] INF-12 (P1) Configurar pipeline básico de CI. *(Concluído em
    2026-12-02 — workflow `.github/workflows/ci.yml` com triggers em
    `main`/`pull_request`/`workflow_dispatch`, menor privilégio
    (`contents: read`), concorrência em PRs e três jobs paralelos
    (`backend` `./mvnw -B verify` com Java 21 + Testcontainers,
    `frontend` Node 24 `npm ci`, `typecheck`, `test` e `build`, e `compose`
    validando política *fail-closed* e `--profile fullstack`), além da
    permissão `100755` em `backend/mvnw`.)*
-   [x] INF-13 (P0) Configurar testes backend e frontend. *(Concluído em
    2026-12-02 — meta-anotação `@IntegrationTest` com isolamento de `.env`
    local via `FITMANAGER_DOTENV_IMPORT`, separação `@Tag("unit")` /
    `@Tag("integration")` em todas as suítes Java, relatórios JaCoCo
    `0.8.14` no `verify`, `@testing-library/user-event` +
    `@vitest/coverage-v8` (`test:coverage`, `cleanup()`, `matchMedia`
    configurável e `renderWithUser`) no frontend, job `frontend` do CI
    executando `npm run test:coverage` e documentação nos READMEs.)*

## 2. Autenticação e autorização (AUT)

-   [x] AUT-01 (P0) Modelar usuário, credenciais, perfis e vínculos com
    academia. *(Concluído em 2026-12-03 — migration
    `V2__create_identity_schema.sql` (`academies` mínima para FK antes
    de `ACA-01`, `users` com índice único `LOWER(email)` e `CHECK` de
    status/hash, e `academy_memberships` com unicidade
    `(user_id, academy_id, role)`), entidades/repositórios JPA
    (`Academy`, `User`, `UserStatus`, `UserAcademyMembership`) com
    `BusinessRuleException` via `DomainText` e integração com
    `AcademyScopeResolver`, além da base `Spring Security 6.5.6`
    (`SecurityConfig` stateless transitória com `BCryptPasswordEncoder`,
    `AuthenticatedUser` desacoplado de JPA e
    `FitManagerUserDetailsService`), glossário atualizado (`Usuário`) e
    testes unitários e Testcontainers validados.)*
-   [x] AUT-02 (P0) Implementar cadastro/ativação de acesso conforme
    fluxo definido. *(Concluído em 2026-12-03 — definido em
    `docs/REGRAS_DE_NEGOCIO.md` §2.6 o fluxo por pré-cadastro e **Convite
    de Ativação** (`GLOSSARY.md`) sem autocadastro aberto em academias;
    migration `V3__create_activation_tokens_schema.sql` (`SHA-256`,
    expiração `48h` configurável via `ACTIVATION_TOKEN_TTL` e `Clock`
    UTC), `AccessProvisioningService` (com `AcademyScope`, reuso de
    usuários `ACTIVE` sem resetar senha e reemissão revogando tokens
    anteriores apenas para vínculo ativo), `AccessActivationService`
    (lock pessimista, validação 8 chars a 72 bytes UTF-8, `BCrypt` e erro
    uniforme `422`), endpoint público `POST /api/v1/auth/activate` com
    bloqueio padrão de `/api/v1/**` em `SecurityConfig` e cobertura TDD
    unitária e Testcontainers.)*
-   [x] AUT-03 (P0) Implementar login e emissão de JWT. *(Concluído em
    2026-12-03 — configurado `spring-boot-starter-oauth2-resource-server`
    (`NimbusJwtEncoder`/`NimbusJwtDecoder` `HS256`) em `JwtConfig` com
    `JWT_SECRET` *fail-closed* (`>= 32` bytes UTF-8 fora de `dev`),
    `JWT_EXPIRATION` (`1h`, mínimo `1s`) e `JWT_ISSUER`
    (`fitmanager-api`) em `AuthProperties`, exigindo `exp` não nulo,
    tolerância zero em `JwtTimestampValidator` (`Clock` injetável) e
    `JwtIssuerValidator`; expostos `POST /api/v1/auth/login` público
    (`AuthLoginService` via `AuthenticationManager` com `401` uniforme e
    `UnauthorizedException`) e `GET /api/v1/auth/me` autenticado
    (`AuthenticatedUser.ActiveMembershipSummary` /
    `AuthenticatedUserResponse` apenas com vínculos e academias ativos);
    `JwtToAuthenticatedUserConverter` e `FitManagerUserDetailsService`
    recarregam usuário e vínculos ativos do servidor por requisição com
    bloqueio imediato `401` (`ProblemDetail` via `ProblemDetailSupport`
    e `WWW-Authenticate: Bearer`) para contas ou vínculos desativados,
    documentação `ADR-0002` e suíte unitária e Testcontainers validada.)*
-   [x] AUT-04 (P0) Criptografar senhas com BCrypt ou algoritmo
    apropriado do Spring Security. *(Concluído em 2026-12-03 —
    centralizada `PasswordPolicy` (`8` caracteres mínimos e `72` bytes
    UTF-8 máximos sem truncagem silenciosa do BCrypt, além de exigência
    de hash `$2a$`/`$2b$`/`$2y$` com custo `10..31` no domínio `User` em
    `createActive` e `activateWithPasswordHash`), padronizado
    `ActivateAccessRequest` para rejeição uniforme `422` acima de `72`
    bytes UTF-8 em `AccessActivationService`, isolada `PasswordProperties`
    (`fitmanager.auth.password.bcrypt-strength` /
    `AUTH_BCRYPT_STRENGTH` padrão `10`, validada *fail-closed* `10..31` e
    injetada diretamente em `SecurityConfig.passwordEncoder` com
    `BCryptPasswordEncoder`) e validados sal aleatório por codificação,
    limites `72`/`73` bytes UTF-8 sem vazamento em logs/respostas e
    custo configurável em suíte unitária e Testcontainers PostgreSQL.)*
-   [x] AUT-05 (P0) Implementar autorização por papel/permissão no
    backend. *(Concluído em 2026-12-03 — habilitado
    `@EnableMethodSecurity` em `SecurityConfig` com allowlist explícita
    (`POST /api/v1/auth/activate`, `POST /api/v1/auth/login`,
    `GET /actuator/health/**`, `GET /v3/api-docs/**`, `/swagger-ui*`,
    `/error`), restrição `/actuator/**` e `/api/v1/admin/**` para
    `ROLE_PLATFORM_ADMIN` e fechamento *fail-closed* via
    `anyRequest().authenticated()` com `BearerTokenResolver` ativo fora
    da allowlist; adicionados `BadRequestException` (`400`), tratamento
    de `AccessDeniedException` em `GlobalExceptionHandler` (`403` RFC
    9457 `ProblemDetail` via `ProblemDetailSupport.accessDenied` para
    autenticados e re-throw para anônimos preservando `401`), política
    centralizada `SecurityAuthorizationService` (`@Service("authz")` com
    `MembershipRole...` tipado, isolamento do `Administrador da
    Plataforma` segundo `ADR-0001` §4 e validação de papel dentro do
    `AcademyScope` via cabeçalho opcional `X-Academy-Id` com `400`/`422`/`403`
    e guarda `401` para principal inválido/inativo), meta-anotações
    `@RequirePlatformAdmin`, `@RequireAcademyProfessional` e
    `@RequireAcademyMember`, `AcademyScopeArgumentResolver` em
    `SecurityWebConfig` e suíte completa unitária, `@WebMvcTest` e
    Testcontainers PostgreSQL validada.)*
-   [x] AUT-06 (P0) Proteger rotas do frontend. *(Concluído em
    2026-12-21 — instalado `react-router-dom` no frontend e
    implementada proteção declarativa de rotas (`/login`, `/admin`,
    `/profissional`, `/aluno`, `/acesso-negado`, `/` e fallback `*`)
    consumindo `POST /api/v1/auth/login` e `GET /api/v1/auth/me` via
    `VITE_API_BASE_URL` (sem alterar o backend; `CORS` fica em
    `SEG-05`). Persistência de token e `selectedAcademyId` em
    `sessionStorage` com revalidação obrigatória *fail-closed* em
    `/auth/me` (proteção contra race condition via `AbortController` +
    `sessionVersionRef`), validação em runtime de `ProblemDetail` e
    `AuthenticatedUser`, preservação da rota de origem com bloqueio
    anti-open-redirect, seleção de academia compatível com o papel
    (`X-Academy-Id` via `getActiveAcademyHeader` / `buildAuthHeaders`),
    isolamento do `Administrador da Plataforma` (`ADR-0001`),
    `LoginPage` acessível (`aria-required`/`aria-invalid`/`aria-describedby`),
    `AccessDeniedPage` e `RoleWorkspacePage` com exibição de perfil e
    logout. Validado: `typecheck` OK, `6` arquivos / `30/30` testes
    Vitest (`--pool=threads --maxWorkers=2`) e `npm run build` OK.)*
-   [x] AUT-07 (P0) Garantir que aluno acesse somente seus próprios
    dados. *(Concluído em 2026-12-21 — auditados os 20 controllers do
    backend sem brechas encontradas; criada a suíte transversal
    `StudentDataIsolationIntegrationTest` (`@IntegrationTest` com JWT
    real e PostgreSQL 16 Testcontainers, sem alterar produção nem
    migrations) cobrindo matriz aluno A × aluno B na mesma academia
    (e personalizado de academia Beta) com dados reais de A e B:
    `/auth/me`, `/students/me` (sem `observations`, ignorando
    `?studentId`), spoofing `X-Academy-Id` (`403`),
    `/students/me/workout-plan` (sem `academyId`), catálogo de
    exercícios (`404` para personalizado estrangeiro), sessões
    ativa/concluída/exercícios/séries (`404` e integridade de linhas e
    valores no banco), mistura de IDs (`sessionA + exB/setB` `404`),
    histórico/frequência/evolução (inclusão positiva de A + exclusão
    de B) e `403` em todas as rotas profissionais e administrativas
    (incl. `prescribed-exercises`). Validado:
    `StudentDataIsolationIntegrationTest` `1/1` (`BUILD SUCCESS`).)*
-   [x] AUT-08 (P0) Garantir que profissional acesse somente dados das
    academias às quais está vinculado. *(Concluído em 2026-12-21 —
    criada a suíte transversal
    `ProfessionalAcademyIsolationIntegrationTest` (`@IntegrationTest`
    com JWT real e PostgreSQL 16 Testcontainers, sem alterar produção
    nem migrations) com 3 academias e contagens assimétricas (Alpha=3
    alunos/2 inativos, Beta=2 alunos/1 inativo, Gamma sem vínculo):
    profissional único (`403` em `X-Academy-Id` estrangeiro e
    `/api/v1/admin/**`, `404` anti-enumeração em leituras, mutações e
    IDs mistos de `students`, `workout-plans`, `days`,
    `prescribed-exercises`, `exercises`, `sessions` e `professionals`,
    integridade preservada no PostgreSQL incl. `RELEASED` e
    `archivedAt == null`), listagens/painéis isolados (incl.
    `inactive-students`, `dashboard/summary`, `quick-actions` e
    `academy/overview` com `$.academy.name`), profissional
    multi-academia (`422` sem header, troca Alpha ↔ Beta isolada, `403`
    em Gamma e revogação imediata `403` sem reemitir JWT após
    desativar vínculo em Beta). Validado:
    `ProfessionalAcademyIsolationIntegrationTest` `1/1` (`BUILD SUCCESS`).)*
-   [x] AUT-09 (P0) Implementar ativação/desativação de contas.
    *(Concluído em 2026-12-21 — endpoints administrativos globais
    `/api/v1/admin/users` sob `@RequirePlatformAdmin` (`GET` paginado
    com filtro `?status=` e guarda contra overflow de offset,
    `GET /{userId}`, `PATCH /{userId}/deactivate` e
    `PATCH /{userId}/reactivate`) via `AdminUserController`,
    `AdminUserService`, `AdminUserResponse` (sem `passwordHash` nem PII
    em `toString()`) e `AdminUserPageResponse`, com sobrecargas
    `User.deactivate(Instant)`/`User.reactivate(Instant)` idempotentes,
    sem nova migration Flyway (auditoria global fica para `SEG-10`).
    Bloqueia autodesativação (`422`), desativação/reativação de
    `PENDING_ACTIVATION` (`422`, evitando deadlock irreversível) e
    revoga/restaura imediatamente login e JWTs já emitidos (`401`/`200`,
    `ADR-0002`) preservando vínculos e histórico. Validado: `6/6`
    (`AdminUserServiceTest` `3/3`, `AdminUserControllerTest` `2/2` e
    `AdminUserIntegrationTest` `1/1`, `BUILD SUCCESS`).)*
-   [x] AUT-10 (P1) Implementar recuperação e troca de senha. *(Concluído
    em 2026-12-21 — migration Flyway `V14` (`password_reset_tokens`
    com hash SHA-256 único, `TIMESTAMPTZ` UTC e `CHECK` de estado
    terminal), `PasswordResetProperties`
    (`fitmanager.auth.password-reset.token-ttl` /
    `PASSWORD_RESET_TOKEN_TTL` padrão `1h`), porta
    `PasswordResetTokenDelivery` (`NoOpPasswordResetTokenDelivery`
    padrão sem logar token/e-mail; envio real fica em `NOT-03`),
    `PasswordManagementService` e `PasswordManagementController`:
    `POST /api/v1/auth/change-password` (autenticada, `204`, `422` para
    senha atual errada/igual/fora da política),
    `POST /api/v1/auth/password-reset/request` (pública,
    anti-enumeração `202` neutro) e
    `POST /api/v1/auth/password-reset/confirm` (pública, `204`, lock
    `PESSIMISTIC_WRITE`, uso único, `422` uniforme), reutilizando
    `PasswordPolicy` e `ActivationTokenCrypto`. Atualizado
    `TestDatabaseCleaner` para `password_reset_tokens`. Validado: `9/9`
    (`PasswordManagementServiceTest` `5/5`,
    `PasswordManagementControllerTest` `3/3` e
    `PasswordManagementIntegrationTest` `1/1`, `BUILD SUCCESS`).)*
-   [x] AUT-11 (P1) Definir estratégia de logout e revogação/expiração
    de tokens. *(Concluído com estratégia híbrida em PostgreSQL via
    migration Flyway `V15__create_token_revocation_schema.sql`
    (`users.token_version` + `revoked_access_tokens` indexada por
    `expires_at` e `user_id`), sem Redis e imune a colisões de relógio
    no mesmo segundo: revogação individual por `jti` em
    `POST /api/v1/auth/logout` (`204`, `INSERT ... ON CONFLICT DO
    NOTHING` atômico em `RevokedAccessTokenRepository`) e invalidação
    global imediata via `token_version` / claim JWT `"tv"` em
    `POST /api/v1/auth/logout-all` (`204`), `change-password` e
    `password-reset/confirm`. Adicionado `JwtAuthenticatedUserToken`
    para preservar o `Jwt` validado após `ProviderManager#eraseCredentials()`,
    rejeição `401` explícita no controller caso ausente, validação
    estrita de `jti` e `tv` exato em `JwtToAuthenticatedUserConverter`
    e extração de `IdentityConfig` (`@Bean @ConditionalOnMissingBean`
    para `PasswordResetTokenDelivery`). Frontend atualizado em
    `AuthContext.logout()` / `logoutWithToken()` para chamar
    `POST /api/v1/auth/logout` best-effort (`keepalive: true`) sem
    disparar `/logout` em falhas `401` no boot. Validado — **AUT 11/11
    concluído!** Backend: `TokenRevocationControllerTest` `3/3`,
    `TokenRevocationIntegrationTest` `1/1`,
    `JwtToAuthenticatedUserConverterTest` `4/4` (`8/8`, `BUILD SUCCESS`)
    + `TokenRevocationServiceTest` `2/2` e
    `PasswordManagementIntegrationTest` (incl. `401` para JWT pré-reset)
    aprovados anteriormente; Frontend: `typecheck`, Vitest `6` arquivos /
    `31/31` e `build` aprovados.)*

## 3. Academias e profissionais (ACA)

-   [x] ACA-01 (P0) Criar cadastro de academia. *(Concluído com
    migration Flyway `V4` adicionando colunas opcionais `email`, `phone` e
    `address` além do índice `(active, name, id)` sem unicidade global em
    `academies.name`, normalização textual em `DomainText`, extensão da
    entidade `Academy` e consultas ordenadas em `AcademyRepository`,
    serviço `AcademyService` com `Clock` UTC, API REST administrativa
    `/api/v1/admin/academies` protegida com `@RequirePlatformAdmin` (`POST`,
    `GET` com filtro `?active`, `GET /{academyId}`, `PUT /{academyId}`,
    `PATCH /{academyId}/deactivate` e `PATCH /{academyId}/reactivate`) e
    suíte completa unitária, `@WebMvcTest` e Testcontainers PostgreSQL com
    cascata imediata de desativação/reativação em `/api/v1/auth/me` e
    `@RequireAcademyMember` validada.)*
-   [x] ACA-02 (P0) Criar vínculo entre profissional e academia. *(Concluído com
    centralização da validação de e-mail/comprimento em `DomainText`
    reaproveitada por `Academy` e `User`, extensão de `User`,
    `UserAcademyMembership`, `ProvisionAccessResult` (`membershipId`) e
    `AccessProvisioningService` com `Clock` UTC único para criação e
    reativação determinística de vínculo sem sobrescrever contas `ACTIVE`
    existentes, contratos `LinkProfessionalRequest` e
    `ProfessionalMembershipResponse` ocultando `activationToken` em
    `toString()`, endpoints `POST /api/v1/admin/academies/{academyId}/professionals`
    (`@RequirePlatformAdmin`) e `POST /api/v1/professionals`
    (`@RequireAcademyProfessional` com `AcademyScope` e `X-Academy-Id`)
    em `ProfessionalMembershipController`, e suíte completa unitária,
    `@WebMvcTest` e Testcontainers PostgreSQL validando ativação,
    multi-academia, `401`/`403`/`404`/`409`/`422` e logs sem segredos.)*
-   [x] ACA-03 (P0) Criar gestão básica de profissionais. *(Concluído com
    extensão de `User.rename`, `UserAcademyMembership.markUpdated`,
    consultas `JOIN FETCH` determinísticas e filtro anti-enumeração por
    `(membershipId, academyId, role)` em
    `UserAcademyMembershipRepository`, consolidação de
    `reissueActivationInviteForPendingMembership` em
    `AccessProvisioningService`, serviço compartilhado
    `ProfessionalManagementService` (`AcademyScope` com papel
    `PROFESSIONAL`, guarda multi-academia na edição pelo escopo local vs
    governança Admin, preservação de `email` imutável e leitura histórica
    em academia desativada), endpoints `GET`, `GET /{membershipId}`,
    `PUT /{membershipId}` e `POST /{membershipId}/reissue-invite` em
    `/api/v1/professionals` e
    `/api/v1/admin/academies/{academyId}/professionals` em
    `ProfessionalManagementController`, e suíte completa unitária,
    `@WebMvcTest` e Testcontainers PostgreSQL validada.)*
-   [x] ACA-04 (P0) Permitir desativar profissional sem apagar
    histórico. *(Concluído com sobrecarga determinística e idempotente
    `UserAcademyMembership.deactivate(Instant)`, operações
    `deactivateInAcademy` / `deactivateByPlatformAdmin` /
    `reactivateInAcademy` / `reactivateByPlatformAdmin` em
    `ProfessionalManagementService` com bloqueio `422` de
    autodesativação no escopo local, preservação da conta `User`, do
    histórico em `academy_memberships` e dos vínculos em outras academias,
    guardas `422` em academia inativa e conta `UserStatus.INACTIVE` na
    reativação, endpoints `PATCH .../deactivate` e `PATCH .../reactivate`
    em `/api/v1/professionals/{membershipId}` e
    `/api/v1/admin/academies/{academyId}/professionals/{membershipId}`, e
    suíte unitária, `@WebMvcTest` e Testcontainers PostgreSQL validando
    cascata imediata em `/api/v1/auth/me` sem reemitir JWT.)*
-   [x] ACA-05 (P1) Criar visão administrativa da academia. *(Concluído
    com `AcademyOverviewService` somente leitura sobre `academies` e
    `academy_memberships` via projeção agregada
    `UserAcademyMembershipRepository.aggregateByAcademyId`, resposta
    `AcademyOverviewResponse` com dados da academia, resumos
    `RoleMembershipSummary` de profissionais e alunos (`total`, `active`,
    `inactive`, `pendingActivation`) e `generatedAt` UTC, sem PII de
    membros, endpoints `GET /api/v1/academy/overview` (escopo de
    academia com `X-Academy-Id` opcional) e
    `GET /api/v1/admin/academies/{academyId}/overview` (inclusive para
    academia desativada), e suíte unitária, `@WebMvcTest` e Testcontainers
    PostgreSQL validando isolamento e atualização imediata após
    desativação/reativação.)*
-   [x] ACA-06 (P1) Registrar ações administrativas relevantes. *(Concluído
    com migration Flyway `V5` criando a tabela append-only
    `administrative_audit_events` sem chaves estrangeiras nem PII, pacote
    `com.fitmanager.audit` (`AdministrativeAuditEvent`, enums
    `AdministrativeAction`, `AuditOrigin` e `AuditTargetType`,
    `AdministrativeAuditEventRepository`, `AdministrativeAuditService`
    com propagação `MANDATORY` na mesma transação da ação e limites de
    paginação), captura explícita de `actorUserId` em `AcademyService`,
    `AccessProvisioningService`, `ProfessionalManagementService` e
    controllers (incluindo operações idempotentes e sem registro em
    falhas de regra), consulta paginada para `Administrador da
    Plataforma` em `AcademyAuditQueryService` e
    `AdminAcademyAuditController` (`GET
    /api/v1/admin/academies/{academyId}/audit-events`, inclusive para
    academia desativada), e suíte unitária, `@WebMvcTest` e Testcontainers
    PostgreSQL validando ordenação reversa, isolamento por academia,
    ausência de PII/segredos e reversão transacional em falha da
    auditoria.)*

## 4. Alunos (ALU)

-   [x] ALU-01 (P0) Cadastrar aluno. *(Concluído com migration Flyway
    `V6` criando a tabela privada por academia `students` (`academy_id`,
    `membership_id`, `user_id`, `name`, `email`, `phone` e índice
    ordenado por nome) mantendo `academy_memberships`/`users` como fonte
    única de ativação, compartilhamento de `DomainText.MAX_PHONE_LENGTH`,
    pacote acíclico `com.fitmanager.student` (`Student`,
    `StudentRepository`, `RegisterStudentRequest`/`Command`,
    `StudentRegistrationResponse` sem vazar `activationToken` em
    `toString()`, `StudentService` com `Clock` UTC integrando
    `AccessProvisioningService`, `ACA-05` e `ACA-06` na mesma
    transação, e `StudentController` em `POST /api/v1/students`
    protegido com `@RequireAcademyProfessional` e `X-Academy-Id`
    opcional), além de suíte unitária, `@WebMvcTest` e Testcontainers
    PostgreSQL validando ativação/login, usuário multi-papel e
    multi-academia, recadastro após vínculo inativo, bloqueios
    `401`/`403`/`409`/`422` sem gravação indevida e reversão atômica em
    falha de persistência.)*
-   [x] ALU-02 (P0) Editar dados cadastrais. *(Concluído sem nova migration
    sobre a tabela `students` da `V6`: adicionados
    `Student.updateRegistrationDetails` com validação atômica de
    invariantes antes da mutação,
    `StudentRepository.findByIdAndAcademyId`,
    `UpdateStudentRequest`/`Command` e `StudentResponse` sem vazar PII
    em `toString()`, `StudentService.update` com `Clock` UTC editando
    apenas `name` obrigatório e `phone` opcional (permitindo limpeza) sem
    alterar `users` nem outras academias e bloqueando vínculo
    inativo/`UserStatus.INACTIVE`/academia inativa com `422`, e endpoint
    `PUT /api/v1/students/{studentId}` em `StudentController` protegido
    com `@RequireAcademyProfessional` e `X-Academy-Id` opcional, além de
    suíte unitária, `@WebMvcTest` e Testcontainers PostgreSQL validando
    isolamento, `updatedAt` UTC e anti-enumeração `404`.)*
-   [x] ALU-03 (P0) Listar e consultar alunos. *(Concluído sem nova migration
    sobre `students` (`V6`): adicionadas consultas JPQL em chamada única
    sem N+1 (`findAllResponsesByAcademyIdAndRoleOrderByName` ordenada por
    `LOWER(s.name), s.name, s.id` usando `idx_students_academy_name` e
    `findResponseByIdAndAcademyIdAndRole` em `StudentRepository`),
    operações somente leitura `list` e `getById` em `StudentService`
    retornando também alunos inativos/pendentes para preservar histórico,
    endpoints `GET /api/v1/students` e `GET /api/v1/students/{studentId}`
    em `StudentController` protegidos com `@RequireAcademyProfessional` e
    `X-Academy-Id` opcional, além de suíte unitária, `@WebMvcTest` e
    Testcontainers PostgreSQL validando ordenação, isolamento entre
    academias, anti-enumeração `404` e proteção de logs sem PII.)*
-   [x] ALU-04 (P1) Pesquisar e filtrar alunos. *(Concluído em 2026-12-07 —
    evoluído `GET /api/v1/students` no escopo autenticado da academia
    (`@RequireAcademyProfessional`, com `X-Academy-Id` opcional e sem
    nova migration sobre `V6`) para aceitar parâmetros opcionais `q`
    (busca case-insensitive com trim e escape de curingas `%`, `_` e `!`
    sobre nome ou e-mail, limite de 254 caracteres), `active` e
    `userStatus` combinados via `AND`, além de paginação `page`/`size`
    (`0`/`20`, máximo `100`, retorno `StudentPageResponse` ordenado por
    `LOWER(name), name, id`); adicionado fragmento JPQL tipado em
    `StudentRepositoryCustom`/`StudentRepositoryImpl` unificando a
    projeção de `StudentResponse`, validação `BadRequestException`/Bean
    Validation (`400 ProblemDetail`), `StudentSearchQuery` sem expor o
    termo buscado em logs e cobertura unitária, `@WebMvcTest` e
    Testcontainers PostgreSQL.)*
-   [x] ALU-05 (P0) Ativar/desativar aluno sem apagar histórico. *(Concluído em
    2026-12-07 — criada migration Flyway `V7` estendendo a constraint de
    auditoria para `STUDENT_DEACTIVATED` e `STUDENT_REACTIVATED` sem
    alterar `V5`, adicionadas operações transacionais idempotentes
    `deactivate` e `reactivate` em `StudentService` operando sobre
    `UserAcademyMembership` com `Clock` UTC, guarda `422` para conta
    `UserStatus.INACTIVE`/academia inativa, permissão para desativar
    papel `STUDENT` em duplo papel e auditoria `ACA-06` sem PII na mesma
    transação, além dos endpoints `PATCH
    /api/v1/students/{studentId}/deactivate` e `/reactivate` em
    `StudentController` sob `@RequireAcademyProfessional` com
    `X-Academy-Id` opcional e suíte unitária, `@WebMvcTest` e
    Testcontainers PostgreSQL validando histórico, cascata `/auth/me`,
    `ACA-05` `/overview`, rollback em falha de auditoria e isolamento
    `401`/`403`/`404`/`422`.)*
-   [x] ALU-06 (P0) Registrar objetivo de treino. *(Concluído em 2026-12-07 —
    criada migration Flyway imutável `V8` adicionando a coluna opcional
    `training_goal VARCHAR(200)` em `students`, estendida a entidade
    `Student` (`normalizeTrainingGoal` e `updateTrainingGoal` em `Clock`
    UTC), atualizados `StudentResponse` e a projeção JPQL de
    `StudentRepositoryImpl` sem N+1, criados
    `UpdateStudentTrainingGoalRequest`/`Command` com remoção via `null`/em
    branco e mascaramento em `toString()`, implementado
    `StudentService.updateTrainingGoal` sobre helper compartilhado de
    edição exigindo vínculo ativo, usuário não `INACTIVE` e academia
    ativa (`422`), preservando `trainingGoal` em `ALU-01`/`ALU-02`/`ALU-05`
    e sem gerar eventos `V5`, adicionado `PATCH
    /api/v1/students/{studentId}/training-goal` em `StudentController`
    sob `@RequireAcademyProfessional` com `X-Academy-Id` opcional e suíte
    unitária, `@WebMvcTest` e Testcontainers PostgreSQL validada.)*
-   [x] ALU-07 (P1) Registrar nível de experiência, disponibilidade e
    observações relevantes. *(Concluído em 2026-12-08 — criada migration
    Flyway imutável `V9` adicionando em `students` as colunas opcionais
    `experience_level VARCHAR(20)` (com constraint `CHECK` para `BEGINNER`,
    `INTERMEDIATE` e `ADVANCED`), `availability VARCHAR(200)` e
    `observations VARCHAR(1000)`, criado o enum `ExperienceLevel`
    (`@Enumerated(EnumType.STRING)`), estendida a entidade `Student` com
    normalização atômica e `updateTrainingContext` em `Clock` UTC,
    atualizados `StudentResponse` (ocultando conteúdo em `toString()`) e a
    projeção JPQL de `StudentRepositoryImpl` sem N+1, criados
    `UpdateStudentTrainingContextRequest`/`Command` com remoção via
    `null`/em branco e mascaramento em `toString()`, implementado
    `StudentService.updateTrainingContext` reutilizando `editStudent` com
    guardas `422` para vínculo/`UserStatus.INACTIVE`/academia inativos,
    preservação mútua em `ALU-01`/`ALU-02`/`ALU-05`/`ALU-06` e sem eventos
    `V5`, adicionado `PATCH /api/v1/students/{studentId}/training-context`
    em `StudentController` sob `@RequireAcademyProfessional` com
    `X-Academy-Id` opcional e suíte unitária, `@WebMvcTest` e
    Testcontainers PostgreSQL validada.)*
-   [x] ALU-08 (P1) Disponibilizar perfil do aluno. *(Concluído em 2026-12-08
    — adicionados `StudentProfileResponse` (com sub-registros estruturados
    `AcademySummary`, `RegistrationDetails`, `MembershipDetails` e
    `TrainingProfile` + `generatedAt` UTC e mascaramento completo de
    PII/contexto de treino em `toString()` via `SEG-06`) e projeção JPQL
    única `StudentProfileRow` sem nova migration SQL, compartilhada em
    `StudentRepositoryImpl` com `LIMIT 1` (`setMaxResults(1)`) e zero
    N+1, implementado `StudentService.getProfile` somente leitura com
    `Clock` UTC, isolamento multi-academia `404` (`ADR-0001`), leitura
    histórica para vínculos/contas inativas e sem gerar eventos `V5`,
    exposto `GET /api/v1/students/{studentId}/profile` em
    `StudentController` sob `@RequireAcademyProfessional` com
    `X-Academy-Id` opcional e suíte unitária, `@WebMvcTest` e
    Testcontainers PostgreSQL validada.)*
-   [x] ALU-09 (P0) Permitir que o aluno consulte seus próprios dados
    básicos. *(Concluído em 2026-12-08 — adicionados
    `SecurityAuthorizationService.isAcademyStudent` e meta-anotação
    `@RequireAcademyStudent` suportando duplo papel e seleção via
    `X-Academy-Id`, DTO `StudentSelfResponse` e projeção JPQL única
    `StudentSelfRow` (reaproveitando `AcademySummary`,
    `RegistrationDetails` e `MembershipDetails` sem selecionar nem expor
    `observations` e com `toString()` mascarado via `SEG-06`), método
    `StudentService.getOwnProfile` resolvendo o aluno exclusivamente por
    `(userId, academyId, MembershipRole.STUDENT)` em `Clock` UTC com
    guardas `401`/`403`/`404` e zero eventos `V5`, endpoint literal
    `GET /api/v1/students/me` em `StudentController` e suíte unitária,
    `@WebMvcTest` de segurança e Testcontainers PostgreSQL validada.)*

## 5. Avaliação inicial (AVA)

-   [x] AVA-01 (P1) Modelar avaliação inicial. *(Concluído em
    2026-12-23 — sem endpoints REST ainda, seguindo `EXE-01`, `TRE-01`
    e `EVO-01`. Adicionado o termo **Avaliação Física** em
    `GLOSSARY.md` (`ADR-0001`), criada migration Flyway imutável
    `V16__create_assessments_schema.sql` (`assessments` com núcleo
    `academy_id`, `student_id`, `author_user_id`, `assessed_on` `DATE`,
    `created_at`/`updated_at` `TIMESTAMPTZ` UTC, FK composta
    `(student_id, academy_id) -> students(id, academy_id)`, `ON DELETE
    RESTRICT`, sem unicidade rígida em `(student_id, assessed_on)`,
    colunas opcionais tipadas `NUMERIC(5,2)` para `weight_kg`,
    `height_cm`, `body_fat_percent` e 11 circunferências em cm,
    `observations` `VARCHAR(2000)`, `CHECK`s de faixa e índice
    `(academy_id, student_id, assessed_on DESC, created_at DESC, id
    DESC)`). Modelado pacote `com.fitmanager.assessment` (`Assessment`,
    `@Embeddable BodyMeasurements` com builder, `AssessmentRepository`),
    extraído `DomainValidation.normalizeOptionalDecimal` (reaproveitado
    por `normalizeOptionalLoadKg`), `equals`/`hashCode` por `id`,
    `toString()` mascarando dados de saúde/autor/observações (`SEG-06`)
    e limpeza em `TestDatabaseCleaner`. Revisão de código (`0 Blocker /
    0 High / 3 Medium / 5 Low`) aplicada e revalidada:
    `AssessmentSchemaAndRepositoryIntegrationTest` `2/2`,
    `AssessmentTest` `9/9` e `DomainValidationTest` `2/2` (`13/13`,
    `BUILD SUCCESS`).)*
-   [x] AVA-02 (P1) Registrar peso e altura quando necessários.
    *(Concluído em 2026-12-23 — sem nova migration Flyway,
    reaproveitando `V16`. Criados `AssessmentController`,
    `AssessmentService`, `AssessmentAccessSupport`, DTOs mascarados
    (`CreateAssessmentRequest`/`Command`,
    `UpdateAssessmentBiometricsRequest`/`Command`, `AssessmentResponse`
    sem `academyId`, `BodyMeasurementsResponse`) e lock pessimista
    `AssessmentRepository.findByIdAndAcademyIdForUpdate`. Endpoints sob
    `@RequireAcademyProfessional` (`X-Academy-Id` opcional):
    `POST /api/v1/students/{studentId}/assessments` (`201` + `Location`,
    `assessedOn` padrão hoje UTC via `Clock`, `weightKg`/`heightCm`/
    `bodyFatPercent` opcionais), `GET /api/v1/assessments/{assessmentId}`
    (`200`/`404`, leitura histórica preservada) e
    `PATCH /api/v1/assessments/{assessmentId}/biometrics` (substituição
    conjunta dos 3 campos; `null`/omissão limpa). `authorUserId`
    extraído via `SecurityAuthorizationService.requireAuthenticatedPrincipal`
    (`403` para `STUDENT`/`PLATFORM_ADMIN`, `404` anti-enumeração
    cross-academy, `422` para vínculo/usuário inativos). Revisão de
    código (`0 High / 3 Medium / 2 Low`, `actorId()` corrigido) aplicada
    e revalidada: `AssessmentControllerTest` `2/2`,
    `AssessmentIntegrationTest` `1/1`,
    `AssessmentSchemaAndRepositoryIntegrationTest` `2/2`,
    `AssessmentServiceTest` `6/6` e `AssessmentTest` `9/9` (`20/20`,
    `BUILD SUCCESS`).)*
-   [x] AVA-03 (P1) Permitir medidas e observações opcionais.
    *(Concluído em 2026-12-24 — sem nova migration Flyway,
    reaproveitando `V16`. Criados `BodyMeasurementsRequest` (11
    circunferências opcionais em cm, `@Valid`, `> 0 && <= 300,00`,
    `toString()` mascarado) e `UpdateAssessmentObservationsRequest`
    (até `2000` caracteres, multilinha preservada, `toString()`
    mascarado). Estendidos `CreateAssessmentRequest`/
    `CreateAssessmentCommand` (retrocompatíveis via construtores de 4
    argumentos) para aceitar `measurements` e `observations` opcionais
    no `POST /api/v1/students/{studentId}/assessments`, e adicionados
    `PATCH /api/v1/assessments/{assessmentId}/measurements` e
    `PATCH /api/v1/assessments/{assessmentId}/observations` em
    `AssessmentController` + `AssessmentService` (helper compartilhado
    `findEditableAssessmentForUpdate` com lock pessimista
    `findByIdAndAcademyIdForUpdate`, `403` para
    `STUDENT`/`PLATFORM_ADMIN`, `404` anti-enumeração cross-academy e
    `422` para vínculo/usuário inativos ou controles inválidos).
    Revisão de código (`0 Blocker / 0 High / 2 Medium de cobertura / 6
    Low`) aplicada com testes extras de nested `@Valid`, `403` admin,
    `404` cross-academy e estado persistido no PostgreSQL. Validado:
    suíte completa `com.fitmanager.assessment` `22/22` (`task-5942`) +
    reteste pós-revisão `AssessmentControllerTest` `3/3` e
    `AssessmentIntegrationTest` `1/1` (`4/4`, `BUILD SUCCESS`).)*
-   [x] AVA-04 (P1) Consultar histórico de avaliações. *(Concluído em
    2026-12-24 — sem nova migration Flyway, reaproveitando `V16` e o
    índice `idx_assessments_academy_student_assessed`. Criados
    `AssessmentHistoryQuery` (`page`/`size` padrão `0`/`20` máx. `100`,
    guarda contra overflow de offset e `422` se `from > to`),
    `AssessmentRepositoryCustom`/`AssessmentRepositoryImpl` (JPQL
    dinâmica tipada ordenada por `assessedOn DESC, createdAt DESC, id
    DESC` com short-circuit `total == 0 || query.offset() >= total`),
    `AssessmentPageResponse`, `StudentAssessmentResponse` (omitindo
    `observations`, `authorUserId`, `studentId` e `academyId`,
    `toString()` mascarado) e `StudentAssessmentPageResponse`. Expostos
    em `AssessmentController` + `AssessmentService`:
    `GET /api/v1/students/{studentId}/assessments`
    (`@RequireAcademyProfessional`, leitura histórica preservada mesmo
    com aluno desativado, `404` cross-academy) e
    `GET /api/v1/students/me/assessments` (`@RequireAcademyStudent`,
    resolvido exclusivamente via JWT ignorando `?studentId=`). Revisão
    de código (`0 Blocker / 0 High / 2 Medium / 6 Low`) aplicada e
    validada: `AssessmentControllerTest` `4/4`,
    `AssessmentIntegrationTest` `1/1`,
    `AssessmentSchemaAndRepositoryIntegrationTest` `2/2`,
    `AssessmentServiceTest` `9/9` e `AssessmentTest` `9/9` (`25/25`,
    `BUILD SUCCESS`).)*
-   [x] AVA-05 (P2) Comparar avaliações e exibir gráficos. *(Concluído em
    2026-12-24 — full-stack, sem nova migration sobre `V16`, fechando
    **AVA 5/5**! No backend: `AssessmentComparisonCalculator` (`BigDecimal`
    escala 2, `HALF_UP`, `percentChange: null` em base zero), DTOs
    mascarados (`MetricDeltaResponse`, `BodyMeasurementsDeltaResponse`,
    `AssessmentComparisonResponse` com `series` em
    `StudentAssessmentResponse` até 100 pontos cronológicos sem
    `observations`/`authorUserId`/`studentId`/`academyId`),
    `findByIdAndStudentIdAndAcademyId`,
    `findRecentChronologicalByStudentAndAcademy` (`maxPoints >= 1`) e
    endpoints `GET /api/v1/students/{studentId}/assessments/comparison`
    (`@RequireAcademyProfessional`) e
    `GET /api/v1/students/me/assessments/comparison`
    (`@RequireAcademyStudent`, ignorando `?studentId=`). No frontend:
    rota protegida `/aluno/avaliacoes` (`StudentAssessmentsPage`
    aderente a `ALP-10`, efeitos independentes para comparativo e
    histórico com erro isolado por seção, reset em `activeAcademyId`,
    aviso de limite de 100 pontos e desambiguação de datas repetidas),
    gráfico SVG leve e acessível `AssessmentTrendChart` (sem libs
    extras) para peso e % de gordura, e link `"Ver avaliações físicas →"`
    em `StudentHomePage`. Revisão full-stack (`0 Blocker / 0 High / 4
    Medium / 4 Low`) aplicada e validada — Backend (`task-6120`):
    `29/29` (`AssessmentComparisonCalculatorTest` `2/2`,
    `AssessmentControllerTest` `5/5`, `AssessmentIntegrationTest` `1/1`,
    `AssessmentSchemaAndRepositoryIntegrationTest` `2/2`,
    `AssessmentServiceTest` `10/10`, `AssessmentTest` `9/9`, `BUILD
    SUCCESS`); Frontend (`task-6125` + `task-6130`): `typecheck` OK,
    `16/16` outras suítes (`109/109`) + `StudentAssessmentsPage.test.tsx`
    `5/5` (`17/17` arquivos, `114/114` testes) e `npm run build` OK
    (`775ms`).)*

## 6. Biblioteca de exercícios (EXE)

-   [x] EXE-01 (P0) Modelar exercício. *(Concluído em 2026-12-13 — atualizados
    os termos **Exercício**, **Exercício Padrão** e **Exercício
    Personalizado** em `GLOSSARY.md` (`ADR-0001`), criada migration Flyway
    imutável `V10__create_exercises_schema.sql` (`exercises` com
    `academy_id` nulo apenas para globais e FK para `academies`, enums
    `muscle_group` e `equipment` em `VARCHAR(30)` com `CHECK`,
    `video_url` HTTPS até `500` chars, `active`/`deactivated_at` em
    `TIMESTAMPTZ` UTC e índices únicos parciais case-insensitive
    `uq_exercises_global_name` e `uq_exercises_academy_name`), modelado o
    pacote `com.fitmanager.exercise` (`MuscleGroup`, `Equipment`, entidade
    `Exercise` com `createGlobal`/`createCustom`, normalização atômica em
    `updateDetails`, `deactivate`/`reactivate` idempotentes e validação
    HTTPS sem `userinfo`, além de `ExerciseRepository` com `@Query`
    explícitas por escopo e checagens normalizadas por nome), e validada
    a suíte completa (`ExerciseTest` + `AcademyIsolationPolicy` em
    `@Tag("unit")` e `ExerciseSchemaAndRepositoryIntegrationTest` em
    Testcontainers PostgreSQL).)*
-   [x] EXE-02 (P0) Criar biblioteca padrão de exercícios. *(Concluído em
    2026-12-13 — formalizada em `docs/REGRAS_DE_NEGOCIO.md` §4.6 a curadoria
    exclusiva pelo **Administrador da Plataforma**; criada migration Flyway
    imutável `V11__seed_standard_exercises.sql` com carga idempotente
    (`ON CONFLICT DO NOTHING` e UUIDs determinísticos) de 28 **Exercícios
    Padrão** em português cobrindo os grupos musculares principais com
    `academy_id = NULL` e `video_url = NULL`; estendido `ExerciseRepository`
    com consultas globais ordenadas (`findAllGlobal`,
    `findAllGlobalByActive`, `findGlobalById`,
    `existsGlobalByNormalizedNameAndIdNot`); criados
    `SaveStandardExerciseCommand`/`Request`, `StandardExerciseResponse`,
    `StandardExerciseService` (`Clock` UTC, validação simétrica de
    invariantes `422` antes da checagem de conflito `409`, ocultação `404`
    de exercícios privados de academias e preservação de
    `active`/`deactivatedAt`) e `AdminExerciseController` em
    `/api/v1/admin/exercises` (`POST`, `GET` com `?active`,
    `GET /{exerciseId}` e `PUT /{exerciseId}` sob `@RequirePlatformAdmin`);
    e validada a suíte completa (`StandardExerciseServiceTest`,
    `AdminExerciseControllerTest` e `AdminExerciseIntegrationTest` com
    Testcontainers PostgreSQL).)*
-   [x] EXE-03 (P0) Cadastrar nome, grupo muscular, equipamento e
    descrição. *(Concluído em 2026-12-13 — endurecido e validado sem nova
    migration sobre `V10`/`V11` o fluxo de cadastro e edição de `name`,
    `muscleGroup`, `equipment` e `description`: adicionados em `DomainText`
    `rejectControlCharacters`, `normalizeOptionalPreservingControlChars` e
    `stripOptional`; atualizados `SaveStandardExerciseRequest` e
    `Exercise.normalizeName`/`normalizeDescription` para rejeitar quebras
    de linha em `name` e bytes nulos/caracteres de controle inválidos em
    `name` e `description` antes de `trim()`/`strip()`, preservando
    multilinha legítima em `description`; atualizado
    `StandardExerciseService` para persistir via `saveAndFlush` traduzindo
    violações concorrentes de `uq_exercises_global_name` (`SQLState 23505`)
    para `409 ConflictException` sem mascarar erros não relacionados; e
    validados cadastro mínimo apenas com `name`, limpeza de opcionais via
    `PUT`, rejeição `400`/`422` de caracteres de controle e corrida
    concorrente em `create` e `update` em `ExerciseTest`,
    `StandardExerciseServiceTest`, `AdminExerciseControllerTest` e
    `AdminExerciseIntegrationTest` com Testcontainers PostgreSQL.)*
-   [x] EXE-04 (P0) Armazenar URL opcional de vídeo demonstrativo. *(Concluído
    em 2026-12-13 — criada política determinística offline de URLs de vídeo
    confiáveis em `ExerciseVideoUrl` sem nova migration sobre `V10`: rejeição
    de caracteres de controle antes de `trim()`/`strip()` (inclusive
    `\n`/`\t`/`\u0000` preservados por
    `DomainText.normalizeOptionalPreservingControlChars` em
    `SaveStandardExerciseRequest` e `UpdateExerciseVideoRequest`), HTTPS
    obrigatório sem `userinfo` nem portas customizadas, allowlist para
    YouTube (`youtube.com`, `www.youtube.com`, `m.youtube.com`, `youtu.be`,
    `www.youtube-nocookie.com`) e Vimeo (`vimeo.com`, `player.vimeo.com`)
    com validação de ID e canonicalização automática para formato
    incorporável (`https://www.youtube.com/embed/<id>` e
    `https://player.vimeo.com/video/<id>`); adicionados
    `Exercise.updateVideoUrl`, `UpdateExerciseVideoCommand`/`Request`,
    `StandardExerciseService.updateVideo` e o endpoint dedicado `PATCH
    /api/v1/admin/exercises/{exerciseId}/video` sob `@RequirePlatformAdmin`
    suportando definição, atualização e remoção (`null`/em branco) preservando
    demais campos; e validada a suíte completa (`ExerciseTest`,
    `StandardExerciseServiceTest`, `AdminExerciseControllerTest` e
    `AdminExerciseIntegrationTest` com Testcontainers PostgreSQL).)*
-   [x] EXE-05 (P0) Listar e pesquisar exercícios. *(Concluído: catálogo paginado
    e leitura individual multi-academia implementados com `ExerciseOrigin`,
    `ExerciseOriginFilter`, `ExerciseResponse`, `ExercisePageResponse`,
    `ExerciseCatalogQuery`, `ExerciseRepositoryCustom` + `ExerciseRepositoryImpl`
    (JPA Criteria ordenando por `LOWER(name), name, id`, filtro `active = true`,
    `LIKE ... ESCAPE '!'` apenas em `name`, `muscleGroup`, `equipment` e `origin`
    `ALL`/`GLOBAL`/`CUSTOM`), `ExerciseCatalogService` (validando `AcademyScope`
    de membro e isolamento via `AcademyIsolationPolicy`), e `ExerciseController` em
    `GET /api/v1/exercises` e `GET /api/v1/exercises/{exerciseId}` sob
    `@RequireAcademyMember` preservando consulta histórica de itens inativos e
    `404` anti-enumeração para personalizados de outra academia; validada a suíte
    completa com `ExerciseCatalogQueryTest`, `ExerciseRepositoryImplTest`,
    `ExerciseCatalogServiceTest`, `ExerciseControllerTest` e
    `ExerciseCatalogIntegrationTest` em Testcontainers PostgreSQL.)*
-   [x] EXE-06 (P1) Permitir exercícios personalizados por academia.
    *(Concluído: criação e edição de Exercícios Personalizados exclusivas para
    Profissional ativo implementadas com `SaveCustomExerciseRequest`,
    `SaveCustomExerciseCommand`, `CustomExerciseService` (`create` e `update`
    validando `AcademyScope`, `MembershipRole.PROFESSIONAL`, `findReadableById`
    + `AcademyIsolationPolicy.requireMutableOwned` retornando `403` para
    **Exercícios Padrão** globais e `404` anti-enumeração com `detail` uniforme
    para outra academia/ausentes), extração compartilhada em
    `ExerciseUniqueConstraintSupport` (reusada com `StandardExerciseService`),
    `ExerciseRepository.existsCustomByAcademyIdAndNormalizedNameAndIdNot*` para
    unicidade por academia no índice `uq_exercises_academy_name` (`409` inclusive
    sob concorrência) e `POST /api/v1/exercises` (`201` + `Location`) +
    `PUT /api/v1/exercises/{exerciseId}` (`200`, preservando edição de detalhes
    quando `active = false`) em `ExerciseController` sob `@RequireAcademyProfessional`;
    validada a suíte completa com `SaveCustomExerciseRequestTest`,
    `ExerciseUniqueConstraintSupportTest`, `CustomExerciseServiceTest`,
    `ExerciseControllerTest` e `ExerciseCustomIntegrationTest` em Testcontainers
    PostgreSQL.)*
-   [x] EXE-07 (P1) Desativar exercício sem quebrar fichas antigas.
    *(Concluído: desativação lógica e reativação idempotentes preservando
    histórico e sem exclusão física implementadas em
    `CustomExerciseService.deactivate`/`reactivate` (`PATCH
    /api/v1/exercises/{exerciseId}/deactivate` e `/reactivate` sob
    `@RequireAcademyProfessional`, com bloqueio `403` para globais e `404`
    uniforme anti-enumeração para outra academia/ausentes) e em
    `StandardExerciseService.deactivate`/`reactivate` (`PATCH
    /api/v1/admin/exercises/{exerciseId}/deactivate` e `/reactivate` sob
    `@RequirePlatformAdmin`, retornando `404` uniforme para personalizados de
    academia); itens inativos somem de `GET /api/v1/exercises` (catálogo ativo)
    e `?active=true`, mas permanecem íntegros em PostgreSQL (`chk_exercises_deactivated_at`),
    acessíveis via `GET /api/v1/exercises/{exerciseId}` para futuras fichas
    históricas (`TRE-*`), editáveis e com unicidade de nome reservada (`409`);
    validada a suíte completa com `CustomExerciseServiceTest`,
    `StandardExerciseServiceTest`, `ExerciseControllerTest`,
    `AdminExerciseControllerTest`, `ExerciseCustomIntegrationTest` e
    `AdminExerciseIntegrationTest` em Testcontainers PostgreSQL.)*
-   [x] EXE-08 (P2) Implementar upload/gestão de vídeos em serviço
    externo. *(Concluído em 2026-12-26 — opção gratuita **YouTube / Vimeo
    HTTPS** sem fluxo de upload pago/R2/S3, fechando **`EXE 9/9`**! Criada
    migration Flyway `V26__create_exercise_video_assets_schema.sql` com
    tabela `exercise_video_assets` (índices únicos parciais para vídeo
    principal ativo e `(exercise_id, provider, external_video_id)` ativo,
    checks de provedor, HTTPS, título não-branco e duração `1..3600s`);
    reaproveitamento de `ExerciseVideoUrl.parseRequired` com
    `VideoProvider`, `ExerciseVideoAsset`,
    `ExerciseVideoAssetRepository`, `ExerciseVideoAssetService` (lock
    `FOR UPDATE` em `exercises`, teto de `10` ativos `422`, duplicidade
    `409`, flush ordenado na troca de principal e sincronização
    transacional de `exercises.video_url` incluindo fallback na remoção) e
    `ExerciseVideoAssetController` (`/api/v1/admin/exercises/{id}/video-assets`
    e `/api/v1/exercises/{id}/video-assets`, leitura `@RequireAcademyMember`
    e escrita restrita a personalizados da própria academia); frontend com
    `ExerciseVideoAssetsPanel.tsx` em `/admin/exercicios` (controle de
    sequência/`AbortController`, `isMutating`, `extractFieldErrors` e
    acessibilidade ARIA). Validado após `code-review`: backend `20/20`
    (`ExerciseVideoAssetTest`, `ExerciseVideoAssetIntegrationTest`,
    `AdminExerciseIntegrationTest`, `ExerciseCustomIntegrationTest`,
    `LoggingPrivacyArchitectureTest` e `AcademyScopingArchitectureTest` —
    `BUILD SUCCESS`) e frontend `2/2` arquivos / `8/8` testes +
    `npm run build` limpo em `1.15s`.)*
-   [x] EXE-09 (P2) Permitir que o aluno solicite inclusão ou alteração de
    exercício para análise e aprovação/recusa pelo profissional. *(Concluído
    em 2026-12-25 — migration Flyway `V25__create_exercise_requests_schema.sql`
    estendendo `notifications.chk_notifications_type` com
    `EXERCISE_REQUEST_REVIEWED` e criando `exercise_requests` com FK composta
    `(student_id, academy_id) -> students(id, academy_id)`, checks de status,
    tipo, não-branco e par de revisão; domínio `com.fitmanager.exercise`
    (`ExerciseRequest`, `ExerciseRequestType`, `ExerciseRequestStatus`,
    `ExerciseRequestRepository`, `ExerciseRequestService`,
    `ExerciseRequestController` e DTOs sem vazar texto livre/`academyId` em
    `toString()`), validação single-line para `requestedExerciseName` (defesa
    em profundidade também em `NotificationService.normalizePlanTitle`), lock
    `FOR UPDATE` no aluno (`MAX_PENDING_PER_STUDENT = 20`) e na solicitação
    (`PENDING → APPROVED/REJECTED` final, `422` em re-revisão), listagens
    limitadas a `MAX_LIST_SIZE = 100`, notificação transacional
    `Propagation.MANDATORY` sem mutação automática de fichas; frontend
    `/aluno/solicitacoes` (`StudentExerciseRequestsPage.tsx`) com atalho em
    `StudentWorkoutPlanPage.tsx` (incluindo estado vazio), validação/foco,
    `extractFieldErrors` e atualização imediata da lista. Validado após
    `code-review`: backend `11/11` (`ExerciseRequestTest`,
    `ExerciseRequestIntegrationTest`, `AcademyScopingArchitectureTest`,
    `LoggingPrivacyArchitectureTest`, `NotificationIntegrationTest` — `BUILD
    SUCCESS`) e frontend `3/3` arquivos / `36/36` testes + `npm run build`
    limpo.)*

## 7. Planejamento e fichas de treino (TRE)

-   [x] TRE-01 (P0) Modelar ficha de treino, treinos/dias e exercícios
    prescritos. *(Concluído: migration `V12__create_workout_plans_schema.sql`
    com `uq_students_id_academy` em `students`, tabelas `workout_plans`,
    `workout_days` e `prescribed_exercises` isoladas via FKs compostas com
    `academy_id` (sem `CASCADE DELETE`), índice único parcial
    `uq_workout_plans_released_student` (`status = 'RELEASED'`), restrições
    posicionais `DEFERRABLE INITIALLY DEFERRED`, carga `NUMERIC(6,2)` e checks
    de domínio; termos canônicos adicionados em `GLOSSARY.md` (**Divisão de
    Treino**, **Exercício Prescrito**, **Ficha de Treino**); pacote
    `com.fitmanager.workout` com `WorkoutPlanStatus`, `WorkoutDomainValidation`,
    `WorkoutPlan`, `WorkoutDay`, `PrescribedExercise` e repositórios scoped
    (`WorkoutPlanRepository`, `WorkoutDayRepository`,
    `PrescribedExerciseRepository`); validada a suíte completa com
    `WorkoutPlanTest`, `WorkoutDayTest`, `PrescribedExerciseTest` e
    `WorkoutSchemaAndRepositoryIntegrationTest` em Testcontainers PostgreSQL.)*
-   [x] TRE-02 (P0) Criar ficha vinculada a um aluno.
-   [x] TRE-03 (P0) Definir objetivo, período/validade e observações da
    ficha. *(Concluído em 2026-12-14 — endpoint `PUT /api/v1/workout-plans/{workoutPlanId}`
    em `WorkoutPlanController` sob `@RequireAcademyProfessional`, payload único
    `SaveWorkoutPlanRequest`/`SaveWorkoutPlanCommand` compartilhado entre `POST` e `PUT`,
    edição de título, objetivo, vigência (`startsOn`/`endsOn`) e observações em fichas
    `DRAFT` e `RELEASED` preservando campos imutáveis e permitindo limpar opcionais,
    extração de `WorkoutPlan.ensureEditable()` bloqueando `ARCHIVED` (`422`), revalidação
    compartilhada de vínculo/usuário/academia ativos do aluno (`422`) e isolamento `404`
    anti-enumeração via `WorkoutPlanService.update`; validado com
    `SaveWorkoutPlanRequestTest`, `WorkoutPlanServiceTest`, `WorkoutPlanControllerTest` e
    `WorkoutPlanIntegrationTest` em Testcontainers PostgreSQL.)*
-   [x] TRE-04 (P0) Organizar treinos por dia ou divisão (A, B, C etc.). *(Concluído em
    2026-12-14 — endpoints `/api/v1/workout-plans/{workoutPlanId}/days` (`GET`, `POST` `201` +
    `Location`, `PUT /{workoutDayId}`, `PATCH /reorder`, `DELETE /{workoutDayId}` `204`) em
    `WorkoutDayController` sob `@RequireAcademyProfessional`, DTOs `SaveWorkoutDayRequest`/
    `Command`, `ReorderWorkoutDaysRequest`/`Command` e `WorkoutDayResponse` (sem `academyId`),
    `WorkoutDayService` com posicionamento sequencial (`max + 1`), lock pessimista
    `findByIdAndAcademyIdForUpdate` na ficha, reordenação completa usando `DEFERRABLE INITIALLY
    DEFERRED` da `V12`, exclusão com recompactação e bloqueio `422` quando houver
    `PrescribedExercise` vinculado (`existsByWorkoutDayIdAndAcademyId`), compartilhamento de
    regras em `WorkoutAccessSupport` (`DRAFT`/`RELEASED` editáveis, `ARCHIVED` e aluno/academia
    inativos bloqueados com `422`, leitura histórica preservada e `404` anti-enumeração);
    validado com `SaveWorkoutDayRequestTest`, `ReorderWorkoutDaysRequestTest`,
    `WorkoutDayServiceTest`, `WorkoutDayControllerTest` e `WorkoutDayIntegrationTest` em
    Testcontainers PostgreSQL.)*
-   [x] TRE-05 (P0) Adicionar exercícios à sessão. *(Concluído em 2026-12-14 —
    endpoints `GET` e `POST` (`201` + `Location`) em
    `/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises` via
    `PrescribedExerciseController` sob `@RequireAcademyProfessional`, contratos
    `SavePrescribedExerciseRequest`/`Command` e `PrescribedExerciseResponse` com resumo
    `ExerciseSummary` (sem `academyId`), `PrescribedExerciseService` com adição sequencial
    (`max + 1`) sob lock pessimista na ficha pai, consulta em lote via
    `ExerciseRepository.findAllReadableByIdInAndAcademyId` sem N+1, permissão para repetir o mesmo
    `exerciseId` na divisão, bloqueio `422` para exercício `active = false`, `ARCHIVED` e
    aluno/academia inativos, preservação histórica no `GET` e `404` anti-enumeração para
    ficha/divisão/exercício de outra academia; validado com
    `SavePrescribedExerciseRequestTest`, `PrescribedExerciseServiceTest`,
    `PrescribedExerciseControllerTest` e `PrescribedExerciseIntegrationTest` em Testcontainers
    PostgreSQL.)*
-   [x] TRE-06 (P0) Definir ordem, séries, repetições, carga sugerida,
    descanso e observações. *(Concluído em 2026-12-14 — consulta unitária
    `GET /{prescribedExerciseId}` (`200`), definição/atualização de ordem e parâmetros
    `PUT /{prescribedExerciseId}` (`200`) e `position` opcional no `POST` (`1..N+1`, padrão
    `max + 1`) em `/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises` via
    `PrescribedExerciseController` sob `@RequireAcademyProfessional`, evolução compartilhada de
    `SavePrescribedExerciseRequest`/`Command` com `@Min(1)` mantendo compatibilidade de 6
    argumentos, resequenciamento contíguo `1..N` via `resequenceExcludingTarget` sob lock
    pessimista na ficha pai e `DEFERRABLE INITIALLY DEFERRED` da `V12`, preservação de `position`
    quando `null` no `PUT` e limpeza de opcionais (`suggestedLoadKg`, `restSeconds`, `notes`),
    manutenção de prescrição do mesmo `exerciseId` desativado (`REGRAS_DE_NEGOCIO.md` §4.5) com
    bloqueio `422` ao trocar para outro exercício desativado, rejeição `422` fora da faixa/ficha
    `ARCHIVED`/aluno inativo e `404` anti-enumeração; validado com
    `SavePrescribedExerciseRequestTest`, `PrescribedExerciseServiceTest`,
    `PrescribedExerciseControllerTest` e `PrescribedExerciseIntegrationTest` em Testcontainers
    PostgreSQL, suíte completa `269/269`.)*
-   [x] TRE-07 (P0) Editar e reorganizar exercícios. *(Concluído em 2026-12-14 —
    endpoints `PATCH /reorder` (`200 OK` com lista ordenada carregada em lote sem N+1),
    `PATCH /{prescribedExerciseId}/move` (`200 OK` para mover entre divisões da mesma ficha ou
    reposicionar na própria divisão com idempotência) e `DELETE /{prescribedExerciseId}` (`204 No
    Content` com recompactação sequencial `1..N`) em
    `/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises` via
    `PrescribedExerciseController` sob `@RequireAcademyProfessional`; remoção de `updatable = false`
    em `PrescribedExercise.workoutDayId` com método `moveToDay(...)`, contratos
    `ReorderPrescribedExercisesRequest`/`Command` e `MovePrescribedExerciseRequest`/`Command`,
    extração compartilhada de `WorkoutAccessSupport.resolveOrderedPermutation`, lock pessimista na
    ficha pai, resequenciamento via `DEFERRABLE INITIALLY DEFERRED` da `V12`, preservação de
    exercícios desativados no catálogo (`REGRAS_DE_NEGOCIO.md` §4.5), bloqueio `422` para
    `ARCHIVED`/aluno ou academia inativos/permutações divergentes/faixa de posição e `404`
    anti-enumeração cross-academy/cross-plan/cross-day; validado com `PrescribedExerciseTest`,
    `ReorderPrescribedExercisesRequestTest`, `MovePrescribedExerciseRequestTest`,
    `PrescribedExerciseServiceTest`, `PrescribedExerciseControllerTest` e
    `PrescribedExerciseIntegrationTest` em Testcontainers PostgreSQL, suíte completa `274/274`.)*
-   [x] TRE-08 (P0) Salvar rascunho e liberar ficha ao aluno. *(Concluído em 2026-12-14 —
    coexistência de múltiplos rascunhos (`DRAFT`) com eventual ficha `RELEASED` vigente e
    operação explícita `PATCH /api/v1/workout-plans/{workoutPlanId}/release` (`200 OK` com
    `WorkoutPlanResponse` sem `academyId`) via `WorkoutPlanController` sob
    `@RequireAcademyProfessional`; projeção escalar `WorkoutPlanRepository.findStudentIdByIdAndAcademyId`
    evitando entidade stale no cache L1 antes do lock, lock pessimista sequencial em `Student`
    (`StudentRepository.findByIdAndAcademyIdForUpdate` via
    `WorkoutAccessSupport.lockAndValidateEligibleStudentMembership`) e na ficha alvo
    (`findPlanInAcademyForUpdate`), `WorkoutPlan.ensureReleasableOn(LocalDate)`, checagem em
    lote sem N+1 de divisões não vazias (`WorkoutDayRepository` e
    `PrescribedExerciseRepository.findAllByWorkoutDayIdInAndAcademyId`) preservando exercícios
    desativados no catálogo (`REGRAS_DE_NEGOCIO.md` §4.5), bloqueios `422` sem arquivar ficha
    vigente em falhas (`RELEASED`/`ARCHIVED`, `endsOn` expirada em UTC, ficha/divisão vazia ou
    aluno/usuário/academia inativos), `404` anti-enumeração e substituição atômica arquivando a
    ficha `RELEASED` anterior (`saveAndFlush`) antes da liberação da nova respeitando
    `uq_workout_plans_released_student`; validado com `WorkoutPlanTest`, `WorkoutPlanServiceTest`,
    `WorkoutPlanControllerTest` e `WorkoutPlanIntegrationTest` em Testcontainers PostgreSQL
    incluindo concorrência `CyclicBarrier`, suíte completa `277/277`.)*
-   [x] TRE-09 (P0) Manter fichas anteriores no histórico. *(Concluído em 2026-12-15 —
    arquivamento manual idempotente em `PATCH /api/v1/workout-plans/{workoutPlanId}/archive`
    (`200 OK` com `WorkoutPlanResponse` sem `academyId`, preservando `archivedAt` e `updatedAt`
    originais em fichas já `ARCHIVED`) via `WorkoutPlanController` sob `@RequireAcademyProfessional`
    e sem endpoint `DELETE` físico (`REGRAS_DE_NEGOCIO.md` §§5.7, 10.1); projeção escalar
    `WorkoutPlanRepository.findStudentIdByIdAndAcademyId` seguida de lock sequencial `Student ->
    WorkoutPlan` (`WorkoutAccessSupport.lockAndValidateActiveAcademyForStudent` com
    `StudentPlanAction.ARCHIVE`), permitindo arquivar fichas `DRAFT`/`RELEASED` mesmo com
    vínculo/usuário de aluno desativados e bloqueando academia desativada (`422` no service / `403`
    via HTTP); filtro opcional `?status=DRAFT|RELEASED|ARCHIVED` em
    `GET /api/v1/students/{studentId}/workout-plans` (`400 ProblemDetail` em valor inválido) com
    ordenação `archivedAt DESC, id DESC` no histórico `ARCHIVED` via
    `findAllByStudentIdAndAcademyIdAndStatusOrderByArchivedAtDescIdDesc` e manutenção de
    `createdAt DESC, id DESC` nos demais estados ou sem filtro; preservação integral de fichas
    `ARCHIVED` com divisões e exercícios desativados nos `GET`s granulares e bloqueio `422` em
    toda mutação; validado com `WorkoutPlanServiceTest`, `WorkoutPlanControllerTest` e
    `WorkoutPlanIntegrationTest` em Testcontainers PostgreSQL incluindo concorrência `archive` ×
    `release` e ordenação oposta `archivedAt DESC` vs `createdAt DESC`, suíte completa `282/282`.)*
-   [x] TRE-10 (P1) Duplicar ficha ou usar modelos. *(Concluído em 2026-12-15 —
    endpoint `POST /api/v1/workout-plans/{workoutPlanId}/duplicate` (`201 Created`, header
    `Location`, body `WorkoutPlanResponse` sem `academyId`) via `WorkoutPlanController` sob
    `@RequireAcademyProfessional`, com payload opcional `DuplicateWorkoutPlanRequest`/`Command`
    (`targetStudentId` opcional defaultando para o mesmo aluno, overrides opcionais de
    `title`/`goal`/`notes`/`startsOn`/`endsOn`, normalização compartilhada
    `DomainText.trimLateralSpacesPreservingEmpty` distinguindo `title == null` de branco explícito
    `400` e preservando controles para validação `422`); orquestração
    `WorkoutPlanService.duplicate` com projeção escalar `findStudentIdByIdAndAcademyId`, lock
    sequencial `Student -> WorkoutPlan` (`StudentPlanAction.DUPLICATE`), herança de título/objetivo/notas
    com `startsOn`/`endsOn` limpos por padrão e linhagem via `sourcePlanId` (`V12`), cópia em lote
    sem N+1 de `WorkoutDay` (`1..N`) e `PrescribedExercise` (`1..M`), permissão de copiar fichas
    `DRAFT`/`RELEASED`/`ARCHIVED` inclusive de aluno origem desativado e com exercícios inativos no
    catálogo (`REGRAS_DE_NEGOCIO.md` §4.5), bloqueio `422` para destino/usuário/academia inativos e
    `404` anti-enumeração para origem ou `targetStudentId` estrangeiros; validado com
    `DuplicateWorkoutPlanRequestTest`, `SaveWorkoutPlanRequestTest`, `WorkoutPlanServiceTest`,
    `WorkoutPlanControllerTest` e `WorkoutPlanIntegrationTest` em Testcontainers PostgreSQL,
    suíte completa `288/288`.)*
-   [x] TRE-11 (P0) Validar que somente ficha liberada seja apresentada
    como atual. *(Concluído em 2026-12-15 — endpoints complementares
    `GET /api/v1/students/me/workout-plan` sob `@RequireAcademyStudent` (resolvendo o aluno no
    servidor via `StudentRepository.findByUserIdAndAcademyId` apoiado em `uq_students_academy_user`,
    validando elegibilidade ativa em `WorkoutAccessSupport.validateOwnStudentEligibility` com
    `StudentPlanAction.VIEW_OWN`) e `GET /api/v1/students/{studentId}/workout-plans/current` sob
    `@RequireAcademyProfessional` (permitindo consulta pelo profissional mesmo com aluno
    desativado e `404` anti-enumeração cross-academy) via `WorkoutPlanController` e
    `WorkoutPlanService` (`getOwnCurrentWorkoutPlan` e `getCurrentByStudent` `@Transactional(readOnly = true)`
    compartilhando `findCurrentPlanResponse`), avaliando exclusivamente `status == RELEASED` e
    vigência em UTC via `WorkoutPlan.isEffectiveOn(hoje UTC)` sem mutações silenciosas,
    retornando `200 OK` com `WorkoutPlanResponse` sem `academyId` ou `204 No Content` quando há
    somente rascunhos `DRAFT`, histórico `ARCHIVED`, ficha `RELEASED` futura/expirada ou nenhuma
    ficha; validado com `WorkoutPlanServiceTest`, `WorkoutPlanControllerTest` e
    `WorkoutPlanIntegrationTest` em Testcontainers PostgreSQL cobrindo isolamento entre alunos,
    usuário multi-papel com `X-Academy-Id`, bloqueio `403` do aluno em rotas profissionais e
    `ADR-0002` após desativação, suíte completa `292/292`.)*

## 8. Área do aluno (ALP)

-   [x] ALP-01 (P0) Criar painel inicial do aluno. *(Concluído em
    2026-12-22 — substituído o placeholder de `/aluno` por
    `StudentHomePage` responsivo (mobile-first), 100% somente-leitura e
    sem alterar o backend, consumindo 5 endpoints já existentes com
    `Authorization: Bearer` e `X-Academy-Id`:
    `GET /api/v1/students/me`,
    `GET /api/v1/students/me/workout-plan` (`200`/`204`),
    `GET /api/v1/workout-sessions/active` (`200`/`204`),
    `GET /api/v1/workout-sessions/frequency` (30 dias UTC) e
    `GET /api/v1/workout-sessions?page=0&size=5`. Adicionados
    `frontend/src/student/{types,api,format}.ts` (com
    `Promise.allSettled` isolando falhas por seção, propagação de
    `401` para `AuthContext.clearSession()` sem chamar `/logout` e
    `AbortController`), limpeza de estado stale na troca de academia
    multi-academia, tratamento de sessão avulsa e singularização,
    estados de loading/vazio/erro recuperável e atalhos `Em breve`
    para `ALP-02..ALP-09`. Alinhado `WeeklyFrequencyItemResponse`
    (`week`, `weekStartDate`) ao contrato Java após revisão. Validado:
    `typecheck` OK, Vitest `8` arquivos / `43/43` (`StudentHomePage.test.tsx`
    `6/6`, `student/api.test.ts` `6/6`, `App.test.tsx` `13/13`) e
    `npm run build` OK (`537ms`).)*
-   [x] ALP-02 (P0) Exibir ficha atual e treinos disponíveis.
    *(Concluído em 2026-12-22 — adicionado endpoint somente-leitura
    `GET /api/v1/students/me/workout-plan/days` (`@RequireAcademyStudent`,
    sem migration e sem alterar `/students/me/workout-plan` nem
    `WorkoutDayController`), retornando `StudentWorkoutDayResponse` sem
    `academyId` com divisões ordenadas da ficha `RELEASED` vigente em
    UTC e `exercisesCount` em lote via
    `PrescribedExerciseRepository.countByWorkoutDayIdsAndAcademyId`
    (`200` ou `204` se inexistente/expirada/`DRAFT`). No frontend,
    criada rota protegida `/aluno/ficha` (`StudentWorkoutPlanPage`),
    ativados os links de ficha completa em `StudentHomePage`,
    `fetchCurrentWorkoutPlanDays` em `student/api.ts`, limpeza de erro
    e loading no retry, `whitespace-pre-line` em notas, isolamento por
    `activeAcademyId` e `clearSession()` em `401`. Extraído helper
    `findCurrentReleasedPlan` em `WorkoutPlanService` e reforçado
    isolamento A × B (com `?studentId=` ignorado, `DRAFT` e expirada)
    em `StudentWorkoutPlanDaysIntegrationTest`. Validado — Backend:
    `WorkoutPlanServiceTest` `13/13`, `WorkoutPlanControllerTest` `9/9`
    e `StudentWorkoutPlanDaysIntegrationTest` `1/1` (`BUILD SUCCESS`);
    Frontend: `typecheck` OK, Vitest `9` arquivos / `51/51`
    (`StudentWorkoutPlanPage.test.tsx` `5/5`, `App.test.tsx` `15/15`,
    `student/api.test.ts` `7/7`) e `npm run build` OK (`491ms`).)*
-   [x] ALP-03 (P0) Exibir exercícios, séries, repetições, descanso e
    observações. *(Concluído em 2026-12-22 — adicionado endpoint
    somente-leitura
    `GET /api/v1/students/me/workout-plan/days/{workoutDayId}/exercises`
    (`@RequireAcademyStudent`, sem migration e sem alterar
    `WorkoutPlanController` nem `PrescribedExerciseController`) via
    `StudentWorkoutDayExercisesController` e
    `PrescribedExerciseService.listOwnCurrentDayExercises`, reaproveitando
    `PrescribedExerciseResponse` (sem `academyId`), leitura em lote sem
    N+1 (preservando exercícios inativos no catálogo) e `404` uniforme
    anti-enumeração para ficha ausente/expirada/`DRAFT` ou divisão de
    outro aluno. No frontend, criada rota protegida
    `/aluno/ficha/treinos/:workoutDayId` (`StudentWorkoutDayPage` e
    `buildStudentWorkoutDayRoute`), formatadores `pt-BR` em
    `student/format.ts` (`MuscleGroup`/`Equipment`/descanso/carga),
    `fetchCurrentWorkoutPlanDayExercises` em `student/api.ts`, link
    `Ver exercícios →` nos cards de `StudentWorkoutPlanPage`, estados de
    loading/vazio/`404` amigável/erro+retry, troca multi-academia com
    `AbortController` e `clearSession()` em `401`. Validado — Backend:
    `PrescribedExerciseServiceTest` `6/6`,
    `StudentWorkoutDayExercisesControllerTest` `1/1` e
    `StudentWorkoutPlanDaysIntegrationTest` `1/1` (`8/8`, `BUILD
    SUCCESS`); Frontend: `typecheck` OK, Vitest `10` arquivos / `58/58`
    (reteste pós-revisão `StudentWorkoutPlanPage.test.tsx` `5/5` e
    `App.test.tsx` `16/16` validando clique `/aluno/ficha` →
    `/aluno/ficha/treinos/day-1`) e `npm run build` OK (`657ms`).)*
-   [x] ALP-04 (P0) Exibir vídeo quando houver URL válida. *(Concluído em
    2026-12-22 — sem alterações no backend, reutilizando
    `exercise.videoUrl` já validado/canonicalizado por
    `ExerciseVideoUrl.java`. Adicionada defesa em profundidade em
    `frontend/src/student/videoUrl.ts` (HTTPS obrigatório, rejeição de
    controles C0/C1, `@` e `:443` explícitos, `> 500` chars, parâmetro
    `v` duplicado e allowlist YouTube/Vimeo com canonicalização de IDs)
    e componente expansível `frontend/src/components/ExerciseVideoEmbed.tsx`
    (carregamento sob demanda em `iframe` `aspect-video` com
    `loading="lazy"`, `referrerPolicy`, `sandbox`, `aria-controls`
    condicional e link externo `target="_blank" rel="noopener
    noreferrer"`), integrado a `StudentWorkoutDayPage`. Quando a URL é
    `null` ou inválida, nenhum botão nem player é exibido. Validado:
    suíte completa `11` arquivos / `62/62` + reteste pós-revisão
    `videoUrl.test.ts` `3/3` e `StudentWorkoutDayPage.test.tsx` `6/6`
    (`9/9`, incl. `videoUrl: null`, `javascript:`, host estranho,
    `C1`/`@`/`:443`/`500..501` chars e `target`/`rel`) + `tsc --noEmit`
    e `vite build` OK (`514ms`).)*
-   [x] ALP-05 (P0) Permitir iniciar um treino. *(Concluído em
    2026-12-22 — sem alterações no backend, reutilizando
    `POST /api/v1/workout-sessions` (`201`/`409`),
    `GET /api/v1/workout-sessions/active` (`200`/`204`) e
    `GET /api/v1/workout-sessions/{sessionId}` (`200`/`404`). Adicionada
    rota protegida `/aluno/sessoes/:sessionId` (`StudentSessionPage`),
    `buildStudentSessionRoute`, tipos completos de execução em
    `student/types.ts`, `startWorkoutSession`/`fetchWorkoutSessionById`
    em `student/api.ts`, hook `useStartWorkoutSession` (com
    `AbortController`, reset na troca de academia, guarda
    `isResolvingActive`, `401` → `clearSession()` sem `/logout` e `409`
    com resolução de sessão ativa) e alerta reutilizável
    `StartSessionAlert`. Botões **Iniciar treino** adicionados em
    `StudentWorkoutPlanPage` e `StudentWorkoutDayPage`, link
    **Continuar treino →** no banner ativo e **Iniciar treino avulso**
    em `StudentHomePage`; nomes/vídeos resolvidos best-effort com
    fallback `"Exercício #<posição>"`. Validado: `typecheck` OK, Vitest
    `12` arquivos / `73/73` (`StudentSessionPage.test.tsx` `6/6`,
    `StudentWorkoutDayPage.test.tsx` `8/8`, `StudentHomePage.test.tsx`
    `6/6`, `student/api.test.ts` `10/10`, `App.test.tsx` `17/17`) e
    `npm run build` OK (`404ms`).)*
-   [x] ALP-06 (P0) Permitir registrar séries, repetições e carga
    executadas. *(Concluído em 2026-12-22 — sem alterações no backend,
    reutilizando os endpoints de `EVO-03` em `ExecutedSetController`
    (`POST`/`PUT`/`DELETE /api/v1/workout-sessions/{sessionId}/exercises/{executedExerciseId}/sets`).
    Adicionados `SaveExecutedSetPayload`, `addExecutedSet`,
    `updateExecutedSet` e `deleteExecutedSet` em
    `frontend/src/student/{types,api}.ts`, além do componente inline
    `ExerciseSetsEditor` em `StudentSessionPage` (vírgula decimal
    `pt-BR`, validação espelhada em `SaveExecutedSetRequest` com limite
    `Integer.MAX_VALUE` e `0..9999,99`, ordenação defensiva por
    `setNumber`, checkbox **Concluída**, edição inline, remoção e modo
    somente-leitura para sessões `COMPLETED`/`CANCELLED`). Pós-mutação
    recarrega `GET /api/v1/workout-sessions/{sessionId}` mantendo
    `summary`/`setNumber` do backend; erro de refresh é isolado em
    banner **Atualizar sessão** evitando `POST` duplicado; `finally`
    protegido por `mutationControllerRef === controller` e `401` aciona
    `clearSession()` sem `/logout`. Validado: suíte completa `13`
    arquivos / `79/79` + reteste pós-revisão
    `ExerciseSetsEditor.test.tsx` `3/3` e
    `StudentSessionPage.test.tsx` `8/8` (`11/11`), `typecheck` OK e
    `npm run build` OK (`565ms`).)*
-   [x] ALP-07 (P0) Permitir concluir exercício e finalizar sessão.
    *(Concluído em 2026-12-22 — sem alterações no backend, reutilizando
    `EVO-02` e `EVO-03` (`PATCH .../exercises/{id}` e
    `PATCH /api/v1/workout-sessions/{id}/{complete|cancel}`). Adicionados
    `UpdateExecutedExercisePayload`, `CloseWorkoutSessionPayload`,
    `updateExecutedExercise`, `completeWorkoutSession` e
    `cancelWorkoutSession` em `frontend/src/student/{types,api}.ts`.
    Em `StudentSessionPage`, adicionados botões **Concluir exercício** /
    **Pular** / **Reabrir** por exercício (recarregando `summary` do
    servidor) e seção **Encerrar sessão** com observações finais
    opcionais (`MAX_SESSION_NOTES_LENGTH = 500`, omitindo `notes` quando
    em branco para preservar o texto existente), confirmação inline para
    **Finalizar sessão** / **Cancelar sessão** (sessões encerradas são
    imutáveis no MVP), transição imediata para modo somente-leitura com
    `completedAt`/`cancelledAt`, trava `busyExerciseId !== null` em
    `handleCloseSession` e nos botões de confirmação e `401` →
    `clearSession()` sem `/logout`. Validado: suíte completa `13`
    arquivos / `84/84` + reteste pós-revisão `student/api.test.ts`
    `12/12` e `StudentSessionPage.test.tsx` `12/12` (`24/24`),
    `typecheck` OK e `npm run build` OK (`1.39s`).)*
-   [x] ALP-08 (P0) Consultar histórico próprio de treinos. *(Concluído
    em 2026-12-22 — sem alterações no backend, reutilizando
    `GET /api/v1/workout-sessions` de `EVO-05`. Adicionada rota
    protegida `ROUTES.studentHistory = '/aluno/historico'`
    (`StudentHistoryPage`), `WorkoutSessionHistoryParams` e
    `fetchWorkoutSessionHistory` em `frontend/src/student/api.ts`
    (reaproveitado por `fetchRecentWorkoutSessions`), filtros de estado e
    período UTC (`from <= to` com `aria-invalid`/`aria-describedby`),
    botões **Aplicar filtros** / **Limpar**, paginação
    **Anterior**/**Próxima**, links **Ver detalhes →** para
    `/aluno/sessoes/:sessionId`, reset limpo de página/filtros via
    `handleAcademyChange` na troca multi-academia, `AbortController` e
    `401` → `clearSession()` sem `/logout`. Ativados os links **Histórico
    completo**, **Ver histórico completo →** e **Detalhes →** em
    `StudentHomePage`. Validado: `13/13` outras suítes (`87/87`) em
    `task-5460` + `StudentHistoryPage.test.tsx` `5/5` pós-ajuste
    (`14/14` arquivos, `92/92` testes), `typecheck` OK e
    `npm run build` OK (`813ms`).)*
-   [x] ALP-09 (P1) Exibir calendário/frequência. *(Concluído em
    2026-12-23 — sem alterações no backend, reutilizando `EVO-06`
    (`GET /api/v1/workout-sessions/frequency`) e `EVO-05`
    (`GET /api/v1/workout-sessions?status=COMPLETED&size=100`).
    Adicionada rota protegida `ROUTES.studentFrequency =
    '/aluno/frequencia'` (`StudentFrequencyPage`),
    `WorkoutFrequencyParams` em `frontend/src/student/api.ts`, seletor
    de janela (`30`/`60`/`90` dias UTC), 4 KPIs, **calendário mensal
    UTC** clicável (1 sessão → `/aluno/sessoes/:id`; múltiplas →
    `/aluno/historico`, com aviso de truncamento quando
    `totalElements > 100`), **resumo semanal** proporcional com estado
    vazio corrigido para `totalCompletedSessions === 0 ||
    weeklyBreakdown.length === 0`, reset via `handleAcademyChange`,
    `AbortController` e `401` → `clearSession()` sem `/logout`. Ativado
    o último atalho **Calendário e frequência** e link **Ver
    calendário →** em `StudentHomePage` (zero atalhos `Em breve`
    restantes). Validado: suíte completa `15` arquivos / `100/100` +
    reteste pós-revisão `StudentFrequencyPage.test.tsx` `5/5`,
    `typecheck` OK e `npm run build` OK (`917ms`).)*
-   [x] ALP-10 (P0) Garantir experiência responsiva em celular.
    *(Concluído em 2026-12-23 — sem alterações no backend, fechando
    **ALP 10/10**! Adicionado `viewport-fit=cover` em
    `frontend/index.html`, nova barra de navegação inferior fixa mobile
    `StudentBottomNav` (`sm:hidden`, `min-h-14`,
    `pb-[env(safe-area-inset-bottom)]`, `focus-visible:ring-2`, ícones
    SVG inline `aria-hidden` e `aria-current="page"` com match exato em
    `/aluno` e prefixo com barra em `/aluno/ficha`, `/aluno/historico` e
    `/aluno/frequencia`), e ajustes responsivos consistentes nas 6
    páginas (`StudentHomePage`, `StudentWorkoutPlanPage`,
    `StudentWorkoutDayPage`, `StudentSessionPage`, `StudentHistoryPage`,
    `StudentFrequencyPage`) e nos 3 componentes compartilhados
    (`ExerciseSetsEditor`, `ExerciseVideoEmbed`, `StartSessionAlert`):
    alvos de toque `min-h-11` (`44px`) em mobile (`sm:min-h-0` no
    desktop), inputs/selects/textareas com `text-base sm:text-sm`
    evitando auto-zoom no iOS Safari, folga inferior
    `pb-[calc(5.5rem+env(safe-area-inset-bottom))] sm:py-8` em `<main>`,
    padding de cards `p-5 sm:p-6` (`p-4 sm:p-6` no calendário) e
    proteções `min-w-0`/`break-words`/`max-w-full` contra overflow em
    `320px–390px` (incl. `<input type="date">` e notas). Revisão de
    código (`0 Blocker / 0 High / 4 Medium / itens Low`) aplicada antes
    do reteste final. Validado: `typecheck` OK, suíte completa Vitest
    `16/16` arquivos / `106/106` testes + reteste pós-revisão `9/9`
    arquivos / `71/71` testes e `npm run build` OK (`377ms`).)*

## 9. Registros e evolução (EVO)

-   [x] EVO-01 (P0) Modelar registro de execução de treino. *(Concluído em
    2026-12-16 — `com.fitmanager.execution` com `WorkoutSession`,
    `ExecutedExercise` e `ExecutedSet`, migration `V13` com FKs compostas
    por `academy_id`, índice único parcial de uma sessão `IN_PROGRESS` por
    aluno, ficha vinculada obrigatoriamente ao próprio aluno, snapshot
    imutável da prescrição preservado via `ON DELETE SET NULL
    (prescribed_exercise_id)`, ordenação `DEFERRABLE`, imutabilidade de
    sessões `COMPLETED`/`CANCELLED` (§6.8) e validações compartilhadas em
    `DomainValidation`, validado em `@Tag("unit")` e `@IntegrationTest`.)*
-   [x] EVO-02 (P0) Registrar início e conclusão de sessão. *(Concluído em
    2026-12-20 — `WorkoutSessionController`, `WorkoutSessionService`,
    comandos/requests/responses e `UniqueConstraintSupport` compartilhado:
    endpoints exclusivos de aluno em `/api/v1/workout-sessions` (`POST`
    iniciando a partir de dia de ficha `RELEASED` vigente com snapshot dos
    `ExecutedExercise` em `PENDING` ou avulso, `GET /active` `200`/`204`,
    `GET /{sessionId}`, `PATCH /{sessionId}/complete` e `.../cancel` com
    `notes` opcional/atômico e imutabilidade `422` pós-encerramento), lock
    pessimista na ficha e na sessão, revalidação de elegibilidade ativa no
    serviço, `409` na pré-checagem e em corrida concorrente `23505`,
    validado em `@Tag("unit")` e `@IntegrationTest`.)*
-   [x] EVO-03 (P0) Registrar exercícios e séries realmente executados.
    *(Concluído em 2026-12-20 — `ExecutedExerciseController`,
    `ExecutedSetController`, `ExecutedExerciseService`,
    `ExecutedSetService`, `ExecutionAccessSupport` compartilhado e
    carregamento em lote de `sets` nas respostas da sessão: endpoints
    exclusivos do aluno para adicionar/atualizar/remover exercícios avulsos
    (bloqueando remoção de exercícios prescritos via `isFromPrescription()`
    mesmo após `ON DELETE SET NULL`) e CRUD de séries com consultas
    `COALESCE(MAX(...), 0)` e recompactação `1..N` via `DEFERRABLE`, lock
    pessimista na sessão raiz, elegibilidade ativa (`UserStatus.ACTIVE`),
    validado em `@Tag("unit")` e `@IntegrationTest`.)*
-   [x] EVO-04 (P0) Diferenciar prescrição da execução real. *(Concluído em
    2026-12-20 — contrato de resposta estruturado sem duplicação em
    `com.fitmanager.execution` (`ExecutedExerciseOrigin` `PRESCRIBED`/`EXTRA`,
    `PrescribedSnapshotResponse`, `PerformedSummaryResponse` com aritmética
    exata `BigDecimal` escala 2 apenas sobre séries concluídas e
    `Math.addExact`, invariante `origin` ⇔ `prescribed != null` e
    `WorkoutSessionSummaryResponse` planejado vs realizado), mantendo
    `PRESCRIBED` mesmo após `ON DELETE SET NULL` e validando `403` para
    aluno em mutações de ficha, divisões e exercícios prescritos em
    `PrescriptionExecutionSeparationIntegrationTest` e `@Tag("unit")`.)*
-   [x] EVO-05 (P0) Exibir histórico ao aluno e ao profissional
    autorizado. *(Concluído em 2026-12-20 — consultas paginadas e
    filtráveis via `WorkoutSessionHistoryController`,
    `WorkoutSessionHistoryService` e JPQL dinâmico tipado em
    `WorkoutSessionRepositoryImpl`: `GET /api/v1/workout-sessions` (aluno),
    `GET /api/v1/students/{studentId}/workout-sessions` e
    `GET /api/v1/students/{studentId}/workout-sessions/{sessionId}`
    (profissional), filtros `status`, `workoutPlanId`, `from`/`to` UTC
    (`422` se `from > to`), paginação `page`/`size` (`400` para inválidos,
    proteção contra overflow `offset > Integer.MAX_VALUE`), ordenação
    determinística `startedAt DESC, id DESC`, carregamento em lote de
    resumos (`summary`) sem N+1, leitura histórica de alunos desativados
    pelo profissional e `404` anti-enumeração, sem nova migration.
    Validado com suíte completa: `337` testes passando, `0` falhas.)*
-   [x] EVO-06 (P1) Exibir frequência e evolução de cargas. *(Concluído em
    2026-12-20 — indicadores determinísticos em Java (`BigDecimal` escala 2)
    exclusivamente sobre sessões `COMPLETED` e séries `completed = true` via
    `WorkoutProgressController`, `WorkoutProgressService`,
    `WorkoutProgressQuery` e `WorkoutProgressCalculator`:
    `GET /api/v1/workout-sessions/frequency` e
    `GET /api/v1/workout-sessions/exercises/{exerciseId}/progression`
    (aluno), além das rotas espelhadas em
    `/api/v1/students/{studentId}/workout-sessions/...` (profissional,
    inclusive alunos desativados), janela UTC padrão de 30 dias (máx. 366,
    `422` fora das regras), breakdown semanal ISO contínuo, streak atual,
    melhor série, delta de carga, consultas em lote sem N+1 e sem nova
    migration. Validado com suíte completa: `349` testes passando,
    `0` falhas.)*
-   [x] EVO-07 (P1) Identificar alunos sem registros recentes. *(Concluído em
    2026-12-20 — endpoint paginado exclusivo do profissional
    `GET /api/v1/workout-sessions/inactive-students` via
    `InactiveStudentsController`, `InactiveStudentsService`,
    `InactiveStudentsQuery` e consulta JPQL agregada com contagem
    `NOT EXISTS` em `WorkoutSessionRepositoryImpl` (`INACTIVE_ELIGIBILITY_FROM`
    e enums vinculados como parâmetros), filtrando apenas alunos com vínculo
    ativo e conta `ACTIVE` cadastrados até `cutoffAt = now - days` (padrão
    `14`, faixa `1..365`) sem sessão `COMPLETED` após o corte, ordenando
    `neverTrained` primeiro seguido por `lastSessionStartedAt ASC`,
    `LOWER(name) ASC` e `studentId ASC`, com guarda `offset > Integer.MAX_VALUE`,
    sem expor `academyId` e sem nova migration. Validado com suíte completa:
    `356` testes passando, `0` falhas.)*
-   [x] EVO-08 (P1) Sinalizar fichas que podem precisar de revisão, sem
    alterar automaticamente. *(Concluído em 2026-12-20 — endpoint paginado
    somente leitura exclusivo do profissional
    `GET /api/v1/workout-plans/review-alerts` via
    `WorkoutPlanReviewController`, `WorkoutPlanReviewService`,
    `WorkoutPlanReviewQuery`, `WorkoutPlanReviewEvaluator` e
    `WorkoutPlanReviewQueryRepository` (consulta JPQL agregada única),
    avaliando fichas `RELEASED` de alunos ativos segundo 5 motivos
    informativos (`EXPIRED`, `EXPIRING_SOON`, `NO_RECENT_ACTIVITY`,
    `STALE_AGE`, `HIGH_USAGE`), filtro opcional `reason`, ordenação por
    urgência, paginação segura contra overflow, garantia explícita de zero
    mutação automática (`§§7.3–7.4`), sem expor `academyId` e sem nova
    migration. Validado com suíte completa: `365` testes passando,
    `0` falhas.)*

## 10. Painel do profissional (DSH)

-   [x] DSH-01 (P0) Exibir quantidade de alunos ativos. *(Concluído em
    2026-12-21 — módulo backend dedicado `com.fitmanager.dashboard`
    expondo `GET /api/v1/dashboard/summary` (somente leitura, exclusivo
    `@RequireAcademyProfessional`) via `DashboardController`,
    `DashboardSummaryService` e `DashboardSummaryResponse`, reutilizando
    `UserAcademyMembershipRepository.aggregateByAcademyId` em consulta única
    para retornar `activeStudentsCount` (vínculo `STUDENT` ativo + conta
    `ACTIVE`), `totalActiveMemberships`, `pendingActivationCount`,
    `inactiveStudentsCount` e `generatedAt`, sem expor `academyId` e sem
    nova migration. Validado com suíte completa: `371` testes passando,
    `0` falhas.)*
-   [x] DSH-02 (P0) Exibir alunos e fichas de forma organizada. *(Concluído
    em 2026-12-21 — endpoint paginado somente leitura exclusivo do
    profissional `GET /api/v1/dashboard/students-overview` via
    `DashboardController`, `DashboardStudentsService`,
    `DashboardStudentsQuery` e `DashboardStudentsQueryRepository` (JPQL
    dinâmica + contagens `DRAFT`/`ARCHIVED` em lote sem N+1), combinando
    aluno, ficha `RELEASED` atual (`inValidityWindow` UTC), busca `q`
    com escape `LIKE` (nome/e-mail/título da ficha), filtros `active` e
    `planState` (`WITH_RELEASED`/`WITHOUT_RELEASED`/`WITH_DRAFT`),
    ordenação `LOWER(name) ASC, studentId ASC`, guarda contra overflow de
    offset, sem expor `academyId` e sem nova migration. Validado com suíte
    completa: `376` testes passando, `0` falhas.)*
-   [x] DSH-03 (P1) Exibir fichas pendentes de revisão. *(Concluído em
    2026-12-21 — reutilização direta de `WorkoutPlanReviewService`
    (`EVO-08`) via `WorkoutPlanReviewQuery.defaultPreview(reason, size)`,
    sem duplicar regras nem criar nova migration: adicionado
    `plansNeedingReviewCount` em `GET /api/v1/dashboard/summary` e novo
    endpoint `GET /api/v1/dashboard/pending-reviews`
    (`@RequireAcademyProfessional`, somente leitura, `reason` opcional e
    `limit` padrão `5` faixa `1..50`, sem expor `academyId`). Também
    corrigido comparator de desempate `UUID` em
    `WorkoutSessionHistoryIntegrationTest` para ordem unsigned
    (`UUID::toString`). Validado: `375/376` na suíte completa + `7/7`
    no reteste de `AdminExerciseIntegrationTest` após queda transitória
    do Testcontainers.)*
-   [x] DSH-04 (P1) Exibir atividade recente dos alunos. *(Concluído em
    2026-12-21 — novo endpoint somente leitura
    `GET /api/v1/dashboard/recent-activity`
    (`@RequireAcademyProfessional`), listando sessões recentes
    (`COMPLETED`, `IN_PROGRESS` e `CANCELLED`, filtro opcional
    `status`, janela `days` padrão `7` faixa `1..90`, `limit` padrão
    `10` faixa `1..50`) ordenadas por `startedAt DESC, id DESC`,
    preservando sessões históricas de alunos desativados e fichas
    avulsas (`null`), aproveitando `idx_workout_sessions_academy_started`
    (`V13`, sem nova migration) e sem expor `academyId`. Extraído
    `WorkoutSessionSummaryBatchLoader` em `com.fitmanager.execution`
    para carregamento em lote de resumos planejado vs realizado sem
    N+1, compartilhado com `WorkoutSessionHistoryService`. Sem alterar
    `GET /api/v1/dashboard/summary`. Validado: `380/381` na suíte
    completa (`0` falhas, `1` erro no fixture `IN_PROGRESS` duplicado
    recém-adicionado em `DashboardRecentActivityIntegrationTest`) +
    `1/1` no reteste de `DashboardRecentActivityIntegrationTest` após
    ajustar o par de desempate para `CANCELLED`.)*
-   [x] DSH-05 (P1) Criar atalhos para tarefas frequentes. *(Concluído em
    2026-12-21 — novo endpoint somente leitura
    `GET /api/v1/dashboard/quick-actions`
    (`@RequireAcademyProfessional`), retornando `generatedAt` (UTC) e
    catálogo determinístico de 6 atalhos operacionais
    (`CREATE_STUDENT`, `CREATE_CUSTOM_EXERCISE`,
    `VIEW_PENDING_ACTIVATIONS`, `VIEW_STUDENTS_WITHOUT_PLAN`,
    `REVIEW_PENDING_PLANS`, `VIEW_RECENT_ACTIVITY`) com `id`, `label`,
    `description`, `apiMethod`, `apiPath`, `enabled` e `badgeCount`
    (`null` para criações, contadores reais para acompanhamento/pendências)
    sem expor `academyId`, sem alterar `/summary` nem o frontend e sem
    nova migration. Reutiliza `DashboardSummaryService`,
    `DashboardStudentsService` e `countRecentSessions` em
    `DashboardRecentActivityQueryRepository` (`V13`). Validado com suíte
    completa: `386` testes passando, `0` falhas, `0` erros.)*

## 11. Notificações (NOT)

-   [x] NOT-01 (P1) Notificar aluno quando ficha for
    liberada/atualizada. *(Concluído em 2026-12-24 — criada migration
    Flyway imutável `V17__create_notifications_schema.sql`
    (`notifications` com `academy_id`, `recipient_user_id`, `type`
    `WORKOUT_PLAN_RELEASED`/`WORKOUT_PLAN_UPDATED`, `reference_type`/
    `reference_id` pareados, `title`, `message`, `read_at` nullable
    pronto para `NOT-02`, FKs `ON DELETE RESTRICT` e índices ordenado e
    parcial de não-lidas). Criado pacote `com.fitmanager.notification`
    (`NotificationType`, `Notification` com `markAsRead` idempotente e
    `toString()` mascarado via `SEG-06`, `NotificationRepository`
    isolado por academia e destinatário e `NotificationService` com
    `Propagation.MANDATORY`). Integrado em `WorkoutPlanService`:
    `release()` dispara `WORKOUT_PLAN_RELEASED` e `update()` dispara
    `WORKOUT_PLAN_UPDATED` apenas quando `status == RELEASED` (zero
    spam em `DRAFT`), reaproveitando o `Student` já carregado/travado em
    `WorkoutAccessSupport` sem query extra. Atualizado
    `TestDatabaseCleaner`. Revisão de código (`0 High / 1 Medium / 6
    Low`, Blocker do construtor de 7 args em `WorkoutPlanServiceTest`
    corrigido) aplicada e validada: `NotificationIntegrationTest` `1/1`,
    `NotificationServiceTest` `1/1`, `NotificationTest` `2/2`
    (`task-6199`) e `WorkoutPlanServiceTest` `14/14` (`task-6204`,
    `18/18`, `BUILD SUCCESS`).)*
-   [x] NOT-02 (P1) Criar notificações internas. *(Concluído em
    2026-12-24 — full-stack reutilizando a tabela `notifications` da
    `V17` (zero nova migration). **Backend:** `NotificationResponse`
    (sem `academyId`/`recipientUserId`, `toString()` mascarado via
    `SEG-06`), `NotificationPageResponse`,
    `UnreadNotificationsCountResponse`, consultas paginadas e
    `markAllAsRead` em `NotificationRepository` (ordenado `createdAt
    DESC, id DESC`, `CASE WHEN n.createdAt > :readAt THEN n.createdAt
    ELSE :readAt END` evitando `500` em `chk_notifications_read_after_created`
    sob *clock skew*), `NotificationInboxService` (paginação segura,
    `Clock` truncado em `ChronoUnit.MICROS` compatível com `TIMESTAMPTZ`
    do PostgreSQL para idempotência exata) e `NotificationController`
    em `/api/v1/notifications` (`@RequireAcademyMember`, `X-Academy-Id`
    opcional, `403` para `PLATFORM_ADMIN` conforme `ADR-0001`,
    `@ApiResponses` padronizados com `ProblemDetail` nos 4 endpoints:
    `GET`, `GET /unread-count`, `PATCH /{id}/read` idempotente com
    `404` anti-enumeração e `PATCH /read-all` `204`). Também corrigido
    retorno em `WorkoutAccessSupport.findEditablePlanForUpdate` após o
    ajuste de `NOT-01`. **Frontend:** rota protegida
    `/aluno/notificacoes` (`StudentNotificationsPage`) com filtro
    **Todas / Não lidas**, **Marcar como lida**, **Marcar todas como
    lidas** guiado pelo `unreadCount` real (funciona entre páginas),
    paginação com recuo automático de página fantasma vazia, atalho
    **Ver ficha →** apenas para `referenceType === 'WORKOUT_PLAN'`,
    contraste WCAG AA sem `opacity-75`, guardas contra unmount/troca de
    academia, `aria-live`/`Atualizando...` e aderência a `ALP-10`;
    badge/link **Notificações** em `StudentHomePage` com concordância
    singular/plural, teto `99+`, degradação best-effort e propagação
    de `401`. Code review (`0 Blocker / 1 High / 4 Medium / 6 Low`)
    aplicado (mantido `findById...` sem lock pessimista extra como nota
    de concorrência `Low #6`). Validado: backend `NotificationTest`
    `2/2`, `NotificationServiceTest` `1/1`, `WorkoutPlanServiceTest`
    `14/14` (`task-6257`), `NotificationInboxServiceTest` `1/1`,
    `NotificationControllerTest` `1/1` (`task-6323`) e
    `NotificationIntegrationTest` `2/2` (`task-6329`); frontend
    pré-revisão `18/18` arquivos / `120/120` testes (`task-6263`) e
    reteste pós-revisão `3/3` arquivos / `48/48` testes
    (`App.test.tsx` `27/27`, `StudentNotificationsPage.test.tsx` `5/5`,
    `student/api.test.ts` `16/16`, `typecheck` OK, `build` OK `405ms`
    em `task-6334`).)*
-   [x] NOT-03 (P2) Implementar notificações por e-mail. *(Concluído em
    2026-12-24 — backend com `spring-boot-starter-mail`, migration
    Flyway imutável `V18__create_notification_email_outbox_schema.sql`
    (`notification_email_outbox` sem duplicar e-mail/título/mensagem,
    FKs `ON DELETE RESTRICT`, `status`
    `PENDING`/`PROCESSING`/`SENT`/`FAILED`/`SKIPPED`, pairings exatos
    de `sent_at` e `locked_at` e índices parciais de polling e
    recuperação), `NotificationEmailProperties` *fail-closed*
    (`MAIL_ENABLED=false` por padrão em `application.yml` e
    `.env.example`, StartTLS obrigatório, `ssl.checkserveridentity=true`,
    `TLSv1.2 TLSv1.3`, timeouts `5000ms` e validação de
    e-mail/porta/`publicAppUrl`), `NotificationEmailOutbox` (guardas de
    transição de estado, backoff exponencial com teto, *lease*
    `attemptCount + lockedAt`, allowlist `[A-Z0-9_]+` em
    `last_error_code` e `toString()` mascarado via `SEG-06`),
    `NotificationEmailOutboxRepository` (`FOR UPDATE SKIP LOCKED`),
    `NotificationEmailTemplate` (texto simples com links `/aluno/ficha`
    e `/aluno/notificacoes` e sanitização Unicode/C1), porta
    `EmailSender` + `SmtpEmailSender` (condicional a `enabled=true`,
    valida `MAIL_HOST`/credenciais em `JavaMailSenderImpl`, remove
    `cause` SMTP bruto em `EmailSendException` e sanitiza header
    injection), `NotificationEmailDispatcher` (transações curtas
    `REQUIRES_NEW` fora do I/O SMTP, proteção contra *poison-pill* em
    `PROCESSING` travado com `attemptCount >= maxAttempts`, renovação
    de lease antes do envio, *fencing* nas gravações finais e checagem
    de `UserStatus.ACTIVE` + vínculo ativo `UserAcademyMembership`) e
    `NotificationEmailScheduler` (`proxyBeanMethods=false`, condicional
    a `enabled=true`). Escopo restrito a `NOT-01`
    (`WORKOUT_PLAN_RELEASED`/`WORKOUT_PLAN_UPDATED`), enfileirando
    atomicamente apenas quando `enabled=true`. Sem alterações em
    `AUT-02`/`AUT-10` nem no frontend. Code review (`0 Blocker / 2 High
    / 6 Medium / 8 Low`) aplicado — inclusive remoção de
    `@ConditionalOnMissingBean` em `SmtpEmailSender` revelada pelo
    `ApplicationContextRunner`. Validado: `NotificationEmailIntegrationTest`
    `1/1`, `NotificationEmailPropertiesTest` `3/3`,
    `SmtpEmailSenderTest` `2/2` (`task-6443`, `BUILD SUCCESS`);
    `NotificationEmailOutboxTest` `1/1`,
    `NotificationEmailTemplateTest` `1/1`,
    `NotificationIntegrationTest` `2/2`, `NotificationServiceTest`
    `2/2` e `NotificationTest` `2/2` (`task-6437`).)*
-   [x] NOT-04 (P2) Criar lembretes configuráveis. *(Concluído em
    2026-12-24 — full-stack, fechando **NOT 4/4**! **Backend:**
    migration Flyway imutável `V19__create_reminders_schema.sql`
    (ampliando `chk_notifications_type` com `REMINDER` e criando
    `reminders` com `days_of_week_mask` `1..127`, `time_of_day`,
    `timezone` IANA, `enabled = (next_trigger_at IS NOT NULL)`, FKs
    `ON DELETE RESTRICT` e índices parcial de vencidos e de listagem),
    `ReminderScheduleCalculator` (recorrência semanal determinística em
    `ZoneId`, DST *spring-forward*/*fall-back*, truncamento a minutos e
    `MICROS`), `Reminder` (`toString()` mascarado via `SEG-06`),
    `ReminderProperties` (`REMINDERS_ENABLED=false` por padrão em
    `application.yml` e `.env.example`), `ReminderRepository`
    (`pg_advisory_xact_lock` contra TOCTOU no limite de `20` lembretes
    e `findDueIds` + `lockDueById` com `FOR UPDATE SKIP LOCKED`),
    `ReminderService` (validação estrita `ZoneId.getAvailableZoneIds()`,
    `404` anti-enumeração), `ReminderController` em `/api/v1/reminders`
    (`@RequireAcademyMember`, `403` para `PLATFORM_ADMIN`,
    `@ApiResponses` `ProblemDetail`), `ReminderDispatcher` (uma
    transação `REQUIRES_NEW` isolada por item eliminando *head-of-line
    blocking* + query única `existsEligibleActiveMember` checando
    usuário/vínculo/academia ativos e desativando automaticamente
    lembretes inelegíveis), `ReminderScheduler` (`proxyBeanMethods=false`,
    condicional a `enabled=true`) e `NotificationService.notifyReminder`
    (enfileira outbox `NOT-03` somente quando `sendEmail &&
    MAIL_ENABLED=true`). **Frontend:** rota protegida
    `/aluno/lembretes` (`StudentRemindersPage` aderente a `ALP-10`,
    criação/edição/pausa/retomada/exclusão com confirmação inline,
    chips de dias com `aria-pressed`, `setBusyKey(null)` na troca de
    academia, regex `HH:mm` estrita, foco automático ao editar e
    `aria-invalid`/`aria-describedby`), helpers em
    `frontend/src/student/api.ts` e atalho **Configurar lembretes** em
    `StudentNotificationsPage`. Code review (`0 Blocker / 1 High / 3
    Medium / 5 Low`) aplicado. Validado: backend `NotificationServiceTest`
    `3/3`, `ReminderControllerTest` `1/1`, `ReminderIntegrationTest`
    `1/1`, `ReminderPropertiesTest` `2/2`,
    `ReminderScheduleCalculatorTest` `1/1`, `ReminderTest` `1/1`
    (`task-6552`) e `ReminderServiceTest` `1/1` (`task-6562`, `10/10`,
    `BUILD SUCCESS`); frontend `typecheck` OK, Vitest `4/4` arquivos /
    `54/54` testes (`App.test.tsx` `29/29`,
    `StudentNotificationsPage.test.tsx` `5/5`, `student/api.test.ts`
    `17/17`, `StudentRemindersPage.test.tsx` `3/3`) e `build` OK
    (`1.86s`, `task-6574`).)*

## 12. Inteligência artificial (IA)

-   [x] IA-01 (P2) Definir casos de uso e limites do assistente. *(Concluído
    em 2026-12-26 — arquitetura **100% determinística em Java e custo \$0**
    sem API paga nem cartão (`ADR-0003`), com port opcional *fail-closed*
    `AssistantSummaryEnhancer` / `NoOpAssistantSummaryEnhancer`
    (`ASSISTANT_EXTERNAL_PROVIDER_ENABLED=false`). Criados
    `docs/ASSISTENTE_IA.md`,
    `docs/adr/0003-arquitetura-assistente-ia-deterministico-custo-zero.md`,
    novos termos em `GLOSSARY.md` (**Assistente Analítico**, **Sugestão
    Assistida**, **Aprovação Humana Explícita**), bloco `fitmanager.assistant`
    em `application.yml` e pacote `com.fitmanager.assistant`
    (`AssistantUseCase`, `AssistantSuggestionStatus`, `AssistantProperties`,
    `AssistantAccessPolicy`, `AssistantSafetyGuard`,
    `AssistantSummaryEnhancer`, `NoOpAssistantSummaryEnhancer` e
    `AssistantConfig`). Matriz: **Profissional** acessa todos os 3 casos de
    uso na própria academia; **Aluno** acessa apenas `HISTORY_SUMMARY` dos
    próprios registros sem `observations` privadas; **Administrador da
    Plataforma** bloqueado (`403`). Validado: `7/7` testes passando
    (`AssistantPolicyTest`, `LoggingPrivacyArchitectureTest`,
    `AcademyScopingArchitectureTest` — `BUILD SUCCESS`).)*
-   [x] IA-02 (P2) Resumir histórico para análise do profissional.
    *(Concluído em 2026-12-26 — motor 100% determinístico e custo \$0 sem
    nova migration: `StudentHistorySummaryResponse`,
    `AssistantHistorySummaryService` (`BigDecimal` scale `2`, `HALF_UP`,
    filtro `ws.status = 'COMPLETED'`, `ee.status <> 'SKIPPED'`,
    `es.completed = TRUE`, janela exata de `windowDays` dias corridos,
    `toString()` sanitizado em `LatestAssessment` e `hidePrivate = true`
    forçado inclusive para usuário duplo-papel `PROFESSIONAL + STUDENT`
    em `/me`) e `AssistantHistoryController`
    (`GET /api/v1/students/{studentId}/assistant/summary` e
    `GET /api/v1/students/me/assistant/summary`, `403` para
    `PLATFORM_ADMIN`/aluno na rota pro e `404` cross-academy). Frontend:
    `StudentHistorySummaryCard.tsx` não-bloqueante em `/aluno/historico`
    com seletor `7d / 30d / 90d`, `key={activeAcademyId}`, `aria-busy` e
    disclaimer analítico. Validado após `code-review`: backend
    `AssistantHistoryIntegrationTest` (`1/1`), `AssistantPolicyTest`
    (`2/2`), `LoggingPrivacyArchitectureTest` (`3/3`) e
    `AcademyScopingArchitectureTest` (`2/2`) — `BUILD SUCCESS`; frontend
    `StudentHistoryPage.test.tsx` (`6/6`), `student/api.test.ts` (`17/17`)
    e `npm run build` limpo.)*
-   [x] IA-03 (P2) Apontar tendências nos registros. *(Concluído em
    2026-12-26 — motor 100% determinístico em Java e custo \$0 sem nova
    migration: `TrendDirection`, `StudentTrendsResponse`,
    `AssistantTrendsCalculator` (`BigDecimal` scale `2`, `HALF_UP`,
    limiar `±5,00%` entre 1ª e 2ª metade da janela, `INSUFFICIENT_DATA`
    abaixo de `minSessionsForTrends`, zero-denominator safe),
    `AssistantTrendsService` (aderência, volume total e `maxLoadKg` por
    exercício com `ws.status = 'COMPLETED'`, `ee.status <> 'SKIPPED'`,
    `es.completed = TRUE` e escopo `academy_id`) e
    `AssistantTrendsController`
    (`GET /api/v1/students/{studentId}/assistant/trends?windowDays=30`,
    exclusivo `@RequireAcademyProfessional`, `403` aluno/admin, `404`
    cross-academy e `422` janela inválida). Validado: `8/8` testes
    passando (`AssistantTrendsCalculatorTest`,
    `AssistantTrendsIntegrationTest`, `LoggingPrivacyArchitectureTest`,
    `AcademyScopingArchitectureTest` — `BUILD SUCCESS`).)*
-   [x] IA-04 (P2) Sugerir pontos para avaliação humana. *(Concluído em
    2026-12-26 — motor 100% determinístico em Java e custo \$0 sem nova
    migration: `SuggestionCategory`, `SuggestionSeverity`,
    `StudentReviewSuggestionsResponse`, `AssistantSuggestionsService`
    (reaproveitando `IA-02` e `IA-03` para derivar `LOW_FREQUENCY`,
    `VOLUME_DROP`, `LOAD_PROGRESSION_OPPORTUNITY`, `LOAD_PLATEAU`,
    `PENDING_EXERCISE_REQUESTS` e `NO_RECENT_ASSESSMENT`, sempre com
    `requiresHumanApproval = true`, `status = PENDING_REVIEW` e validação
    `AssistantSafetyGuard`) e `AssistantSuggestionsController`
    (`GET /api/v1/students/{studentId}/assistant/suggestions?windowDays=30`,
    exclusivo `@RequireAcademyProfessional`, `403` aluno/admin, `404`
    cross-academy e `422` janela inválida). Validado: `7/7` testes
    passando (`AssistantSuggestionsServiceTest`,
    `AssistantSuggestionsIntegrationTest`,
    `LoggingPrivacyArchitectureTest`, `AcademyScopingArchitectureTest` —
    `BUILD SUCCESS`).)*
-   [x] IA-05 (P2) Exigir aprovação explícita do profissional para
    qualquer mudança. *(Concluído em 2026-12-26 — migration Flyway
    `V27__create_assistant_suggestions_schema.sql` impondo no próprio
    PostgreSQL `requires_human_approval = TRUE`, `auto_applied = FALSE`,
    `chk_as_decision_pair` e `chk_as_decision_note_not_blank`; domínio
    `AssistantSuggestion`, `AssistantSuggestionRepository`,
    `DecideAssistantSuggestionRequest` (`explicitConfirmation = true`
    obrigatório, `422` se falso), `AssistantSuggestionRecordResponse`,
    `AssistantSuggestionWorkflowService` (lock `FOR UPDATE`, transição
    final `PENDING_REVIEW → APPROVED / REJECTED`, zero mutação automática
    em `workout_plans`) e `AssistantSuggestionWorkflowController`
    (`POST /api/v1/students/{studentId}/assistant/suggestions/generate` e
    `PATCH /api/v1/assistant/suggestions/{suggestionId}/decision`,
    exclusivos `@RequireAcademyProfessional`, `403` aluno/admin e `404`
    cross-academy). Validado: `7/7` testes passando
    (`AssistantSuggestionTest`, `AssistantSuggestionApprovalIntegrationTest`,
    `LoggingPrivacyArchitectureTest`, `AcademyScopingArchitectureTest` —
    `BUILD SUCCESS`).)*
-   [x] IA-06 (P2) Registrar sugestões e decisões. *(Concluído em
    2026-12-26 — fechando **`IA 6/6`** e **`136/136` (`100%`)** do
    backlog! Criada migration Flyway
    `V28__create_assistant_suggestion_events_schema.sql` com trilha
    append-only `assistant_suggestion_events` (`CREATED`, `APPROVED`,
    `REJECTED`, `note` não-branca e `occurred_at` UTC),
    `AssistantSuggestionEventType`, `AssistantSuggestionEvent`
    (`toString()` sem `note`), `AssistantSuggestionEventRepository`,
    `AssistantSuggestionEventResponse`, gravação transacional em
    `AssistantSuggestionWorkflowService`,
    `AssistantSuggestionQueryService` (paginação limitada a `size <= 100`
    e `404` anti-enumeração) e `AssistantSuggestionHistoryController`
    (`GET /api/v1/assistant/suggestions`,
    `GET /api/v1/students/{studentId}/assistant/suggestions/history`,
    `GET /api/v1/assistant/suggestions/{suggestionId}/events` e
    `GET /api/v1/students/{studentId}/assistant/events`, exclusivos
    `@RequireAcademyProfessional`). Validado: `13/13` testes passando
    (`AssistantPolicyTest`, `AssistantSuggestionApprovalIntegrationTest`,
    `AssistantSuggestionAuditIntegrationTest`,
    `AssistantSuggestionsServiceTest`, `AssistantSuggestionTest`,
    `AssistantTrendsCalculatorTest`, `LoggingPrivacyArchitectureTest` e
    `AcademyScopingArchitectureTest` — `BUILD SUCCESS`).)*

## 13. SaaS e multi-academia (SAAS)

-   [x] SAAS-01 (P0) Definir estratégia de isolamento entre academias
    antes de permitir múltiplas organizações. *(Concluído em
    2026-12-02 — estratégia formalizada no `ADR-0001` (banco/schema
    compartilhados no PostgreSQL com `academia_id` `UUID`, resolução
    explícita do escopo no servidor sem `ThreadLocal` e `Administrador da
    Plataforma` separado dos dados privados), vocabulário em
    `GLOSSARY.md`, `ForbiddenException` (`403` no `GlobalExceptionHandler`)
    e núcleo `com.fitmanager.common.tenancy` (`AcademyScope`,
    `AcademyMembership`, `MembershipRole`, `AcademyScopeResolver` e
    `AcademyIsolationPolicy` com `404` anti-enumeração e proteção de
    recursos globais compartilhados), validado em `@Tag("unit")`.)*
-   [x] SAAS-02 (P0) Aplicar vínculo/escopo de academia em todos os
    dados pertencentes à academia. *(Concluído em 2026-12-24 —
    auditoria transversal confirmou todas as `14` tabelas de academia
    com `academy_id` (`13` estritas `NOT NULL` + `exercises` nullable
    exclusivamente para biblioteca padrão `V11`) e todos os controllers
    de produção escopados. Hardening aplicado: migration Flyway imutável
    `V20__enforce_notification_outbox_tenant_fk.sql` adicionando
    `uq_notifications_id_academy_recipient` e substituindo a FK simples
    de `notification_email_outbox` pela FK composta
    `fk_notif_email_outbox_notification_scope` (`notification_id`,
    `academy_id`, `recipient_user_id`), leitura escopada
    `findByIdAndAcademyIdAndRecipientUserId` e checagem
    `existsEligibleActiveMember` (incluindo `academy.active = TRUE`) em
    `NotificationEmailDispatcher`. Adicionadas guardas automatizadas
    `AcademyScopingArchitectureTest` (varredura via
    `PathMatchingResourcePatternResolver` + `CachingMetadataReaderFactory`
    incluindo controllers `@ConditionalOnWebApplication`, allowlist
    explícita por FQN+método em auth self-service, pisos mínimos de
    `19` entidades e `20` controllers) e `AcademyScopingIntegrationTest`
    (validando `V20`, `NOT NULL` nas `13` tabelas estritas, `YES` em
    `exercises`, erro exato de `fk_notif_email_outbox_notification_scope`
    e controle positivo). Code review (`0 Blocker / 0 High / 2 Medium /
    3 Low`) aplicado. Validado: `AcademyScopingArchitectureTest` `2/2`
    (`task-6649`, `BUILD SUCCESS`), `AcademyScopingIntegrationTest`
    `1/1` e `NotificationEmailIntegrationTest` `1/1` (`task-6629`).)*
-   [x] SAAS-03 (P0) Testar que uma academia não consiga consultar dados
    de outra. *(Concluído em 2026-12-24 — criado
    `CrossAcademyDataIsolationIntegrationTest` complementando
    `ProfessionalAcademyIsolationIntegrationTest` (`AUT-08`),
    `StudentDataIsolationIntegrationTest` (`AUT-07`) e
    `AcademyIsolationPolicyTest` (`SAAS-01`), sem alteração de código
    de produção. Cobre `100%` dos endpoints adicionados após `AUT-08`:
    `AssessmentController` (`9/9`, incl. ataque de IDs mistos
    `baseId=assessmentBeta` sobre `studentAlpha`, spoofing `403`,
    preservação completa de biometria/medidas/observações/contagem/
    `updatedAt`), `NotificationController` (`4/4`, incl.
    `unread-count`, `unreadOnly=true`, controle positivo `notifs[0]`
    lida e `notifs[1]`/`notifs[3]` preservadas não lidas) e
    `ReminderController` (`5/5`, incl. `POST` spoof `403`, `PUT`/
    `PATCH toggle`/`DELETE` `404` e preservação de campos), além de
    alternância multi-academia `X-Academy-Id` (`422` sem header),
    separação de `PLATFORM_ADMIN` (`403`, `ADR-0001`) e uso de `Clock`
    UTC injetado. Code review (`0 Blocker / 1 High / 2 Medium / 2 Low`)
    aplicado. Validado: suíte completa `11/11` em `task-6678`
    (`AcademyIsolationPolicyTest` `8/8`,
    `CrossAcademyDataIsolationIntegrationTest` `1/1`,
    `ProfessionalAcademyIsolationIntegrationTest` `1/1`,
    `StudentDataIsolationIntegrationTest` `1/1`) e reteste pós-revisão
    `CrossAcademyDataIsolationIntegrationTest` `1/1` (`task-6697`,
    `BUILD SUCCESS`).)*
-   [x] SAAS-04 (P2) Criar administração global da plataforma.
    *(Concluído em 2026-12-25 — console frontend completo em `/admin/**`
    conectado às APIs `/api/v1/admin/**` já existentes (`ACA-01..06`,
    `EXE-02..07`, `AUT-09`, `SEG-10`), sem alterações no backend e com
    isolamento estrito `ADR-0001` (zero `X-Academy-Id`, zero dados
    privados de alunos/fichas/avaliações e zero `console.*`). Criados
    `frontend/src/admin/{types,format,api}.ts` (cliente global com
    `Promise.allSettled` e propagação `401` → `clearSession()` sem
    `/logout`), rotas `adminAcademies` (`/admin/academias`),
    `adminExercises` (`/admin/exercicios`) e `adminUsersAudit`
    (`/admin/contas`) em `authorization.ts`/`App.tsx`/
    `RouteTitleUpdater.tsx`, navegação real `NavLink` em
    `AdminLayout.tsx`, `AdminWorkspacePage` (KPIs globais + auditoria
    recente), `AdminAcademiesPage` (academias, overview agregado,
    profissionais com `activationToken` efêmero fora de `role="status"`
    e auditoria da academia), `AdminExercisesPage` (biblioteca padrão,
    vídeo `PATCH .../video` com guarda `https://` e ativação/desativação)
    e `AdminUsersAuditPage` (contas paginadas protegendo própria conta e
    `PENDING_ACTIVATION` + auditoria global filtrável sem PII). Code
    review (`0 Blocker / 0 High / 5 Medium / 5 Low`) aplicado nos pontos
    de segurança/a11y/performance (`activationToken` fora de live
    region, `401` não engolido em `listAcademies`, `role="tabpanel"`/
    `aria-controls`, `aria-invalid`/`aria-describedby`, `selectedAcademyId`,
    `unexpectedError`, confirmações explícitas e checagem `https://`).
    Validado: `tsc --noEmit` OK, suíte completa pré-fix `33/34`
    arquivos Vitest (`182/183`, apenas `strict mode` em
    `AdminUsersAuditPage.test.tsx`; `e2e/` fora do Vitest), reteste
    pós-review `7/7` arquivos / `52/52` testes (`admin/api.test.ts`
    `5/5`, `AdminAcademiesPage.test.tsx` `2/2`,
    `AdminExercisesPage.test.tsx` `2/2`,
    `AdminUsersAuditPage.test.tsx` `2/2`, `layouts.test.tsx` `4/4`,
    `accessibility.test.tsx` `7/7`, `App.test.tsx` `30/30`) e
    `npm run build` OK (`520ms`).)*
-   [x] SAAS-05 (P2) Criar planos e limites. *(Concluído em
    2026-12-25 — entrega full-stack com enforcement rígido `422` e
    auditoria sem PII. **Backend:** migration Flyway imutável
    `V22__create_plans_and_limits_schema.sql` (tabela global `plans`
    com seed idempotente `FREE`/`STARTER`/`PRO`/`ENTERPRISE`, valores
    `BigDecimal` `NUMERIC(10,2)` em BRL, limites `NULL` = ilimitado,
    `academies.plan_id` nullable preservando academias/testes legados e
    extensão de `administrative_audit_events` com `target_type = 'PLAN'`
    e `ACADEMY_PLAN_ASSIGNED`), `Plan`, `PlanRepository`, `PlanService`,
    `AdminPlanController` (`/api/v1/admin/plans`: `GET`/`POST`/`PUT`/
    `PATCH deactivate|reactivate`), `AcademyPlanUsageService` +
    `GET /api/v1/admin/academies/{id}/plan-usage`,
    `PATCH /api/v1/admin/academies/{id}/plan` (bloqueia plano inativo
    com `422` e preserva dados existentes em downgrade) e
    `AcademyPlanLimitService` (sem ciclos; `SELECT plan_id FROM
    academies WHERE id = ? FOR UPDATE` via `JdbcTemplate` antes de
    invocar `LongSupplier` da contagem, imune a corridas e cache L1
    stale) integrado a `AccessProvisioningService`,
    `ProfessionalManagementService`, `StudentService` e
    `CustomExerciseService` apenas em criações e reativações
    `false -> true` (preservando idempotência). Atualizados
    `AcademyScopingArchitectureTest` e `TestDatabaseCleaner`.
    **Frontend:** rota `/admin/planos` (`AdminPlansPage`), link
    `Planos` em `AdminLayout`, bloco **Plano e limites** na aba
    **Visão consolidada** de `AdminAcademiesPage` (uso vs limite,
    atribuição/remoção e opção desabilitada para plano atual inativo) e
    helpers em `frontend/src/admin/{types,format,api}.ts`. Code review
    (`0 Blocker / 2 High / 3 Medium / 5 Low`) aplicado nos 2 `High` de
    concorrência, `Medium #3`/`#4` (`401`/erro em `plan-usage` e plano
    inativo no `<select>`), `Low #8` (teto `2147483647`) e `Low #9`.
    Validado: backend `47/48` na suíte (`task-8902`) +
    `PlanAndLimitsIntegrationTest` `1/1` (`task-8918`, `BUILD SUCCESS`,
    `48/48` total); frontend `AdminAcademiesPage.test.tsx` `2/2`
    (`task-8903`), `AdminPlansPage.test.tsx` `2/2` e `npm run build`
    OK (`775ms`, `task-8919`).)*
-   [x] SAAS-06 (P2) Integrar gateway de pagamento e assinaturas.
    *(Concluído em 2026-12-25 — arquitetura plugável full-stack
    *fail-closed* seguindo o padrão `NOT-03`. **Backend:** migration
    Flyway imutável `V23__create_billing_subscriptions_schema.sql`
    (`subscriptions` com `NUMERIC(10,2)` BRL, índice único parcial
    `uq_subscriptions_open_academy` e `billing_webhook_events` com
    `UNIQUE(gateway_provider, external_event_id)`, além da extensão de
    `administrative_audit_events` com `SUBSCRIPTION`),
    `BillingProperties` (`BILLING_ENABLED=false` por padrão, exigindo
    `webhookSecret >= 32` bytes UTF-8 quando ativo), porta
    `PaymentGateway` + `NoOpPaymentGateway` registrado em
    `BillingConfig`, `WebhookSignatureVerifier` (HMAC-SHA256 em tempo
    constante via `MessageDigest.isEqual`),
    `BillingWebhookEventRepository.insertIfAbsent` (`INSERT ... ON
    CONFLICT DO NOTHING` nativo após `FOR UPDATE` eliminando corrida
    `25P02`/HTTP 500), `SubscriptionService` (criação *fail-closed*
    quando `BILLING_ENABLED=false`, validação de `provider`,
    `IGNORED_TERMINAL_STATE` para `PAYMENT_CONFIRMED` em assinatura
    encerrada, sincronização atômica de `academy.planId` e auditoria
    apenas em transição real no `cancel`), `AdminSubscriptionController`
    (`/api/v1/admin/subscriptions` sob `@RequirePlatformAdmin`) e
    `BillingWebhookController` (`POST /api/v1/billing/webhooks` na
    allowlist de `SecurityConfig` e `AcademyScopingArchitectureTest`).
    **Frontend:** rota `/admin/assinaturas` (`AdminSubscriptionsPage`),
    link `Assinaturas` em `AdminLayout` e helpers em
    `frontend/src/admin/{types,format,api}.ts`. Code review (`0 Blocker
    / 1 High / 4 Medium / 4 Low`) aplicado nos pontos `High #1`,
    `Medium #2`/`#4`/`#5` e `Low #6`/`#7`. Validado: backend `9/10`
    (`task-9024`, corrigido `@ConditionalOnMissingBean` via
    `BillingConfig`) + `SubscriptionIntegrationTest` `1/1` (`task-9041`,
    `BUILD SUCCESS`, `10/10` total); frontend pré-review `3/3` /
    `35/35` (`task-9008`) e pós-review `AdminSubscriptionsPage.test.tsx`
    `1/1` + `npm run build` OK (`6.33s`, `task-9025`).)*
-   [x] SAAS-07 (P2) Tratar inadimplência, cancelamento e relatórios
    comerciais. *(Concluído em 2026-12-25 — fechando **SAAS 7/7**!
    Política segura sem perda de dados. **Backend:** migration Flyway
    imutável `V24__add_subscription_delinquency_and_cancellation_reason.sql`
    (`past_due_since` pareado com `PAST_DUE`, `cancellation_reason
    VARCHAR(500)` restrito a `CANCELLED` e índice de status/atraso),
    `Subscription` (`markPastDue`, `cancel` com motivo normalizado e
    `expire` com retorno booleano para auditoria apenas em transições
    reais), `SubscriptionRepository.findOverduePastDueForUpdate`
    ordenado por `ORDER BY s.id ASC` contra deadlocks,
    `CommercialReportCalculator` (`BigDecimal` escala `2`, `HALF_UP`,
    guarda de divisão por zero, zero PII), `BillingReportService`,
    `AdminBillingReportController`
    (`GET /api/v1/admin/billing/reports/summary`) e extensões em
    `SubscriptionService` / `AdminSubscriptionController`:
    `PATCH /{id}/mark-past-due` (`422` em encerradas),
    `PATCH /{id}/confirm-payment` (`422` se já `ACTIVE`, sincronizando
    `academy.planId`), `PATCH /{id}/cancel` (motivo opcional) e
    `POST /expire-overdue?graceDays=15` (`1..90`). **Frontend:**
    `/admin/assinaturas` (`AdminSubscriptionsPage`) ampliado com aba
    **Relatórios comerciais** (MRR, valor em atraso, inadimplência,
    churn, contagens pendente/total e quebra por plano), ações inline
    **Confirmar pagamento**, **Marcar inadimplente**, **Cancelar** com
    motivo opcional, **Expirar vencidas** com confirmação inline e
    exibição de `pastDueSince`. Code review (`0 Blocker / 1 High /
    4 Medium / 6 Low`) aplicado nos pontos `High #1`, `Medium #1–#4` e
    `Low #1–#2`. Validado: backend `7/7` (`task-9106`, `BUILD SUCCESS` —
    `CommercialReportCalculatorTest` `2/2`, `SubscriptionTest` `1/1`,
    `SubscriptionIntegrationTest` `1/1`,
    `SubscriptionDelinquencyAndReportsIntegrationTest` `1/1`,
    `AcademyScopingArchitectureTest` `2/2`); frontend
    `AdminSubscriptionsPage.test.tsx` `1/1` e `npm run build` OK
    (`4.13s`, `task-9107`).)*

## 14. Segurança e privacidade (SEG)

-   [x] SEG-01 (P0) Validar permissões no backend, nunca somente no
    frontend. *(Concluído em 2026-12-24 — auditoria de `SecurityConfig`
    (`@EnableMethodSecurity`, `SessionCreationPolicy.STATELESS`,
    `permitAll` mínimo, `anyRequest().authenticated()` *fail-closed* e
    `/actuator/**` + `/api/v1/admin/**` restritos a `PLATFORM_ADMIN`) e
    `SecurityAuthorizationService` confirmou zero bypass de papel,
    academia ou usuário inativo. Corrigido bug real detectado pelo teste:
    adicionado `management.health.mail.enabled: ${MAIL_ENABLED:false}`
    em `application.yml` evitando `503 {"status":"DOWN"}` em
    `/actuator/health` quando `MAIL_ENABLED=false` (`NOT-03`). Criado
    `BackendPermissionEnforcementIntegrationTest` validando com JWTs
    reais `401` (anônimo e usuário desativado pós-login), `403` entre
    `STUDENT`, `PROFESSIONAL` e `PLATFORM_ADMIN` (incluindo mutações
    `POST`/`PUT`/`PATCH`/`DELETE`, rotas `TRE`/`EVO`/`AVA`/`NOT`/`REM`,
    `/api/v1/admin/**` aninhadas e `/actuator/env` `404`), `400` para
    `X-Academy-Id` malformado e controles positivos `200`, em conjunto
    com `AcademyScopingArchitectureTest` (`SAAS-02`). Code review (`0
    Blocker / 0 High / 2 Medium / 5 Low`) aplicado na matriz de testes.
    Validado: `AcademyScopingArchitectureTest` `2/2` (`task-6721`) e
    `BackendPermissionEnforcementIntegrationTest` `1/1` (`task-6731`,
    `BUILD SUCCESS`).)*
-   [x] SEG-02 (P0) Validar propriedade de cada recurso acessado.
    *(Concluído em 2026-12-24 — auditoria de todos os controllers com
    `@PathVariable` e services (`WorkoutDay`, `PrescribedExercise`,
    `WorkoutSession`, `ExecutedExercise`, `ExecutedSet`, `Assessment`,
    `Notification`, `Reminder`, `Student`, `WorkoutProgress`,
    `WorkoutSessionHistory`) confirmou validação completa de
    propriedade e cadeia pai-filho com `404` anti-enumeração (zero
    alteração de produção). Criado `ResourceOwnershipIntegrationTest`
    cobrindo BOLA/IDOR horizontal intra-academia (`Aluno A` × `Aluno B`)
    e *parent-child tampering* pelo profissional: `TRE` (`dayB`,
    `planA + dayB`, `planA/dayA + prescExB`), `EVO` (`sessionB`,
    `POST /sessions/{sessionB}/exercises`, `sessionA + exB`,
    `sessionA/exB/sets`, `sessionA/exA/setB`), `AVA` (`compareOwn` e
    profissional com `baseId=assessmentB`), `NOT` (listagens,
    `unread-count`, `read`, `read-all`) e `REM` (listagem, `PUT`,
    `PATCH toggle`, `DELETE`), com asserções completas de preservação
    de estado (`sessionB`, `exB`, `setB`, `notifB`, `reminderB`). Code
    review (`0` falhas em produção; todos os achados `High`/`Medium`/
    `Low` da suíte aplicados). Validado:
    `ResourceOwnershipIntegrationTest` `1/1` (`task-6787`,
    `BUILD SUCCESS`).)*
-   [x] SEG-03 (P0) Validar entradas e limitar dados recebidos.
    *(Concluído em 2026-12-24 — auditoria de `@Valid` em todos os
    `@RequestBody` dos controllers (`>= 44` parâmetros cobertos), adição
    de limites `@Size` nos DTOs sem teto (`LoginRequest`,
    `ChangePasswordRequest`, `ConfirmPasswordResetRequest`,
    `ActivateAccessRequest`, mantendo a regra de `72` bytes UTF-8 de
    `PasswordPolicy` em `422` com `@Size(max = 256)` apenas como guarda
    anti-DoS, além de `ReorderWorkoutDaysRequest` `max = 100` e
    `ReorderPrescribedExercisesRequest` `max = 200`), configuração
    explícita de limites HTTP/multipart em `application.yml`
    (`spring.servlet.multipart.enabled: false`, `max-file-size`/`max-request-size: 1MB`,
    `server.max-http-request-header-size: 8KB`,
    `server.tomcat.max-http-form-post-size: 1MB`,
    `server.tomcat.max-swallow-size: 2MB` e
    `fitmanager.http.max-request-body-bytes: ${HTTP_MAX_REQUEST_BODY_BYTES:1048576}`),
    filtro `RequestSizeLimitFilter` (`@Order(Ordered.HIGHEST_PRECEDENCE + 1)`,
    retornando `413 Payload Too Large` em `ProblemDetail` para
    `Content-Length` excedente e streams *chunked* via
    `BoundedInputStream`) e testes `InputValidationLimitsTest` +
    `RequestSizeLimitFilterTest` (`@Tag("unit")`). Code review
    (`0 Blocker / 2 High / 4 Medium / 5 Low`) aplicado, preservando o
    contrato existente de criação de dias/exercícios. Validado:
    `InputValidationLimitsTest` `2/2`, `RequestSizeLimitFilterTest`
    `1/1` (`task-6859`, `BUILD SUCCESS` após registro do
    `JavaTimeModule` via `findAndRegisterModules()`),
    `AuthControllerTest` `8/8`, `PasswordManagementControllerTest`
    `3/3`, `WorkoutDayControllerTest` `2/2` e
    `PrescribedExerciseControllerTest` `4/4` (`20/20` no total).)*
-   [x] SEG-04 (P0) Não expor segredos no repositório. *(Concluído em
    2026-12-24 — auditoria completa do working tree e do histórico Git
    confirmou zero segredos reais e nenhum arquivo sensível rastreado
    (apenas `.env.example`, `frontend/.env.example`, 4 fixtures
    negativas de URL com userinfo e o mock `'jwt-dual'` em
    `App.test.tsx`). Hardening aplicado: `.gitignore` e
    `backend/.dockerignore` ampliados com `id_rsa`, `id_ed25519`,
    `credentials.json`, `service-account*.json`,
    `application-local.{yml,yaml,properties}`,
    `application-secrets.{yml,yaml,properties}`,
    `secret.{yml,yaml}` e `secrets.{yml,yaml}`;
    `frontend/.dockerignore` ampliado com chaves, certificados,
    keystores, SSH keys e JSONs de credenciais; defaults locais
    mantidos apenas em `application-dev.yml` com `application.yml` base
    estritamente *fail-closed*; adicionada guarda
    `NoSecretsInRepositoryTest` (`@Tag("unit")`, com SnakeYAML
    validando caminhos exatos em `application.yml`,
    `Files.walkFileTree` + `SKIP_SUBTREE`, leitura UTF-8 resiliente e
    checagem de `import.meta.env` público em `frontend/src/`,
    `vite.config.ts` e `index.html`) e novo job leve `secrets` em
    `.github/workflows/ci.yml` (`actions/checkout@v4` com
    `fetch-depth: 0`, sem actions de terceiros,
    `-c core.quotepath=false`, `-m` em `git log --all`, delimitador
    `__COMMIT__\t%h`, zero vazamento de conteúdo em stdout/stderr).
    Code review (`0 Blocker / 1 High / 5 Medium / 4 Low`) aplicado
    (`High #1`, `Medium #2–#6` e `Low #7–#9`; `Low #10` mantido para
    não acoplar Maven ao job leve `secrets`). Validado:
    `NoSecretsInRepositoryTest` `3/3` (`task-6942`, `BUILD SUCCESS`),
    `git check-ignore` em todos os padrões novos e scan POSIX ERE
    (`git log --all -m -G` `exit 0` e `git grep -E -l -e` `exit 1`,
    zero matches).)*
-   [x] SEG-05 (P0) Configurar CORS para origens necessárias. *(Concluído em
    2026-12-21 — adicionada configuração *fail-closed* de CORS em
    `CorsProperties` (`fitmanager.cors.allowed-origins` /
    `CORS_ALLOWED_ORIGINS`, vazio na base `application.yml` e default
    `http://localhost:5173` em `application-dev.yml`) e
    `SecurityConfig` (`CorsConfigurationSource` restrita a `/api/v1/**`,
    métodos `GET`/`POST`/`PUT`/`PATCH`/`DELETE`/`OPTIONS`, headers
    `Authorization`/`Content-Type`/`Accept`/`X-Academy-Id`/`X-Request-Id`
    reutilizando `RequestLoggingFilter.REQUEST_ID_HEADER`, headers
    expostos `Location`/`X-Request-Id`, `allowCredentials = false` e
    `maxAge = 3600s`). Rejeita wildcard `*`, esquemas fora de
    `http`/`https`, `userinfo`, path, query, fragment, portas inválidas
    e normaliza portas padrão (`:80`/`:443`) sem ecoar `rawOrigin` em
    mensagens de erro. Validado: `7/7` (`CorsPropertiesTest`,
    `CorsIntegrationTest`, `CorsFailClosedIntegrationTest` e
    `AuthorizationIntegrationTest`, `BUILD SUCCESS`).)*
-   [x] SEG-06 (P0) Evitar dados pessoais/sensíveis em logs. *(Concluído
    em 2026-12-24 — hardening completo sobre a infraestrutura `INF-11`:
    `SensitiveDataMasker` ampliado para mascarar variantes
    camelCase/snake_case/kebab-case (`currentPassword`, `newPassword`,
    `passwordHash`, `rawToken`, `activationToken`, `resetToken`,
    `tokenHash`), campos de contato/observações (`phone`/`telefone`/
    `celular` com prefixos, `address` pessoal/`endereco`/`endereço`,
    `observations`/`observacao`/`observacoes`), JWTs crus sem `Bearer `
    (`[REDACTED_JWT]`, ≥ `6` chars por bloco), aspas escapadas `\"` em
    JSON, `EMAIL_PATTERN` limitado para evitar backtracking quadrático,
    sanitização recursiva de `Collection` em `sanitizeValue`,
    normalização NFD de acentos em `isSensitiveKey` e preservação de
    chaves diagnósticas (`ipAddress`/`remoteAddress`/`macAddress`/
    `serverAddress`/`localAddress`). Adicionado `toString()` mascarado
    em todos os `22` `record`s de produção com PII/segredos (`academy`,
    `dashboard`, `execution`, `identity` e `notification`, incluindo
    `LoginResult`, `AccessProvisioningService$IssuedToken`,
    `WorkoutPlanReviewAlertResponse`, `WorkoutPlanReviewProjection`,
    `DashboardRecentActivityItemResponse`,
    `DashboardRecentActivityRowProjection`, `UpdateProfessionalRequest`
    e `UpdateProfessionalCommand`). Criada guarda arquitetural
    `LoggingPrivacyArchitectureTest` (`@Tag("unit")`, detectando
    `toString()` sintético de `record` via bytecode ASM
    `ObjectMethods.bootstrap`, casando campos compostos com
    `isSensitiveKey` + `studentName`/`professionalName`, bloqueando
    `System.{out,err}.{print,format,write,append,::}` /
    `printStackTrace()` no backend e `console?.{log,debug,info,warn,error,trace,table,dir,group}`
    no frontend não-teste). Code review (`0 Blocker / 3 High / 5
    Medium / 4 Low`) aplicado (`Medium #4` mantido com delimitador
    seguro JSON/aspado para não engolir campos estruturados em linhas
    não-estruturadas). Validado: `FitManagerStructuredLogFormatterTest`
    `3/3`, `LoggingPrivacyArchitectureTest` `3/3`,
    `NoSecretsInRepositoryTest` `3/3` (`9/9`, `task-7079`,
    `BUILD SUCCESS`); `LoggingProfileIntegrationTest` `4/4` e
    `RequestLoggingFilterIntegrationTest` `4/4` (`task-7037`).)*
-   [x] SEG-07 (P1) Definir política de privacidade e tratamento de
    dados. *(Concluído em 2026-12-24 — criado
    `docs/PRIVACIDADE_E_DADOS.md` com enquadramento técnico-operacional
    pré-produção alinhado à LGPD (aviso explícito de revisão jurídica
    antes de produção e placeholders **A definir** para Controlador,
    Operador, Encarregado/DPO e prazos de retenção em `SEG-08`).
    Inventaria fielmente as `19` tabelas reais do PostgreSQL
    (`V1`–`V20`), categorias pessoais e sensíveis (`assessments` e
    `students.observations`), colunas de texto livre/autoria
    (`workout_plans.notes`/`created_by_user_id`, `workout_days.notes`/
    `division_code`), matriz de acesso por papel (`Aluno`,
    `Profissional` e `Administrador da Plataforma`, separando
    `Academias`, `users`/`Profissionais`, `administrative_audit_events`
    e `Exercícios Personalizados`), fluxos externos reais (SMTP
    opcional `NOT-03` com mensagem completa e link condicionado a
    `APP_PUBLIC_URL`, embeds YouTube/Vimeo sob demanda e
    `sessionStorage` sem cookies/analytics) e controles `AUT`/`SAAS`/
    `SEG-01`..`SEG-06`, além dos pontos pendentes (`SEG-08`, `SEG-09`,
    `SEG-10`, `DEP-04`). Code review factual (`0 Blocker / 1 High / 4
    Medium / 4 Low`) aplicado integralmente (corrigida rota
    `/api/v1/students/me/assessments`, SMTP, separação da matriz de
    acesso, colunas de `V3`/`V5`/`V12`/`V14`/`V15`/`V18`/`V19`,
    prefixos `/api/v1`, qualificação `@Immutable` e link em
    `README.md`).)*
-   [x] SEG-08 (P1) Definir retenção, correção e exclusão de dados.
    *(Concluído em 2026-12-24 — criado
    `docs/RETENCAO_CORRECAO_EXCLUSAO.md` complementar a
    `docs/PRIVACIDADE_E_DADOS.md` (também atualizado com links e status)
    e `README.md`, sem código destrutivo automático nem migrations.
    Cobre as `19` tabelas reais (`V1`–`V20`) com prazos de negócio/
    saúde explicitamente **A definir com jurídico** e diretrizes
    técnicas apenas para tokens efêmeros expirados
    (`RevokedAccessTokenRepository.deleteExpired`, `activation_tokens`,
    `password_reset_tokens`), mapeia os fluxos reais de correção vs
    lacunas (`users.email` imutável, sem autoedição/exportação/
    anonimização via API) e traz runbook SQL manual em transação
    (`ROLLBACK` por padrão) respeitando `ON DELETE RESTRICT`, FK
    composta `V20`, `uq_users_email_lower`, `chk_users_active_password`,
    `chk_assessments_timestamps` (`GREATEST`), guarda
    `platform_admin = FALSE`, `experience_level = NULL` e limpeza de
    `observations`/`notes`. Code review factual (`0 Blocker / 2 High /
    4 Medium / 6 Low`) aplicado integralmente.)*
-   [x] SEG-09 (P1) Planejar backups e restauração. *(Concluído em
    2026-12-24 — criado `docs/BACKUPS_E_RESTAURACAO.md` cobrindo
    PostgreSQL 16 (`postgres:16-alpine`, `fitmanager-postgres`,
    `postgres_data`, `${POSTGRES_PORT:-5435}:5432`) + Flyway `V1`–`V20`
    (`validate-on-migrate: true`, `baseline-on-migrate: false`,
    `ddl-auto: validate`, `19` tabelas + `flyway_schema_history` =
    `20`), metas de RPO/RTO/frequência/retenção/criptografia como **A
    definir em `DEP-03`** (com referências para MVP SaaS sem provedor
    cloud fixo), runbook manual `pg_dump`/`pg_restore` seguro em Bash e
    PowerShell 5.1 (`docker cp`, `umask 077`, checksum `SHA-256` sem
    BOM, criação/remoção de `fitmanager_restore_test`, rollback de
    versão do backend em falha de migration e sem expor senhas),
    checklist pós-restore com reaplicação de anonimizações de `SEG-08`
    e rotação de segredos (`JWT_SECRET`, `DB_PASSWORD`, `MAIL_PASSWORD`)
    antes da subida controlada com `MAIL_ENABLED=false` /
    `REMINDERS_ENABLED=false`. Atualizados `PRIVACIDADE_E_DADOS.md`,
    `RETENCAO_CORRECAO_EXCLUSAO.md` e `README.md`. Code review factual
    (`0 Blocker / 2 High / 4 Medium / 9 Low`) aplicado integralmente.)*
-   [x] SEG-10 (P1) Auditar alterações relevantes em fichas e
    permissões. *(Concluído em 2026-12-24 — fechando **SEG 10/10**!
    Migration Flyway imutável
    `V21__extend_audit_events_for_workout_plans_and_users.sql` estendendo
    `administrative_audit_events` (`academy_id` nullable exclusivamente
    para `target_type = 'USER'`, novos `target_type` `WORKOUT_PLAN` e
    `USER`, novas ações `WORKOUT_PLAN_CREATED`, `WORKOUT_PLAN_UPDATED`,
    `WORKOUT_PLAN_RELEASED`, `WORKOUT_PLAN_ARCHIVED`,
    `WORKOUT_PLAN_DUPLICATED`, `USER_DEACTIVATED` e `USER_REACTIVATED`,
    constraints `chk_administrative_audit_events_academy_scope` e
    `chk_administrative_audit_events_target_action_pair` e índices
    globais). Validação estrita de `(targetType, action, origin)` em
    `AdministrativeAuditEvent.record(...)`, lock pessimista
    `findByIdForUpdate` em `UserRepository`/`AdminUserService` evitando
    eventos duplicados sob concorrência, registro transacional
    (`Propagation.MANDATORY`, sem PII nem `notes`) em
    `WorkoutPlanService` (incluindo `ARCHIVED` automático em `release`
    e idempotência em `archive`) e `AdminUserService` (idempotente em
    `deactivate`/`reactivate`), e endpoint global
    `GET /api/v1/admin/audit-events` (`AdminAuditController`,
    `@RequirePlatformAdmin`, filtros opcionais `academyId`, `targetType`,
    `action`, paginação `1..100` com overflow guard). Atualizados
    `AdminAcademyAuditController` (`MAX_PAGE_SIZE` e Javadoc),
    `AcademyScopingArchitectureTest` e `AcademyScopingIntegrationTest`.
    Code review (`0 Blocker / 0 High / 3 Medium / 5 Low`) aplicado.
    Validado: `44/44` (`task-7329`, `BUILD SUCCESS`) —
    `AdminAuditControllerTest` `1/1`, `AdministrativeAuditServiceTest`
    `5/5`, `SecurityAuditIntegrationTest` `1/1`, `AdminUserServiceTest`
    `3/3`, `AdminUserControllerTest` `2/2`, `WorkoutPlanServiceTest`
    `14/14`, `WorkoutPlanControllerTest` `9/9`,
    `AcademyScopingArchitectureTest` `2/2`,
    `AcademyScopingIntegrationTest` `1/1`,
    `LoggingPrivacyArchitectureTest` `3/3` e
    `NoSecretsInRepositoryTest` `3/3`.)*

## 15. Experiência e interface (UX)

-   [x] UX-01 (P0) Criar identidade visual simples e consistente.
    *(Concluído em 2026-12-24 — paleta **Slate + Emerald**
    (`#047857` / `emerald-700`, hover `#065f46` / `emerald-800`,
    contraste WCAG AA/AAA verificado: `5.48:1`, `7.68:1`, `7.29:1`),
    tokens semânticos Tailwind v4 (`@theme`) em `frontend/src/index.css`,
    `frontend/public/favicon.svg`, `theme-color` em
    `frontend/index.html`, componente `BrandLogo` (SVG decorativo
    `aria-hidden` idêntico ao favicon), primitives reutilizáveis
    `Button`/`buttonClasses` (com anel `focus-visible` sólido WCAG
    1.4.11 e `min-h-11` mobile-first) e `Badge` em
    `frontend/src/components/ui/`, aplicados em `LoginPage`,
    `AccessDeniedPage`, `RoleWorkspacePage` (badge único em `Perfil`),
    `SessionLoadingScreen` e `StudentBottomNav`, além do guia
    `docs/IDENTIDADE_VISUAL.md`. Code review (`0 Blocker / 0 High /
    3 Medium / 5 Low`) aplicado. Validado: `typecheck` OK, suíte
    completa pré-fix `20/21` arquivos (`132/134`), pós-fix `4/4`
    arquivos / `40/40` testes (`App.test.tsx` `29/29`,
    `StudentBottomNav.test.tsx` `5/5`, `ui.test.tsx` `4/4`,
    `BrandLogo.test.tsx` `2/2`) e `build` OK (`405ms`, `task-7402`).)*
-   [x] UX-02 (P0) Criar layouts separados por perfil. *(Concluído em
    2026-12-24 — criados 3 layouts dedicados em
    `frontend/src/components/layouts/` conectados por rotas aninhadas
    `<Outlet />` em `App.tsx`: `AdminLayout` (`data-layout="admin"`,
    cabeçalho escuro `bg-ink` com `BrandLogo inverse`, borda
    `border-white/50`, estritamente global sem seletor de academia nem
    dados privados per `ADR-0001`), `ProfessionalLayout`
    (`data-layout="professional"`, destaque `emerald`, barra lateral e
    seletor multi-academia responsivo com `focus-visible` sólido) e
    `StudentLayout` (`data-layout="student"`, wrapper mobile-first leve
    sem duplicar cabeçalhos/`StudentBottomNav` existentes nas 9 páginas
    `/aluno/**`). Criadas `AdminWorkspacePage` e
    `ProfessionalWorkspacePage` e removido o arquivo órfão
    `RoleWorkspacePage.tsx`. Code review (`0 Blocker / 0 High /
    4 Medium / 5 Low`) aplicado (`sr-only` em placeholders estáticos,
    WCAG 1.4.11, truncamento/`min-w-0` em strings longas, remoção de
    `RoleWorkspacePage.tsx` e cobertura extra em `layouts.test.tsx`).
    Validado: `typecheck` OK, `3/3` arquivos / `35/35` testes
    (`layouts.test.tsx` `4/4`, `App.test.tsx` `29/29`,
    `BrandLogo.test.tsx` `2/2`) e `build` OK (`615ms`, `task-7456`).)*
-   [x] UX-03 (P0) Criar navegação clara. *(Concluído em 2026-12-24 —
    criada fonte única `frontend/src/student/navigation.ts`
    (`STUDENT_NAV_ITEMS` e `STUDENT_MOBILE_NAV_ITEMS`, reusando
    `STUDENT_SESSION_BASE` de `authorization.ts`), barra desktop
    persistente `StudentDesktopNav` (`hidden sm:block`, 7 links reais
    no `StudentLayout` com `scroll-px-2`, `min-h-11 md:min-h-9` e
    `focus-visible` sólido WCAG 1.4.11), `StudentBottomNav` refatorada
    para consumir a mesma definição (`grid-flow-col auto-cols-fr`,
    switch exaustivo `MobileStudentNavKey`, `min-w-0`/`max-w-full`,
    `font-medium`/`font-semibold` exclusivos), realce de `Ficha` em
    `/aluno/ficha/treinos/*` e `Histórico` em `/aluno/sessoes/*`, e
    componente acessível `Breadcrumbs` (`src/components/ui/Breadcrumbs.tsx`).
    Consolidação do `<header>`/`StudentBottomNav` no `StudentLayout` e
    adoção de `Breadcrumbs` nas subpáginas ficam registradas como
    follow-up em `UX-06`/`UX-07`. Code review (`2 Blocker / 1 High /
    5 Medium / 4 Low`) aplicado nos pontos do escopo. Validado:
    `typecheck` OK, `5/5` arquivos / `42/42` testes (`App.test.tsx`
    `29/29`, `StudentBottomNav.test.tsx` `5/5`, `layouts.test.tsx`
    `4/4`, `StudentDesktopNav.test.tsx` `2/2`, `Breadcrumbs.test.tsx`
    `2/2`) e `build` OK (`588ms`, `task-7518`).)*
-   [x] UX-04 (P0) Criar formulários com validação e mensagens úteis.
    *(Concluído em 2026-12-24 — tipado `errors?: ProblemDetailFieldError[]`
    em `ProblemDetail` (`frontend/src/auth/types.ts`, alinhado ao
    `GlobalExceptionHandler` RFC 9457), criados helpers em
    `frontend/src/components/ui/formValidation.ts` (`extractFieldErrors`
    com `Object.create(null)`/`Object.hasOwn`, `isValidEmail` até `254`
    chars e `buildDescribedBy`), primitives `FormField`/`inputClasses`
    (borda `border-ink-subtle` `4.76:1`, `focus-visible` sólido WCAG
    1.4.11, `forced-colors`, `disabled:cursor-not-allowed`, `hint`
    persistente junto do erro, trim de strings em branco e
    `announceError`) e `FormAlert` (`<div>` com `role="alert"`/
    `role="status"`). Aplicado em `LoginPage.tsx` (validação individual
    e limite `254` chars, separação de erros conhecidos vs globais em
    `400 ProblemDetail.errors[]`, foco no primeiro campo inválido via
    `pendingFocusRef` + `useEffect` após reabilitar inputs, limpeza ao
    digitar e `aria-describedby` sem redundância). Atualizado
    `docs/IDENTIDADE_VISUAL.md` (`--color-ink-subtle` em controles de
    formulário). Code review (`0 Blocker / 2 High / 4 Medium / 6 Low`)
    aplicado integralmente. Validado: `typecheck` OK, `App.test.tsx`
    `29/29` e `forms.test.tsx` `4/4` (`task-7577`), `LoginPage.test.tsx`
    `3/3` e `build` OK (`529ms`, `task-7582`).)*
-   [x] UX-05 (P0) Implementar estados de carregamento, erro e vazio.
    *(Concluído em 2026-12-24 — criados primitives reutilizáveis em
    `frontend/src/components/ui/` alinhados aos tokens `@theme` de
    `UX-01`: `LoadingState` (`card`/`compact`, `role="status"`,
    `aria-live="polite"`, spinner `aria-hidden` com
    `motion-reduce:animate-none`), `ErrorState` (`card`/`compact`,
    `role="alert"`, `title`/`onRetry`/`retryLabel`/`retryAriaLabel`
    opcionais, botão `min-h-11` mobile-first, borda sólida
    `border-danger` WCAG 1.4.11 e `focus-visible:ring-danger` sólido) e
    `EmptyState` (`card`/`compact`, `title`/`description`/`icon`/`action`
    opcionais e `headingLevel` `'h2' | 'h3'`, borda
    `border-border-strong`). Aplicados em `SessionLoadingScreen`,
    `StudentHomePage` (removido `SectionError`, migrados loading inicial,
    erro por seção com `retryAriaLabel` contextual, `"Atualizando..."`
    com `text-ink-subtle` e 2 estados vazios) e
    `StudentWorkoutPlanPage` (loading, erro com retry e estados vazios
    de ficha e de divisões). Code review (`1 High / 3 Medium / 4 Low`)
    aplicado e coberto por `states.test.tsx` e
    `SessionLoadingScreen.test.tsx`. Validado: `typecheck` OK, `5/5`
    arquivos / `49/49` testes (`StudentWorkoutPlanPage.test.tsx` `5/5`,
    `App.test.tsx` `29/29`, `StudentHomePage.test.tsx` `6/6`,
    `states.test.tsx` `8/8`, `SessionLoadingScreen.test.tsx` `1/1`) e
    `npm run build` OK (`598ms`).)*
-   [x] UX-06 (P0) Garantir responsividade. *(Concluído em 2026-12-24 —
    consolidado `StudentBottomNav` dentro de `StudentLayout` (follow-up
    de `UX-03`, removendo a montagem duplicada nas 9 páginas
    `Student*Page.tsx` e mantendo
    `pb-[calc(5.5rem+env(safe-area-inset-bottom))]` em todas), aplicado
    `overflow-x-clip` no wrapper raiz dos 3 layouts (`AdminLayout`,
    `ProfessionalLayout`, `StudentLayout`) sem afetar
    `position: fixed`/`sticky`, ajustado seletor multi-academia em
    `ProfessionalLayout` (empilhado no mobile e `sm:max-w-64`),
    aplicado `p-6 sm:p-8` nos cards de `LoginPage` e `AccessDeniedPage`,
    trocado `h-11` fixo por `min-h-11 min-w-0 px-0.5 py-1` nas células
    do calendário de `StudentFrequencyPage` e adicionado
    `max-w-full overflow-hidden` ao `<svg>` de `AssessmentTrendChart`.
    Code review (`0 Blocker / 0 High / 1 Medium / 5 Low`) aplicado e
    coberto por `frontend/src/components/layouts/responsiveness.test.tsx`.
    Validado: `typecheck` OK, `4/4` arquivos / `19/19` testes pós-review
    (`responsiveness.test.tsx` `5/5`, `layouts.test.tsx` `4/4`,
    `StudentFrequencyPage.test.tsx` `5/5`,
    `StudentAssessmentsPage.test.tsx` `5/5`) + `App.test.tsx` `29/29`,
    `LoginPage.test.tsx` `3/3` e `StudentBottomNav.test.tsx` `5/5` na
    execução anterior, e `npm run build` OK (`531ms`).)*
-   [x] UX-07 (P1) Melhorar acessibilidade e navegação por teclado.
    *(Concluído em 2026-12-25 — criados `SkipLink`
    (`frontend/src/components/ui/SkipLink.tsx`, 1º Tab stop em
    `AdminLayout`, `ProfessionalLayout` e `StudentLayout`, `preventDefault()`
    para não poluir o hash/histórico e `focus:outline-2
    focus:outline-transparent` para `forced-colors`) e
    `RouteTitleUpdater` (`frontend/src/components/RouteTitleUpdater.tsx`
    em `App.tsx`, sincronizando `document.title` com normalização de
    barra final e anúncio `aria-live="polite" aria-atomic="true"` sem
    `role="status"` fantasma); adicionados `id="main-content"
    tabIndex={-1}` nos 13 `<main>` (2 layouts, 9 `Student*Page.tsx`,
    `LoginPage` e `AccessDeniedPage`); adicionados `:focus-visible`
    global sólido (`var(--color-brand)`), `outline-offset: -2px` em
    `main[tabindex="-1"]:focus-visible` (sem clipping por
    `overflow-x-clip`) e `@media (prefers-reduced-motion: reduce)` com
    duração/delay zerados em `frontend/src/index.css`; aprimorado
    `ExerciseVideoEmbed` com fechamento por `Escape` (retornando foco ao
    botão, com nota sobre limitação de `iframe` cross-origin),
    `focus-visible` compatível com `forced-colors` e aviso
    `(abre em nova aba)` em `sr-only`. Code review (`0 Blocker / 0 High
    / 5 Medium / 6 Low`) aplicado nos pontos do escopo (56 anéis
    translúcidos legados registrados como follow-up opcional). Validado:
    `typecheck` OK, `accessibility.test.tsx` `7/7` e `App.test.tsx`
    `29/29` (`36/36`), além de `StudentWorkoutDayPage.test.tsx` `8/8`,
    `layouts.test.tsx` `4/4` e `responsiveness.test.tsx` `5/5`,
    `npm run build` OK (`995ms`) e `CSS_RULES_VERIFIED=OK` — **UX 7/7
    concluído!**)*

## 16. Testes e qualidade (QUA)

-   [x] QUA-01 (P0) Testar regras de negócio dos services. *(Concluído em
    2026-12-25 — auditados os `38` `@Service` do backend (`35` já
    cobertos por `*Test.java` dedicado com `@Tag("unit")`) e criadas as
    `3` suítes unitárias faltantes mais o helper package-private
    `NoOpTransactionManager`: `AccessActivationServiceTest` (`6/6`:
    ativação com trim/SHA-256/BCrypt/`markUsed`/revogação de tokens
    abertos, política de senha, token nulo/em branco sem consulta ao
    repositório, token inexistente com hash exato, expirado no limite
    `expiresAt == now`/usado e usuário `ACTIVE`),
    `NotificationEmailDispatcherTest` (`6/6`: desativação *fail-closed*
    e `EmailSender` ausente, caminho feliz com `InOrder` comprovando
    `renewLease` antes do SMTP e `ArgumentCaptor<EmailMessage>`, timeout
    esgotado `PROCESSING_TIMEOUT_EXHAUSTED`, skips
    `MISSING_NOTIFICATION`/`MISSING_USER`/`USER_INACTIVE`/
    `MEMBERSHIP_INACTIVE`/`INVALID_RECIPIENT_EMAIL`, retry com backoff
    exato para `EmailSendException`/`RuntimeException` ->
    `SMTP_UNEXPECTED_ERROR` e *fencing* nos 3 pontos de perda de lease:
    `prepareOrSkip`, `finishSent` e `finishFailure`) e
    `ReminderDispatcherTest` (`4/4`: desativação *fail-closed*/fila
    vazia, disparo avançando `nextTriggerAt` exato em
    `America/Sao_Paulo`, lock vazio/auto-desativação para vínculo
    inelegível e isolamento de falha por item sem *head-of-line
    blocking*), atingindo **38/38** `@Service` com cobertura unitária
    dedicada. Code review (`0 Blocker / 0 High / 6 Medium / 9 Low`)
    aplicado nos pontos relevantes. Validado: suíte unitária completa
    `.\mvnw.cmd -B test "-Dgroups=unit"` `393/393` (`0` falhas, `BUILD
    SUCCESS`, `task-7924`) e reexecução pós-review dos 3 testes
    `16/16` (`BUILD SUCCESS`, `task-7944`).)*
-   [x] QUA-02 (P0) Testar autenticação e autorização. *(Concluído em
    2026-12-25 — auditadas as `17` classes de `com.fitmanager.security`,
    os testes de `com.fitmanager.identity` e as suítes
    `frontend/src/auth/*.test.*`; criada a única cobertura unitária
    faltante `AcademyScopeArgumentResolverTest` (`@Tag("unit")`, `3/3`:
    `supportsParameter`, resolução delegada a
    `SecurityAuthorizationService` via `AuthenticatedUser.from(...)`,
    rejeições `UnauthorizedException` para autenticação
    nula/não autenticada/principal inválido e limpeza em `@AfterEach`).
    Code review (`0 Blocker / 0 High / 0 Medium / 6 Low`). Validado:
    suíte backend transversal de autenticação e autorização (`24`
    classes unitárias + integração PostgreSQL Testcontainers:
    `AuthLoginIntegrationTest`, `AuthorizationIntegrationTest`,
    `BackendPermissionEnforcementIntegrationTest`,
    `AccessActivationIntegrationTest`,
    `PasswordManagementIntegrationTest`,
    `TokenRevocationIntegrationTest`, `AdminUserIntegrationTest`,
    `CorsFailClosedIntegrationTest` + unitários/WebMvc) **70/70** (`0`
    falhas, `BUILD SUCCESS`, `task-7994`) e suíte frontend
    `src/auth/*.test.*` (`api.test.ts` `7/7`, `authorization.test.ts`
    `4/4`, `storage.test.ts` `2/2`) **3/3 arquivos, 13/13 testes**
    (`task-8000`).)*
-   [x] QUA-03 (P0) Testar isolamento entre academias. *(Concluído em
    2026-12-25 — revalidada sobre o estado atual do repositório (sem
    duplicar testes já criados em `SAAS-01`..`SAAS-03`, `AUT-08` e
    `SEG-02`) a suíte completa de isolamento entre academias (`7`
    classes: unitários/guardas arquiteturais + integração PostgreSQL 16
    Testcontainers): `AcademyIsolationPolicyTest` `8/8`,
    `AcademyScopeResolverTest` `9/9`,
    `AcademyScopingArchitectureTest` `2/2`,
    `AcademyScopingIntegrationTest` `1/1`,
    `CrossAcademyDataIsolationIntegrationTest` `1/1`,
    `ProfessionalAcademyIsolationIntegrationTest` `1/1` e
    `ResourceOwnershipIntegrationTest` `1/1` — **23/23 testes, 0
    falhas, `BUILD SUCCESS`** (`task-8030`, `2m11s`).)*
-   [x] QUA-04 (P0) Testar acesso do aluno aos próprios dados.
    *(Concluído em 2026-12-25 — revalidada sobre o estado atual do
    repositório (sem duplicar suítes de `AUT-07`, `SEG-02`, `ALP`,
    `AVA` e `NOT`) a matriz completa de acesso próprio do aluno em
    PostgreSQL 16 Testcontainers (`6` classes):
    `AssessmentIntegrationTest` `1/1`, `NotificationIntegrationTest`
    `2/2`, `ReminderIntegrationTest` `1/1`,
    `ResourceOwnershipIntegrationTest` `1/1`,
    `StudentDataIsolationIntegrationTest` `1/1` e
    `StudentWorkoutPlanDaysIntegrationTest` `1/1` — **7/7 testes, 0
    falhas, `BUILD SUCCESS`** (`task-8055`, `4m51s`).)*
-   [x] QUA-05 (P0) Testar criação/liberação de fichas. *(Concluído em
    2026-12-25 — revalidada sobre o estado atual do repositório (sem
    duplicar testes já criados em `TRE-01`..`TRE-11` e `ALP-02`) a suíte
    completa de `com.fitmanager.workout.*Test` (`22` classes: validação
    de DTOs, entidades, services, controllers e integração PostgreSQL 16
    Testcontainers, incl. `WorkoutSchemaAndRepositoryIntegrationTest`
    `2/2`, `WorkoutPlanIntegrationTest` `6/6`,
    `WorkoutDayIntegrationTest` `2/2`,
    `PrescribedExerciseIntegrationTest` `4/4` e
    `StudentWorkoutPlanDaysIntegrationTest` `1/1`) — **71/71 testes, 0
    falhas, `BUILD SUCCESS`** (`task-8078`, `3m15s`).)*
-   [x] QUA-06 (P0) Testar registro de execução. *(Concluído em
    2026-12-25 — revalidada sobre o estado atual do repositório (sem
    duplicar testes de `EVO-01`..`EVO-08`) a suíte completa de
    `com.fitmanager.execution.*Test` (`34` classes: entidades, DTOs,
    calculadores, avaliadores, services, controllers e `8` suítes de
    integração PostgreSQL 16 Testcontainers:
    `ExecutionLoggingIntegrationTest` `1/1`,
    `ExecutionSchemaAndRepositoryIntegrationTest` `3/3`,
    `InactiveStudentsIntegrationTest` `1/1`,
    `PrescriptionExecutionSeparationIntegrationTest` `1/1`,
    `WorkoutPlanReviewIntegrationTest` `1/1`,
    `WorkoutProgressIntegrationTest` `1/1`,
    `WorkoutSessionHistoryIntegrationTest` `1/1` e
    `WorkoutSessionIntegrationTest` `3/3`) — **70/70 testes, 0 falhas,
    `BUILD SUCCESS`** (`task-8101`, `3m18s`).)*
-   [x] QUA-07 (P1) Testar integração com PostgreSQL. *(Concluído em
    2026-12-25 — revalidada a suíte completa não-unitária com
    Testcontainers PostgreSQL 16 (`postgres:16-alpine`) + Flyway `V1`–`V21`
    (`.\mvnw.cmd -B test "-Dgroups=!unit"`). A execução descobriu e
    permitiu corrigir **2 bugs reais** de ciclo de vida na
    infraestrutura de testes em `TestcontainersConfiguration.java` (sem
    alterar código de produção): (1) substituição do bean
    `PostgreSQLContainer` por `DynamicPropertyRegistrar` (impedindo que
    `OpenApiDevIntegrationTest` com `@DirtiesContext(AFTER_CLASS)`
    encerrasse o container compartilhado no meio da suíte); e (2)
    `.withCommand("postgres", "-c", "max_connections=300")` (evitando
    `FATAL: sorry, too many clients already` com os múltiplos contextos
    Spring em cache). Validado: **56 classes / 117/117 testes, 0
    falhas, `BUILD SUCCESS`** (`task-8174`, `7m29s`), incl.
    `FlywayMigrationTest` `2/2`, `PostgresConnectionTest` `2/2`,
    `OpenApiDevIntegrationTest` `2/2`, `LoggingProfileIntegrationTest`
    `4/4`, `CorsIntegrationTest` `3/3` e `StudentIntegrationTest`
    `9/9`.)*
-   [x] QUA-08 (P1) Testar componentes e fluxos frontend. *(Concluído em
    2026-12-25 — executada a suíte completa de qualidade do frontend
    espelhando o CI (`npm run typecheck`,
    `npx vitest run --pool=threads --maxWorkers=2 --coverage` e
    `npm run build`): **30/30 arquivos, 171/171 testes passaram**
    (`task-8198`), cobertura V8 global de **86,64% statements / 83,39%
    branches / 91,28% functions / 86,64% lines** (`src/components/ui`
    `100%`, `src/components/layouts` `95,65%`, `src/auth` `94,11%`,
    `src/config` `100%`) e build de produção aprovado (`496ms`).)*
-   [x] QUA-09 (P2) Implementar testes end-to-end. *(Concluído em
    2026-12-25 — configurado **Playwright** (`@playwright/test`) em
    `frontend/` (`playwright.config.ts` com `vite preview` em
    `http://127.0.0.1:4173 --strictPort`, `forbidOnly`, `retries`,
    `trace: 'on-first-retry'`, scripts `pretest:e2e`/`test:e2e` em
    `frontend/package.json` e `playwright-report/`/`test-results/` no
    `.gitignore`) com Chromium real e API determinística via
    `page.route` em `frontend/e2e/app.e2e.spec.ts`. Cobre login
    (validação client-side, `400 ProblemDetail` com `errors[]` por campo
    e `401 ProblemDetail`), `SkipLink` (1º Tab stop →
    `main#main-content` sem mutar hash), `document.title` dinâmico,
    proteção de `/admin` → `/acesso-negado`, fluxo completo de ficha →
    divisão → início de sessão → série decimal brasileira `42,5 kg` →
    finalização com confirmação inline, logout com `expect.poll` sem
    corrida, viewport mobile `390×844` sem overflow horizontal em
    `/login`, `/aluno`, `/aluno/ficha`, `/aluno/ficha/treinos/day-1`,
    `/aluno/historico` e `/aluno/frequencia` com `StudentBottomNav`,
    além de guarda contra `pageerror` e chamadas `/api/v1/**` não
    mockadas. Code review (`0 Blocker / 2 High / 2 Medium / 4 Low`)
    aplicado integralmente (incl. contrato fiel
    `PrescribedExerciseResponse` com `origin: 'GLOBAL'`, checagem de
    `Authorization` em `/auth/me` e doc em `frontend/README.md`).
    Validado: `npm run test:e2e` (`pretest:e2e` build `695ms` +
    Playwright `2/2` em `10.4s`, `task-8282`) — **QUA 9/9
    concluído!**)*

## 17. Deploy e operação (DEP)

-   [x] DEP-01 (P1) Definir ambiente de produção. *(Concluído em
    2026-12-25 — documentada a arquitetura de produção em
    `docs/AMBIENTE_DE_PRODUCAO.md`: frontend SPA em hospedagem
    estática/CDN com HTTPS (`dist/` ou `frontend/Dockerfile`), backend
    Spring Boot em PaaS Docker (`backend/Dockerfile` não-root,
    `/actuator/health`), banco **Aiven for PostgreSQL (plano Free)**
    com TLS obrigatório (`sslmode=verify-full` + `sslrootcert`) e
    cuidados de pool Hikari/DR (`SEG-09`), e SMTP transacional
    gerenciado ativo no go-live (`MAIL_ENABLED=true`, STARTTLS
    TLSv1.2/TLSv1.3, SPF/DKIM/DMARC). Inclui diagrama Mermaid, matriz
    completa das `44` variáveis reais de `application.yml`/`env.ts`
    (distinguindo obrigatórias no startup vs operacionais), checklists
    de SMTP e postura de segurança/LGPD, com placeholders *A definir*
    para `DEP-02`..`DEP-05`. Revisão factual (`0 Blocker / 0 High /
    3 Medium / 3 Low`) aplicada integralmente.)*
-   [x] DEP-02 (P1) Publicar frontend e backend. *(Concluído em
    2026-12-25 no escopo de repositório — criados e validados os
    manifestos e o runbook para **Render Free (Docker)** + **Vercel
    Free (Vite)** + **Aiven PostgreSQL Free**: `render.yaml`
    (`fitmanager-backend`, `rootDir: backend`, `dockerfilePath:
    ./Dockerfile`, `healthCheckPath: /actuator/health`,
    `autoDeployTrigger: commit`, `SERVER_PORT=10000`,
    `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=5` e `sync: false` em
    todos os segredos/URLs), `frontend/vercel.json` (JSON válido com
    rewrite SPA `/(.*) -> /index.html`, headers de segurança e cache
    imutável em `/assets/(.*)`), `docs/DEPLOY.md` (passo a passo
    completo incl. nota de permissão de `/etc/secrets/aiven-ca.pem`
    para `USER fitmanager`, cold start Render Free e
    `MailHealthIndicator`) e atualização de
    `docs/AMBIENTE_DE_PRODUCAO.md`. Revisão factual (`0 Blocker /
    0 High / 1 Medium / 4 Low`) aplicada. Validado:
    `frontend/vercel.json` JSON OK e `NoSecretsInRepositoryTest` `3/3`
    (`BUILD SUCCESS`, `task-8345`). **Nota:** a publicação live nas
    contas externas Render/Vercel/Aiven depende da conexão do GitHub e
    preenchimento dos segredos pelo usuário conforme `docs/DEPLOY.md`,
    seguida da validação em `DEP-06`.)*
-   [x] DEP-03 (P1) Configurar PostgreSQL de produção. *(Concluído em
    2026-12-25 no escopo de repositório — criado
    `docs/POSTGRESQL_PRODUCAO.md` para **Aiven for PostgreSQL (plano
    Free)** (`PostgreSQL 16`, TLS `sslmode=verify-full` +
    `sslrootcert=/etc/secrets/aiven-ca.pem`, nota de permissão para
    `USER fitmanager`, pool Hikari `maximum-pool-size=5`, validação
    Flyway `V1`–`V21` / `20` tabelas base, comandos seguros `pg_dump
    -Fc --no-owner --no-acl` em Bash e PowerShell 5.1 com SHA-256 sem
    BOM e gatilhos de upgrade), atualizado `docs/BACKUPS_E_RESTAURACAO.md`
    corrigindo o drift `V1`–`V20` → `V1`–`V21` e formalizando **RPO ≤
    24h**, **RTO 1h–4h**, retenção **7 diários + 4 semanais** e teste
    mensal de restauração, e atualizado `docs/AMBIENTE_DE_PRODUCAO.md`.
    **Nota:** o provisionamento real no console do Aiven e a carga de
    `DB_*`/`aiven-ca.pem` no Render são etapas manuais documentadas em
    `docs/POSTGRESQL_PRODUCAO.md` e `docs/DEPLOY.md`.)*
-   [x] DEP-04 (P1) Configurar domínio e HTTPS. *(Concluído em
    2026-12-25 no escopo de repositório — criado
    `docs/DOMINIO_E_HTTPS.md` com estratégia em 2 fases: (1) go-live
    imediato com domínios HTTPS gratuitos `*.vercel.app` (Vercel) e
    `*.onrender.com` (Render), aviso sobre exigência de domínio
    remetente verificado para SMTP `MAIL_ENABLED=true`; e (2) guia de
    migração para domínio próprio (`app.<dominio>` / `api.<dominio>`,
    registros `CNAME`/`SPF`/`DKIM`/`DMARC`, atualização simultânea de
    `VITE_API_BASE_URL`, `CORS_ALLOWED_ORIGINS` e `APP_PUBLIC_URL`,
    HSTS/headers de segurança e checklist de validação Bash/PowerShell
    5.1). Atualizado `docs/AMBIENTE_DE_PRODUCAO.md`. **Nota:** registros
    DNS e emissão de certificados ocorrem nos painéis externos ao
    conectar os serviços.)*
-   [x] DEP-05 (P1) Configurar monitoramento e logs. *(Concluído em
    2026-12-25 no escopo de repositório — criado
    `docs/MONITORAMENTO_E_LOGS.md` com estratégia a custo zero: logs
    JSON nativos do **Render Free** (campos reais verificados em
    `FitManagerStructuredLogFormatter` e `RequestLoggingFilter` com
    `X-Request-Id` sanitizado, `/actuator/health` em `DEBUG` e
    mascaramento `SEG-06`), logs de build/runtime da **Vercel Free**,
    métricas do console **Aiven Free** e monitor gratuito de uptime
    (UptimeRobot/Better Stack, timeout `60s`, trade-off de horas do
    Render Free e risco do `MailHealthIndicator`). Inclui consultas SQL
    sem PII para outbox de e-mail, conexões e checklist de ativação.
    Atualizado `docs/AMBIENTE_DE_PRODUCAO.md`. **Nota:** ativação real
    dos monitores ocorre após o deploy em `DEP-06`.)*
-   [x] DEP-06 (P1) Validar fluxo completo em produção. *(Concluído em
    2026-12-25 — validação live executada sobre **Vercel Free**
    (`https://fit-manager-chi.vercel.app`), **Render Free Docker**
    (`https://fitmanager-9vrt.onrender.com`) e **Aiven PostgreSQL Free**
    (`fitmanage`), fechando **DEP 6/6** e todos os itens `P0`/`P1` do
    backlog! Verificados: headers de segurança/HSTS e SPA rewrite `200`,
    `/actuator/health` e `/readiness` `UP`, Swagger/OpenAPI `404`,
    `/actuator/env` e rotas privadas `401` sem JWT, CORS *fail-closed*
    (`403` sem ACAO para origem externa / `200` para Vercel), `400`/`401`
    `ProblemDetail` sanitizado, `413` acima de `1 MB`, `X-Request-Id`,
    login/fluxo autenticado do aluno demo (`students/me`, ficha,
    divisões, exercícios, avaliações sem `observations`, notificações,
    lembretes, frequência e histórico com `1` sessão `IN_PROGRESS`),
    isolamento `403`/`404` (`admin`, `dashboard`, `X-Academy-Id` forjado
    e UUID inexistente) e revogação de JWT (`logout` `204` → `/auth/me`
    `401`). Registro completo em `docs/VALIDACAO_PRODUCAO.md`. Pendências
    operacionais pós-MVP: ativar SMTP (`MAIL_ENABLED=true`), configurar
    monitor de uptime externo, executar o 1º `pg_dump` externo, fazer
    inspeção visual em smartphone real e limpar dados demo/rotacionar
    credenciais de setup.)*

## Ordem sugerida para o MVP

1.  Fundação, banco, migrations e documentação.
2.  Usuários, autenticação, papéis e escopo de academia.
3.  Cadastro de alunos.
4.  Biblioteca de exercícios.
5.  Criação e liberação de fichas.
6.  Área do aluno e registro de execução.
7.  Histórico e painel básico do profissional.
8.  Testes de segurança, validação com usuários e deploy.

## Critério geral de conclusão

Um item só deve ser marcado como concluído quando estiver implementado,
validado, testado de acordo com seu risco, documentado e integrado sem
quebrar os fluxos existentes.
