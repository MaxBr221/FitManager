import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import {
  createStandardExerciseVideoAsset,
  deleteStandardExerciseVideoAsset,
  listStandardExerciseVideoAssets,
  setPrimaryStandardExerciseVideoAsset,
} from '../../admin/api.ts';
import type { ExerciseVideoAssetResponse } from '../../admin/types.ts';
import { ApiError, isAbortError } from '../../auth/api.ts';
import { Badge } from '../ui/Badge.tsx';
import { Button } from '../ui/Button.tsx';
import { EmptyState } from '../ui/EmptyState.tsx';
import { ErrorState } from '../ui/ErrorState.tsx';
import { FormAlert } from '../ui/FormAlert.tsx';
import { FormField, inputClasses } from '../ui/FormField.tsx';
import {
  buildDescribedBy,
  extractFieldErrors,
} from '../ui/formValidation.ts';
import { LoadingState } from '../ui/LoadingState.tsx';

interface ExerciseVideoAssetsPanelProps {
  accessToken: string;
  exerciseId: string;
  exerciseName: string;
  onUnauthorized: () => void;
  onVideoUrlSynced: (videoUrl: string | null) => void;
  onClose: () => void;
}

function formatDuration(seconds: number | null): string | null {
  if (!seconds) {
    return null;
  }
  const mins = Math.floor(seconds / 60);
  const secs = seconds % 60;
  return `${mins}:${String(secs).padStart(2, '0')}`;
}

/** Painel de gestão de vídeos externos gratuitos (YouTube/Vimeo) de um exercício padrão (EXE-08). */
export function ExerciseVideoAssetsPanel({
  accessToken,
  exerciseId,
  exerciseName,
  onUnauthorized,
  onVideoUrlSynced,
  onClose,
}: ExerciseVideoAssetsPanelProps) {
  const [assets, setAssets] = useState<ExerciseVideoAssetResponse[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  const [videoUrl, setVideoUrl] = useState('');
  const [title, setTitle] = useState('');
  const [durationSeconds, setDurationSeconds] = useState('');
  const [setPrimary, setSetPrimary] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);
  const [busyAssetId, setBusyAssetId] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const requestSeqRef = useRef(0);
  const abortControllerRef = useRef<AbortController | null>(null);
  const isMutating = isSaving || busyAssetId !== null;

  const handleError = useCallback(
    (error: unknown, fallback: string): string | null => {
      if (isAbortError(error)) {
        return null;
      }
      if (error instanceof ApiError && error.status === 401) {
        onUnauthorized();
        return null;
      }
      return error instanceof ApiError ? error.message : fallback;
    },
    [onUnauthorized],
  );

  useEffect(() => {
    const seq = ++requestSeqRef.current;
    abortControllerRef.current?.abort();
    const controller = new AbortController();
    abortControllerRef.current = controller;
    setIsLoading(true);
    setLoadError(null);

    listStandardExerciseVideoAssets(
      { accessToken, signal: controller.signal },
      exerciseId,
    )
      .then((items) => {
        if (!controller.signal.aborted && requestSeqRef.current === seq) {
          setAssets(items);
        }
      })
      .catch((error: unknown) => {
        const message = handleError(
          error,
          'Não foi possível carregar os vídeos externos.',
        );
        if (message && !controller.signal.aborted && requestSeqRef.current === seq) {
          setLoadError(message);
        }
      })
      .finally(() => {
        if (!controller.signal.aborted && requestSeqRef.current === seq) {
          setIsLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [accessToken, exerciseId, handleError, reloadKey]);

  const reloadAssetsAndSync = useCallback(async () => {
    const seq = ++requestSeqRef.current;
    abortControllerRef.current?.abort();
    const controller = new AbortController();
    abortControllerRef.current = controller;

    try {
      const items = await listStandardExerciseVideoAssets(
        { accessToken, signal: controller.signal },
        exerciseId,
      );
      if (controller.signal.aborted || requestSeqRef.current !== seq) {
        return;
      }
      setAssets(items);
      setLoadError(null);
      const primary = items.find((item) => item.primary);
      onVideoUrlSynced(primary ? primary.embedUrl : null);
    } catch (error) {
      const message = handleError(
        error,
        'Não foi possível atualizar a lista de vídeos externos.',
      );
      if (message && !controller.signal.aborted && requestSeqRef.current === seq) {
        setStatusMessage(null);
        setLoadError(message);
      }
    }
  }, [accessToken, exerciseId, handleError, onVideoUrlSynced]);

  async function handleAdd(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (isMutating) {
      return;
    }

    const trimmedUrl = videoUrl.trim();
    const errors: Record<string, string> = {};
    if (!trimmedUrl) {
      errors.videoUrl = 'Informe uma URL HTTPS do YouTube ou Vimeo.';
    }

    let parsedDuration: number | null = null;
    if (durationSeconds.trim()) {
      const n = Number(durationSeconds.trim());
      if (!Number.isInteger(n) || n < 1 || n > 3600) {
        errors.durationSeconds =
          'Duração deve ser um número inteiro entre 1 e 3600 segundos.';
      } else {
        parsedDuration = n;
      }
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setFormError(null);
      return;
    }

    setIsSaving(true);
    setFieldErrors({});
    setFormError(null);
    setStatusMessage(null);

    try {
      await createStandardExerciseVideoAsset({ accessToken }, exerciseId, {
        videoUrl: trimmedUrl,
        title: title.trim() || null,
        durationSeconds: parsedDuration,
        setPrimary,
      });
      setVideoUrl('');
      setTitle('');
      setDurationSeconds('');
      setSetPrimary(false);
      setStatusMessage('Vídeo externo adicionado com sucesso.');
      await reloadAssetsAndSync();
    } catch (error) {
      const mapped = extractFieldErrors(error);
      if (Object.keys(mapped).length > 0) {
        setFieldErrors(mapped);
      }
      const message = handleError(
        error,
        'Não foi possível vincular o vídeo externo.',
      );
      if (message) {
        setFormError(message);
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleSetPrimary(assetId: string) {
    if (isMutating) {
      return;
    }
    setBusyAssetId(assetId);
    setFormError(null);
    setStatusMessage(null);
    try {
      await setPrimaryStandardExerciseVideoAsset({ accessToken }, exerciseId, assetId);
      setStatusMessage('Vídeo principal atualizado e sincronizado com o exercício.');
      await reloadAssetsAndSync();
    } catch (error) {
      const message = handleError(
        error,
        'Não foi possível definir o vídeo principal.',
      );
      if (message) {
        setFormError(message);
      }
    } finally {
      setBusyAssetId(null);
    }
  }

  async function handleDelete(assetId: string) {
    if (isMutating) {
      return;
    }
    setBusyAssetId(assetId);
    setConfirmDeleteId(null);
    setFormError(null);
    setStatusMessage(null);
    try {
      await deleteStandardExerciseVideoAsset({ accessToken }, exerciseId, assetId);
      setStatusMessage('Vídeo removido do exercício.');
      await reloadAssetsAndSync();
    } catch (error) {
      const message = handleError(
        error,
        'Não foi possível remover o vídeo externo.',
      );
      if (message) {
        setFormError(message);
      }
    } finally {
      setBusyAssetId(null);
    }
  }

  const headingId = `eva-heading-${exerciseId}`;
  const panelId = `eva-panel-${exerciseId}`;

  return (
    <div
      id={panelId}
      role="region"
      aria-labelledby={headingId}
      className="mt-4 space-y-4 rounded-xl border border-border-default bg-canvas p-4"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 id={headingId} className="text-sm font-semibold text-ink">
            Vídeos externos (YouTube / Vimeo) — {exerciseName}
          </h3>
          <p className="text-xs text-ink-subtle">
            Até 10 vídeos ativos por exercício. O vídeo principal alimenta o player do aluno.
          </p>
        </div>
        <Button size="sm" variant="ghost" onClick={onClose}>
          Fechar painel
        </Button>
      </div>

      {formError && <FormAlert variant="error">{formError}</FormAlert>}
      {statusMessage && <FormAlert variant="success">{statusMessage}</FormAlert>}

      <form onSubmit={handleAdd} noValidate className="grid gap-3 sm:grid-cols-2">
        <FormField
          id={`eva-url-${exerciseId}`}
          label="URL do vídeo (YouTube ou Vimeo HTTPS)"
          required
          error={fieldErrors.videoUrl}
          className="sm:col-span-2"
        >
          <input
            id={`eva-url-${exerciseId}`}
            type="url"
            maxLength={500}
            placeholder="https://www.youtube.com/watch?v=..."
            value={videoUrl}
            onChange={(e) => {
              setVideoUrl(e.target.value);
              setFieldErrors((prev) => ({ ...prev, videoUrl: '' }));
              setFormError(null);
            }}
            aria-required="true"
            aria-invalid={Boolean(fieldErrors.videoUrl)}
            aria-describedby={buildDescribedBy(
              fieldErrors.videoUrl && `eva-url-${exerciseId}-error`,
            )}
            className={inputClasses(Boolean(fieldErrors.videoUrl))}
          />
        </FormField>

        <FormField
          id={`eva-title-${exerciseId}`}
          label="Título opcional"
          error={fieldErrors.title}
        >
          <input
            id={`eva-title-${exerciseId}`}
            type="text"
            maxLength={120}
            placeholder="Ex.: Execução lateral"
            value={title}
            onChange={(e) => {
              setTitle(e.target.value);
              setFieldErrors((prev) => ({ ...prev, title: '' }));
            }}
            aria-invalid={Boolean(fieldErrors.title)}
            aria-describedby={buildDescribedBy(
              fieldErrors.title && `eva-title-${exerciseId}-error`,
            )}
            className={inputClasses(Boolean(fieldErrors.title))}
          />
        </FormField>

        <FormField
          id={`eva-duration-${exerciseId}`}
          label="Duração em segundos (opcional)"
          error={fieldErrors.durationSeconds}
        >
          <input
            id={`eva-duration-${exerciseId}`}
            type="number"
            min={1}
            max={3600}
            step={1}
            value={durationSeconds}
            onChange={(e) => {
              setDurationSeconds(e.target.value);
              setFieldErrors((prev) => ({ ...prev, durationSeconds: '' }));
            }}
            aria-invalid={Boolean(fieldErrors.durationSeconds)}
            aria-describedby={buildDescribedBy(
              fieldErrors.durationSeconds && `eva-duration-${exerciseId}-error`,
            )}
            className={inputClasses(Boolean(fieldErrors.durationSeconds))}
          />
        </FormField>

        <div className="flex flex-wrap items-center justify-between gap-3 sm:col-span-2">
          <label className="inline-flex items-center gap-2 text-xs font-medium text-ink">
            <input
              type="checkbox"
              checked={setPrimary}
              onChange={(e) => setSetPrimary(e.target.checked)}
              className="h-4 w-4 rounded border-border-default"
            />
            Definir como vídeo principal
          </label>
          <Button type="submit" size="sm" disabled={isMutating}>
            {isSaving ? 'Adicionando...' : 'Adicionar vídeo externo'}
          </Button>
        </div>
      </form>

      {isLoading ? (
        <LoadingState message="Carregando vídeos externos..." />
      ) : loadError ? (
        <ErrorState
          message={loadError}
          onRetry={() => setReloadKey((prev) => prev + 1)}
          retryAriaLabel="Tentar carregar vídeos externos novamente"
        />
      ) : assets.length === 0 ? (
        <EmptyState
          variant="compact"
          title="Nenhum vídeo externo vinculado"
          description="Cole um link não listado do YouTube ou Vimeo acima."
        />
      ) : (
        <ul className="space-y-2">
          {assets.map((asset) => {
            const duration = formatDuration(asset.durationSeconds);
            const assetLabel = asset.title || asset.externalVideoId;
            return (
              <li
                key={asset.id}
                className="flex flex-col gap-2 rounded-lg border border-border-default bg-surface p-3 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Badge variant={asset.provider === 'YOUTUBE' ? 'danger' : 'brand'}>
                      {asset.provider === 'YOUTUBE' ? 'YouTube' : 'Vimeo'}
                    </Badge>
                    {asset.primary && <Badge variant="success">Principal</Badge>}
                    {duration && <Badge variant="neutral">{duration}</Badge>}
                    <span className="break-words text-sm font-medium text-ink">
                      {assetLabel}
                    </span>
                  </div>
                  <a
                    href={asset.externalUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="block break-all text-xs text-brand underline hover:text-brand-hover"
                  >
                    {asset.externalUrl}
                  </a>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {!asset.primary && (
                    <Button
                      size="sm"
                      variant="secondary"
                      disabled={isMutating}
                      aria-label={`Tornar "${assetLabel}" vídeo principal`}
                      onClick={() => handleSetPrimary(asset.id)}
                    >
                      Tornar principal
                    </Button>
                  )}
                  {confirmDeleteId === asset.id ? (
                    <>
                      <Button
                        size="sm"
                        variant="danger"
                        disabled={isMutating}
                        aria-label={`Confirmar remoção de "${assetLabel}"`}
                        onClick={() => handleDelete(asset.id)}
                      >
                        Confirmar remoção
                      </Button>
                      <Button
                        size="sm"
                        variant="ghost"
                        disabled={isMutating}
                        onClick={() => setConfirmDeleteId(null)}
                      >
                        Cancelar
                      </Button>
                    </>
                  ) : (
                    <Button
                      size="sm"
                      variant="ghost"
                      disabled={isMutating}
                      aria-label={`Remover vídeo "${assetLabel}"`}
                      onClick={() => setConfirmDeleteId(asset.id)}
                    >
                      Remover
                    </Button>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
