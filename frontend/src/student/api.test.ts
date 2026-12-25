import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../auth/api.ts';
import {
  addExecutedSet,
  cancelWorkoutSession,
  completeWorkoutSession,
  createReminder,
  deleteExecutedSet,
  deleteReminder,
  fetchActiveWorkoutSession,
  fetchCurrentWorkoutPlan,
  fetchCurrentWorkoutPlanDayExercises,
  fetchCurrentWorkoutPlanDays,
  fetchNotifications,
  fetchOwnAssessmentComparison,
  fetchOwnAssessments,
  fetchRecentWorkoutSessions,
  fetchReminders,
  fetchStudentDashboardData,
  fetchStudentProfile,
  fetchUnreadNotificationsCount,
  fetchWorkoutFrequency,
  fetchWorkoutSessionById,
  fetchWorkoutSessionHistory,
  markAllNotificationsAsRead,
  markNotificationAsRead,
  startWorkoutSession,
  toggleReminder,
  updateExecutedExercise,
  updateExecutedSet,
  updateReminder,
} from './api.ts';
import type {
  StudentSelfResponse,
  WorkoutFrequencyResponse,
  WorkoutPlanResponse,
  WorkoutSessionHistoryPageResponse,
  WorkoutSessionResponse,
} from './types.ts';

const sampleProfile: StudentSelfResponse = {
  studentId: 'stu-1',
  membershipId: 'mem-1',
  userId: 'usr-1',
  academy: { academyId: 'acad-1', name: 'Academia Alpha', active: true },
  registration: {
    name: 'Ana Aluna',
    email: 'ana@fit.com',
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
  availability: '4x por semana',
  generatedAt: '2026-12-22T12:00:00Z',
};

const samplePlan: WorkoutPlanResponse = {
  id: 'plan-1',
  studentId: 'stu-1',
  createdByUserId: 'pro-1',
  sourcePlanId: null,
  title: 'Hipertrofia A/B',
  goal: 'Ganho de força e massa',
  notes: null,
  status: 'RELEASED',
  startsOn: '2026-12-01',
  endsOn: '2027-01-31',
  releasedAt: '2026-12-01T12:00:00Z',
  archivedAt: null,
  createdAt: '2026-12-01T11:00:00Z',
  updatedAt: '2026-12-01T12:00:00Z',
};

const sampleActiveSession: WorkoutSessionResponse = {
  id: 'ses-active',
  studentId: 'stu-1',
  workoutPlanId: 'plan-1',
  workoutDayId: 'day-1',
  status: 'IN_PROGRESS',
  startedAt: '2026-12-22T11:00:00Z',
  completedAt: null,
  cancelledAt: null,
  notes: null,
  createdAt: '2026-12-22T11:00:00Z',
  updatedAt: '2026-12-22T11:05:00Z',
  summary: {
    prescribedExercisesCount: 6,
    completedPrescribedExercisesCount: 2,
    skippedPrescribedExercisesCount: 0,
    extraExercisesCount: 0,
    completedSetsCount: 6,
    totalVolumeKg: 480,
  },
};

const sampleFrequency: WorkoutFrequencyResponse = {
  from: '2026-11-22T12:00:00Z',
  to: '2026-12-22T12:00:00Z',
  inclusiveDays: 30,
  totalCompletedSessions: 12,
  distinctTrainingDays: 11,
  averageSessionsPerWeek: 2.8,
  currentStreakDays: 3,
  weeklyBreakdown: [],
};

const sampleHistory: WorkoutSessionHistoryPageResponse = {
  items: [
    {
      id: 'ses-1',
      studentId: 'stu-1',
      workoutPlanId: 'plan-1',
      workoutDayId: 'day-1',
      status: 'COMPLETED',
      startedAt: '2026-12-21T10:00:00Z',
      completedAt: '2026-12-21T11:00:00Z',
      cancelledAt: null,
      notes: null,
      summary: {
        prescribedExercisesCount: 5,
        completedPrescribedExercisesCount: 5,
        skippedPrescribedExercisesCount: 0,
        extraExercisesCount: 1,
        completedSetsCount: 18,
        totalVolumeKg: 3250.5,
      },
    },
  ],
  page: 0,
  size: 5,
  totalElements: 1,
  totalPages: 1,
};

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('student API client', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('sends Authorization and X-Academy-Id headers to student endpoints', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(sampleProfile))
      .mockResolvedValueOnce(jsonResponse(samplePlan))
      .mockResolvedValueOnce(jsonResponse(sampleActiveSession))
      .mockResolvedValueOnce(jsonResponse(sampleFrequency))
      .mockResolvedValueOnce(jsonResponse(sampleHistory));

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };

    expect(await fetchStudentProfile(ctx)).toEqual(sampleProfile);
    expect(await fetchCurrentWorkoutPlan(ctx)).toEqual(samplePlan);
    expect(await fetchActiveWorkoutSession(ctx)).toEqual(sampleActiveSession);
    expect(await fetchWorkoutFrequency(ctx)).toEqual(sampleFrequency);
    expect(await fetchRecentWorkoutSessions(ctx, 5)).toEqual(sampleHistory);

    const expectedHeaders = expect.objectContaining({
      Authorization: 'Bearer jwt-1',
      'X-Academy-Id': 'acad-1',
    });

    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      'http://localhost:8080/api/v1/students/me',
      expect.objectContaining({ method: 'GET', headers: expectedHeaders }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/students/me/workout-plan',
      expect.objectContaining({ method: 'GET', headers: expectedHeaders }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      3,
      'http://localhost:8080/api/v1/workout-sessions/active',
      expect.objectContaining({ method: 'GET', headers: expectedHeaders }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      4,
      'http://localhost:8080/api/v1/workout-sessions/frequency',
      expect.objectContaining({ method: 'GET', headers: expectedHeaders }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      5,
      'http://localhost:8080/api/v1/workout-sessions?page=0&size=5',
      expect.objectContaining({ method: 'GET', headers: expectedHeaders }),
    );
  });

  it('returns null when workout-plan, days, or active session respond with 204 No Content', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    expect(await fetchCurrentWorkoutPlan(ctx)).toBeNull();
    expect(await fetchCurrentWorkoutPlanDays(ctx)).toBeNull();
    expect(await fetchActiveWorkoutSession(ctx)).toBeNull();
  });

  it('fetches current workout plan days with Bearer and X-Academy-Id headers', async () => {
    const sampleDays = [
      {
        id: 'day-1',
        workoutPlanId: 'plan-1',
        divisionCode: 'A',
        title: 'Superiores',
        position: 1,
        notes: null,
        exercisesCount: 4,
      },
    ];
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(sampleDays));

    const days = await fetchCurrentWorkoutPlanDays({
      accessToken: 'jwt-1',
      academyId: 'acad-1',
    });

    expect(days).toEqual(sampleDays);
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/students/me/workout-plan/days',
      expect.objectContaining({
        method: 'GET',
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );
  });

  it('fetches prescribed exercises for a workout day and propagates 404 errors', async () => {
    const sampleExercises = [
      {
        id: 'pe-1',
        workoutDayId: 'day-1',
        exerciseId: 'ex-1',
        exercise: {
          id: 'ex-1',
          name: 'Supino Reto',
          muscleGroup: 'CHEST',
          equipment: 'BARBELL',
          videoUrl: null,
          origin: 'GLOBAL',
          active: true,
        },
        position: 1,
        sets: 4,
        reps: '10',
        suggestedLoadKg: 50,
        restSeconds: 60,
        notes: null,
        createdAt: '2026-12-01T12:00:00Z',
        updatedAt: '2026-12-01T12:00:00Z',
      },
    ];
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(sampleExercises))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ status: 404, detail: 'Divisão de treino não encontrada.' }),
          { status: 404, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    expect(await fetchCurrentWorkoutPlanDayExercises(ctx, 'day-1')).toEqual(
      sampleExercises,
    );
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/students/me/workout-plan/days/day-1/exercises',
      expect.objectContaining({
        method: 'GET',
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );

    await expect(
      fetchCurrentWorkoutPlanDayExercises(ctx, 'day-missing'),
    ).rejects.toMatchObject({ name: 'ApiError', status: 404 });
  });

  it('starts a workout session via POST and normalizes 409 conflict', async () => {
    const started = {
      ...sampleActiveSession,
      id: 'ses-new',
      exercises: [],
    };
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(started, 201))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            status: 409,
            detail: 'Já existe uma sessão em andamento.',
          }),
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    expect(await startWorkoutSession(ctx, { workoutDayId: 'day-1' })).toEqual(
      started,
    );
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/workout-sessions',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ workoutDayId: 'day-1', notes: null }),
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );

    await expect(startWorkoutSession(ctx)).rejects.toMatchObject({
      name: 'ApiError',
      status: 409,
    });
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/workout-sessions',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ workoutDayId: null, notes: null }),
      }),
    );
  });

  it('fetches workout session details by id and propagates 404', async () => {
    const detail = { ...sampleActiveSession, exercises: [] };
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(detail))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 404 }), { status: 404 }),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    expect(await fetchWorkoutSessionById(ctx, 'ses-active')).toEqual(detail);
    await expect(fetchWorkoutSessionById(ctx, 'missing')).rejects.toMatchObject(
      { name: 'ApiError', status: 404 },
    );
  });

  it('adds, updates and deletes executed sets and propagates 422 errors', async () => {
    const sampleSet = {
      id: 'set-1',
      setNumber: 1,
      performedReps: 10,
      performedLoadKg: 62.5,
      completed: true,
      notes: 'Boa série',
      createdAt: '2026-12-22T12:00:00Z',
      updatedAt: '2026-12-22T12:00:00Z',
    };
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(sampleSet, 201))
      .mockResolvedValueOnce(
        jsonResponse({ ...sampleSet, performedReps: 12 }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ status: 422, detail: 'Sessão já encerrada.' }),
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    const payload = {
      performedReps: 10,
      performedLoadKg: 62.5,
      completed: true,
      notes: 'Boa série',
    };
    expect(await addExecutedSet(ctx, 'ses-1', 'ee-1', payload)).toEqual(
      sampleSet,
    );
    expect(
      await updateExecutedSet(ctx, 'ses-1', 'ee-1', 'set-1', {
        ...payload,
        performedReps: 12,
      }),
    ).toEqual({ ...sampleSet, performedReps: 12 });
    await deleteExecutedSet(ctx, 'ses-1', 'ee-1', 'set-1');
    await expect(
      addExecutedSet(ctx, 'ses-1', 'ee-1', payload),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 422,
      message: 'Sessão já encerrada.',
    });

    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      'http://localhost:8080/api/v1/workout-sessions/ses-1/exercises/ee-1/sets',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify(payload),
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/workout-sessions/ses-1/exercises/ee-1/sets/set-1',
      expect.objectContaining({ method: 'PUT' }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      3,
      'http://localhost:8080/api/v1/workout-sessions/ses-1/exercises/ee-1/sets/set-1',
      expect.objectContaining({ method: 'DELETE' }),
    );
  });

  it('updates executed exercise status and completes/cancels session with PATCH', async () => {
    const completedExercise = {
      id: 'ee-1',
      exerciseId: 'ex-1',
      position: 1,
      origin: 'PRESCRIBED',
      prescribed: null,
      performed: {
        status: 'COMPLETED',
        notes: null,
        totalSets: 0,
        completedSets: 0,
        totalCompletedReps: 0,
        maxCompletedLoadKg: null,
        totalVolumeKg: null,
      },
      createdAt: '2026-12-22T12:00:00Z',
      updatedAt: '2026-12-22T12:10:00Z',
      sets: [],
    };
    const completedSession = {
      ...sampleActiveSession,
      status: 'COMPLETED',
      completedAt: '2026-12-22T13:00:00Z',
      exercises: [],
    };
    const cancelledSession = {
      ...sampleActiveSession,
      status: 'CANCELLED',
      cancelledAt: '2026-12-22T13:00:00Z',
      exercises: [],
    };

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(completedExercise))
      .mockResolvedValueOnce(jsonResponse(completedSession))
      .mockResolvedValueOnce(jsonResponse(cancelledSession))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ status: 422, detail: 'Sessão imutável.' }),
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    expect(
      await updateExecutedExercise(ctx, 'ses-1', 'ee-1', {
        status: 'COMPLETED',
      }),
    ).toEqual(completedExercise);
    expect(
      await completeWorkoutSession(ctx, 'ses-1', { notes: 'Ótimo treino' }),
    ).toEqual(completedSession);
    expect(await cancelWorkoutSession(ctx, 'ses-1')).toEqual(cancelledSession);
    await expect(completeWorkoutSession(ctx, 'ses-1')).rejects.toMatchObject({
      name: 'ApiError',
      status: 422,
      message: 'Sessão imutável.',
    });

    const expectedHeaders = expect.objectContaining({
      Authorization: 'Bearer jwt-1',
      'X-Academy-Id': 'acad-1',
    });
    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      'http://localhost:8080/api/v1/workout-sessions/ses-1/exercises/ee-1',
      expect.objectContaining({
        method: 'PATCH',
        headers: expectedHeaders,
        body: JSON.stringify({ status: 'COMPLETED' }),
      }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/workout-sessions/ses-1/complete',
      expect.objectContaining({
        method: 'PATCH',
        headers: expectedHeaders,
        body: JSON.stringify({ notes: 'Ótimo treino' }),
      }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      3,
      'http://localhost:8080/api/v1/workout-sessions/ses-1/cancel',
      expect.objectContaining({
        method: 'PATCH',
        headers: expectedHeaders,
        body: JSON.stringify({}),
      }),
    );
  });

  it('fetches paginated and filtered workout session history and propagates 422', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(sampleHistory))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ status: 422, detail: 'Intervalo inválido.' }),
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    const result = await fetchWorkoutSessionHistory(ctx, {
      status: 'COMPLETED',
      from: '2026-12-01T00:00:00Z',
      to: '2026-12-22T23:59:59.999Z',
      page: 1,
      size: 10,
    });
    expect(result).toEqual(sampleHistory);
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/workout-sessions?status=COMPLETED&from=2026-12-01T00%3A00%3A00Z&to=2026-12-22T23%3A59%3A59.999Z&page=1&size=10',
      expect.objectContaining({
        method: 'GET',
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );

    await expect(
      fetchWorkoutSessionHistory(ctx, {
        from: '2026-12-22T00:00:00Z',
        to: '2026-12-01T00:00:00Z',
      }),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 422,
      message: 'Intervalo inválido.',
    });
  });

  it('sends optional UTC from/to params to workout-sessions/frequency', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse(sampleFrequency));

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    expect(
      await fetchWorkoutFrequency(ctx, {
        from: '2026-11-24T00:00:00.000Z',
        to: '2026-12-23T23:59:59.999Z',
      }),
    ).toEqual(sampleFrequency);
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/workout-sessions/frequency?from=2026-11-24T00%3A00%3A00.000Z&to=2026-12-23T23%3A59%3A59.999Z',
      expect.objectContaining({
        method: 'GET',
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );
  });

  it('normalizes ProblemDetail errors into ApiError', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({ status: 403, detail: 'Acesso negado à academia.' }),
        { status: 403, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    await expect(
      fetchStudentProfile({ accessToken: 'jwt-1', academyId: 'acad-other' }),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 403,
      message: 'Acesso negado à academia.',
    });
  });

  it('keeps other sections when one dashboard request fails', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/students/me')) return Promise.resolve(jsonResponse(sampleProfile));
      if (url.endsWith('/students/me/workout-plan')) return Promise.resolve(new Response(null, { status: 204 }));
      if (url.endsWith('/workout-sessions/active')) return Promise.resolve(new Response(null, { status: 204 }));
      if (url.endsWith('/workout-sessions/frequency')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 500, detail: 'Falha ao calcular frequência.' }),
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      return Promise.resolve(jsonResponse(sampleHistory));
    });

    const data = await fetchStudentDashboardData({
      accessToken: 'jwt-1',
      academyId: 'acad-1',
    });

    expect(data.profile).toEqual({ data: sampleProfile, error: null });
    expect(data.currentPlan).toEqual({ data: null, error: null });
    expect(data.activeSession).toEqual({ data: null, error: null });
    expect(data.frequency).toEqual({
      data: null,
      error: 'Falha ao calcular frequência.',
    });
    expect(data.recentSessions).toEqual({ data: sampleHistory, error: null });
  });

  it('propagates 401 ApiError from fetchStudentDashboardData so session expires fail-closed', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.endsWith('/workout-sessions/frequency')) {
        return Promise.resolve(
          new Response(
            JSON.stringify({ status: 401, detail: 'Token revogado.' }),
            { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        );
      }
      return Promise.resolve(new Response(null, { status: 204 }));
    });

    await expect(
      fetchStudentDashboardData({ accessToken: 'revoked', academyId: 'acad-1' }),
    ).rejects.toSatisfy(
      (error: unknown) => error instanceof ApiError && error.status === 401,
    );
  });

  it('propagates AbortError when signal is aborted', async () => {
    const controller = new AbortController();
    controller.abort();
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(
      new DOMException('Aborted', 'AbortError'),
    );

    await expect(
      fetchStudentDashboardData({
        accessToken: 'jwt-1',
        academyId: 'acad-1',
        signal: controller.signal,
      }),
    ).rejects.toMatchObject({ name: 'AbortError' });
  });

  it('fetches own assessments page and comparison with optional baseId/targetId', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        jsonResponse({
          items: [],
          page: 1,
          size: 5,
          totalElements: 0,
          totalPages: 0,
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          baseAssessmentId: 'ava-1',
          baseAssessedOn: '2026-11-01',
          targetAssessmentId: 'ava-2',
          targetAssessedOn: '2026-12-01',
          totalAssessments: 2,
          weightKg: null,
          heightCm: null,
          bodyFatPercent: null,
          measurements: {
            neckCm: null,
            chestCm: null,
            waistCm: null,
            abdomenCm: null,
            hipCm: null,
            rightArmCm: null,
            leftArmCm: null,
            rightThighCm: null,
            leftThighCm: null,
            rightCalfCm: null,
            leftCalfCm: null,
          },
          series: [],
        }),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    await fetchOwnAssessments(ctx, { page: 1, size: 5 });
    await fetchOwnAssessmentComparison(ctx, {
      baseId: 'ava-1',
      targetId: 'ava-2',
    });

    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      'http://localhost:8080/api/v1/students/me/assessments?page=1&size=5',
      expect.any(Object),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/students/me/assessments/comparison?baseId=ava-1&targetId=ava-2',
      expect.any(Object),
    );
  });

  it('fetches notifications, unread count, marks single and all as read, and propagates ApiError', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        jsonResponse({
          items: [],
          page: 0,
          size: 10,
          totalElements: 0,
          totalPages: 0,
        }),
      )
      .mockResolvedValueOnce(
        jsonResponse({
          items: [],
          page: 1,
          size: 20,
          totalElements: 0,
          totalPages: 0,
        }),
      )
      .mockResolvedValueOnce(jsonResponse({ unreadCount: 3 }))
      .mockResolvedValueOnce(
        jsonResponse({
          id: 'n-1',
          type: 'WORKOUT_PLAN_RELEASED',
          referenceType: 'WORKOUT_PLAN',
          referenceId: 'plan-1',
          title: 'Nova',
          message: 'Msg',
          readAt: '2026-12-24T16:00:00Z',
          createdAt: '2026-12-24T15:00:00Z',
        }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401 }), { status: 401 }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 404 }), { status: 404 }),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    await fetchNotifications(ctx, { unreadOnly: true, page: 0, size: 10 });
    await fetchNotifications(ctx, { unreadOnly: false, page: 1, size: 20 });
    expect((await fetchUnreadNotificationsCount(ctx)).unreadCount).toBe(3);
    await markNotificationAsRead(ctx, 'n-1');
    await markAllNotificationsAsRead(ctx);
    await expect(fetchUnreadNotificationsCount(ctx)).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
    });
    await expect(markNotificationAsRead(ctx, 'missing')).rejects.toMatchObject({
      name: 'ApiError',
      status: 404,
    });

    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      'http://localhost:8080/api/v1/notifications?unreadOnly=true&page=0&size=10',
      expect.any(Object),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/notifications?page=1&size=20',
      expect.any(Object),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      3,
      'http://localhost:8080/api/v1/notifications/unread-count',
      expect.any(Object),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      4,
      'http://localhost:8080/api/v1/notifications/n-1/read',
      expect.objectContaining({ method: 'PATCH' }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      5,
      'http://localhost:8080/api/v1/notifications/read-all',
      expect.objectContaining({ method: 'PATCH' }),
    );
  });

  it('lists, creates, updates, toggles and deletes reminders and propagates errors', async () => {
    const sample = {
      id: 'r-1',
      title: 'Treino',
      message: 'Hora de treinar',
      daysOfWeek: ['MONDAY', 'WEDNESDAY'],
      timeOfDay: '07:30',
      timezone: 'America/Sao_Paulo',
      enabled: true,
      sendEmail: true,
      nextTriggerAt: '2026-12-28T10:30:00Z',
      lastTriggeredAt: null,
      createdAt: '2026-12-24T12:00:00Z',
      updatedAt: '2026-12-24T12:00:00Z',
    };
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse([sample]))
      .mockResolvedValueOnce(jsonResponse(sample, 201))
      .mockResolvedValueOnce(jsonResponse(sample))
      .mockResolvedValueOnce(jsonResponse({ ...sample, enabled: false }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(jsonResponse({ unexpected: true }))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401 }), { status: 401 }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 422, detail: 'Limite.' }), {
          status: 422,
        }),
      );

    const ctx = { accessToken: 'jwt-1', academyId: 'acad-1' };
    const payload = {
      title: 'Treino',
      message: 'Hora de treinar',
      daysOfWeek: ['MONDAY', 'WEDNESDAY'] as const,
      timeOfDay: '07:30',
      timezone: 'America/Sao_Paulo',
      sendEmail: true,
    };

    expect(await fetchReminders(ctx)).toEqual([sample]);
    await createReminder(ctx, { ...payload, daysOfWeek: [...payload.daysOfWeek] });
    await updateReminder(ctx, 'r-1', {
      ...payload,
      daysOfWeek: [...payload.daysOfWeek],
    });
    expect((await toggleReminder(ctx, 'r-1', false)).enabled).toBe(false);
    await deleteReminder(ctx, 'r-1');
    await expect(fetchReminders(ctx)).rejects.toMatchObject({
      name: 'ApiError',
      status: 500,
    });
    await expect(fetchReminders(ctx)).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
    });
    await expect(
      createReminder(ctx, { ...payload, daysOfWeek: [...payload.daysOfWeek] }),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 422,
    });

    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      'http://localhost:8080/api/v1/reminders',
      expect.objectContaining({
        headers: expect.objectContaining({
          Authorization: 'Bearer jwt-1',
          'X-Academy-Id': 'acad-1',
        }),
      }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      'http://localhost:8080/api/v1/reminders',
      expect.objectContaining({ method: 'POST' }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      3,
      'http://localhost:8080/api/v1/reminders/r-1',
      expect.objectContaining({ method: 'PUT' }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      4,
      'http://localhost:8080/api/v1/reminders/r-1/toggle',
      expect.objectContaining({ method: 'PATCH' }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      5,
      'http://localhost:8080/api/v1/reminders/r-1',
      expect.objectContaining({ method: 'DELETE' }),
    );
  });
});
