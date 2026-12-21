const ACCESS_TOKEN_KEY = 'fitmanager.auth.accessToken';
const SELECTED_ACADEMY_ID_KEY = 'fitmanager.auth.selectedAcademyId';

function readStorage(key: string): string | null {
  try {
    const value = window.sessionStorage.getItem(key);
    return value && value.trim().length > 0 ? value : null;
  } catch {
    return null;
  }
}

function writeStorage(key: string, value: string | null): void {
  try {
    if (value && value.trim().length > 0) {
      window.sessionStorage.setItem(key, value);
    } else {
      window.sessionStorage.removeItem(key);
    }
  } catch {
    // Ignora bloqueio de sessionStorage em ambientes restritivos.
  }
}

export function getAccessToken(): string | null {
  return readStorage(ACCESS_TOKEN_KEY);
}

export function setAccessToken(token: string | null): void {
  writeStorage(ACCESS_TOKEN_KEY, token);
}

export function getSelectedAcademyId(): string | null {
  return readStorage(SELECTED_ACADEMY_ID_KEY);
}

export function setSelectedAcademyId(academyId: string | null): void {
  writeStorage(SELECTED_ACADEMY_ID_KEY, academyId);
}

export function clearAuthStorage(): void {
  writeStorage(ACCESS_TOKEN_KEY, null);
  writeStorage(SELECTED_ACADEMY_ID_KEY, null);
}
