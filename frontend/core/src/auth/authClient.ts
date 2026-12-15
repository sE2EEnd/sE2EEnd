import type { AuthClient } from './types';

let current: AuthClient | null = null;

/** Registers the application's auth client. Called once, at boot. */
export function setAuthClient(client: AuthClient): void {
  current = client;
}

/** The application's auth client, for code outside React (HTTP clients). */
export function getAuthClient(): AuthClient {
  if (!current) throw new Error('Auth client not initialized');
  return current;
}

/** Bearer token for API calls, or `undefined` when signed out (or before boot). */
export async function getAccessToken(): Promise<string | undefined> {
  return current ? current.getToken() : undefined;
}
