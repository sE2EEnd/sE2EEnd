/** Runtime configuration, written to /config.js by docker-entrypoint.sh (or by hand for a static build). */
export interface RuntimeConfig {
  apiUrl?: string;
  oidcAuthority?: string;
  oidcClientId?: string;
  oidcScope?: string;
  oidcRolesClaim?: string;
  oidcAdminRole?: string;
  /** @deprecated used only when oidcAuthority is empty. */
  keycloakUrl?: string;
  /** @deprecated used only when oidcAuthority is empty. */
  keycloakRealm?: string;
  /** @deprecated used only when oidcAuthority is empty. */
  keycloakClientId?: string;
}

declare global {
  interface Window {
    __config: RuntimeConfig;
  }
}

/** Effective OpenID Connect settings of the frontend. */
export interface AuthConfig {
  authority: string;
  clientId: string;
  scope: string;
  rolesClaim: string;
  adminRole: string;
  /** `true` when resolved from the deprecated keycloak* keys. */
  legacy: boolean;
}

export const DEFAULT_SCOPE = 'openid profile email';
export const DEFAULT_CLIENT_ID = 'se2eend-frontend';
export const DEFAULT_ROLES_CLAIM = 'groups';
export const DEFAULT_ADMIN_ROLE = 'admin';
export const LEGACY_DEFAULT_URL = 'http://localhost:8090';
export const LEGACY_DEFAULT_REALM = 'se2eend';
export const LEGACY_ROLES_CLAIM = 'realm_access.roles';

function text(value: string | undefined): string | undefined {
  const trimmed = value?.trim();
  return trimmed ? trimmed : undefined;
}

/**
 * Resolves the effective settings, with the same rules as the backend (OidcSettings.java):
 * - oidcAuthority set: generic OIDC, roles claim defaults to `groups`;
 * - otherwise: deprecated Keycloak fallback, authority = `${keycloakUrl}/realms/${keycloakRealm}`,
 *   roles claim defaults to `realm_access.roles`, so an unchanged 1.5 configuration keeps working.
 * oidcScope, oidcRolesClaim and oidcAdminRole apply in both cases when set.
 */
export function resolveAuthConfig(raw: RuntimeConfig | undefined): AuthConfig {
  const scope = text(raw?.oidcScope) ?? DEFAULT_SCOPE;
  const adminRole = text(raw?.oidcAdminRole) ?? DEFAULT_ADMIN_ROLE;
  const rolesClaim = text(raw?.oidcRolesClaim);
  const authority = text(raw?.oidcAuthority);

  if (authority) {
    return {
      authority,
      clientId: text(raw?.oidcClientId) ?? DEFAULT_CLIENT_ID,
      scope,
      rolesClaim: rolesClaim ?? DEFAULT_ROLES_CLAIM,
      adminRole,
      legacy: false,
    };
  }

  const url = (text(raw?.keycloakUrl) ?? LEGACY_DEFAULT_URL).replace(/\/+$/, '');
  const realm = text(raw?.keycloakRealm) ?? LEGACY_DEFAULT_REALM;
  return {
    authority: `${url}/realms/${realm}`,
    clientId: text(raw?.oidcClientId) ?? text(raw?.keycloakClientId) ?? DEFAULT_CLIENT_ID,
    scope,
    rolesClaim: rolesClaim ?? LEGACY_ROLES_CLAIM,
    adminRole,
    legacy: true,
  };
}

export const config: RuntimeConfig = window.__config ?? {};
