# FitManager Frontend

Aplicação web do FitManager (React 19.3.1 + TypeScript 6.0.3 + Vite 8.4.0 + Tailwind CSS 4.3.5).

## Versões adotadas

- Node: `v24.14.1` / npm: `11.11.0`
- React / ReactDOM: `19.3.1`
- TypeScript: `6.0.3` (`strict: true`)
- Vite: `8.4.0` (`@vitejs/plugin-react` `6.3.0`)
- Tailwind CSS: `4.3.5` (`@tailwindcss/vite` `4.3.5`)
- Testes e cobertura: Vitest `5.1.2` (`@vitest/coverage-v8` `5.1.2`) + React Testing Library `16.3.3` + `@testing-library/user-event` `14.6.14` + `jest-dom` `8.0.0` + `jsdom` `31.0.1`

## Configuração de ambiente

- Variáveis públicas expostas ao cliente Vite devem usar prefixo `VITE_`; o template está em [.env.example](./.env.example) (`VITE_API_BASE_URL`, validada em `src/config/env.ts` com fallback local `http://localhost:8080`).
- Containerização local (`INF-09`): [Dockerfile](./Dockerfile) multi-estágio (`node:24-alpine` + `nginx:1.31.6-alpine` sem `root` com [nginx.conf](./nginx.conf) para fallback SPA) integrado ao perfil opcional `fullstack` do [../docker-compose.yml](../docker-compose.yml) (porta padrão `5173`, recebendo `VITE_API_BASE_URL` no build).

## Execução local

Dentro de `frontend/`, com Node.js `v24+` e `npm` instalados (consulte [../README.md](../README.md) para o roteiro conjunto com PostgreSQL e backend):

1. Instalar dependências:

   ```bash
   npm install
   ```

2. *(Opcional)* Copiar o arquivo de variáveis públicas para ajustar `VITE_API_BASE_URL`:
   - Linux / macOS / Git Bash: `cp .env.example .env`
   - Windows PowerShell: `Copy-Item .env.example .env`

3. Subir o servidor de desenvolvimento Vite (padrão `http://localhost:5173`):

   ```bash
   npm run dev
   ```

## Qualidade, testes e build

Dentro de `frontend/`:

- **Checagem de tipos TypeScript:** `npm run typecheck`
- **Testes automatizados (Vitest + Testing Library):** `npm test` (modo observação: `npm run test:watch`)
- **Cobertura de testes (`coverage/`):** `npm run test:coverage` (usa `src/test/setup.ts` com `cleanup()` e stub `matchMedia`, além do helper `renderWithUser` em `src/test/render.tsx`)
- **Testes end-to-end (Playwright / Chromium):** `npm run test:e2e` (executa `pretest:e2e` com `npm run build` e roda `e2e/app.e2e.spec.ts` contra `vite preview` em `http://127.0.0.1:4173` com API simulada via `page.route`; instale o navegador uma vez com `npx playwright install chromium`)
- **Build de produção (`dist/`):** `npm run build`
- **Pré-visualização do build de produção local:** `npm run preview`

## Estado atual

Projeto base inicializado (`INF-03`, `INF-05`, `INF-09`, `INF-10`, `INF-12`, `INF-13`) com Tailwind CSS v4, leitura tipada de `VITE_API_BASE_URL`, `Dockerfile` + `nginx.conf` para perfil `fullstack` no Docker Compose, instruções de execução local, validação no CI (`.github/workflows/ci.yml`), infraestrutura de testes com Vitest, `user-event` e cobertura V8, autenticação/proteção de rotas no cliente (`AUT-06` com `react-router-dom`, `src/auth/*`, `ProtectedRoute`, `SessionLoadingScreen`, `LoginPage`, `AccessDeniedPage` e `RoleWorkspacePage` para `/login`, `/admin`, `/profissional`, `/aluno` e `/acesso-negado`, sessão em `sessionStorage` revalidada *fail-closed* em `GET /api/v1/auth/me`, anti-open-redirect e suporte a `X-Academy-Id` multi-academia; `AUT-11` com `logout()` acionando `POST /api/v1/auth/logout` *best-effort* com `keepalive: true` sem chamar `/logout` em falhas `401` no boot), e o painel inicial responsivo da Área do Aluno (`ALP-01` em `/aluno` via `StudentHomePage` e `src/student/{types,api,format}.ts`, consumindo `/students/me`, ficha atual, sessão ativa, frequência 30d e últimas sessões com isolamento de erros por seção, troca multi-academia via `X-Academy-Id` e `clearSession()` em `401`) além da visualização da ficha atual e divisões disponíveis (`ALP-02` em `/aluno/ficha` via `StudentWorkoutPlanPage` consumindo `/students/me/workout-plan` e `/students/me/workout-plan/days`) e da listagem ordenada de exercícios prescritos por divisão (`ALP-03` em `/aluno/ficha/treinos/:workoutDayId` via `StudentWorkoutDayPage` exibindo séries, repetições, carga sugerida, descanso, observações e selo de exercício inativo) com vídeo demonstrativo expansível e seguro (`ALP-04` via `ExerciseVideoEmbed` e `src/student/videoUrl.ts`, allowlist YouTube/Vimeo HTTPS com carregamento sob demanda e `sandbox`), e início/retomada de sessão de treino (`ALP-05` via `useStartWorkoutSession`, `StartSessionAlert` e `/aluno/sessoes/:sessionId` com `StudentSessionPage`, `POST /api/v1/workout-sessions` para divisão ou avulso, tratamento de `409 Conflict` e abort em troca de academia) com registro, edição, conclusão e remoção de séries executadas (`ALP-06` via `ExerciseSetsEditor`, vírgula `pt-BR`, validação espelhada em `SaveExecutedSetRequest` e re-fetch dos totais do servidor) e conclusão/pulo/reabertura de exercício + finalização/cancelamento da sessão com confirmação inline (`ALP-07` via `updateExecutedExercise`, `completeWorkoutSession` e `cancelWorkoutSession`), e histórico próprio paginado e filtrável (`ALP-08` em `/aluno/historico` via `StudentHistoryPage` e `fetchWorkoutSessionHistory` com filtros de estado/período UTC e links para `/aluno/sessoes/:sessionId`), além de calendário mensal e detalhamento semanal de frequência (`ALP-09` em `/aluno/frequencia` via `StudentFrequencyPage` com janelas `30`/`60`/`90` dias UTC, dias clicáveis e resumo semanal), e experiência responsiva mobile completa na Área do Aluno (`ALP-10` com `StudentBottomNav` fixa em `< 640px`, `viewport-fit=cover`, `safe-area-inset-bottom`, alvos de toque ≥ `44px`, inputs `text-base sm:text-sm` anti-zoom iOS e proteção `min-w-0`/`break-words`, fechando **ALP 10/10**), e visualização/comparativo de avaliações físicas com gráficos SVG leves (`AVA-05` em `/aluno/avaliacoes` via `StudentAssessmentsPage` e `AssessmentTrendChart`, sem libs externas), e caixa de entrada de notificações internas (`NOT-02` em `/aluno/notificacoes` via `StudentNotificationsPage`, com filtros **Todas / Não lidas**, leitura individual e em lote, paginação e badge de não lidas em `StudentHomePage`), e gestão de lembretes semanais configuráveis (`NOT-04` em `/aluno/lembretes` via `StudentRemindersPage` com criação/edição/pausa/exclusão e opção de envio por e-mail, fechando **NOT 4/4**).

Testes funcionais (`QUA-08`), CORS no backend (`SEG-05`), telas de negócio (`ALP-*`, `UX-*`) e formulários avançados (React Hook Form + Zod) entrarão nos próximos tickets.

## Referências

- Arquitetura e convenções: [../docs/REGRAS_DE_DESENVOLVIMENTO.md](../docs/REGRAS_DE_DESENVOLVIMENTO.md)
- Regras de negócio: [../docs/REGRAS_DE_NEGOCIO.md](../docs/REGRAS_DE_NEGOCIO.md)
