/** The signed-in user, as read from the identity provider's tokens. */
export interface AuthUser {
  /** Stable subject identifier (`sub`). */
  id: string;
  /** Login name (`preferred_username`, falls back to `sub`). */
  username: string;
  /** Full display name (`name`), if provided. */
  name?: string;
  /** First name (`given_name`), if provided. */
  givenName?: string;
  email?: string;
  emailVerified?: boolean;
  /** Time of the authentication, in seconds since the epoch (`auth_time`). */
  authTime?: number;
}

/** Immutable snapshot of the authentication state, replaced on every change. */
export interface AuthState {
  /** `false` until the client has restored (or failed to restore) the session. */
  initialized: boolean;
  authenticated: boolean;
  user: AuthUser | null;
  roles: string[];
  isAdmin: boolean;
  /** Set when the redirect back from the identity provider could not be processed. */
  error: string | null;
}

export const ANONYMOUS_STATE: AuthState = Object.freeze({
  initialized: false,
  authenticated: false,
  user: null,
  roles: [],
  isAdmin: false,
  error: null,
}) as AuthState;

/** Provider-agnostic authentication client used by the whole application. */
export interface AuthClient {
  readonly authenticated: boolean;
  readonly user: AuthUser | null;
  readonly roles: string[];
  readonly isAdmin: boolean;

  /** Restores the session (or completes a login redirect). Must be called once, at boot. */
  init(): Promise<void>;
  /** Returns a valid access token, refreshing it first if it expires within 30 seconds. */
  getToken(): Promise<string | undefined>;
  /** Redirects to the identity provider; once signed in, comes back to `returnTo` (default: current page). */
  login(returnTo?: string): Promise<void>;
  /** Ends the session locally and at the identity provider. */
  logout(): Promise<void>;

  getState(): AuthState;
  subscribe(listener: () => void): () => void;
}
