import { AxiosError, AxiosHeaders } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

// The default API pulls the shared axios instance, which reads window.__config at load time.
vi.mock('@/services/authApi', () => ({ authApi: {} }))

import {
  RETURN_TO_STORAGE_KEY,
  SESSION_STORAGE_KEY,
  SimpleAuthClient,
  type SimpleAuthApi,
} from './SimpleAuthClient'

const NOW = new Date('2026-12-15T10:00:00Z').getTime()

function base64Url(value: string): string {
  return btoa(value).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

function token(roles: string[] = ['admin'], name = 'admin'): string {
  const payload = {
    sub: '469db327-dd5c-311a-bf23-28d2ff35d128',
    preferred_username: name,
    email: 'admin@se2eend.local',
    email_verified: true,
    realm_access: { roles },
    auth_time: NOW / 1000,
  }
  return `${base64Url('{"alg":"HS256"}')}.${base64Url(JSON.stringify(payload))}.sig`
}

function httpError(status: number): AxiosError {
  const headers = new AxiosHeaders()
  return new AxiosError('Request failed', 'ERR_BAD_REQUEST', undefined, undefined, {
    status, statusText: '', headers, config: { headers }, data: {},
  })
}

function networkError(): AxiosError {
  return new AxiosError('Network Error', 'ERR_NETWORK')
}

function setup(api: Partial<SimpleAuthApi> = {}) {
  const fullApi: SimpleAuthApi = {
    login: vi.fn().mockResolvedValue({ token: token(), expiresIn: 3600 }),
    refresh: vi.fn().mockResolvedValue({ token: token(['admin'], 'refreshed'), expiresIn: 3600 }),
    ...api,
  }
  const navigate = vi.fn<(url: string) => void>()
  const client = new SimpleAuthClient({ api: fullApi, basePath: '/', storage: window.sessionStorage, navigate })
  return { client, api: fullApi, navigate }
}

function store(session: { token: string; expiresAt: number }) {
  window.sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session))
}

beforeEach(() => {
  vi.useFakeTimers()
  vi.setSystemTime(NOW)
  window.sessionStorage.clear()
  vi.spyOn(console, 'warn').mockImplementation(() => undefined)
})

afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
})

describe('SimpleAuthClient — storage', () => {
  it('starts signed out without a stored session', async () => {
    const { client } = setup()
    await client.init()
    expect(client.getState()).toMatchObject({ initialized: true, authenticated: false, user: null })
    expect(await client.getToken()).toBeUndefined()
  })

  it('signs in and keeps the token in sessionStorage', async () => {
    const { client, api } = setup()
    await client.init()
    const listener = vi.fn()
    client.subscribe(listener)

    await client.signIn('admin', 'secret')

    expect(api.login).toHaveBeenCalledWith('admin', 'secret')
    expect(listener).toHaveBeenCalled()
    const stored = JSON.parse(window.sessionStorage.getItem(SESSION_STORAGE_KEY) ?? '{}')
    expect(stored).toEqual({ token: token(), expiresAt: NOW + 3600_000 })
    expect(await client.getToken()).toBe(token())
  })

  it('reads the user, roles and admin flag from the token', async () => {
    const { client } = setup()
    await client.signIn('admin', 'secret')
    expect(client.getState()).toMatchObject({
      authenticated: true,
      roles: ['admin'],
      isAdmin: true,
      user: { id: '469db327-dd5c-311a-bf23-28d2ff35d128', username: 'admin', email: 'admin@se2eend.local', emailVerified: true },
    })
  })

  it('is not admin without the admin role', async () => {
    const { client } = setup({ login: vi.fn().mockResolvedValue({ token: token(['user']), expiresIn: 3600 }) })
    await client.signIn('admin', 'secret')
    expect(client.isAdmin).toBe(false)
    expect(client.roles).toEqual(['user'])
  })

  it('propagates a rejected sign-in and stays signed out', async () => {
    const { client } = setup({ login: vi.fn().mockRejectedValue(httpError(401)) })
    await client.init()
    await expect(client.signIn('admin', 'wrong')).rejects.toBeInstanceOf(AxiosError)
    expect(client.authenticated).toBe(false)
    expect(window.sessionStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
  })

  it('restores the session after a reload', async () => {
    store({ token: token(), expiresAt: NOW + 600_000 })
    const { client, api } = setup()
    await client.init()
    expect(client.authenticated).toBe(true)
    expect(api.refresh).not.toHaveBeenCalled()
  })

  it('drops an expired or malformed stored session', async () => {
    store({ token: token(), expiresAt: NOW - 1 })
    const expired = setup()
    await expired.client.init()
    expect(expired.client.authenticated).toBe(false)
    expect(window.sessionStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()

    window.sessionStorage.setItem(SESSION_STORAGE_KEY, '{not json')
    const malformed = setup()
    await malformed.client.init()
    expect(malformed.client.authenticated).toBe(false)

    store({ token: 'opaque', expiresAt: NOW + 600_000 })
    const opaque = setup()
    await opaque.client.init()
    expect(opaque.client.authenticated).toBe(false)
  })
})

describe('SimpleAuthClient — refresh', () => {
  it('refreshes at init when the token expires soon', async () => {
    store({ token: token(), expiresAt: NOW + 10_000 })
    const { client, api } = setup()
    await client.init()
    expect(api.refresh).toHaveBeenCalledWith(token())
    expect(client.user?.username).toBe('refreshed')
  })

  it('refreshes before use when the token expires within 30 s, once for concurrent calls', async () => {
    const { client, api } = setup({ login: vi.fn().mockResolvedValue({ token: token(), expiresIn: 60 }) })
    await client.signIn('admin', 'secret')
    vi.setSystemTime(NOW + 40_000)

    const [a, b] = await Promise.all([client.getToken(), client.getToken()])

    expect(api.refresh).toHaveBeenCalledTimes(1)
    expect(a).toBe(token(['admin'], 'refreshed'))
    expect(b).toBe(a)
    expect(JSON.parse(window.sessionStorage.getItem(SESSION_STORAGE_KEY) ?? '{}').expiresAt).toBe(NOW + 40_000 + 3600_000)
  })

  it('refreshes on a timer, 30 s before expiry', async () => {
    const { client, api } = setup({ login: vi.fn().mockResolvedValue({ token: token(), expiresIn: 120 }) })
    await client.signIn('admin', 'secret')
    await vi.advanceTimersByTimeAsync(89_000)
    expect(api.refresh).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(1_000)
    expect(api.refresh).toHaveBeenCalledTimes(1)
    expect(client.user?.username).toBe('refreshed')
  })

  it('ends the session when the backend rejects the refresh', async () => {
    const { client, navigate } = setup({
      login: vi.fn().mockResolvedValue({ token: token(), expiresIn: 60 }),
      refresh: vi.fn().mockRejectedValue(httpError(401)),
    })
    await client.signIn('admin', 'secret')
    vi.setSystemTime(NOW + 40_000)

    expect(await client.getToken()).toBeUndefined()
    expect(client.getState()).toMatchObject({ initialized: true, authenticated: false })
    expect(window.sessionStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
    // The app (App.tsx) then sends the user to the login page.
    expect(navigate).not.toHaveBeenCalled()
  })

  it('keeps a still-valid token on a network error, then ends the session at expiry', async () => {
    const { client } = setup({
      login: vi.fn().mockResolvedValue({ token: token(), expiresIn: 60 }),
      refresh: vi.fn().mockRejectedValue(networkError()),
    })
    await client.signIn('admin', 'secret')
    vi.setSystemTime(NOW + 40_000)

    expect(await client.getToken()).toBe(token())
    expect(client.authenticated).toBe(true)

    await vi.advanceTimersByTimeAsync(20_000)
    expect(client.authenticated).toBe(false)
  })
})

describe('SimpleAuthClient — login and logout', () => {
  it('navigates to the login page, keeping the fragment out of the URL', async () => {
    const { client, navigate } = setup()
    window.history.replaceState(null, '', '/download/abc?x=1#s3cr3t-key')

    await client.login()

    expect(navigate).toHaveBeenCalledWith(`/login?returnTo=${encodeURIComponent('/download/abc?x=1')}`)
    expect(navigate.mock.calls[0][0]).not.toContain('s3cr3t')
    expect(window.sessionStorage.getItem(RETURN_TO_STORAGE_KEY)).toBe('/download/abc?x=1#s3cr3t-key')
    expect(client.takeReturnTo('/download/abc?x=1')).toBe('/download/abc?x=1#s3cr3t-key')
    expect(window.sessionStorage.getItem(RETURN_TO_STORAGE_KEY)).toBeNull()
  })

  it('uses the given return target and the base path', async () => {
    const navigate = vi.fn<(url: string) => void>()
    const client = new SimpleAuthClient({ api: setup().api, basePath: '/app', navigate })
    await client.login('/app/upload')
    expect(navigate).toHaveBeenCalledWith('/app/login?returnTo=%2Fapp%2Fupload')
  })

  it('rejects an external return target', () => {
    const { client } = setup()
    expect(client.takeReturnTo('https://evil.example')).toBe('/')
  })

  it('clears the token and goes back to the home page on logout', async () => {
    const { client, api, navigate } = setup({ login: vi.fn().mockResolvedValue({ token: token(), expiresIn: 120 }) })
    await client.signIn('admin', 'secret')
    window.sessionStorage.setItem(RETURN_TO_STORAGE_KEY, '/upload')

    await client.logout()

    expect(window.sessionStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
    expect(window.sessionStorage.getItem(RETURN_TO_STORAGE_KEY)).toBeNull()
    expect(await client.getToken()).toBeUndefined()
    expect(navigate).toHaveBeenCalledWith('/')
    // The refresh timer is cancelled.
    await vi.advanceTimersByTimeAsync(200_000)
    expect(api.refresh).not.toHaveBeenCalled()
  })
})
