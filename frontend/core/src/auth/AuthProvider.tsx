import type { ReactNode } from 'react';
import { AuthContext } from './AuthContext';
import type { AuthClient } from './types';

interface AuthProviderProps {
  client: AuthClient;
  children: ReactNode;
}

export function AuthProvider({ client, children }: AuthProviderProps) {
  return <AuthContext.Provider value={client}>{children}</AuthContext.Provider>;
}
