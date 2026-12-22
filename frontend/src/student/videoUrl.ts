export type VideoProvider = 'youtube' | 'vimeo';

export interface SafeExerciseVideo {
  provider: VideoProvider;
  providerLabel: 'YouTube' | 'Vimeo';
  embedUrl: string;
  externalUrl: string;
}

const MAX_VIDEO_URL_LENGTH = 500;
const CONTROL_CHAR_REGEX = /[\u0000-\u001f\u007f-\u009f]/;
const EXPLICIT_AUTHORITY_PORT_OR_USERINFO_REGEX = /^https:\/\/[^/?#]*(@|:443(?=[/?#]|$))/i;
const YOUTUBE_STANDARD_HOSTS = new Set([
  'youtube.com',
  'www.youtube.com',
  'm.youtube.com',
]);
const YOUTUBE_EMBED_PREFIXES = new Set(['embed', 'shorts', 'live']);
const EMBED_ONLY_PREFIXES = new Set(['embed']);
const VIDEO_ONLY_PREFIXES = new Set(['video']);
const YOUTUBE_VIDEO_ID_REGEX = /^[A-Za-z0-9_-]{3,64}$/;
const VIMEO_VIDEO_ID_REGEX = /^[0-9]{4,15}$/;

function pathSegments(pathname: string): string[] {
  if (!pathname || pathname === '/') {
    return [];
  }
  const withoutLeading = pathname.startsWith('/') ? pathname.slice(1) : pathname;
  if (!withoutLeading || withoutLeading.endsWith('/')) {
    return [];
  }
  return withoutLeading.split('/');
}

function singleSegment(segments: string[]): string | null {
  return segments.length === 1 ? segments[0] : null;
}

function secondSegmentIfPrefix(
  segments: string[],
  prefixes: Set<string>,
): string | null {
  if (segments.length === 2 && prefixes.has(segments[0])) {
    return segments[1];
  }
  return null;
}

function extractSingleQueryParam(
  rawSearch: string,
  paramName: string,
): string | null {
  const query = rawSearch.startsWith('?') ? rawSearch.slice(1) : rawSearch;
  if (!query) {
    return null;
  }
  let found: string | null = null;
  for (const pair of query.split('&')) {
    const eqIndex = pair.indexOf('=');
    if (eqIndex <= 0) {
      continue;
    }
    const key = pair.slice(0, eqIndex);
    if (key === paramName) {
      if (found !== null) {
        return null;
      }
      found = pair.slice(eqIndex + 1);
    }
  }
  return found;
}

function canonicalYouTube(videoId: string | null): SafeExerciseVideo | null {
  if (!videoId || !YOUTUBE_VIDEO_ID_REGEX.test(videoId)) {
    return null;
  }
  return {
    provider: 'youtube',
    providerLabel: 'YouTube',
    embedUrl: `https://www.youtube.com/embed/${videoId}`,
    externalUrl: `https://www.youtube.com/watch?v=${videoId}`,
  };
}

function canonicalVimeo(videoId: string | null): SafeExerciseVideo | null {
  if (!videoId || !VIMEO_VIDEO_ID_REGEX.test(videoId)) {
    return null;
  }
  return {
    provider: 'vimeo',
    providerLabel: 'Vimeo',
    embedUrl: `https://player.vimeo.com/video/${videoId}`,
    externalUrl: `https://vimeo.com/${videoId}`,
  };
}

/**
 * Revalida e canonicaliza URLs de vídeo demonstrativo (YouTube/Vimeo HTTPS)
 * espelhando `ExerciseVideoUrl.java` como defesa em profundidade no cliente (ALP-04).
 */
export function resolveSafeExerciseVideo(
  rawVideoUrl: string | null | undefined,
): SafeExerciseVideo | null {
  if (typeof rawVideoUrl !== 'string') {
    return null;
  }
  if (CONTROL_CHAR_REGEX.test(rawVideoUrl)) {
    return null;
  }
  const trimmed = rawVideoUrl.trim();
  if (!trimmed || trimmed.length > MAX_VIDEO_URL_LENGTH) {
    return null;
  }
  if (EXPLICIT_AUTHORITY_PORT_OR_USERINFO_REGEX.test(trimmed)) {
    return null;
  }

  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }

  if (
    parsed.protocol !== 'https:' ||
    !parsed.hostname ||
    parsed.username !== '' ||
    parsed.password !== '' ||
    parsed.port !== ''
  ) {
    return null;
  }

  const host = parsed.hostname.toLowerCase();
  const segments = pathSegments(parsed.pathname);

  if (host === 'youtu.be') {
    return canonicalYouTube(singleSegment(segments));
  }
  if (host === 'www.youtube-nocookie.com') {
    return canonicalYouTube(secondSegmentIfPrefix(segments, EMBED_ONLY_PREFIXES));
  }
  if (YOUTUBE_STANDARD_HOSTS.has(host)) {
    if (segments.length === 1 && segments[0] === 'watch') {
      return canonicalYouTube(extractSingleQueryParam(parsed.search, 'v'));
    }
    return canonicalYouTube(
      secondSegmentIfPrefix(segments, YOUTUBE_EMBED_PREFIXES),
    );
  }
  if (host === 'vimeo.com') {
    return canonicalVimeo(singleSegment(segments));
  }
  if (host === 'player.vimeo.com') {
    return canonicalVimeo(secondSegmentIfPrefix(segments, VIDEO_ONLY_PREFIXES));
  }

  return null;
}
