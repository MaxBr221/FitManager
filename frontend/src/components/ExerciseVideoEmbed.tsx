import { useRef, useState } from 'react';
import { resolveSafeExerciseVideo } from '../student/videoUrl.ts';

interface ExerciseVideoEmbedProps {
  exerciseName: string;
  videoUrl: string | null | undefined;
  elementId: string;
}

/**
 * Player expansível e seguro (YouTube/Vimeo HTTPS) com carregamento sob demanda
 * para não pesar em dispositivos móveis (ALP-04 / UX-07).
 */
export function ExerciseVideoEmbed({
  exerciseName,
  videoUrl,
  elementId,
}: ExerciseVideoEmbedProps) {
  const [isOpen, setIsOpen] = useState(false);
  const toggleButtonRef = useRef<HTMLButtonElement | null>(null);
  const video = resolveSafeExerciseVideo(videoUrl);

  if (!video) {
    return null;
  }

  return (
    <div
      className="mt-3 space-y-3"
      onKeyDown={(event) => {
        if (event.key === 'Escape' && isOpen) {
          event.stopPropagation();
          setIsOpen(false);
          toggleButtonRef.current?.focus();
        }
      }}
    >
      {/* Nota: eventos Escape dentro do iframe cross-origin não borbulham para o pai. */}
      <button
        ref={toggleButtonRef}
        type="button"
        aria-expanded={isOpen}
        aria-controls={isOpen ? elementId : undefined}
        onClick={() => setIsOpen((current) => !current)}
        className="inline-flex min-h-11 items-center gap-2 rounded-lg border border-border-strong bg-surface px-3.5 py-2 text-xs font-semibold text-ink transition hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-offset-1 focus-visible:outline-2 focus-visible:outline-transparent sm:min-h-9 sm:px-3 sm:py-1.5"
      >
        {isOpen ? 'Ocultar vídeo' : 'Ver vídeo demonstrativo'}
      </button>

      {isOpen && (
        <div id={elementId} className="space-y-2">
          <div className="aspect-video w-full overflow-hidden rounded-xl border border-border-default bg-slate-950">
            <iframe
              src={video.embedUrl}
              title={`Vídeo demonstrativo: ${exerciseName}`}
              loading="lazy"
              referrerPolicy="strict-origin-when-cross-origin"
              sandbox="allow-scripts allow-same-origin allow-presentation"
              allow="encrypted-media; picture-in-picture; fullscreen"
              allowFullScreen
              className="h-full w-full"
            />
          </div>
          <a
            href={video.externalUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex min-h-11 items-center text-xs font-medium text-ink-muted underline decoration-border-strong underline-offset-4 transition hover:text-ink hover:decoration-ink focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-offset-2 focus-visible:outline-2 focus-visible:outline-transparent sm:min-h-9"
          >
            Abrir no {video.providerLabel} <span aria-hidden="true">↗</span>
            <span className="sr-only"> (abre em nova aba)</span>
          </a>
        </div>
      )}
    </div>
  );
}
