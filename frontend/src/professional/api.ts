import {
  buildAuthHeaders,
  normalizeNetworkError,
  parseErrorResponse,
  parseJsonSafe,
} from '../auth/api.ts';
import { env } from '../config/env.ts';
import type {
  AssistantSuggestionRecordResponse,
  AssistantSuggestionStatus,
  DashboardSummaryResponse,
  ExerciseOrigin,
  ExercisePageResponse,
  ExerciseRequestResponse,
  ExerciseRequestStatus,
  ExerciseResponse,
  PrescribedExerciseResponse,
  ProfessionalAssessmentPageResponse,
  ProfessionalAssessmentResponse,
  CreateAssessmentPayload,
  RegisterStudentPayload,
  SaveCustomExercisePayload,
  SavePrescribedExercisePayload,
  SaveWorkoutDayPayload,
  SaveWorkoutPlanPayload,
  StudentHistorySummaryResponse,
  StudentPageResponse,
  StudentRegistrationResponse,
  StudentResponse,
  StudentTrendsResponse,
  WorkoutDayResponse,
  WorkoutPlanResponse,
} from './types.ts';

export interface ProfessionalRequestOptions {
  accessToken: string;
  academyId: string;
  signal?: AbortSignal;
}

async function proRequestJson<T>(
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  options: ProfessionalRequestOptions,
  body?: unknown,
): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json, application/problem+json',
    ...buildAuthHeaders(options.accessToken, options.academyId),
  };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: options.signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await parseJsonSafe(
    response,
    'Resposta inválida recebida do servidor.',
  )) as T;
}

function buildQs(
  entries: Record<string, string | number | boolean | null | undefined>,
): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(entries)) {
    if (value !== null && value !== undefined && value !== '') {
      params.set(key, String(value));
    }
  }
  const qs = params.toString();
  return qs ? `?${qs}` : '';
}

export function getDashboardSummary(
  options: ProfessionalRequestOptions,
): Promise<DashboardSummaryResponse> {
  return proRequestJson('GET', '/api/v1/dashboard/summary', options);
}

export function listStudents(
  options: ProfessionalRequestOptions,
  params: { q?: string; active?: boolean | null; page?: number; size?: number } = {},
): Promise<StudentPageResponse> {
  const qs = buildQs({
    q: params.q?.trim() || undefined,
    active: params.active ?? undefined,
    page: params.page ?? 0,
    size: params.size ?? 50,
  });
  return proRequestJson('GET', `/api/v1/students${qs}`, options);
}

export function registerStudent(
  options: ProfessionalRequestOptions,
  payload: RegisterStudentPayload,
): Promise<StudentRegistrationResponse> {
  return proRequestJson('POST', '/api/v1/students', options, payload);
}

export function deactivateStudent(
  options: ProfessionalRequestOptions,
  studentId: string,
): Promise<StudentResponse> {
  return proRequestJson(
    'PATCH',
    `/api/v1/students/${encodeURIComponent(studentId)}/deactivate`,
    options,
  );
}

export function reactivateStudent(
  options: ProfessionalRequestOptions,
  studentId: string,
): Promise<StudentResponse> {
  return proRequestJson(
    'PATCH',
    `/api/v1/students/${encodeURIComponent(studentId)}/reactivate`,
    options,
  );
}

export function listStudentWorkoutPlans(
  options: ProfessionalRequestOptions,
  studentId: string,
): Promise<WorkoutPlanResponse[]> {
  return proRequestJson(
    'GET',
    `/api/v1/students/${encodeURIComponent(studentId)}/workout-plans`,
    options,
  );
}

export function createWorkoutPlan(
  options: ProfessionalRequestOptions,
  studentId: string,
  payload: SaveWorkoutPlanPayload,
): Promise<WorkoutPlanResponse> {
  return proRequestJson(
    'POST',
    `/api/v1/students/${encodeURIComponent(studentId)}/workout-plans`,
    options,
    payload,
  );
}

export function releaseWorkoutPlan(
  options: ProfessionalRequestOptions,
  planId: string,
): Promise<WorkoutPlanResponse> {
  return proRequestJson(
    'PATCH',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/release`,
    options,
  );
}

export function archiveWorkoutPlan(
  options: ProfessionalRequestOptions,
  planId: string,
): Promise<WorkoutPlanResponse> {
  return proRequestJson(
    'PATCH',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/archive`,
    options,
  );
}

export function duplicateWorkoutPlan(
  options: ProfessionalRequestOptions,
  planId: string,
): Promise<WorkoutPlanResponse> {
  return proRequestJson(
    'POST',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/duplicate`,
    options,
  );
}

export function listWorkoutDays(
  options: ProfessionalRequestOptions,
  planId: string,
): Promise<WorkoutDayResponse[]> {
  return proRequestJson(
    'GET',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days`,
    options,
  );
}

export function createWorkoutDay(
  options: ProfessionalRequestOptions,
  planId: string,
  payload: SaveWorkoutDayPayload,
): Promise<WorkoutDayResponse> {
  return proRequestJson(
    'POST',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days`,
    options,
    payload,
  );
}

export function deleteWorkoutDay(
  options: ProfessionalRequestOptions,
  planId: string,
  dayId: string,
): Promise<void> {
  return proRequestJson(
    'DELETE',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days/${encodeURIComponent(dayId)}`,
    options,
  );
}

export function listPrescribedExercises(
  options: ProfessionalRequestOptions,
  planId: string,
  dayId: string,
): Promise<PrescribedExerciseResponse[]> {
  return proRequestJson(
    'GET',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days/${encodeURIComponent(dayId)}/exercises`,
    options,
  );
}

export function addPrescribedExercise(
  options: ProfessionalRequestOptions,
  planId: string,
  dayId: string,
  payload: SavePrescribedExercisePayload,
): Promise<PrescribedExerciseResponse> {
  return proRequestJson(
    'POST',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days/${encodeURIComponent(dayId)}/exercises`,
    options,
    payload,
  );
}

export function deletePrescribedExercise(
  options: ProfessionalRequestOptions,
  planId: string,
  dayId: string,
  prescribedExerciseId: string,
): Promise<void> {
  return proRequestJson(
    'DELETE',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days/${encodeURIComponent(dayId)}/exercises/${encodeURIComponent(prescribedExerciseId)}`,
    options,
  );
}

export function updatePrescribedExercise(
  options: ProfessionalRequestOptions,
  planId: string,
  dayId: string,
  prescribedExerciseId: string,
  payload: SavePrescribedExercisePayload,
): Promise<PrescribedExerciseResponse> {
  return proRequestJson(
    'PUT',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days/${encodeURIComponent(dayId)}/exercises/${encodeURIComponent(prescribedExerciseId)}`,
    options,
    payload,
  );
}

export function reorderPrescribedExercises(
  options: ProfessionalRequestOptions,
  planId: string,
  dayId: string,
  prescribedExerciseIds: string[],
): Promise<PrescribedExerciseResponse[]> {
  return proRequestJson(
    'PATCH',
    `/api/v1/workout-plans/${encodeURIComponent(planId)}/days/${encodeURIComponent(dayId)}/exercises/reorder`,
    options,
    { prescribedExerciseIds },
  );
}

export function listStudentAssessments(
  options: ProfessionalRequestOptions,
  studentId: string,
  page = 0,
  size = 20,
): Promise<ProfessionalAssessmentPageResponse> {
  return proRequestJson(
    'GET',
    `/api/v1/students/${encodeURIComponent(studentId)}/assessments?page=${page}&size=${size}`,
    options,
  );
}

export function createStudentAssessment(
  options: ProfessionalRequestOptions,
  studentId: string,
  payload: CreateAssessmentPayload,
): Promise<ProfessionalAssessmentResponse> {
  return proRequestJson(
    'POST',
    `/api/v1/students/${encodeURIComponent(studentId)}/assessments`,
    options,
    payload,
  );
}

export function listExercises(
  options: ProfessionalRequestOptions,
  params: {
    q?: string;
    origin?: ExerciseOrigin | null;
    active?: boolean | null;
    page?: number;
    size?: number;
  } = {},
): Promise<ExercisePageResponse> {
  const qs = buildQs({
    q: params.q?.trim() || undefined,
    origin: params.origin ?? undefined,
    active: params.active ?? undefined,
    page: params.page ?? 0,
    size: params.size ?? 50,
  });
  return proRequestJson('GET', `/api/v1/exercises${qs}`, options);
}

export function createCustomExercise(
  options: ProfessionalRequestOptions,
  payload: SaveCustomExercisePayload,
): Promise<ExerciseResponse> {
  return proRequestJson('POST', '/api/v1/exercises', options, payload);
}

export function updateCustomExercise(
  options: ProfessionalRequestOptions,
  exerciseId: string,
  payload: SaveCustomExercisePayload,
): Promise<ExerciseResponse> {
  return proRequestJson(
    'PUT',
    `/api/v1/exercises/${encodeURIComponent(exerciseId)}`,
    options,
    payload,
  );
}

export function deactivateCustomExercise(
  options: ProfessionalRequestOptions,
  exerciseId: string,
): Promise<ExerciseResponse> {
  return proRequestJson(
    'PATCH',
    `/api/v1/exercises/${encodeURIComponent(exerciseId)}/deactivate`,
    options,
  );
}

export function reactivateCustomExercise(
  options: ProfessionalRequestOptions,
  exerciseId: string,
): Promise<ExerciseResponse> {
  return proRequestJson(
    'PATCH',
    `/api/v1/exercises/${encodeURIComponent(exerciseId)}/reactivate`,
    options,
  );
}

export function listExerciseRequests(
  options: ProfessionalRequestOptions,
  status?: ExerciseRequestStatus | null,
): Promise<ExerciseRequestResponse[]> {
  const qs = buildQs({ status: status ?? undefined });
  return proRequestJson('GET', `/api/v1/exercise-requests${qs}`, options);
}

export function reviewExerciseRequest(
  options: ProfessionalRequestOptions,
  requestId: string,
  decision: 'APPROVED' | 'REJECTED',
  note?: string | null,
): Promise<ExerciseRequestResponse> {
  const trimmed = note?.trim();
  return proRequestJson(
    'PATCH',
    `/api/v1/exercise-requests/${encodeURIComponent(requestId)}/review`,
    options,
    trimmed ? { decision, note: trimmed } : { decision },
  );
}

export function getStudentAssistantSummary(
  options: ProfessionalRequestOptions,
  studentId: string,
  windowDays = 30,
): Promise<StudentHistorySummaryResponse> {
  return proRequestJson(
    'GET',
    `/api/v1/students/${encodeURIComponent(studentId)}/assistant/summary?windowDays=${windowDays}`,
    options,
  );
}

export function getStudentAssistantTrends(
  options: ProfessionalRequestOptions,
  studentId: string,
  windowDays = 30,
): Promise<StudentTrendsResponse> {
  return proRequestJson(
    'GET',
    `/api/v1/students/${encodeURIComponent(studentId)}/assistant/trends?windowDays=${windowDays}`,
    options,
  );
}

export function generateStudentAssistantSuggestions(
  options: ProfessionalRequestOptions,
  studentId: string,
  windowDays = 30,
): Promise<AssistantSuggestionRecordResponse[]> {
  return proRequestJson(
    'POST',
    `/api/v1/students/${encodeURIComponent(studentId)}/assistant/suggestions/generate?windowDays=${windowDays}`,
    options,
  );
}

export function listStudentSuggestionHistory(
  options: ProfessionalRequestOptions,
  studentId: string,
  status?: AssistantSuggestionStatus | null,
): Promise<AssistantSuggestionRecordResponse[]> {
  const qs = buildQs({ status: status ?? undefined, page: 0, size: 50 });
  return proRequestJson(
    'GET',
    `/api/v1/students/${encodeURIComponent(studentId)}/assistant/suggestions/history${qs}`,
    options,
  );
}

export function decideAssistantSuggestion(
  options: ProfessionalRequestOptions,
  suggestionId: string,
  decision: 'APPROVED' | 'REJECTED',
  explicitConfirmation: boolean,
  note?: string | null,
): Promise<AssistantSuggestionRecordResponse> {
  const trimmed = note?.trim();
  return proRequestJson(
    'PATCH',
    `/api/v1/assistant/suggestions/${encodeURIComponent(suggestionId)}/decision`,
    options,
    {
      decision,
      explicitConfirmation,
      ...(trimmed ? { note: trimmed } : {}),
    },
  );
}
