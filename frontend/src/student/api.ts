import {
  ApiError,
  buildAuthHeaders,
  isAbortError,
  normalizeNetworkError,
  parseErrorResponse,
  parseJsonSafe,
} from '../auth/api.ts';
import { env } from '../config/env.ts';
import type {
  CloseWorkoutSessionPayload,
  DashboardSectionResult,
  ExecutedExerciseResponse,
  ExecutedSetResponse,
  PrescribedExerciseResponse,
  SaveExecutedSetPayload,
  StudentDashboardData,
  StudentSelfResponse,
  StudentWorkoutDayResponse,
  UpdateExecutedExercisePayload,
  WorkoutFrequencyResponse,
  WorkoutPlanResponse,
  WorkoutSessionDetailResponse,
  WorkoutSessionHistoryPageResponse,
  WorkoutSessionResponse,
  WorkoutSessionStatus,
} from './types.ts';

export interface WorkoutSessionHistoryParams {
  status?: WorkoutSessionStatus | null;
  workoutPlanId?: string | null;
  from?: string | null;
  to?: string | null;
  page?: number;
  size?: number;
}

export interface WorkoutFrequencyParams {
  from?: string | null;
  to?: string | null;
}

export interface StudentRequestOptions {
  accessToken: string;
  academyId?: string | null;
  signal?: AbortSignal;
}

const DEFAULT_RECENT_SESSIONS_SIZE = 5;

async function getStudentJson<T>(
  path: string,
  options: StudentRequestOptions,
  allowNoContent = false,
): Promise<T | null> {
  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}${path}`, {
      method: 'GET',
      headers: {
        Accept: 'application/json, application/problem+json',
        ...buildAuthHeaders(options.accessToken, options.academyId),
      },
      signal: options.signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (allowNoContent && response.status === 204) {
    return null;
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const data = await parseJsonSafe(
    response,
    'Resposta inválida recebida do servidor.',
  );
  return data as T;
}

export async function fetchStudentProfile(
  options: StudentRequestOptions,
): Promise<StudentSelfResponse> {
  const data = await getStudentJson<StudentSelfResponse>(
    '/api/v1/students/me',
    options,
  );
  if (!data) {
    throw new ApiError(500, 'Resposta inválida ao carregar perfil do aluno.');
  }
  return data;
}

export async function fetchCurrentWorkoutPlan(
  options: StudentRequestOptions,
): Promise<WorkoutPlanResponse | null> {
  return getStudentJson<WorkoutPlanResponse>(
    '/api/v1/students/me/workout-plan',
    options,
    true,
  );
}

export async function fetchCurrentWorkoutPlanDays(
  options: StudentRequestOptions,
): Promise<StudentWorkoutDayResponse[] | null> {
  return getStudentJson<StudentWorkoutDayResponse[]>(
    '/api/v1/students/me/workout-plan/days',
    options,
    true,
  );
}

export async function fetchCurrentWorkoutPlanDayExercises(
  options: StudentRequestOptions,
  workoutDayId: string,
): Promise<PrescribedExerciseResponse[]> {
  const data = await getStudentJson<PrescribedExerciseResponse[]>(
    `/api/v1/students/me/workout-plan/days/${encodeURIComponent(workoutDayId)}/exercises`,
    options,
  );
  if (!data) {
    throw new ApiError(
      500,
      'Resposta inválida ao carregar exercícios da divisão.',
    );
  }
  return data;
}

export async function fetchActiveWorkoutSession(
  options: StudentRequestOptions,
): Promise<WorkoutSessionResponse | null> {
  return getStudentJson<WorkoutSessionResponse>(
    '/api/v1/workout-sessions/active',
    options,
    true,
  );
}

export interface StartWorkoutSessionPayload {
  workoutDayId?: string | null;
  notes?: string | null;
}

export async function startWorkoutSession(
  options: StudentRequestOptions,
  payload: StartWorkoutSessionPayload = {},
): Promise<WorkoutSessionDetailResponse> {
  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}/api/v1/workout-sessions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json, application/problem+json',
        ...buildAuthHeaders(options.accessToken, options.academyId),
      },
      body: JSON.stringify({
        workoutDayId: payload.workoutDayId ?? null,
        notes: payload.notes ?? null,
      }),
      signal: options.signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const data = await parseJsonSafe(
    response,
    'Resposta inválida ao iniciar sessão de treino.',
  );
  return data as WorkoutSessionDetailResponse;
}

export async function fetchWorkoutSessionById(
  options: StudentRequestOptions,
  sessionId: string,
): Promise<WorkoutSessionDetailResponse> {
  const data = await getStudentJson<WorkoutSessionDetailResponse>(
    `/api/v1/workout-sessions/${encodeURIComponent(sessionId)}`,
    options,
  );
  if (!data) {
    throw new ApiError(500, 'Resposta inválida ao carregar sessão de treino.');
  }
  return data;
}

function buildExecutedSetsPath(
  sessionId: string,
  executedExerciseId: string,
  setId?: string,
): string {
  const base = `/api/v1/workout-sessions/${encodeURIComponent(sessionId)}/exercises/${encodeURIComponent(executedExerciseId)}/sets`;
  return setId ? `${base}/${encodeURIComponent(setId)}` : base;
}

async function mutateExecutedSetJson(
  path: string,
  method: 'POST' | 'PUT',
  options: StudentRequestOptions,
  payload: SaveExecutedSetPayload,
  invalidMessage: string,
): Promise<ExecutedSetResponse> {
  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}${path}`, {
      method,
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json, application/problem+json',
        ...buildAuthHeaders(options.accessToken, options.academyId),
      },
      body: JSON.stringify(payload),
      signal: options.signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const data = await parseJsonSafe(response, invalidMessage);
  return data as ExecutedSetResponse;
}

export async function addExecutedSet(
  options: StudentRequestOptions,
  sessionId: string,
  executedExerciseId: string,
  payload: SaveExecutedSetPayload,
): Promise<ExecutedSetResponse> {
  return mutateExecutedSetJson(
    buildExecutedSetsPath(sessionId, executedExerciseId),
    'POST',
    options,
    payload,
    'Resposta inválida ao registrar série.',
  );
}

export async function updateExecutedSet(
  options: StudentRequestOptions,
  sessionId: string,
  executedExerciseId: string,
  setId: string,
  payload: SaveExecutedSetPayload,
): Promise<ExecutedSetResponse> {
  return mutateExecutedSetJson(
    buildExecutedSetsPath(sessionId, executedExerciseId, setId),
    'PUT',
    options,
    payload,
    'Resposta inválida ao atualizar série.',
  );
}

export async function deleteExecutedSet(
  options: StudentRequestOptions,
  sessionId: string,
  executedExerciseId: string,
  setId: string,
): Promise<void> {
  let response: Response;
  try {
    response = await fetch(
      `${env.apiBaseUrl}${buildExecutedSetsPath(sessionId, executedExerciseId, setId)}`,
      {
        method: 'DELETE',
        headers: {
          Accept: 'application/json, application/problem+json',
          ...buildAuthHeaders(options.accessToken, options.academyId),
        },
        signal: options.signal,
      },
    );
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }
}

export async function updateExecutedExercise(
  options: StudentRequestOptions,
  sessionId: string,
  executedExerciseId: string,
  payload: UpdateExecutedExercisePayload,
): Promise<ExecutedExerciseResponse> {
  let response: Response;
  try {
    response = await fetch(
      `${env.apiBaseUrl}/api/v1/workout-sessions/${encodeURIComponent(sessionId)}/exercises/${encodeURIComponent(executedExerciseId)}`,
      {
        method: 'PATCH',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json, application/problem+json',
          ...buildAuthHeaders(options.accessToken, options.academyId),
        },
        body: JSON.stringify(payload),
        signal: options.signal,
      },
    );
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const data = await parseJsonSafe(
    response,
    'Resposta inválida ao atualizar exercício.',
  );
  return data as ExecutedExerciseResponse;
}

async function closeWorkoutSession(
  action: 'complete' | 'cancel',
  options: StudentRequestOptions,
  sessionId: string,
  payload?: CloseWorkoutSessionPayload,
): Promise<WorkoutSessionDetailResponse> {
  let response: Response;
  try {
    response = await fetch(
      `${env.apiBaseUrl}/api/v1/workout-sessions/${encodeURIComponent(sessionId)}/${action}`,
      {
        method: 'PATCH',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'application/json, application/problem+json',
          ...buildAuthHeaders(options.accessToken, options.academyId),
        },
        body: JSON.stringify(payload ?? {}),
        signal: options.signal,
      },
    );
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const data = await parseJsonSafe(
    response,
    action === 'complete'
      ? 'Resposta inválida ao finalizar sessão.'
      : 'Resposta inválida ao cancelar sessão.',
  );
  return data as WorkoutSessionDetailResponse;
}

export async function completeWorkoutSession(
  options: StudentRequestOptions,
  sessionId: string,
  payload?: CloseWorkoutSessionPayload,
): Promise<WorkoutSessionDetailResponse> {
  return closeWorkoutSession('complete', options, sessionId, payload);
}

export async function cancelWorkoutSession(
  options: StudentRequestOptions,
  sessionId: string,
  payload?: CloseWorkoutSessionPayload,
): Promise<WorkoutSessionDetailResponse> {
  return closeWorkoutSession('cancel', options, sessionId, payload);
}

export async function fetchWorkoutFrequency(
  options: StudentRequestOptions,
  params: WorkoutFrequencyParams = {},
): Promise<WorkoutFrequencyResponse> {
  const search = new URLSearchParams();
  if (params.from) {
    search.set('from', params.from);
  }
  if (params.to) {
    search.set('to', params.to);
  }
  const query = search.toString();
  const path = query
    ? `/api/v1/workout-sessions/frequency?${query}`
    : '/api/v1/workout-sessions/frequency';
  const data = await getStudentJson<WorkoutFrequencyResponse>(path, options);
  if (!data) {
    throw new ApiError(500, 'Resposta inválida ao carregar frequência.');
  }
  return data;
}

export async function fetchWorkoutSessionHistory(
  options: StudentRequestOptions,
  params: WorkoutSessionHistoryParams = {},
): Promise<WorkoutSessionHistoryPageResponse> {
  const search = new URLSearchParams();
  if (params.status) {
    search.set('status', params.status);
  }
  if (params.workoutPlanId) {
    search.set('workoutPlanId', params.workoutPlanId);
  }
  if (params.from) {
    search.set('from', params.from);
  }
  if (params.to) {
    search.set('to', params.to);
  }
  search.set('page', String(params.page ?? 0));
  search.set('size', String(params.size ?? DEFAULT_RECENT_SESSIONS_SIZE));

  const data = await getStudentJson<WorkoutSessionHistoryPageResponse>(
    `/api/v1/workout-sessions?${search.toString()}`,
    options,
  );
  if (!data) {
    throw new ApiError(500, 'Resposta inválida ao carregar histórico de sessões.');
  }
  return data;
}

export async function fetchRecentWorkoutSessions(
  options: StudentRequestOptions,
  size = DEFAULT_RECENT_SESSIONS_SIZE,
): Promise<WorkoutSessionHistoryPageResponse> {
  return fetchWorkoutSessionHistory(options, { page: 0, size });
}

function unwrapSection<T>(
  result: PromiseSettledResult<T | null>,
  fallbackError: string,
): DashboardSectionResult<T> {
  if (result.status === 'fulfilled') {
    return { data: result.value, error: null };
  }
  const reason: unknown = result.reason;
  if (reason instanceof ApiError && reason.status === 401) {
    throw reason;
  }
  if (isAbortError(reason)) {
    throw reason;
  }
  return {
    data: null,
    error: reason instanceof ApiError ? reason.message : fallbackError,
  };
}

/**
 * Carrega em paralelo todas as seções do painel inicial do aluno (`ALP-01`).
 * Erros pontuais ficam isolados por seção; `401` e `AbortError` são propagados.
 */
export async function fetchStudentDashboardData(
  options: StudentRequestOptions,
): Promise<StudentDashboardData> {
  const [profile, currentPlan, activeSession, frequency, recentSessions] =
    await Promise.allSettled([
      fetchStudentProfile(options),
      fetchCurrentWorkoutPlan(options),
      fetchActiveWorkoutSession(options),
      fetchWorkoutFrequency(options),
      fetchRecentWorkoutSessions(options),
    ]);

  return {
    profile: unwrapSection(
      profile,
      'Não foi possível carregar seu perfil de treino.',
    ),
    currentPlan: unwrapSection(
      currentPlan,
      'Não foi possível carregar sua ficha atual.',
    ),
    activeSession: unwrapSection(
      activeSession,
      'Não foi possível verificar se há treino em andamento.',
    ),
    frequency: unwrapSection(
      frequency,
      'Não foi possível carregar seus indicadores de frequência.',
    ),
    recentSessions: unwrapSection(
      recentSessions,
      'Não foi possível carregar suas sessões recentes.',
    ),
  };
}
