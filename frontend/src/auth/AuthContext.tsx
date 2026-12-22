import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import {
  fetchCurrentUser,
  isAbortError,
  loginWithCredentials,
  logoutWithToken,
} from './api.ts';
import {
  getDefaultRoleForUser,
  resolveSelectedAcademyId,
} from './authorization.ts';
import {
  clearAuthStorage,
  getAccessToken,
  getSelectedAcademyId,
  setAccessToken,
  setSelectedAcademyId,
} from './storage.ts';
import type { AuthenticatedUser, AuthStatus } from './types.ts';

export interface AuthContextValue {
  status: AuthStatus;
  user: AuthenticatedUser | null;
  accessToken: string | null;
  selectedAcademyId: string | null;
  login: (email: string, password: string) => Promise<AuthenticatedUser>;
  logout: () => void;
  clearSession: () => void;
  selectAcademy: (academyId: string) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

/**
 * Gerencia o estado de sessão JWT no cliente com revalidação obrigatória em GET /api/v1/auth/me.
 * A proteção de rotas no frontend é apenas UX; o backend permanece a autoridade de segurança (SEG-01).
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>(() =>
    getAccessToken() ? 'loading' : 'unauthenticated',
  );
  const [user, setUser] = useState<AuthenticatedUser | null>(null);
  const [accessToken, setAccessTokenState] = useState<string | null>(() =>
    getAccessToken(),
  );
  const [selectedAcademyId, setSelectedAcademyIdState] = useState<string | null>(
    () => getSelectedAcademyId(),
  );

  const verificationControllerRef = useRef<AbortController | null>(null);
  const sessionVersionRef = useRef(0);

  const cancelPendingVerification = useCallback(() => {
    verificationControllerRef.current?.abort();
    verificationControllerRef.current = null;
  }, []);

  const applyAuthenticatedSession = useCallback(
    (token: string, nextUser: AuthenticatedUser) => {
      const resolvedAcademyId = resolveSelectedAcademyId(
        nextUser,
        getSelectedAcademyId(),
        getDefaultRoleForUser(nextUser),
      );
      setAccessToken(token);
      setSelectedAcademyId(resolvedAcademyId);
      setAccessTokenState(token);
      setSelectedAcademyIdState(resolvedAcademyId);
      setUser(nextUser);
      setStatus('authenticated');
    },
    [],
  );

  const clearLocalSession = useCallback(() => {
    sessionVersionRef.current += 1;
    cancelPendingVerification();
    clearAuthStorage();
    setAccessTokenState(null);
    setSelectedAcademyIdState(null);
    setUser(null);
    setStatus('unauthenticated');
  }, [cancelPendingVerification]);

  const logout = useCallback(() => {
    const tokenToRevoke = getAccessToken();
    clearLocalSession();
    if (tokenToRevoke) {
      void logoutWithToken(tokenToRevoke);
    }
  }, [clearLocalSession]);

  useEffect(() => {
    const storedToken = getAccessToken();
    if (!storedToken) {
      return;
    }

    const requestVersion = sessionVersionRef.current;
    const controller = new AbortController();
    verificationControllerRef.current = controller;

    fetchCurrentUser(storedToken, controller.signal)
      .then((verifiedUser) => {
        if (
          controller.signal.aborted ||
          sessionVersionRef.current !== requestVersion
        ) {
          return;
        }
        verificationControllerRef.current = null;
        applyAuthenticatedSession(storedToken, verifiedUser);
      })
      .catch((error: unknown) => {
        if (
          controller.signal.aborted ||
          sessionVersionRef.current !== requestVersion ||
          isAbortError(error)
        ) {
          return;
        }
        verificationControllerRef.current = null;
        // Fail-closed: qualquer falha na revalidação encerra a sessão local sem chamar /logout.
        clearLocalSession();
      });

    return () => {
      controller.abort();
      if (verificationControllerRef.current === controller) {
        verificationControllerRef.current = null;
      }
    };
  }, [applyAuthenticatedSession, clearLocalSession]);

  const login = useCallback(
    async (email: string, password: string): Promise<AuthenticatedUser> => {
      sessionVersionRef.current += 1;
      cancelPendingVerification();
      const loginVersion = sessionVersionRef.current;

      const response = await loginWithCredentials(email, password);
      if (sessionVersionRef.current === loginVersion) {
        applyAuthenticatedSession(response.accessToken, response.user);
      }
      return response.user;
    },
    [applyAuthenticatedSession, cancelPendingVerification],
  );

  const selectAcademy = useCallback(
    (academyId: string) => {
      if (!user) {
        return;
      }
      const exists = user.memberships.some(
        (membership) => membership.academyId === academyId,
      );
      if (!exists) {
        return;
      }
      setSelectedAcademyId(academyId);
      setSelectedAcademyIdState(academyId);
    },
    [user],
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      user,
      accessToken,
      selectedAcademyId,
      login,
      logout,
      clearSession: clearLocalSession,
      selectAcademy,
    }),
    [
      status,
      user,
      accessToken,
      selectedAcademyId,
      login,
      logout,
      clearLocalSession,
      selectAcademy,
    ],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth deve ser utilizado dentro de um AuthProvider.');
  }
  return context;
}
