import { ApiError } from '../../auth/api.ts';

const SIMPLE_EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/**
 * Converte `ProblemDetail.errors[]` (RFC 9457 do GlobalExceptionHandler) em um mapa
 * `campo -> primeira mensagem útil`, ignorando entradas malformadas.
 */
export function extractFieldErrors(error: unknown): Record<string, string> {
  if (!(error instanceof ApiError) || !Array.isArray(error.problem?.errors)) {
    return {};
  }

  const mapped: Record<string, string> = Object.create(null);
  for (const entry of error.problem.errors) {
    if (!entry || typeof entry !== 'object') {
      continue;
    }
    const field = typeof entry.field === 'string' ? entry.field.trim() : '';
    const message =
      typeof entry.message === 'string' ? entry.message.trim() : '';
    if (
      field &&
      field !== '__proto__' &&
      message &&
      !Object.hasOwn(mapped, field)
    ) {
      mapped[field] = message;
    }
  }
  return { ...mapped };
}

export function isValidEmail(value: string): boolean {
  const trimmed = value.trim();
  return trimmed.length > 0 && trimmed.length <= 254 && SIMPLE_EMAIL_REGEX.test(trimmed);
}

/**
 * Junta IDs opcionais de hint e erro para `aria-describedby` sem espaços sobrando.
 */
export function buildDescribedBy(
  ...ids: Array<string | undefined | false | null>
): string | undefined {
  const filtered = ids.filter((id): id is string => Boolean(id && id.trim()));
  return filtered.length > 0 ? filtered.join(' ') : undefined;
}
