import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError, isAbortError } from '../auth/api.ts';
import { useAuth } from '../auth/AuthContext.tsx';
import { buildStudentSessionRoute, ROUTES } from '../auth/authorization.ts';
import { fetchActiveWorkoutSession, startWorkoutSession } from './api.ts';

/**
 * Encapsula o início de sessão de treino (`POST /api/v1/workout-sessions`),
 * tratando `401` (expira sessão local), `409` (sessão já em andamento) e troca de
 * academia/desmontagem com `AbortController` de forma uniforme (ALP-05).
 */
export function useStartWorkoutSession(activeAcademyId: string | null) {
  const { accessToken, clearSession } = useAuth();
  const navigate = useNavigate();

  const [startingKey, setStartingKey] = useState<string | null>(null);
  const [isResolvingActive, setIsResolvingActive] = useState(false);
  const [startError, setStartError] = useState<string | null>(null);
  const [hasActiveConflict, setHasActiveConflict] = useState(false);

  const pendingControllerRef = useRef<AbortController | null>(null);
  const requestVersionRef = useRef(0);

  useEffect(() => {
    requestVersionRef.current += 1;
    pendingControllerRef.current?.abort();
    pendingControllerRef.current = null;
    setStartingKey(null);
    setIsResolvingActive(false);
    setStartError(null);
    setHasActiveConflict(false);

    return () => {
      requestVersionRef.current += 1;
      pendingControllerRef.current?.abort();
      pendingControllerRef.current = null;
    };
  }, [activeAcademyId]);

  async function start(workoutDayId: string | null, key = workoutDayId ?? 'free') {
    if (
      !accessToken ||
      !activeAcademyId ||
      startingKey !== null ||
      isResolvingActive
    ) {
      return;
    }

    pendingControllerRef.current?.abort();
    const controller = new AbortController();
    pendingControllerRef.current = controller;
    const version = ++requestVersionRef.current;

    setStartingKey(key);
    setStartError(null);
    setHasActiveConflict(false);

    try {
      const session = await startWorkoutSession(
        { accessToken, academyId: activeAcademyId, signal: controller.signal },
        { workoutDayId },
      );
      if (controller.signal.aborted || requestVersionRef.current !== version) {
        return;
      }
      navigate(buildStudentSessionRoute(session.id));
    } catch (error: unknown) {
      if (
        controller.signal.aborted ||
        requestVersionRef.current !== version ||
        isAbortError(error)
      ) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      if (error instanceof ApiError && error.status === 409) {
        setHasActiveConflict(true);
        setStartError(
          'Você já possui um treino em andamento. Finalize ou continue a sessão atual.',
        );
        return;
      }
      setStartError(
        error instanceof ApiError
          ? error.message
          : 'Não foi possível iniciar o treino. Tente novamente.',
      );
    } finally {
      if (requestVersionRef.current === version) {
        pendingControllerRef.current = null;
        setStartingKey(null);
      }
    }
  }

  async function goToActiveSession() {
    if (!accessToken || !activeAcademyId || isResolvingActive) {
      return;
    }

    pendingControllerRef.current?.abort();
    const controller = new AbortController();
    pendingControllerRef.current = controller;
    const version = ++requestVersionRef.current;

    setIsResolvingActive(true);
    try {
      const active = await fetchActiveWorkoutSession({
        accessToken,
        academyId: activeAcademyId,
        signal: controller.signal,
      });
      if (controller.signal.aborted || requestVersionRef.current !== version) {
        return;
      }
      if (active) {
        navigate(buildStudentSessionRoute(active.id));
        return;
      }
      setHasActiveConflict(false);
      setStartError('Nenhuma sessão em andamento encontrada.');
    } catch (error: unknown) {
      if (
        controller.signal.aborted ||
        requestVersionRef.current !== version ||
        isAbortError(error)
      ) {
        return;
      }
      if (error instanceof ApiError && error.status === 401) {
        clearSession();
        navigate(ROUTES.login, { replace: true });
        return;
      }
      setStartError('Não foi possível abrir o treino em andamento.');
    } finally {
      if (requestVersionRef.current === version) {
        pendingControllerRef.current = null;
        setIsResolvingActive(false);
      }
    }
  }

  function clearStartError() {
    setStartError(null);
    setHasActiveConflict(false);
  }

  return {
    startingKey,
    isResolvingActive,
    startError,
    hasActiveConflict,
    start,
    goToActiveSession,
    clearStartError,
  };
}
