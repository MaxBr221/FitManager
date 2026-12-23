import { useState } from 'react';
import { resolveSafeExerciseVideo } from '../student/videoUrl.ts';

interface ExerciseVideoEmbedProps {
  exerciseName: string;
  videoUrl: string | null | undefined;
  elementId: string;
}

/**
 * Player expansível e seguro (YouTube/Vimeo HTTPS) com carregamento sob demanda
 * para não pesar em dispositivos móveis (ALP-04).
 */
export function ExerciseVideoEmbed({
  exerciseName,
  videoUrl,
  elementId,
}: ExerciseVideoEmbedProps) {
  const [isOpen, setIsOpen] = useState(false);
  const video = resolveSafeExerciseVideo(videoUrl);

  if (!video) {
    return null;
  }

  return (
    <div className="mt-3 space-y-3">
      <button
        type="button"
        aria-expanded={isOpen}
        aria-controls={isOpen ? elementId : undefined}
        onClick={() => setIsOpen((current) => !current)}
        className="inline-flex min-h-11 items-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-800 transition hover:bg-slate-100 focus:ring-2 focus:ring-slate-900/20 focus:outline-none sm:min-h-0 sm:px-3 sm:py-1.5"
      >
        {isOpen ? 'Ocultar vídeo' : 'Ver vídeo demonstrativo'}
      </button>

      {isOpen && (
        <div id={elementId} className="space-y-2">
          <div className="aspect-video w-full overflow-hidden rounded-xl border border-slate-200 bg-slate-950">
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
            className="inline-flex min-h-11 items-center text-xs font-medium text-slate-600 underline decoration-slate-300 underline-offset-4 transition hover:text-slate-900 hover:decoration-slate-900 sm:min-h-0"
          >
            Abrir no {video.providerLabel} <span aria-hidden="true">↗</span>
          </a>
        </div>
      )}
    </div>
  );
}
