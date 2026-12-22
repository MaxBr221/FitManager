import { env } from '../config/env.ts';
import { getSelectedAcademyId } from './storage.ts';
import type {
  ActiveMembershipSummary,
  AuthenticatedUser,
  LoginResponse,
  ProblemDetail,
} from './types.ts';

export const ACADEMY_ID_HEADER = 'X-Academy-Id';

export class ApiError extends Error {
  readonly status: number;
  readonly problem?: ProblemDetail;

  constructor(status: number, message: string, problem?: ProblemDetail) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }
}

export function isAbortError(error: unknown): boolean {
  return (
    (error instanceof DOMException || error instanceof Error) &&
    error.name === 'AbortError'
  );
}

export function buildAuthHeaders(
  accessToken: string | null,
  academyId?: string | null,
): Record<string, string> {
  const headers: Record<string, string> = {};
  const trimmedToken = accessToken?.trim();
  if (trimmedToken) {
    headers.Authorization = `Bearer ${trimmedToken}`;
  }
  const trimmedAcademyId = academyId?.trim();
  if (trimmedAcademyId) {
    headers[ACADEMY_ID_HEADER] = trimmedAcademyId;
  }
  return headers;
}

export function getActiveAcademyHeader(
  academyId: string | null = getSelectedAcademyId(),
): Record<string, string> {
  const trimmed = academyId?.trim();
  return trimmed ? { [ACADEMY_ID_HEADER]: trimmed } : {};
}

function isNonEmptyString(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0;
}

function isValidMembership(value: unknown): value is ActiveMembershipSummary {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return (
    isNonEmptyString(candidate.academyId) &&
    isNonEmptyString(candidate.academyName) &&
    (candidate.role === 'PROFESSIONAL' || candidate.role === 'STUDENT')
  );
}

function isAuthenticatedUser(value: unknown): value is AuthenticatedUser {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return (
    isNonEmptyString(candidate.id) &&
    isNonEmptyString(candidate.name) &&
    isNonEmptyString(candidate.email) &&
    typeof candidate.platformAdmin === 'boolean' &&
    Array.isArray(candidate.memberships) &&
    candidate.memberships.every(isValidMembership)
  );
}

export async function parseJsonSafe(
  response: Response,
  invalidMessage: string,
): Promise<unknown> {
  try {
    return await response.json();
  } catch {
    throw new ApiError(500, invalidMessage);
  }
}

export async function parseErrorResponse(
  response: Response,
): Promise<ApiError> {
  let problem: ProblemDetail | undefined;
  try {
    const data: unknown = await response.json();
    if (data && typeof data === 'object') {
      problem = data as ProblemDetail;
    }
  } catch {
    problem = undefined;
  }

  const detail =
    typeof problem?.detail === 'string' ? problem.detail.trim() : '';
  const title = typeof problem?.title === 'string' ? problem.title.trim() : '';
  const fallbackMessage =
    response.status === 401
      ? 'Sessão expirada ou credenciais inválidas.'
      : 'Não foi possível concluir a requisição. Tente novamente.';

  return new ApiError(response.status, detail || title || fallbackMessage, problem);
}

export function normalizeNetworkError(error: unknown): never {
  if (error instanceof ApiError || isAbortError(error)) {
    throw error;
  }
  throw new ApiError(
    0,
    'Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente.',
  );
}

export async function loginWithCredentials(
  email: string,
  password: string,
  signal?: AbortSignal,
): Promise<LoginResponse> {
  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}/api/v1/auth/login`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json, application/problem+json',
      },
      body: JSON.stringify({ email: email.trim(), password }),
      signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const data = await parseJsonSafe(
    response,
    'Resposta de autenticação inválida.',
  );
  if (
    !data ||
    typeof data !== 'object' ||
    !isNonEmptyString((data as Record<string, unknown>).accessToken) ||
    !isAuthenticatedUser((data as Record<string, unknown>).user)
  ) {
    throw new ApiError(500, 'Resposta de autenticação inválida.');
  }
  return data as LoginResponse;
}

export async function fetchCurrentUser(
  accessToken: string,
  signal?: AbortSignal,
): Promise<AuthenticatedUser> {
  let response: Response;
  try {
    response = await fetch(`${env.apiBaseUrl}/api/v1/auth/me`, {
      method: 'GET',
      headers: {
        Accept: 'application/json, application/problem+json',
        ...buildAuthHeaders(accessToken),
      },
      signal,
    });
  } catch (error) {
    normalizeNetworkError(error);
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  const user = await parseJsonSafe(response, 'Resposta de sessão inválida.');
  if (!isAuthenticatedUser(user)) {
    throw new ApiError(500, 'Resposta de sessão inválida.');
  }
  return user;
}

export async function logoutWithToken(accessToken: string): Promise<void> {
  const trimmed = accessToken.trim();
  if (!trimmed) {
    return;
  }
  try {
    await fetch(`${env.apiBaseUrl}/api/v1/auth/logout`, {
      method: 'POST',
      keepalive: true,
      headers: {
        Accept: 'application/json, application/problem+json',
        ...buildAuthHeaders(trimmed),
      },
    });
  } catch {
    // Best-effort: o encerramento local da sessão nunca deve ficar travado por falha de rede.
  }
}
