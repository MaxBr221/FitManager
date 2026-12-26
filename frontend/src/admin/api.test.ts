import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../auth/api.ts';
import {
  createAcademy,
  deactivateAdminUser,
  fetchAdminOverview,
  linkAcademyProfessional,
  listAcademies,
  listGlobalAuditEvents,
  listStandardExercises,
  updateStandardExerciseVideo,
} from './api.ts';

describe('admin/api', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('never sends X-Academy-Id header on global admin requests', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }));

    await listAcademies({ accessToken: 'admin-jwt' }, true);

    expect(fetchSpy).toHaveBeenCalledTimes(1);
    const [url, init] = fetchSpy.mock.calls[0];
    expect(String(url)).toContain('/api/v1/admin/academies?active=true');
    const headers = init?.headers as Record<string, string>;
    expect(headers.Authorization).toBe('Bearer admin-jwt');
    expect(headers['X-Academy-Id']).toBeUndefined();
  });

  it('serializes query filters for global audit events and parses ProblemDetail errors', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            items: [],
            page: 1,
            size: 10,
            totalElements: 0,
            totalPages: 0,
          }),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            title: 'Erro de validação',
            status: 422,
            detail: 'URL inválida.',
          }),
          {
            status: 422,
            headers: { 'Content-Type': 'application/problem+json' },
          },
        ),
      );

    await listGlobalAuditEvents(
      { accessToken: 'admin-jwt' },
      {
        academyId: 'acad-1',
        targetType: 'WORKOUT_PLAN',
        action: 'WORKOUT_PLAN_RELEASED',
        page: 1,
        size: 10,
      },
    );
    const [url] = fetchSpy.mock.calls[0];
    expect(String(url)).toContain(
      '/api/v1/admin/audit-events?academyId=acad-1&targetType=WORKOUT_PLAN&action=WORKOUT_PLAN_RELEASED&page=1&size=10',
    );

    await expect(
      updateStandardExerciseVideo(
        { accessToken: 'admin-jwt' },
        'ex-1',
        { videoUrl: 'http://evil.example' },
      ),
    ).rejects.toMatchObject({ status: 422, message: 'URL inválida.' });
  });

  it('sends JSON bodies for createAcademy, linkAcademyProfessional, and deactivateAdminUser', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            id: 'a-1',
            name: 'Fit Center',
            email: null,
            phone: null,
            address: null,
            active: true,
            createdAt: '2026-12-25T10:00:00Z',
            updatedAt: '2026-12-25T10:00:00Z',
          }),
          { status: 201 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            membershipId: 'm-1',
            userId: 'u-1',
            academyId: 'a-1',
            role: 'PROFESSIONAL',
            userStatus: 'PENDING_ACTIVATION',
            activationRequired: true,
            activationToken: 'tok-once',
            expiresAt: '2026-12-27T10:00:00Z',
          }),
          { status: 201 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            id: 'u-2',
            name: 'User',
            email: 'u2@fit.com',
            status: 'INACTIVE',
            platformAdmin: false,
            createdAt: '2026-12-01T10:00:00Z',
            updatedAt: '2026-12-25T10:00:00Z',
          }),
          { status: 200 },
        ),
      );

    await createAcademy({ accessToken: 'admin-jwt' }, { name: 'Fit Center' });
    const invite = await linkAcademyProfessional(
      { accessToken: 'admin-jwt' },
      'a-1',
      { name: 'Carla', email: 'carla@fit.com' },
    );
    expect(invite.activationToken).toBe('tok-once');
    await deactivateAdminUser({ accessToken: 'admin-jwt' }, 'u-2');

    expect(fetchSpy).toHaveBeenCalledTimes(3);
    expect(fetchSpy.mock.calls[0][1]?.method).toBe('POST');
    expect(fetchSpy.mock.calls[1][1]?.method).toBe('POST');
    expect(fetchSpy.mock.calls[2][1]?.method).toBe('PATCH');
  });

  it('isolates section failures in fetchAdminOverview and propagates 401', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ title: 'Falha', status: 500, detail: 'Erro interno' }),
          { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ items: [], page: 0, size: 1, totalElements: 3, totalPages: 3 }),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ items: [], page: 0, size: 5, totalElements: 8, totalPages: 2 }),
          { status: 200 },
        ),
      );

    const overview = await fetchAdminOverview({ accessToken: 'admin-jwt' });
    expect(overview.academies.status).toBe('ok');
    expect(overview.exercises.status).toBe('error');
    expect(overview.users.status).toBe('ok');
    expect(overview.auditEvents.status).toBe('ok');

    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ items: [] }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ items: [] }), { status: 200 }));

    await expect(
      fetchAdminOverview({ accessToken: 'expired-jwt' }),
    ).rejects.toBeInstanceOf(ApiError);
  });

  it('fetches standard exercises with optional active filter', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }));

    await listStandardExercises({ accessToken: 'admin-jwt' }, false);
    expect(String(fetchSpy.mock.calls[0][0])).toContain(
      '/api/v1/admin/exercises?active=false',
    );
  });
});
