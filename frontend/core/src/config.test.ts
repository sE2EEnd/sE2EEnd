import { describe, expect, it, vi } from 'vitest'
import { resolveAuthConfig, resolveAuthMode } from './config'

describe('resolveAuthConfig', () => {
  it('uses the OIDC settings when oidcAuthority is set, with "groups" as default roles claim', () => {
    expect(resolveAuthConfig({
      oidcAuthority: ' https://idp.example.com/application/o/se2eend/ ',
      oidcClientId: 'my-client',
      keycloakUrl: 'http://ignored:8090',
      keycloakRealm: 'ignored',
      keycloakClientId: 'ignored',
    })).toEqual({
      authority: 'https://idp.example.com/application/o/se2eend/',
      clientId: 'my-client',
      scope: 'openid profile email',
      rolesClaim: 'groups',
      adminRole: 'admin',
      legacy: false,
    })
  })

  it('applies the optional OIDC settings', () => {
    const config = resolveAuthConfig({
      oidcAuthority: 'https://idp.example.com',
      oidcScope: 'openid email groups',
      oidcRolesClaim: 'resource_access.se2eend.roles',
      oidcAdminRole: 'se2eend-admins',
    })
    expect(config.scope).toBe('openid email groups')
    expect(config.rolesClaim).toBe('resource_access.se2eend.roles')
    expect(config.adminRole).toBe('se2eend-admins')
    expect(config.clientId).toBe('se2eend-frontend')
  })

  it('falls back to the deprecated Keycloak keys when oidcAuthority is empty', () => {
    expect(resolveAuthConfig({
      oidcAuthority: '  ',
      keycloakUrl: 'https://auth.example.com/',
      keycloakRealm: 'acme',
      keycloakClientId: 'acme-frontend',
    })).toEqual({
      authority: 'https://auth.example.com/realms/acme',
      clientId: 'acme-frontend',
      scope: 'openid profile email',
      rolesClaim: 'realm_access.roles',
      adminRole: 'admin',
      legacy: true,
    })
  })

  it('resolves the 1.5 defaults when nothing is configured', () => {
    const expected = {
      authority: 'http://localhost:8090/realms/se2eend',
      clientId: 'se2eend-frontend',
      scope: 'openid profile email',
      rolesClaim: 'realm_access.roles',
      adminRole: 'admin',
      legacy: true,
    }
    expect(resolveAuthConfig({})).toEqual(expected)
    expect(resolveAuthConfig(undefined)).toEqual(expected)
    // What docker-entrypoint.sh writes when no variable is set.
    expect(resolveAuthConfig({
      oidcAuthority: '', oidcClientId: '', oidcScope: '', oidcRolesClaim: '', oidcAdminRole: '',
      keycloakUrl: '', keycloakRealm: '', keycloakClientId: '',
    })).toEqual(expected)
  })

  it('lets OIDC_* overrides apply in the Keycloak fallback', () => {
    const config = resolveAuthConfig({
      keycloakUrl: 'http://localhost:8090',
      oidcClientId: 'other-client',
      oidcRolesClaim: 'groups',
      oidcAdminRole: 'superuser',
    })
    expect(config).toMatchObject({
      authority: 'http://localhost:8090/realms/se2eend',
      clientId: 'other-client',
      rolesClaim: 'groups',
      adminRole: 'superuser',
      legacy: true,
    })
  })
})

describe('resolveAuthMode', () => {
  it('defaults to oidc', () => {
    expect(resolveAuthMode(undefined)).toBe('oidc')
    expect(resolveAuthMode({})).toBe('oidc')
    expect(resolveAuthMode({ authMode: '  ' })).toBe('oidc')
    expect(resolveAuthMode({ authMode: 'oidc' })).toBe('oidc')
  })

  it('reads simple, ignoring case and spaces', () => {
    expect(resolveAuthMode({ authMode: 'simple' })).toBe('simple')
    expect(resolveAuthMode({ authMode: ' SIMPLE ' })).toBe('simple')
  })

  it('falls back to oidc for an unknown value', () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined)
    expect(resolveAuthMode({ authMode: 'keycloak' })).toBe('oidc')
    expect(warn).toHaveBeenCalled()
    warn.mockRestore()
  })
})
