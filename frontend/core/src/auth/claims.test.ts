import { describe, expect, it } from 'vitest'
import { buildUser, decodeJwtPayload, readRolesClaim, resolveRoles } from './claims'

function base64Url(value: string): string {
  const bytes = new TextEncoder().encode(value)
  return btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

function jwt(payload: object): string {
  return `${base64Url('{"alg":"RS256"}')}.${base64Url(JSON.stringify(payload))}.signature`
}

describe('decodeJwtPayload', () => {
  it('decodes a base64url payload, including non-ASCII characters', () => {
    expect(decodeJwtPayload(jwt({ sub: 'u1', name: 'Hélène ~?>' }))).toEqual({ sub: 'u1', name: 'Hélène ~?>' })
  })

  it('returns null for opaque or malformed tokens', () => {
    expect(decodeJwtPayload(undefined)).toBeNull()
    expect(decodeJwtPayload('opaque-token')).toBeNull()
    expect(decodeJwtPayload('a.%%%.c')).toBeNull()
    expect(decodeJwtPayload(`a.${base64Url('[1]')}.c`)).toBeNull()
  })
})

describe('readRolesClaim', () => {
  const claims = {
    groups: ['users', 'admin'],
    realm_access: { roles: ['admin', 'offline_access'] },
    resource_access: { se2eend: { roles: ['uploader'] } },
    scalar: 'admin',
    mixed: ['ok', 42, null, '', '  ', 'also-ok'],
  }

  it('reads a top-level claim', () => {
    expect(readRolesClaim(claims, 'groups')).toEqual(['users', 'admin'])
  })

  it('reads a nested claim', () => {
    expect(readRolesClaim(claims, 'realm_access.roles')).toEqual(['admin', 'offline_access'])
    expect(readRolesClaim(claims, ' resource_access.se2eend.roles ')).toEqual(['uploader'])
  })

  it('yields no role for a missing claim or a claim of the wrong type', () => {
    expect(readRolesClaim(claims, 'missing')).toEqual([])
    expect(readRolesClaim(claims, 'realm_access.missing')).toEqual([])
    expect(readRolesClaim(claims, 'groups.nested')).toEqual([])
    expect(readRolesClaim(claims, 'scalar')).toEqual([])
    expect(readRolesClaim(claims, 'realm_access')).toEqual([])
    expect(readRolesClaim(claims, '')).toEqual([])
    expect(readRolesClaim(null, 'groups')).toEqual([])
  })

  it('keeps only non-blank strings', () => {
    expect(readRolesClaim(claims, 'mixed')).toEqual(['ok', 'also-ok'])
  })
})

describe('resolveRoles', () => {
  it('grants admin with the default admin role', () => {
    expect(resolveRoles(['admin', 'users'], 'admin')).toEqual({ roles: ['admin', 'users'], isAdmin: true })
    expect(resolveRoles(['users'], 'admin')).toEqual({ roles: ['users'], isAdmin: false })
  })

  it('grants admin with a custom admin role', () => {
    expect(resolveRoles(['se2eend-admins'], 'se2eend-admins')).toEqual({ roles: ['se2eend-admins'], isAdmin: true })
  })

  it('ignores a role literally named "admin" when the admin role is custom', () => {
    expect(resolveRoles(['admin', 'users'], 'se2eend-admins')).toEqual({ roles: ['users'], isAdmin: false })
  })

  it('never grants admin with an empty admin role', () => {
    expect(resolveRoles(['admin'], '').isAdmin).toBe(false)
  })
})

describe('buildUser', () => {
  it('reads the ID token claims first, then the access token claims', () => {
    expect(buildUser(
      { sub: 'u1', preferred_username: 'alice', email: 'alice@example.com', email_verified: true, auth_time: 1700000000 },
      { sub: 'u1', given_name: 'Alice', name: 'Alice Martin', email: 'other@example.com' },
    )).toEqual({
      id: 'u1',
      username: 'alice',
      name: 'Alice Martin',
      givenName: 'Alice',
      email: 'alice@example.com',
      emailVerified: true,
      authTime: 1700000000,
    })
  })

  it('falls back to the subject as username', () => {
    const user = buildUser({ sub: 'u2' }, null)
    expect(user.username).toBe('u2')
    expect(user.emailVerified).toBeUndefined()
    expect(user.authTime).toBeUndefined()
  })
})
