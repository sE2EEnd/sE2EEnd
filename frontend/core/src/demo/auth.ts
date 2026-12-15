import type { AuthClient, AuthState } from '@/auth/types';

const demoState: AuthState = Object.freeze({
  initialized: true,
  authenticated: true,
  user: {
    id: 'demo',
    username: 'demo',
    givenName: 'Demo',
    email: 'demo@se2eend.local',
    emailVerified: true,
    authTime: Math.floor(Date.now() / 1000),
  },
  roles: ['admin'],
  isAdmin: true,
  error: null,
}) as AuthState;

/** Always signed in as an admin; the demo backend (fetch/axios adapters) ignores the token. */
export const demoAuthClient: AuthClient = {
  authenticated: true,
  user: demoState.user,
  roles: demoState.roles,
  isAdmin: true,
  init: () => Promise.resolve(),
  getToken: () => Promise.resolve('demo-token'),
  login: () => Promise.resolve(),
  logout: () => { window.location.reload(); return Promise.resolve(); },
  getState: () => demoState,
  subscribe: () => () => undefined,
};
