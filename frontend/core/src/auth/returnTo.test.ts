import { describe, expect, it } from 'vitest'
import { isLoginPath, resolveReturnTo, sanitizeReturnTo, stripHash, toRouterPath } from './returnTo'

describe('sanitizeReturnTo', () => {
  it('accepts internal paths, with query and fragment', () => {
    expect(sanitizeReturnTo('/upload', '/')).toBe('/upload')
    expect(sanitizeReturnTo('/dashboard?page=2', '/')).toBe('/dashboard?page=2')
    expect(sanitizeReturnTo('/download/abc#key', '/')).toBe('/download/abc#key')
    expect(sanitizeReturnTo('/', '/')).toBe('/')
  })

  it('falls back to the base path when missing', () => {
    expect(sanitizeReturnTo(null, '/')).toBe('/')
    expect(sanitizeReturnTo(undefined, '/app/')).toBe('/app/')
    expect(sanitizeReturnTo('', '/')).toBe('/')
  })

  it.each([
    'https://evil.example/',
    'http:/evil.example',
    'javascript:alert(1)',
    '//evil.example/path',
    '/\\evil.example',
    '\\\\evil.example',
    '/..//evil.example',
    '/upload\nLocation: x',
    'upload',
  ])('rejects %s', (value) => {
    expect(sanitizeReturnTo(value, '/')).toBe('/')
  })

  it('never returns to the login page itself', () => {
    expect(sanitizeReturnTo('/login', '/')).toBe('/')
    expect(sanitizeReturnTo('/login/?returnTo=/upload', '/')).toBe('/')
    expect(sanitizeReturnTo('/app/login', '/app/')).toBe('/app/')
  })

  it('stays under the base path', () => {
    expect(sanitizeReturnTo('/app/upload', '/app/')).toBe('/app/upload')
    expect(sanitizeReturnTo('/app', '/app')).toBe('/app')
    expect(sanitizeReturnTo('/other/upload', '/app/')).toBe('/app/')
    expect(sanitizeReturnTo('/application', '/app/')).toBe('/app/')
  })
})

describe('resolveReturnTo', () => {
  it('restores the fragment kept in sessionStorage when it matches the query', () => {
    expect(resolveReturnTo('/download/abc', '/download/abc#k3y', '/')).toBe('/download/abc#k3y')
  })

  it('ignores a stored target that does not match the query', () => {
    expect(resolveReturnTo('/upload', '/download/abc#k3y', '/')).toBe('/upload')
  })

  it('validates both values', () => {
    expect(resolveReturnTo('//evil.example', '//evil.example#x', '/')).toBe('/')
    expect(resolveReturnTo(null, null, '/')).toBe('/')
  })
})

describe('helpers', () => {
  it('strips the fragment', () => {
    expect(stripHash('/download/abc#key')).toBe('/download/abc')
    expect(stripHash('/upload?x=1')).toBe('/upload?x=1')
  })

  it('detects the login page', () => {
    expect(isLoginPath('/login', '/')).toBe(true)
    expect(isLoginPath('/login/', '/')).toBe(true)
    expect(isLoginPath('/app/login', '/app/')).toBe(true)
    expect(isLoginPath('/login-help', '/')).toBe(false)
  })

  it('converts app paths to router paths', () => {
    expect(toRouterPath('/upload', '/')).toBe('/upload')
    expect(toRouterPath('/app/upload?x=1#k', '/app/')).toBe('/upload?x=1#k')
    expect(toRouterPath('/app/', '/app/')).toBe('/')
    expect(toRouterPath('/app', '/app/')).toBe('/')
  })
})
