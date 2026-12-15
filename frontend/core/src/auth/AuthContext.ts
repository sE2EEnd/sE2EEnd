import { createContext } from 'react';
import type { AuthClient } from './types';

export const AuthContext = createContext<AuthClient | null>(null);
