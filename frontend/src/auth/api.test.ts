import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  ACADEMY_ID_HEADER,
  ApiError,
  buildAuthHeaders,
  fetchCurrentUser,
  getActiveAcademyHeader,
  isAbortError,
  loginWithCredentials,
  logoutWithToken,
} from './api.ts';
import { setSelectedAcademyId } from './storage.ts';

describe('auth api client', () => {
  afterEach(() => {
    window.sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('builds trimmed Authorization and X-Academy-Id headers safely', () => {
    expect(buildAuthHeaders(null)).toEqual({});
    expect(buildAuthHeaders('   ', '   ')).toEqual({});
    expect(buildAuthHeaders(' tok ')).toEqual({ Authorization: 'Bearer tok' });
    expect(buildAuthHeaders('tok', ' ac-1 ')).toEqual({
      Authorization: 'Bearer tok',
      [ACADEMY_ID_HEADER]: 'ac-1',
    });

    expect(getActiveAcademyHeader()).toEqual({});
    setSelectedAcademyId('ac-2');
    expect(getActiveAcademyHeader()).toEqual({ [ACADEMY_ID_HEADER]: 'ac-2' });
  });

  it('sends trimmed credentials on login and returns LoginResponse', async () => {
    const payload = {
      accessToken: 'jwt-1',
      tokenType: 'Bearer',
      expiresIn: 3600,
      user: {
        id: 'u-1',
        name: 'Ana',
        email: 'ana@academia.com',
        platformAdmin: false,
        memberships: [],
      },
    };
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(new Response(JSON.stringify(payload), { status: 200 }));

    const result = await loginWithCredentials('  ana@academia.com  ', 'secret123');
    expect(result).toEqual(payload);
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/auth/login',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ email: 'ana@academia.com', password: 'secret123' }),
      }),
    );
  });

  it('parses ProblemDetail on 401/400, tolerates non-string fields and wraps network errors', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            status: 401,
            title: 'Não autenticado',
            detail: 'E-mail ou senha inválidos.',
          }),
          {
            status: 401,
            headers: { 'Content-Type': 'application/problem+json' },
          },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            status: 400,
            detail: 123,
            title: null,
          }),
          { status: 400 },
        ),
      )
      .mockRejectedValueOnce(new TypeError('offline'));

    await expect(
      loginWithCredentials('ana@academia.com', 'wrong'),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
      message: 'E-mail ou senha inválidos.',
    });

    await expect(
      loginWithCredentials('ana@academia.com', 'bad'),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
      message: 'Não foi possível concluir a requisição. Tente novamente.',
    });

    await expect(fetchCurrentUser('tok')).rejects.toBeInstanceOf(ApiError);
  });

  it('rejects malformed JSON and invalid payload shapes fail-closed', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response('<html>502</html>', { status: 200 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            accessToken: 'jwt-1',
            tokenType: 'Bearer',
            expiresIn: 3600,
            user: { id: 'u-1', name: 'Ana', email: 'a@b.com' },
          }),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: 'u-1', memberships: 'nope' }), {
          status: 200,
        }),
      );

    await expect(fetchCurrentUser('tok')).rejects.toMatchObject({ status: 500 });
    await expect(
      loginWithCredentials('a@b.com', 'secret'),
    ).rejects.toMatchObject({ status: 500 });
    await expect(fetchCurrentUser('tok')).rejects.toMatchObject({ status: 500 });
  });

  it('passes through AbortError for both DOMException and Error instances', async () => {
    const abortDom = new DOMException('aborted', 'AbortError');
    const abortErr = new Error('aborted');
    abortErr.name = 'AbortError';
    expect(isAbortError(abortDom)).toBe(true);
    expect(isAbortError(abortErr)).toBe(true);
    expect(isAbortError(new TypeError('offline'))).toBe(false);

    vi.spyOn(globalThis, 'fetch').mockRejectedValueOnce(abortErr);
    await expect(fetchCurrentUser('tok')).rejects.toBe(abortErr);
  });

  it('sends Bearer token to GET /api/v1/auth/me', async () => {
    const user = {
      id: 'u-2',
      name: 'Bruno',
      email: 'bruno@academia.com',
      platformAdmin: false,
      memberships: [
        { academyId: 'a-1', academyName: 'Alpha', role: 'PROFESSIONAL' as const },
      ],
    };
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(new Response(JSON.stringify(user), { status: 200 }));

    const result = await fetchCurrentUser('my-jwt');
    expect(result).toEqual(user);
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/auth/me',
      expect.objectContaining({
        method: 'GET',
        headers: expect.objectContaining({ Authorization: 'Bearer my-jwt' }),
      }),
    );
  });

  it('calls POST /api/v1/auth/logout best-effort and swallows network errors', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockRejectedValueOnce(new TypeError('offline'));

    await logoutWithToken('tok-1');
    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/auth/logout',
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({ Authorization: 'Bearer tok-1' }),
      }),
    );

    await expect(logoutWithToken('tok-2')).resolves.toBeUndefined();
  });
});
