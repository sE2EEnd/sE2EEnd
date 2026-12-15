import { useContext, useSyncExternalStore } from 'react';
import { AuthContext } from './AuthContext';
import type { AuthState } from './types';

export interface UseAuthResult extends AuthState {
  login: (returnTo?: string) => Promise<void>;
  logout: () => Promise<void>;
  getToken: () => Promise<string | undefined>;
}

/** Current authentication state; re-renders on login, token refresh and logout. */
export function useAuth(): UseAuthResult {
  const client = useContext(AuthContext);
  if (!client) throw new Error('useAuth must be used within an AuthProvider');
  const state = useSyncExternalStore(client.subscribe, client.getState);
  return {
    ...state,
    login: (returnTo) => client.login(returnTo),
    logout: () => client.logout(),
    getToken: () => client.getToken(),
  };
}
