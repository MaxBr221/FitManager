import { describe, expect, it } from 'vitest';
import {
  getDefaultRoleForUser,
  getDefaultRouteForUser,
  getMembershipsForRole,
  meetsRequirement,
  resolveSafeRedirectPath,
  resolveSelectedAcademyId,
  ROUTES,
} from './authorization.ts';
import type { AuthenticatedUser } from './types.ts';

const baseUser: AuthenticatedUser = {
  id: 'u-1',
  name: 'Ana',
  email: 'ana@academia.com',
  platformAdmin: false,
  memberships: [],
};

describe('auth authorization helpers', () => {
  it('resolves default route and role strictly by platformAdmin and active role', () => {
    const admin = { ...baseUser, platformAdmin: true };
    expect(getDefaultRouteForUser(admin)).toBe(ROUTES.admin);
    expect(getDefaultRoleForUser(admin)).toBeNull();

    const dual: AuthenticatedUser = {
      ...baseUser,
      memberships: [
        { academyId: 'a-1', academyName: 'Alpha', role: 'STUDENT' },
        { academyId: 'a-2', academyName: 'Beta', role: 'PROFESSIONAL' },
      ],
    };
    expect(getDefaultRouteForUser(dual)).toBe(ROUTES.professional);
    expect(getDefaultRoleForUser(dual)).toBe('PROFESSIONAL');

    const student: AuthenticatedUser = {
      ...baseUser,
      memberships: [
        { academyId: 'a-1', academyName: 'Alpha', role: 'STUDENT' },
      ],
    };
    expect(getDefaultRouteForUser(student)).toBe(ROUTES.student);
    expect(getDefaultRoleForUser(student)).toBe('STUDENT');
    expect(getDefaultRouteForUser(baseUser)).toBe(ROUTES.accessDenied);
    expect(getDefaultRoleForUser(baseUser)).toBeNull();
  });

  it('keeps platform admin isolated from academy role requirements (ADR-0001)', () => {
    const admin: AuthenticatedUser = { ...baseUser, platformAdmin: true };
    expect(meetsRequirement(admin, { kind: 'platformAdmin' })).toBe(true);
    expect(
      meetsRequirement(admin, { kind: 'role', role: 'PROFESSIONAL' }),
    ).toBe(false);
    expect(meetsRequirement(admin, { kind: 'role', role: 'STUDENT' })).toBe(
      false,
    );
  });

  it('rejects external, protocol-relative, control chars, backslash and login redirects', () => {
    expect(resolveSafeRedirectPath('/profissional?tab=1#top', '/aluno')).toBe(
      '/profissional?tab=1#top',
    );
    expect(resolveSafeRedirectPath('//evil.example', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath('https://evil.example', '/aluno')).toBe(
      '/aluno',
    );
    expect(resolveSafeRedirectPath('/\\evil.example', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath('/\t/evil.example', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath('/login', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath('/login/', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath('/login?next=/admin', '/aluno')).toBe(
      '/aluno',
    );
    expect(resolveSafeRedirectPath('/login#section', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath('', '/aluno')).toBe('/aluno');
    expect(resolveSafeRedirectPath(null, '/aluno')).toBe('/aluno');
  });

  it('resolves valid selected academy id respecting optional preferredRole', () => {
    const multi: AuthenticatedUser = {
      ...baseUser,
      memberships: [
        { academyId: 'a-stu', academyName: 'Alpha Aluno', role: 'STUDENT' },
        { academyId: 'a-pro-1', academyName: 'Beta Pro', role: 'PROFESSIONAL' },
        { academyId: 'a-pro-2', academyName: 'Gama Pro', role: 'PROFESSIONAL' },
      ],
    };
    expect(resolveSelectedAcademyId(multi, 'a-pro-2', 'PROFESSIONAL')).toBe(
      'a-pro-2',
    );
    expect(resolveSelectedAcademyId(multi, 'a-stu', 'PROFESSIONAL')).toBe(
      'a-pro-1',
    );
    expect(resolveSelectedAcademyId(multi, 'foreign-id')).toBe('a-stu');
    expect(resolveSelectedAcademyId(baseUser, 'a-1')).toBeNull();
    expect(getMembershipsForRole(multi, 'PROFESSIONAL')).toHaveLength(2);
  });
});
