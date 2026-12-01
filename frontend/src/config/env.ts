const DEFAULT_API_BASE_URL = 'http://localhost:8080';

export function resolveApiBaseUrl(rawUrl?: string): string {
  const trimmed = rawUrl?.trim();
  if (!trimmed) {
    return DEFAULT_API_BASE_URL;
  }

  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error(
      `VITE_API_BASE_URL inválida: "${trimmed}". Informe uma URL HTTP ou HTTPS válida.`,
    );
  }

  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error(
      `VITE_API_BASE_URL inválida: protocolo "${parsed.protocol}" não suportado. Use http:// ou https://.`,
    );
  }

  return trimmed.replace(/\/+$/, '');
}

export const env = {
  apiBaseUrl: resolveApiBaseUrl(import.meta.env.VITE_API_BASE_URL),
} as const;
