# FitManager

Plataforma web para planejamento e acompanhamento de treinos em academias.

## Objetivo

Apoiar profissionais na criação de fichas individualizadas e permitir que alunos consultem e registrem seus treinos, mantendo histórico de execução e evolução.

## Tecnologias

-   **Backend:** Java 21 LTS + Spring Boot 3.5.7 (Spring Security `6.5.6` + OAuth2 Resource Server / JWT) + Flyway 11.7.2 + springdoc-openapi 2.8.14 + Maven 3.9.12 (Maven Wrapper `3.3.4`)
-   **Frontend:** React 19.3.1 + TypeScript 6.0.3 + Vite 8.4.0 + Tailwind CSS 4.3.5 + Vitest 5.1.2
-   **Banco de dados:** PostgreSQL 16 (`postgres:16-alpine` em desenvolvimento, porta `5435`)
-   **Containers locais:** Docker Compose (`postgres:16-alpine` padrão na porta `5435` e perfil opcional `fullstack` com `eclipse-temurin:21-jre-alpine` e `nginx:1.31.6-alpine`)
-   **Arquitetura:** monorepo, monólito modular e API REST

## Estrutura

``` text
fitmanager/
  .github/workflows/   # Pipeline de CI no GitHub Actions (INF-12)
  backend/             # API REST Java 21 + Spring Boot 3.5.7 (Maven)
  frontend/            # Aplicação web React 19 + TypeScript 6 + Vite 8
  docs/                # Documentação de produto, regras e backlog
  docker-compose.yml   # Serviços locais (postgres padrão e perfil fullstack)
  .env.example         # Template seguro de variáveis para backend e Compose
  README.md
```

## Pré-requisitos

-   **Java 21 LTS (JDK)** disponível no `PATH` (`java -version`).
-   **Node.js `v24+` e `npm`** para o frontend (`node -v`, `npm -v`).
-   **Docker e Docker Compose v2+** em execução para o PostgreSQL local, perfil `fullstack` e testes de integração do backend (Testcontainers).

## Configuração de ambiente

O projeto adota política *fail-closed*: não há credenciais padrão de produção nem exposição aberta do Swagger UI fora do perfil `dev`. O algoritmo de hash `BCrypt` utiliza custo configurável via `AUTH_BCRYPT_STRENGTH` (padrão `10`, faixa válida `10..31` em modo *fail-closed*). Nunca versione arquivos `.env` reais.

1.  Crie o arquivo `.env` na raiz do repositório a partir de [.env.example](.env.example):

    -   **Linux / macOS / Git Bash:**

        ```bash
        cp .env.example .env
        ```

    -   **Windows PowerShell:**

        ```powershell
        Copy-Item .env.example .env
        ```

2.  Defina uma senha local no `.env` mantendo `POSTGRES_PASSWORD` e `DB_PASSWORD` com o mesmo valor (necessário para o backend nativo conectar ao PostgreSQL do Docker Compose). Na primeira inicialização do volume `postgres_data`, essa senha fica gravada no banco.

3.  *(Opcional)* Caso queira alterar a URL da API no cliente Vite (`VITE_API_BASE_URL`, fallback padrão `http://localhost:8080`), crie também [frontend/.env.example](frontend/.env.example) como `frontend/.env`:

    -   **Linux / macOS / Git Bash:** `cp frontend/.env.example frontend/.env`
    -   **Windows PowerShell:** `Copy-Item frontend/.env.example frontend/.env`

## Como executar localmente

### Modo recomendado (PostgreSQL no Docker Compose + backend e frontend nativos)

Ideal para desenvolvimento diário com *hot reload*.

1.  **Subir o PostgreSQL** (na raiz do repositório):

    ```bash
    docker compose up -d --wait
    ```

2.  **Subir o backend** (em outro terminal, dentro de `backend/`):

    -   **Linux / macOS / Git Bash:**

        ```bash
        cd backend
        ./mvnw spring-boot:run
        ```

    -   **Windows PowerShell:**

        ```powershell
        cd backend
        .\mvnw.cmd spring-boot:run
        ```

    > O `application.yml` importa `../.env` automaticamente. Caso execute sem `.env` contra um banco local inicializado com usuário/senha padrão `fitmanager` na porta `5435`, ative o perfil `dev`: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`).

3.  **Instalar dependências e subir o frontend** (em outro terminal, dentro de `frontend/`):

    ```bash
    cd frontend
    npm install
    npm run dev
    ```

### Modo containerizado completo (`--profile fullstack`)

Para subir PostgreSQL, backend e frontend juntos em containers na raiz do repositório (requer `.env` com `POSTGRES_PASSWORD` definida):

```bash
docker compose --profile fullstack up -d --build --wait
```

Comandos úteis do Compose:

-   **Parar e remover todos os containers mantendo os dados do banco:**

    ```bash
    docker compose --profile fullstack down
    ```

-   **Parar containers e apagar também o volume local `postgres_data`:**

    ```bash
    docker compose --profile fullstack down -v
    ```

-   **Voltar ao modo híbrido mantendo apenas o `postgres` ativo e liberando as portas `8080` e `5173`:**
    -   **Linux / macOS / Git Bash:** `docker compose --profile fullstack stop backend frontend && docker compose --profile fullstack rm -f backend frontend`
    -   **Windows PowerShell:** `docker compose --profile fullstack stop backend frontend; docker compose --profile fullstack rm -f backend frontend`

## URLs locais e API

| Serviço / Recurso | Endereço padrão | Observação |
| :--- | :--- | :--- |
| Frontend Web | `http://localhost:5173` | Vite (`npm run dev`) ou Nginx (`fullstack`) |
| Backend API | `http://localhost:8080` | Spring Boot REST |
| Healthcheck | `http://localhost:8080/actuator/health` | Retorna `{"status":"UP"}` sem detalhes internos |
| Swagger UI | `http://localhost:8080/swagger-ui.html` | Ativo no perfil `dev` ou com `OPENAPI_ENABLED=true` |
| OpenAPI 3 JSON | `http://localhost:8080/v3/api-docs` | Ativo no perfil `dev` ou com `OPENAPI_ENABLED=true` |

## Testes e validações

Detalhes adicionais por módulo estão em [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md).

-   **Backend** (dentro de `backend/`):
    -   Suíte completa (requer Docker em execução para Testcontainers): `./mvnw test` (Linux/macOS/Git Bash) ou `.\mvnw.cmd test` (Windows PowerShell)
    -   Apenas testes unitários/slice sem Docker (`@Tag("unit")`): `./mvnw test -Dgroups=unit` / `.\mvnw.cmd test "-Dgroups=unit"`
    -   Verificação completa com relatório de cobertura JaCoCo (`backend/target/site/jacoco/`): `./mvnw -B verify` / `.\mvnw.cmd -B verify`
-   **Frontend** (dentro de `frontend/`):
    -   Checagem de tipos: `npm run typecheck`
    -   Testes Vitest: `npm test` (com cobertura V8 em `frontend/coverage/`: `npm run test:coverage`)
    -   Build de produção (`dist/`): `npm run build`
-   **Pipeline de CI ([.github/workflows/ci.yml](.github/workflows/ci.yml)):** executa automaticamente em `push`/`pull_request` para `main` (e `workflow_dispatch`) quatro jobs paralelos (`backend` com `./mvnw -B verify` + JaCoCo e Testcontainers em Java 21, `frontend` com Node 24 `npm ci`, `typecheck`, `test:coverage` e `build`, `compose` validando a configuração *fail-closed* e o perfil `fullstack`, e `secrets` validando higiene de segredos no repositório, histórico Git e `application.yml`).

## Solução de problemas comuns

-   **`required variable POSTGRES_PASSWORD is missing`:** garanta que o arquivo `.env` exista na raiz (copiado de [.env.example](.env.example)) ou exporte `POSTGRES_PASSWORD` na sessão antes de chamar `docker compose`.
-   **Erro de autenticação no PostgreSQL após alterar a senha no `.env`:** o volume `postgres_data` preserva a senha usada na primeira inicialização. Para recriar o banco local limpo com a nova senha, rode `docker compose down -v` e suba novamente com `docker compose up -d --wait` (atenção: apaga dados locais do volume).
-   **Porta `5435`, `8080` ou `5173` ocupada:** encerre o processo/container em uso ou ajuste as portas conforme o modo de execução:
    -   **Backend e PostgreSQL / `--profile fullstack`:** ajuste `POSTGRES_PORT`, `SERVER_PORT` ou `FRONTEND_PORT` (esta última aplicada apenas ao Nginx do perfil `fullstack`) no `.env` da raiz, atualizando também `DB_URL` para execução nativa (`VITE_API_BASE_URL` no Compose já deriva de `SERVER_PORT` se omitida).
    -   **Frontend nativo (`npm run dev`):** execute `npm run dev -- --port <porta>` e, se alterar a porta do backend, defina `VITE_API_BASE_URL` em `frontend/.env`.

## Documentação

-   [docs/CONTEXTO_PROJETO.md](docs/CONTEXTO_PROJETO.md): visão, problema, usuários e escopo.
-   [docs/BACKLOG.md](docs/BACKLOG.md): épicos, funcionalidades e prioridades.
-   [docs/REGRAS_DE_NEGOCIO.md](docs/REGRAS_DE_NEGOCIO.md): comportamento esperado do produto.
-   [docs/REGRAS_DE_DESENVOLVIMENTO.md](docs/REGRAS_DE_DESENVOLVIMENTO.md): arquitetura, padrões e fluxo de implementação.
-   [docs/PRIVACIDADE_E_DADOS.md](docs/PRIVACIDADE_E_DADOS.md): política de privacidade e tratamento de dados (pré-produção, LGPD — `SEG-07`).
-   [docs/RETENCAO_CORRECAO_EXCLUSAO.md](docs/RETENCAO_CORRECAO_EXCLUSAO.md): política de retenção, correção, anonimização e runbook operacional (`SEG-08`).
-   [docs/BACKUPS_E_RESTAURACAO.md](docs/BACKUPS_E_RESTAURACAO.md): plano de backups, restauração e DR do PostgreSQL 16 (`SEG-09`).
-   [docs/AMBIENTE_DE_PRODUCAO.md](docs/AMBIENTE_DE_PRODUCAO.md): definição do ambiente de produção (Render Free + Vercel Free + Aiven PostgreSQL Free, SMTP transacional e matriz de `44` variáveis — `DEP-01`).
-   [docs/DEPLOY.md](docs/DEPLOY.md): guia de publicação no Aiven Free, Render Free ([render.yaml](render.yaml)) e Vercel Free ([frontend/vercel.json](frontend/vercel.json)) (`DEP-02`).
-   [docs/POSTGRESQL_PRODUCAO.md](docs/POSTGRESQL_PRODUCAO.md): configuração, TLS, Flyway `V1`–`V21`, backups externos e metas RPO/RTO do Aiven PostgreSQL Free (`DEP-03`).
-   [docs/DOMINIO_E_HTTPS.md](docs/DOMINIO_E_HTTPS.md): estratégia de domínio/HTTPS (Fase 1 `*.vercel.app`/`*.onrender.com` e Fase 2 domínio próprio + DNS `SPF`/`DKIM`/`DMARC` — `DEP-04`).
-   [docs/MONITORAMENTO_E_LOGS.md](docs/MONITORAMENTO_E_LOGS.md): observabilidade gratuita (logs JSON Render/Vercel, métricas Aiven Free, monitor de uptime e sinais operacionais — `DEP-05`).
-   [docs/VALIDACAO_PRODUCAO.md](docs/VALIDACAO_PRODUCAO.md): checklist e registro de validação ponta a ponta em produção (`DEP-06` — concluído em 2026-12-25; pendências operacionais SMTP/uptime/backup listadas no documento).
-   [docs/IDENTIDADE_VISUAL.md](docs/IDENTIDADE_VISUAL.md): identidade visual, tokens `@theme`, contraste e primitives de UI (`UX-01`).
-   [AGENTS.md](AGENTS.md) e `docs/agents/`: fluxo de engenharia, specs locais e documentação de domínio (`GLOSSARY.md` e `docs/adr/` sob demanda).
-   [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md): guias específicos de cada módulo.

## Estado atual

Base técnica inicializada (`INF-01` a `INF-13`), fundação multi-academia (`SAAS-01` em [GLOSSARY.md](GLOSSARY.md), [ADR-0001](docs/adr/0001-estrategia-isolamento-multi-academia.md) e `com.fitmanager.common.tenancy`), modelagem de identidade (`AUT-01`), ativação por convite (`AUT-02`), login/JWT HS256 (`AUT-03` em [ADR-0002](docs/adr/0002-autenticacao-jwt-hs256-e-carga-ativa.md) com `POST /api/v1/auth/login` e `GET /api/v1/auth/me` protegidos via Bearer), política/criptografia BCrypt configurável (`AUT-04` via `PasswordPolicy` e `AUTH_BCRYPT_STRENGTH`), autorização por papel e escopo (`AUT-05` com `@EnableMethodSecurity`, `SecurityAuthorizationService`, `@RequirePlatformAdmin`, `/api/v1/admin/**`, cabeçalho opcional `X-Academy-Id` e `anyRequest().authenticated()` *fail-closed*), cadastro administrativo de academias (`ACA-01` em `/api/v1/admin/academies`), criação de vínculo entre profissional e academia (`ACA-02` em `POST /api/v1/admin/academies/{academyId}/professionals` e `POST /api/v1/professionals`), gestão básica de profissionais (`ACA-03` com listagem, consulta, atualização e reemissão de convites), desativação/reativação de profissional preservando histórico (`ACA-04` em `PATCH .../deactivate` e `.../reactivate`), visão administrativa consolidada da academia (`ACA-05` em `GET /api/v1/academy/overview` e `GET /api/v1/admin/academies/{academyId}/overview`), registro append-only de ações administrativas sem PII (`ACA-06` com tabela `administrative_audit_events` na mesma transação e consulta paginada em `GET /api/v1/admin/academies/{academyId}/audit-events`), cadastro básico de alunos (`ALU-01` com `students` na migration `V6`, `POST /api/v1/students` por profissional no escopo da academia e integração automática com convite de ativação, `ACA-05` e `ACA-06`), edição cadastral privada de alunos (`ALU-02` em `PUT /api/v1/students/{studentId}`), consulta unitária de alunos (`ALU-03` em `GET /api/v1/students/{studentId}`), pesquisa/filtragem paginada de alunos (`ALU-04` em `GET /api/v1/students` com `q`, `active`, `userStatus`, `page` e `size`), ativação/desativação de aluno preservando histórico (`ALU-05` com `PATCH /api/v1/students/{studentId}/deactivate` e `/reactivate` + `V7`), registro de objetivo de treino do aluno (`ALU-06` em `PATCH /api/v1/students/{studentId}/training-goal` + `V8`), registro de nível de experiência, disponibilidade e observações relevantes do aluno (`ALU-07` em `PATCH /api/v1/students/{studentId}/training-context` + `V9`), perfil consolidado do aluno (`ALU-08` em `GET /api/v1/students/{studentId}/profile`), autoatendimento do aluno (`ALU-09` em `GET /api/v1/students/me` sob `@RequireAcademyStudent`) e modelagem, biblioteca padrão inicial, cadastro completo, URL de vídeo demonstrativo, catálogo pesquisável, exercícios personalizados e desativação/reativação preservando histórico (`EXE-01` a `EXE-07` em `com.fitmanager.exercise`, migrations `V10`–`V11` com seed idempotente de 28 **Exercícios Padrão**, curadoria e ciclo de vida administrativos em `/api/v1/admin/exercises` e `/api/v1/admin/exercises/{exerciseId}/{video|deactivate|reactivate}` sob `@RequirePlatformAdmin` com allowlist/canonicalização YouTube e Vimeo, higienização de caracteres de controle e unicidade concorrente `409`, consulta/pesquisa paginada multi-academia em `GET /api/v1/exercises` e `GET /api/v1/exercises/{exerciseId}` sob `@RequireAcademyMember` com `q`, `muscleGroup`, `equipment`, `origin`, preservação histórica de inativos na leitura por ID e `404` anti-enumeração, além de cadastro, edição e desativação/reativação lógica de personalizados em `POST /api/v1/exercises`, `PUT /api/v1/exercises/{exerciseId}` e `PATCH /api/v1/exercises/{exerciseId}/{deactivate|reactivate}` sob `@RequireAcademyProfessional` com unicidade por academia `409`, bloqueio `403` para globais e `404` anti-enumeração) e modelagem multi-academia do domínio de fichas de treino (`TRE-01` em `com.fitmanager.workout` e migration `V12` com `WorkoutPlan`, `WorkoutDay`, `PrescribedExercise`, índice único parcial para ficha `RELEASED` por aluno, FKs compostas com `academy_id`, ordenação `DEFERRABLE` e carga em `BigDecimal`), além da criação em rascunho (`DRAFT`), edição de metadados (`DRAFT`/`RELEASED` via `PUT /api/v1/workout-plans/{workoutPlanId}`), organização de divisões de treino (`GET`/`POST`/`PUT`/`PATCH /reorder`/`DELETE` em `/api/v1/workout-plans/{workoutPlanId}/days`), vinculação, listagem em lote, consulta unitária, edição de ordem (`position`) e parâmetros de prescrição (`sets`, `reps`, `suggestedLoadKg`, `restSeconds`, `notes`), reordenação em lote, movimentação entre divisões da mesma ficha e remoção com recompactação em exercícios prescritos por sessão (`GET`/`POST`/`GET /{prescribedExerciseId}`/`PUT /{prescribedExerciseId}`/`PATCH /reorder`/`PATCH /{prescribedExerciseId}/move`/`DELETE /{prescribedExerciseId}` em `/api/v1/workout-plans/{workoutPlanId}/days/{workoutDayId}/exercises`), consulta de fichas vinculadas a alunos com filtro opcional por estado (`?status=DRAFT|RELEASED|ARCHIVED`, ordenando `ARCHIVED` por `archivedAt DESC`), liberação explícita de rascunho com substituição atômica da ficha vigente (`PATCH /api/v1/workout-plans/{workoutPlanId}/release`), arquivamento manual idempotente preservando histórico sem exclusão física (`PATCH /api/v1/workout-plans/{workoutPlanId}/archive`), duplicação profunda de fichas com linhagem `sourcePlanId` para o mesmo aluno ou outro aluno elegível da academia (`POST /api/v1/workout-plans/{workoutPlanId}/duplicate`) e validação/consulta da ficha atual liberada e vigente em UTC para profissional e aluno (`GET /api/v1/students/{studentId}/workout-plans/current` e `GET /api/v1/students/me/workout-plan` com `204 No Content` quando inexistente ou fora da vigência, `TRE-02` a `TRE-11` via `WorkoutPlanController`, `WorkoutDayController`, `PrescribedExerciseController`, serviços respectivos e `WorkoutAccessSupport`), e modelagem multi-academia do registro de execução de treino (`EVO-01` em `com.fitmanager.execution` e migration `V13` com `WorkoutSession`, `ExecutedExercise`, `ExecutedSet`, no máximo uma sessão `IN_PROGRESS` por aluno via índice único parcial, imutabilidade de sessões `COMPLETED`/`CANCELLED`, snapshot imutável da prescrição preservado com `ON DELETE SET NULL (prescribed_exercise_id)` e FKs compostas com `academy_id`) e ciclo de vida de sessões de treino exclusivo do aluno (`EVO-02` em `/api/v1/workout-sessions` com `POST` iniciando a partir de ficha liberada vigente com snapshot dos exercícios em `PENDING` ou avulso, `GET /active` `200`/`204`, `GET /{sessionId}`, `PATCH /{sessionId}/complete` e `PATCH /{sessionId}/cancel` com observações opcionais, `409` concorrente e imutabilidade `422` pós-encerramento), e registro de exercícios avulsos, status/observações e séries executadas na sessão (`EVO-03` em `/api/v1/workout-sessions/{sessionId}/exercises` e `.../sets`, com bloqueio de remoção de exercícios prescritos mesmo após `ON DELETE SET NULL`, recompactação `1..N` `DEFERRABLE`, lock na sessão raiz e `sets` carregadas em lote sem N+1), e diferenciação estrutural entre prescrição e execução real (`EVO-04` com `origin` `PRESCRIBED`/`EXTRA`, `prescribed` imutável, `performed` determinístico em `BigDecimal` sobre séries concluídas, `summary` consolidado da sessão e teste dedicado de bloqueio `403` do aluno sobre a prescrição), e exibição de histórico paginado e filtrável de sessões ao aluno e ao profissional autorizado (`EVO-05` em `GET /api/v1/workout-sessions`, `GET /api/v1/students/{studentId}/workout-sessions` e `GET /api/v1/students/{studentId}/workout-sessions/{sessionId}`, com filtros `status`, `workoutPlanId`, `from`/`to` UTC, paginação `page`/`size`, ordenação `startedAt DESC, id DESC`, cálculo em lote de `summary` sem N+1 e leitura histórica de alunos desativados pelo profissional), e indicadores determinísticos de frequência e evolução de cargas (`EVO-06` em `GET /api/v1/workout-sessions/frequency`, `GET /api/v1/workout-sessions/exercises/{exerciseId}/progression` e rotas espelhadas em `/api/v1/students/{studentId}/workout-sessions/...`, exclusivamente sobre sessões `COMPLETED` e séries `completed = true`, janela UTC padrão de 30 dias até 366, breakdown semanal ISO contínuo, streak, melhor série e delta de carga), e identificação paginada de alunos ativos sem registros recentes (`EVO-07` em `GET /api/v1/workout-sessions/inactive-students`, exclusivo para profissionais, janela `days` padrão `14` faixa `1..365`, excluindo recém-cadastrados/desativados/`PENDING_ACTIVATION` e ordenando `neverTrained` primeiro), e alertas informativos somente leitura de fichas liberadas candidatas à revisão (`EVO-08` em `GET /api/v1/workout-plans/review-alerts`, exclusivo para profissionais, 5 motivos objetivos `EXPIRED`/`EXPIRING_SOON`/`NO_RECENT_ACTIVITY`/`STALE_AGE`/`HIGH_USAGE`, ordenação por urgência e zero alteração automática), e resumo operacional de alunos ativos do painel do profissional (`DSH-01` em `GET /api/v1/dashboard/summary`, exclusivo para profissionais, reutilizando `UserAcademyMembershipRepository.aggregateByAcademyId` para separar `activeStudentsCount`, `totalActiveMemberships`, `pendingActivationCount` e `inactiveStudentsCount`), e visão organizada paginada de alunos e fichas (`DSH-02` em `GET /api/v1/dashboard/students-overview`, combinando ficha `RELEASED` atual com `inValidityWindow` UTC e contagens `DRAFT`/`ARCHIVED` em lote sem N+1, filtros `q`/`active`/`planState` e ordenação alfabética), e fichas pendentes de revisão no painel reutilizando `EVO-08` (`DSH-03` com `plansNeedingReviewCount` em `GET /api/v1/dashboard/summary` e prévia priorizada em `GET /api/v1/dashboard/pending-reviews`), e feed de atividade recente dos alunos no painel (`DSH-04` em `GET /api/v1/dashboard/recent-activity`, somente leitura para profissionais, com filtros `status`/`days`/`limit`, ordenação `startedAt DESC, id DESC`, preservação de histórico de alunos desativados e carregamento em lote de resumos via `WorkoutSessionSummaryBatchLoader` compartilhado com `EVO-05`), e catálogo determinístico de atalhos rápidos para tarefas frequentes com badges reais (`DSH-05` em `GET /api/v1/dashboard/quick-actions`, somente leitura para profissionais, 6 ações operacionais reutilizando `DSH-01`, `DSH-02` e contagem leve de sessões recentes), além da autenticação e proteção de rotas no frontend (`AUT-06` com `react-router-dom`, `sessionStorage` revalidado *fail-closed* em `GET /api/v1/auth/me`, `/login`, `/admin`, `/profissional`, `/aluno`, `/acesso-negado`, anti-open-redirect, seleção de academia para `X-Academy-Id` e isolamento do `Administrador da Plataforma` alinhado ao `ADR-0001`), da auditoria e suíte transversal de isolamento do aluno (`AUT-07` em `StudentDataIsolationIntegrationTest` validando ponta a ponta todos os 20 controllers), e da configuração CORS *fail-closed* no backend (`SEG-05` via `CorsProperties` / `CORS_ALLOWED_ORIGINS`, liberando `http://localhost:5173` apenas em `dev`), além da suíte transversal de isolamento multi-academia do profissional (`AUT-08` em `ProfessionalAcademyIsolationIntegrationTest` cobrindo profissional único, multi-academia com `X-Academy-Id` e revogação imediata sem reemitir JWT), e da administração global de contas de usuário (`AUT-09` em `/api/v1/admin/users`, desativação/reativação idempotente com efeito imediato em login e JWTs sem apagar vínculos nem histórico), além da troca autenticada e recuperação de senha com tokens SHA-256 (`AUT-10` com `V14` em `/api/v1/auth/change-password`, `/password-reset/request` anti-enumeração `202` e `/password-reset/confirm`), e da estratégia híbrida de logout e revogação de tokens JWT em PostgreSQL (`AUT-11` com `V15`, `jti` em `revoked_access_tokens` via `POST /api/v1/auth/logout` *best-effort* no frontend, `users.token_version`/claim `"tv"` em `POST /api/v1/auth/logout-all`, `change-password` e `password-reset/confirm`, e `JwtAuthenticatedUserToken` preservando o `Jwt` após `eraseCredentials()`, concluindo **AUT 11/11**), e do painel inicial responsivo da Área do Aluno no frontend (`ALP-01` em `/aluno` via `StudentHomePage` e `src/student/*` consumindo os 5 endpoints de aluno já prontos com isolamento de erro por seção, troca multi-academia e estados de loading/vazio), além da página dedicada de ficha atual e divisões disponíveis (`ALP-02` com `GET /api/v1/students/me/workout-plan/days` e `/aluno/ficha` via `StudentWorkoutPlanPage`) e da exibição ordenada de exercícios prescritos por divisão (`ALP-03` com `GET /api/v1/students/me/workout-plan/days/{workoutDayId}/exercises` em `StudentWorkoutDayExercisesController` e `/aluno/ficha/treinos/:workoutDayId` via `StudentWorkoutDayPage`) com player expansível de vídeo demonstrativo seguro YouTube/Vimeo (`ALP-04` via `ExerciseVideoEmbed` e `src/student/videoUrl.ts`), e início/retomada de sessão de treino (`ALP-05` via `useStartWorkoutSession`, `StartSessionAlert` e `/aluno/sessoes/:sessionId` com `StudentSessionPage`) com registro/edição/conclusão/remoção de séries executadas (`ALP-06` via `ExerciseSetsEditor`) e conclusão/pulo/reabertura de exercícios + finalização/cancelamento da sessão com confirmação inline (`ALP-07`), além do histórico próprio paginado e filtrável do aluno (`ALP-08` em `/aluno/historico` via `StudentHistoryPage`) e do calendário mensal/frequência semanal (`ALP-09` em `/aluno/frequencia` via `StudentFrequencyPage`), e da experiência responsiva mobile completa na Área do Aluno (`ALP-10` com `StudentBottomNav` fixa `< 640px`, `viewport-fit=cover`, `safe-area-inset-bottom`, alvos de toque ≥ `44px`, inputs `text-base sm:text-sm` anti-zoom iOS e proteção `min-w-0`/`break-words`, concluindo **ALP 10/10**), além do módulo completo de avaliações físicas (`AVA-01` a `AVA-05` em `com.fitmanager.assessment` e `V16` com biometria/medidas/observações opcionais, histórico paginado profissional e do aluno sem `observations`, comparação determinística `BigDecimal` com série temporal até 100 pontos e página `/aluno/avaliacoes` com gráficos SVG leves, concluindo **AVA 5/5**), e do módulo completo de notificações e lembretes configuráveis (`NOT-01` a `NOT-04` em `com.fitmanager.notification`, `V17`–`V19` com geração transacional em liberação/atualização de ficha `RELEASED`, endpoints `/api/v1/notifications` e `/api/v1/reminders`, páginas `/aluno/notificacoes` e `/aluno/lembretes`, outbox persistida de e-mail via `spring-boot-starter-mail` com `MAIL_ENABLED=false` e agendador de lembretes com `REMINDERS_ENABLED=false` por padrão, concluindo **NOT 4/4**), além do hardening transversal de escopo multi-academia (`SAAS-02` com `V20`, FK composta em `notification_email_outbox` e guardas automatizadas `AcademyScopingArchitectureTest` e `AcademyScopingIntegrationTest`) e da suíte ponta a ponta de isolamento entre academias (`SAAS-03` com `CrossAcademyDataIsolationIntegrationTest` cobrindo `AVA`, `NOT` e `REM` em complemento a `AUT-07`/`AUT-08`), além da validação server-side transversal de permissões (`SEG-01` com `BackendPermissionEnforcementIntegrationTest` e ajuste `management.health.mail.enabled: ${MAIL_ENABLED:false}` em `application.yml` para `/actuator/health` `200 UP`) e de propriedade horizontal/pai-filho intra-academia (`SEG-02` com `ResourceOwnershipIntegrationTest`), além da validação de entradas e limites de tamanho de requisições (`SEG-03` com `@Size` nos DTOs de autenticação e reordenação, limites HTTP/multipart em `application.yml`, filtro `RequestSizeLimitFilter` retornando `413 ProblemDetail` para `Content-Length` e *chunked*, e suíte `InputValidationLimitsTest`), e da higiene e proteção contra exposição de segredos (`SEG-04` com auditoria limpa do repositório e histórico Git, `.gitignore`/`.dockerignore` endurecidos, `NoSecretsInRepositoryTest` e job `secrets` no CI), além do hardening de privacidade em logs (`SEG-06` ampliando `SensitiveDataMasker`, `toString()` mascarado nos `record`s com PII/segredos e guarda ASM `LoggingPrivacyArchitectureTest`), e da política operacional de privacidade e tratamento de dados (`SEG-07` em [docs/PRIVACIDADE_E_DADOS.md](docs/PRIVACIDADE_E_DADOS.md), mapeando as 19 tabelas `V1`–`V20`, matriz de acesso e enquadramento LGPD pré-produção), e da política de retenção, correção, anonimização e runbook SQL manual compatível com `V1`–`V20` (`SEG-08` em [docs/RETENCAO_CORRECAO_EXCLUSAO.md](docs/RETENCAO_CORRECAO_EXCLUSAO.md)), e do plano de backups e restauração PostgreSQL 16 + Flyway (`SEG-09` em [docs/BACKUPS_E_RESTAURACAO.md](docs/BACKUPS_E_RESTAURACAO.md)), além da auditoria transacional sem PII de alterações relevantes em fichas e permissões (`SEG-10` com `V21`, `WORKOUT_PLAN_*`, `USER_*` e `GET /api/v1/admin/audit-events`, concluindo **SEG 10/10**), e da identidade visual **Slate + Emerald** no frontend (`UX-01` com tokens `@theme`, `favicon.svg`, `BrandLogo`, `Button`/`Badge` em `src/components/ui/` e [docs/IDENTIDADE_VISUAL.md](docs/IDENTIDADE_VISUAL.md)), e dos layouts separados por perfil via `<Outlet />` (`UX-02` com `AdminLayout`, `ProfessionalLayout`, `StudentLayout`, `AdminWorkspacePage` e `ProfessionalWorkspacePage`, removendo `RoleWorkspacePage.tsx`), e da navegação unificada da Área do Aluno (`UX-03` com `src/student/navigation.ts`, `StudentDesktopNav`, `StudentBottomNav` refatorada e componente `Breadcrumbs`), e dos primitives acessíveis de formulários e validação RFC 9457 (`UX-04` com `FormField`/`inputClasses`, `FormAlert`, `formValidation.ts` e `LoginPage` mapeando `ProblemDetail.errors[]`), e dos estados reutilizáveis de carregamento, erro e vazio (`UX-05` com `LoadingState`, `ErrorState` e `EmptyState` em `src/components/ui/`, aplicados em `SessionLoadingScreen`, `StudentHomePage` e `StudentWorkoutPlanPage`), e da consolidação responsiva (`UX-06` com `StudentBottomNav` persistente em `StudentLayout`, `overflow-x-clip` nos 3 layouts, ajustes móveis em `ProfessionalLayout`/`LoginPage`/`AccessDeniedPage`/`StudentFrequencyPage`/`AssessmentTrendChart` e suíte `responsiveness.test.tsx`), e da acessibilidade e navegação por teclado (`UX-07` com `SkipLink`, `<main id="main-content" tabIndex={-1}>` nos layouts e páginas, `:focus-visible` sólido/`prefers-reduced-motion` globais em `index.css`, `RouteTitleUpdater` com anúncio `aria-live="polite"`, e `Escape` + `(abre em nova aba)` em `ExerciseVideoEmbed`, concluindo **UX 7/7**), e da cobertura unitária integral de regras de negócio dos `@Service` (`QUA-01` fechando **38/38** `@Service` com `AccessActivationServiceTest`, `NotificationEmailDispatcherTest` e `ReminderDispatcherTest` + `393/393` testes `-Dgroups=unit`), e da validação consolidada de autenticação e autorização (`QUA-02` com `AcademyScopeArgumentResolverTest` `3/3`, `24` classes backend unitárias + Testcontainers PostgreSQL `70/70` e `src/auth/*.test.*` no frontend `13/13`), e da revalidação completa de isolamento entre academias (`QUA-03`, `7` classes unitárias/arquiteturais e Testcontainers PostgreSQL `23/23`), e da revalidação de acesso do aluno aos próprios dados (`QUA-04`, `6` suítes Testcontainers PostgreSQL `7/7`), e da revalidação integral de criação e liberação de fichas (`QUA-05`, `22` classes `com.fitmanager.workout.*Test` `71/71`), e da revalidação integral do registro de execução (`QUA-06`, `34` classes `com.fitmanager.execution.*Test` `70/70`), e da validação completa de integração PostgreSQL 16 + Flyway `V1`–`V21` (`QUA-07`, `56` classes / `117/117` testes `-Dgroups=!unit`, corrigindo em `TestcontainersConfiguration.java` o ciclo de vida com `@DirtiesContext` via `DynamicPropertyRegistrar` e `max_connections=300`), e da validação completa com cobertura V8 do frontend (`QUA-08`, `30/30` arquivos / `171/171` testes, `86,64%` statements / `91,28%` functions e build `496ms`), e dos testes end-to-end com Playwright no Chromium real (`QUA-09` em `frontend/e2e/app.e2e.spec.ts` via `npm run test:e2e`, `2/2` passando contra o build de produção com API simulada via `page.route`, concluindo **QUA 9/9**), e da definição do ambiente de produção (`DEP-01` em [docs/AMBIENTE_DE_PRODUCAO.md](docs/AMBIENTE_DE_PRODUCAO.md): Render Free + Vercel Free + **Aiven PostgreSQL Free** e SMTP transacional ativo no go-live), e dos manifestos/runbook de publicação (`DEP-02` com [render.yaml](render.yaml), [frontend/vercel.json](frontend/vercel.json) e [docs/DEPLOY.md](docs/DEPLOY.md); publicação live depende do vínculo/segredos nas contas do usuário), e da especificação operacional do PostgreSQL de produção (`DEP-03` em [docs/POSTGRESQL_PRODUCAO.md](docs/POSTGRESQL_PRODUCAO.md) para **Aiven Free** + metas **RPO ≤ 24h / RTO 1h–4h / 7 diários + 4 semanais** em [docs/BACKUPS_E_RESTAURACAO.md](docs/BACKUPS_E_RESTAURACAO.md), corrigindo o drift `V1`–`V20` → `V1`–`V21`), e do guia de domínio, DNS e HTTPS (`DEP-04` em [docs/DOMINIO_E_HTTPS.md](docs/DOMINIO_E_HTTPS.md)), e do plano de monitoramento e logs a custo zero (`DEP-05` em [docs/MONITORAMENTO_E_LOGS.md](docs/MONITORAMENTO_E_LOGS.md)). Último item do épico: `DEP-06`.
