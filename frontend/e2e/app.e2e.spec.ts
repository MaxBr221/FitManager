import { expect, test, type Page, type Route } from '@playwright/test';
import type { PrescribedExerciseResponse } from '../src/student/types.ts';

const ACCESS_TOKEN = 'e2e-student-jwt';

const studentUser = {
  id: 'u-stu-1',
  name: 'Ana Silva',
  email: 'ana@academia.com',
  platformAdmin: false,
  memberships: [
    { academyId: 'a-1', academyName: 'Academia Alpha', role: 'STUDENT' as const },
  ],
};

const studentProfile = {
  studentId: 'stu-1',
  membershipId: 'mem-1',
  userId: 'u-stu-1',
  academy: { academyId: 'a-1', name: 'Academia Alpha', active: true },
  registration: {
    name: 'Ana Silva',
    email: 'ana@academia.com',
    phone: null,
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  },
  membership: {
    active: true,
    userStatus: 'ACTIVE',
    linkedAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    deactivatedAt: null,
  },
  trainingGoal: 'Hipertrofia',
  experienceLevel: 'INTERMEDIATE',
  availability: 'Seg, Qua e Sex',
  generatedAt: '2026-12-25T12:00:00Z',
};

const samplePlan = {
  id: 'plan-1',
  studentId: 'stu-1',
  createdByUserId: 'pro-1',
  sourcePlanId: null,
  title: 'Hipertrofia A/B',
  goal: 'Ganho de massa',
  notes: 'Controlar cadência',
  status: 'RELEASED',
  startsOn: '2026-12-01',
  endsOn: '2027-01-31',
  releasedAt: '2026-12-01T12:00:00Z',
  archivedAt: null,
  createdAt: '2026-12-01T11:00:00Z',
  updatedAt: '2026-12-01T12:00:00Z',
};

const sampleDays = [
  {
    id: 'day-1',
    workoutPlanId: 'plan-1',
    divisionCode: 'A',
    title: 'Superiores',
    position: 1,
    notes: 'Peito e costas',
    exercisesCount: 1,
  },
];

const sampleDayExercises: PrescribedExerciseResponse[] = [
  {
    id: 'pe-1',
    workoutDayId: 'day-1',
    exerciseId: 'ex-1',
    position: 1,
    sets: 3,
    reps: '10',
    suggestedLoadKg: 40,
    restSeconds: 90,
    notes: 'Escápulas retraídas',
    createdAt: '2026-12-01T11:00:00Z',
    updatedAt: '2026-12-01T11:00:00Z',
    exercise: {
      id: 'ex-1',
      name: 'Supino reto',
      muscleGroup: 'CHEST',
      equipment: 'BARBELL',
      videoUrl: null,
      origin: 'GLOBAL',
      active: true,
    },
  },
];

function json(route: Route, body: unknown, status = 200) {
  return route.fulfill({
    status,
    contentType: 'application/json',
    body: JSON.stringify(body),
  });
}

function problem(
  route: Route,
  status: number,
  detail: string,
  errors?: Array<{ field: string; message: string }>,
) {
  return route.fulfill({
    status,
    contentType: 'application/problem+json',
    body: JSON.stringify({ status, title: 'Erro', detail, ...(errors ? { errors } : {}) }),
  });
}

interface MockApiState {
  logoutCalls: number;
  unmockedRequests: string[];
  pageErrors: string[];
  session: {
    id: string;
    studentId: string;
    workoutPlanId: string | null;
    workoutDayId: string | null;
    status: 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';
    startedAt: string;
    completedAt: string | null;
    cancelledAt: string | null;
    notes: string | null;
    createdAt: string;
    updatedAt: string;
    summary: {
      prescribedExercisesCount: number;
      completedPrescribedExercisesCount: number;
      skippedPrescribedExercisesCount: number;
      extraExercisesCount: number;
      completedSetsCount: number;
      totalVolumeKg: number | null;
    };
    exercises: Array<{
      id: string;
      exerciseId: string;
      position: number;
      origin: 'PRESCRIBED' | 'EXTRA';
      prescribed: {
        prescribedExerciseId: string | null;
        sets: number;
        reps: string;
        loadKg: number | null;
        restSeconds: number | null;
      } | null;
      performed: {
        status: 'PENDING' | 'COMPLETED' | 'SKIPPED';
        notes: string | null;
        totalSets: number;
        completedSets: number;
        totalCompletedReps: number;
        maxCompletedLoadKg: number | null;
        totalVolumeKg: number | null;
      };
      createdAt: string;
      updatedAt: string;
      sets: Array<{
        id: string;
        setNumber: number;
        performedReps: number | null;
        performedLoadKg: number | null;
        completed: boolean;
        notes: string | null;
        createdAt: string;
        updatedAt: string;
      }>;
    }>;
  } | null;
}

function createInitialSession(workoutDayId: string | null) {
  return {
    id: 'ses-1',
    studentId: 'stu-1',
    workoutPlanId: workoutDayId ? 'plan-1' : null,
    workoutDayId,
    status: 'IN_PROGRESS' as const,
    startedAt: '2026-12-25T15:00:00Z',
    completedAt: null,
    cancelledAt: null,
    notes: null,
    createdAt: '2026-12-25T15:00:00Z',
    updatedAt: '2026-12-25T15:00:00Z',
    summary: {
      prescribedExercisesCount: 1,
      completedPrescribedExercisesCount: 0,
      skippedPrescribedExercisesCount: 0,
      extraExercisesCount: 0,
      completedSetsCount: 0,
      totalVolumeKg: null,
    },
    exercises: [
      {
        id: 'ee-1',
        exerciseId: 'ex-1',
        position: 1,
        origin: 'PRESCRIBED' as const,
        prescribed: {
          prescribedExerciseId: 'pe-1',
          sets: 3,
          reps: '10',
          loadKg: 40,
          restSeconds: 90,
        },
        performed: {
          status: 'PENDING' as const,
          notes: null,
          totalSets: 0,
          completedSets: 0,
          totalCompletedReps: 0,
          maxCompletedLoadKg: null,
          totalVolumeKg: null,
        },
        createdAt: '2026-12-25T15:00:00Z',
        updatedAt: '2026-12-25T15:00:00Z',
        sets: [],
      },
    ],
  };
}

async function setupMockApi(page: Page): Promise<MockApiState> {
  const state: MockApiState = {
    logoutCalls: 0,
    unmockedRequests: [],
    pageErrors: [],
    session: null,
  };

  page.on('pageerror', (error) => {
    state.pageErrors.push(error.message);
  });

  await page.route('**/api/v1/**', async (route) => {
    const req = route.request();
    const method = req.method();
    const url = new URL(req.url());
    const path = url.pathname;
    const authHeader = req.headers()['authorization'];

    if (method === 'POST' && path === '/api/v1/auth/login') {
      const body = req.postDataJSON() as { email?: string; password?: string };
      if (body.email === 'invalido@academia.com') {
        return problem(route, 400, 'Erro de validação.', [
          {
            field: 'email',
            message: 'Endereço de e-mail recusado pelo servidor.',
          },
        ]);
      }
      if (body.email === 'ana@academia.com' && body.password === 'SenhaForte!123') {
        return json(route, {
          accessToken: ACCESS_TOKEN,
          tokenType: 'Bearer',
          expiresIn: 3600,
          user: studentUser,
        });
      }
      return problem(route, 401, 'E-mail ou senha inválidos.');
    }

    if (method === 'GET' && path === '/api/v1/auth/me') {
      if (authHeader !== `Bearer ${ACCESS_TOKEN}`) {
        return problem(route, 401, 'Token de autenticação ausente ou inválido.');
      }
      return json(route, studentUser);
    }

    if (method === 'POST' && path === '/api/v1/auth/logout') {
      state.logoutCalls += 1;
      return route.fulfill({ status: 204 });
    }

    if (method === 'GET' && path === '/api/v1/students/me') {
      return json(route, studentProfile);
    }

    if (method === 'GET' && path === '/api/v1/students/me/workout-plan') {
      return json(route, samplePlan);
    }

    if (method === 'GET' && path === '/api/v1/students/me/workout-plan/days') {
      return json(route, sampleDays);
    }

    if (
      method === 'GET' &&
      path === '/api/v1/students/me/workout-plan/days/day-1/exercises'
    ) {
      return json(route, sampleDayExercises);
    }

    if (method === 'GET' && path === '/api/v1/notifications/unread-count') {
      return json(route, { unreadCount: 1 });
    }

    if (method === 'GET' && path === '/api/v1/workout-sessions/active') {
      if (state.session && state.session.status === 'IN_PROGRESS') {
        return json(route, state.session);
      }
      return route.fulfill({ status: 204 });
    }

    if (method === 'POST' && path === '/api/v1/workout-sessions') {
      const body = (req.postDataJSON() as { workoutDayId?: string | null } | null) ?? {};
      state.session = createInitialSession(body.workoutDayId ?? null);
      return json(route, state.session, 201);
    }

    if (method === 'GET' && path === '/api/v1/workout-sessions/ses-1') {
      if (!state.session) {
        return problem(route, 404, 'Sessão não encontrada.');
      }
      return json(route, state.session);
    }

    if (
      method === 'POST' &&
      path === '/api/v1/workout-sessions/ses-1/exercises/ee-1/sets' &&
      state.session
    ) {
      const payload = req.postDataJSON() as {
        performedReps: number | null;
        performedLoadKg: number | null;
        completed: boolean;
        notes: string | null;
      };
      const ex = state.session.exercises[0];
      const newSet = {
        id: `set-${ex.sets.length + 1}`,
        setNumber: ex.sets.length + 1,
        performedReps: payload.performedReps,
        performedLoadKg: payload.performedLoadKg,
        completed: payload.completed,
        notes: payload.notes,
        createdAt: '2026-12-25T15:05:00Z',
        updatedAt: '2026-12-25T15:05:00Z',
      };
      ex.sets.push(newSet);
      const completedSets = ex.sets.filter((s) => s.completed);
      const volume = completedSets.reduce(
        (acc, s) => acc + (s.performedReps ?? 0) * (s.performedLoadKg ?? 0),
        0,
      );
      ex.performed.totalSets = ex.sets.length;
      ex.performed.completedSets = completedSets.length;
      ex.performed.totalCompletedReps = completedSets.reduce(
        (acc, s) => acc + (s.performedReps ?? 0),
        0,
      );
      ex.performed.maxCompletedLoadKg =
        completedSets.length > 0
          ? Math.max(...completedSets.map((s) => s.performedLoadKg ?? 0))
          : null;
      ex.performed.totalVolumeKg = completedSets.length > 0 ? volume : null;
      state.session.summary.completedSetsCount = completedSets.length;
      state.session.summary.totalVolumeKg =
        completedSets.length > 0 ? volume : null;
      return json(route, newSet, 201);
    }

    if (
      method === 'PATCH' &&
      path === '/api/v1/workout-sessions/ses-1/complete' &&
      state.session
    ) {
      const body = (req.postDataJSON() as { notes?: string | null } | null) ?? {};
      state.session.status = 'COMPLETED';
      state.session.notes = body.notes ?? state.session.notes;
      state.session.completedAt = '2026-12-25T15:40:00Z';
      return json(route, state.session);
    }

    if (method === 'GET' && path === '/api/v1/workout-sessions/frequency') {
      return json(route, {
        from: '2026-11-25T00:00:00Z',
        to: '2026-12-25T23:59:59Z',
        inclusiveDays: 30,
        totalCompletedSessions: 4,
        distinctTrainingDays: 4,
        averageSessionsPerWeek: 1.0,
        currentStreakDays: 2,
        weeklyBreakdown: [],
      });
    }

    if (method === 'GET' && path === '/api/v1/workout-sessions') {
      const size = Number(url.searchParams.get('size') ?? '10');
      const pageParam = Number(url.searchParams.get('page') ?? '0');
      return json(route, {
        items: [],
        page: Number.isFinite(pageParam) ? pageParam : 0,
        size: Number.isFinite(size) ? size : 10,
        totalElements: 0,
        totalPages: 0,
      });
    }

    state.unmockedRequests.push(`${method} ${path}`);
    return route.fulfill({ status: 404, body: '' });
  });

  return state;
}

async function loginAsStudent(page: Page) {
  await page.goto('/login');
  await page.getByLabel(/e-mail/i).fill('ana@academia.com');
  await page.getByLabel(/senha/i).fill('SenhaForte!123');
  await page.getByRole('button', { name: /^entrar$/i }).click();
  await expect(page).toHaveURL(/\/aluno$/);
  await expect(
    page.getByRole('heading', { name: /olá, ana/i }),
  ).toBeVisible();
}

async function expectNoHorizontalOverflow(page: Page, context: string) {
  const hasOverflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth,
  );
  expect(hasOverflow, `Horizontal overflow on ${context}`).toBe(false);
}

test('validates login errors (inline, 400 and 401 ProblemDetail), protects /admin, executes workout session and logs out', async ({
  page,
}) => {
  const api = await setupMockApi(page);

  await page.goto('/login');
  await expect(page).toHaveTitle('Entrar · FitManager');

  // 1) Validação client-side
  await page.getByRole('button', { name: /^entrar$/i }).click();
  await expect(page.getByRole('alert')).toContainText(
    /informe e-mail e senha/i,
  );

  // 2) Erro 400 ProblemDetail com errors[] mapeado no campo de e-mail
  await page.getByLabel(/e-mail/i).fill('invalido@academia.com');
  await page.getByLabel(/senha/i).fill('SenhaForte!123');
  await page.getByRole('button', { name: /^entrar$/i }).click();
  await expect(
    page.getByText('Endereço de e-mail recusado pelo servidor.'),
  ).toBeVisible();
  await expect(page.getByLabel(/e-mail/i)).toHaveAttribute(
    'aria-invalid',
    'true',
  );

  // 3) Erro 401 ProblemDetail global
  await page.getByLabel(/e-mail/i).fill('ana@academia.com');
  await page.getByLabel(/senha/i).fill('Errada!123');
  await page.getByRole('button', { name: /^entrar$/i }).click();
  await expect(page.getByRole('alert')).toContainText(
    /e-mail ou senha inválidos/i,
  );

  // 4) Login válido -> /aluno
  await page.getByLabel(/senha/i).fill('SenhaForte!123');
  await page.getByRole('button', { name: /^entrar$/i }).click();
  await expect(page).toHaveURL(/\/aluno$/);
  await expect(page).toHaveTitle('Início · FitManager');
  await expect(
    page.getByRole('heading', { name: /olá, ana/i }),
  ).toBeVisible();

  // 5) SkipLink como 1º Tab stop movendo foco para #main-content sem alterar hash
  await page.keyboard.press('Tab');
  const skipLink = page.getByRole('link', {
    name: /pular para o conteúdo principal/i,
  });
  await expect(skipLink).toBeFocused();
  await skipLink.click();
  await expect(page.locator('main#main-content')).toBeFocused();
  expect(new URL(page.url()).hash).toBe('');

  // 6) Proteção de rota: aluno tentando /admin -> /acesso-negado
  await page.goto('/admin');
  await expect(page).toHaveURL(/\/acesso-negado$/);
  await expect(page).toHaveTitle('Acesso negado · FitManager');
  await page.getByRole('link', { name: /ir para minha área/i }).click();
  await expect(page).toHaveURL(/\/aluno$/);

  // 7) Fluxo desktop: ficha -> divisão -> iniciar sessão -> registrar série -> finalizar
  await page
    .getByRole('navigation', { name: /menu da área do aluno/i })
    .getByRole('link', { name: 'Ficha' })
    .click();
  await expect(page).toHaveURL(/\/aluno\/ficha$/);
  await expect(page).toHaveTitle('Ficha atual · FitManager');
  await expect(
    page.getByRole('heading', { name: 'Hipertrofia A/B' }),
  ).toBeVisible();

  await page.getByRole('link', { name: /ver exercícios/i }).click();
  await expect(page).toHaveURL(/\/aluno\/ficha\/treinos\/day-1$/);
  await expect(page).toHaveTitle('Treino · FitManager');
  await expect(
    page.getByRole('heading', { name: /supino reto/i }),
  ).toBeVisible();

  await page.getByRole('button', { name: /iniciar treino/i }).click();
  await expect(page).toHaveURL(/\/aluno\/sessoes\/ses-1$/);
  await expect(page).toHaveTitle('Sessão de treino · FitManager');

  // Registrar série (carga decimal brasileira)
  await page.getByLabel(/repetições/i).fill('10');
  await page.getByLabel(/carga/i).fill('42,5');
  await page.getByRole('button', { name: /adicionar série/i }).click();
  await expect(page.getByText(/42,5 kg/i)).toBeVisible();

  // Finalizar sessão com confirmação inline
  await page.getByRole('button', { name: /finalizar sessão/i }).click();
  await page.getByRole('button', { name: /confirmar finalização/i }).click();
  await expect(
    page.getByRole('banner').getByText('Concluída', { exact: true }),
  ).toBeVisible();

  // Logout (sem corrida: aguarda a chamada assíncrona fire-and-forget)
  await page.getByRole('button', { name: /^sair$/i }).click();
  await expect(page).toHaveURL(/\/login$/);
  await expect.poll(() => api.logoutCalls).toBe(1);

  expect(api.pageErrors).toEqual([]);
  expect(api.unmockedRequests).toEqual([]);
});

test('keeps mobile viewport (390x844) free of horizontal overflow with working bottom nav', async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  const api = await setupMockApi(page);

  await page.goto('/login');
  await expect(
    page.getByRole('heading', { name: 'FitManager' }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page, '/login');

  await loginAsStudent(page);
  await expect(
    page.getByRole('heading', { name: 'Hipertrofia A/B' }).or(
      page.getByText('Hipertrofia A/B'),
    ),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page, '/aluno');

  const bottomNav = page.getByRole('navigation', {
    name: /navegação da área do aluno/i,
  });
  await expect(bottomNav).toBeVisible();

  await bottomNav.getByRole('link', { name: 'Ficha' }).click();
  await expect(page).toHaveURL(/\/aluno\/ficha$/);
  await expect(page).toHaveTitle('Ficha atual · FitManager');
  await expect(
    page.getByRole('heading', { name: 'Hipertrofia A/B' }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page, '/aluno/ficha');

  await page.getByRole('link', { name: /ver exercícios/i }).click();
  await expect(page).toHaveURL(/\/aluno\/ficha\/treinos\/day-1$/);
  await expect(page).toHaveTitle('Treino · FitManager');
  await expect(
    page.getByRole('heading', { name: /supino reto/i }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page, '/aluno/ficha/treinos/day-1');

  await bottomNav.getByRole('link', { name: 'Histórico' }).click();
  await expect(page).toHaveURL(/\/aluno\/historico$/);
  await expect(page).toHaveTitle('Histórico · FitManager');
  await expect(
    page.getByRole('heading', { name: /histórico de treinos/i }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page, '/aluno/historico');

  await bottomNav.getByRole('link', { name: 'Frequência' }).click();
  await expect(page).toHaveURL(/\/aluno\/frequencia$/);
  await expect(page).toHaveTitle('Frequência · FitManager');
  await expect(
    page.getByRole('heading', { name: /calendário e frequência/i }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page, '/aluno/frequencia');

  expect(api.pageErrors).toEqual([]);
  expect(api.unmockedRequests).toEqual([]);
});
