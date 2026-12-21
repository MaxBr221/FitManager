export type MembershipRole = 'PROFESSIONAL' | 'STUDENT';

export interface ActiveMembershipSummary {
  academyId: string;
  academyName: string;
  role: MembershipRole;
}

export interface AuthenticatedUser {
  id: string;
  name: string;
  email: string;
  platformAdmin: boolean;
  memberships: ActiveMembershipSummary[];
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: AuthenticatedUser;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  timestamp?: string;
}

export type RouteRequirement =
  | { kind: 'platformAdmin' }
  | { kind: 'role'; role: MembershipRole };

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated';
