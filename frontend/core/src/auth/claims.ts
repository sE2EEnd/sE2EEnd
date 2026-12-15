import type { AuthUser } from './types';

export type Claims = Record<string, unknown>;

/** The application-level admin role, as checked by the backend (`ROLE_admin`). */
const ADMIN_AUTHORITY_ROLE = 'admin';

/**
 * Decodes the payload of a JWT without verifying it (the backend does).
 * Returns `null` for anything that is not a well-formed JWT (e.g. an opaque access token).
 */
export function decodeJwtPayload(token: string | undefined): Claims | null {
  if (!token) return null;
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
    const payload: unknown = JSON.parse(new TextDecoder().decode(bytes));
    return payload !== null && typeof payload === 'object' && !Array.isArray(payload)
      ? (payload as Claims)
      : null;
  } catch {
    return null;
  }
}

/**
 * Reads a list of roles at a dot-separated claim path (`realm_access.roles`, `groups`...).
 * A missing claim, or a claim of the wrong type, yields no role. Same rules as the backend's
 * OidcJwtAuthenticationConverter.
 */
export function readRolesClaim(claims: Claims | null, path: string): string[] {
  const segments = path.trim() ? path.trim().split('.') : [];
  if (!claims || segments.length === 0) return [];
  let current: unknown = claims;
  for (const segment of segments) {
    if (current === null || typeof current !== 'object' || Array.isArray(current)) return [];
    current = (current as Claims)[segment];
  }
  if (!Array.isArray(current)) return [];
  return current.filter((role): role is string => typeof role === 'string' && role.trim() !== '');
}

/**
 * Applies the admin-role mapping of the backend: with a custom admin role, a provider role
 * literally named "admin" does not grant admin rights on its own and is dropped.
 */
export function resolveRoles(rawRoles: string[], adminRole: string): { roles: string[]; isAdmin: boolean } {
  const admin = adminRole.trim();
  const roles = rawRoles.filter((role) => role !== ADMIN_AUTHORITY_ROLE || admin === ADMIN_AUTHORITY_ROLE);
  return { roles, isAdmin: admin !== '' && roles.includes(admin) };
}

function stringClaim(value: unknown): string | undefined {
  return typeof value === 'string' && value !== '' ? value : undefined;
}

/** Builds the user from the ID token claims, falling back to the access token claims. */
export function buildUser(idClaims: Claims, accessClaims: Claims | null): AuthUser {
  const pick = (name: string): unknown => idClaims[name] ?? accessClaims?.[name];
  const id = stringClaim(pick('sub')) ?? '';
  const emailVerified = pick('email_verified');
  const authTime = pick('auth_time');
  return {
    id,
    username: stringClaim(pick('preferred_username')) ?? id,
    name: stringClaim(pick('name')),
    givenName: stringClaim(pick('given_name')),
    email: stringClaim(pick('email')),
    emailVerified: typeof emailVerified === 'boolean' ? emailVerified : undefined,
    authTime: typeof authTime === 'number' ? authTime : undefined,
  };
}
