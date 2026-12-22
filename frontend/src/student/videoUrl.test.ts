import { describe, expect, it } from 'vitest';
import { resolveSafeExerciseVideo } from './videoUrl.ts';

describe('resolveSafeExerciseVideo', () => {
  it('canonicalizes supported YouTube URL formats to embed and watch links', () => {
    const expected = {
      provider: 'youtube',
      providerLabel: 'YouTube',
      embedUrl: 'https://www.youtube.com/embed/rT7DgCr-3pg',
      externalUrl: 'https://www.youtube.com/watch?v=rT7DgCr-3pg',
    };

    expect(
      resolveSafeExerciseVideo('https://www.youtube.com/embed/rT7DgCr-3pg'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo('https://youtube.com/watch?v=rT7DgCr-3pg'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo('https://www.youtube.com/watch?v=rT7DgCr-3pg'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo('https://m.youtube.com/watch?v=rT7DgCr-3pg&t=12'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo('https://youtu.be/rT7DgCr-3pg'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo('https://www.youtube.com/shorts/rT7DgCr-3pg'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo('https://www.youtube.com/live/rT7DgCr-3pg'),
    ).toEqual(expected);
    expect(
      resolveSafeExerciseVideo(
        'https://www.youtube-nocookie.com/embed/rT7DgCr-3pg',
      ),
    ).toEqual(expected);
  });

  it('canonicalizes supported Vimeo URL formats', () => {
    const expected = {
      provider: 'vimeo',
      providerLabel: 'Vimeo',
      embedUrl: 'https://player.vimeo.com/video/123456789',
      externalUrl: 'https://vimeo.com/123456789',
    };

    expect(resolveSafeExerciseVideo('https://vimeo.com/123456789')).toEqual(
      expected,
    );
    expect(
      resolveSafeExerciseVideo('https://player.vimeo.com/video/123456789'),
    ).toEqual(expected);
  });

  it('rejects null, insecure, malformed, oversized, duplicate-param or untrusted URLs', () => {
    expect(resolveSafeExerciseVideo(null)).toBeNull();
    expect(resolveSafeExerciseVideo(undefined)).toBeNull();
    expect(resolveSafeExerciseVideo('   ')).toBeNull();
    expect(
      resolveSafeExerciseVideo('http://www.youtube.com/watch?v=rT7DgCr-3pg'),
    ).toBeNull();
    expect(resolveSafeExerciseVideo('javascript:alert(1)')).toBeNull();
    expect(resolveSafeExerciseVideo('data:text/html,<h1>hi</h1>')).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://evil.example/embed/rT7DgCr-3pg'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://user:pass@youtu.be/rT7DgCr-3pg'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://youtu.be:8443/rT7DgCr-3pg'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://youtu.be/rT7DgCr-3pg\n'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://youtu.be/rT7DgCr-3pg\u0085'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://@youtu.be/rT7DgCr-3pg'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://youtu.be:443/rT7DgCr-3pg'),
    ).toBeNull();
    expect(
      resolveSafeExerciseVideo(
        'https://www.youtube.com/watch?v=aaa111&v=bbb222',
      ),
    ).toBeNull();
    expect(resolveSafeExerciseVideo('https://vimeo.com/abc')).toBeNull();
    const base = 'https://www.youtube.com/watch?v=rT7DgCr-3pg&p=';
    expect(resolveSafeExerciseVideo(base + 'a'.repeat(500 - base.length))).not.toBeNull();
    expect(resolveSafeExerciseVideo(base + 'a'.repeat(501 - base.length))).toBeNull();
    expect(
      resolveSafeExerciseVideo('https://www.youtube.com/embed/a'),
    ).toBeNull();
  });
});
