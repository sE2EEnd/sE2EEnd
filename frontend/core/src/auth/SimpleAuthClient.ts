import { isAxiosError } from 'axios';
import { authApi, type AuthTokenResponse } from '@/services/authApi';
import { buildUser, decodeJwtPayload, readRolesClaim, resolveRoles } from './claims';
import { LOGIN_PATH, normalizeBasePath, resolveReturnTo, stripHash } from './returnTo';
import { ANONYMOUS_STATE, type AuthClient, type AuthState, type AuthUser } from './types';

/** sessionStorage key of the current session (token and local expiry time). */
export const SESSION_STORAGE_KEY = 'se2eend.simpleAuth.session';
/** sessionStorage key of the full post-login target (with its `#fragment`). */
export const RETURN_TO_STORAGE_KEY = 'se2eend.simpleAuth.returnTo';
/** Tokens expiring within this delay are refreshed before use. */
const REFRESH_MARGIN_SECONDS = 30;
/** Claim and role set by the backend's built-in login (SimpleAuthService). */
const ROLES_CLAIM = 'realm_access.roles';
const ADMIN_ROLE = 'admin';

/** Backend calls of the simple mode; injectable for tests. */
export interface SimpleAuthApi {
  login(username: string, password: string): Promise<AuthTokenResponse>;
  refresh(token: string): Promise<AuthTokenResponse>;
}

interface StoredSession {
  token: string;
  /** Expiry time on the local clock (ms), computed from `expiresIn`: immune to clock skew. */
  expiresAt: number;
}

function isStoredSession(value: unknown): value is StoredSession {
  return value !== null && typeof value === 'object'
    && typeof (value as StoredSession).token === 'string'
    && typeof (value as StoredSession).expiresAt === 'number';
}

export interface SimpleAuthClientOptions {
  api?: SimpleAuthApi;
  basePath?: string;
  storage?: Storage;
  /** Full page navigation. */
  navigate?: (url: string) => void;
}

/**
 * Built-in login of the backend (AUTH_MODE=simple), without any identity provider.
 *
 * The token lives in sessionStorage: a reload keeps the session, closing the tab ends it.
 * It is refreshed through /auth/refresh shortly before it expires; when the backend rejects the
 * refresh, the session ends and the app sends the user back to the login page.
 */
export class SimpleAuthClient implements AuthClient {
  private readonly api: SimpleAuthApi;
  private readonly basePath: string;
  private readonly storage: Storage;
  private readonly navigate: (url: string) => void;
  private state: AuthState = ANONYMOUS_STATE;
  private readonly listeners = new Set<() => void>();
  private session: StoredSession | null = null;
  private refreshing: Promise<StoredSession | null> | null = null;
  private timer: ReturnType<typeof setTimeout> | null = null;

  constructor(options: SimpleAuthClientOptions = {}) {
    this.api = options.api ?? authApi;
    this.basePath = normalizeBasePath(options.basePath ?? import.meta.env.BASE_URL);
    this.storage = options.storage ?? window.sessionStorage;
    this.navigate = options.navigate ?? ((url) => window.location.assign(url));
  }

  get authenticated(): boolean { return this.state.authenticated; }
  get user(): AuthUser | null { return this.state.user; }
  get roles(): string[] { return this.state.roles; }
  get isAdmin(): boolean { return this.state.isAdmin; }

  getState = (): AuthState => this.state;

  subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => { this.listeners.delete(listener); };
  };

  async init(): Promise<void> {
    const stored = this.readSession();
    if (!stored || stored.expiresAt <= Date.now()) {
      this.clearSession();
      return;
    }
    this.setSession(stored);
    if (this.expiresSoon(stored)) {
      await this.refresh();
    }
  }

  async getToken(): Promise<string | undefined> {
    const session = this.session;
    if (!session) return undefined;
    if (!this.expiresSoon(session)) return session.token;
    const refreshed = await this.refresh();
    if (refreshed) return refreshed.token;
    // Refresh failed for a transient reason: the current token may still be usable.
    return this.session && this.session.expiresAt > Date.now() ? this.session.token : undefined;
  }

  /** Sends the user to the login page; once signed in, comes back to `returnTo` (default: current page). */
  login(returnTo?: string): Promise<void> {
    const { pathname, search, hash } = window.location;
    const target = returnTo ?? `${pathname}${search}${hash}`;
    // The fragment may hold a decryption key: it stays in sessionStorage, never in the URL.
    this.storage.setItem(RETURN_TO_STORAGE_KEY, target);
    this.navigate(`${this.basePath}${LOGIN_PATH}?returnTo=${encodeURIComponent(stripHash(target))}`);
    return Promise.resolve();
  }

  /**
   * Checks the credentials with the backend and starts the session.
   * Rejects with the Axios error on failure (401: wrong credentials, 429: too many attempts).
   */
  async signIn(username: string, password: string): Promise<void> {
    const response = await this.api.login(username, password);
    this.setSession(this.toSession(response));
  }

  /** Post-login target for the `returnTo` query parameter, validated. Consumes the stored target. */
  takeReturnTo(query: string | null): string {
    const pending = this.storage.getItem(RETURN_TO_STORAGE_KEY);
    this.storage.removeItem(RETURN_TO_STORAGE_KEY);
    return resolveReturnTo(query, pending, this.basePath);
  }

  logout(): Promise<void> {
    // The page is left right away: the state is not published, so that the app does not start
    // a login redirect to the current page in the meantime.
    this.cancelTimer();
    this.session = null;
    this.storage.removeItem(SESSION_STORAGE_KEY);
    this.storage.removeItem(RETURN_TO_STORAGE_KEY);
    this.navigate(this.basePath);
    return Promise.resolve();
  }

  private expiresSoon(session: StoredSession): boolean {
    return session.expiresAt - Date.now() < REFRESH_MARGIN_SECONDS * 1000;
  }

  /** Refreshes the token; concurrent calls share the same request. */
  private refresh(): Promise<StoredSession | null> {
    if (!this.refreshing) {
      this.refreshing = this.doRefresh().finally(() => { this.refreshing = null; });
    }
    return this.refreshing;
  }

  private async doRefresh(): Promise<StoredSession | null> {
    const current = this.session;
    if (!current) return null;
    try {
      const session = this.toSession(await this.api.refresh(current.token));
      this.setSession(session);
      return session;
    } catch (error) {
      console.warn('[auth] Token refresh failed', error);
      if (this.session !== current) return this.session;
      // The backend rejected the refresh (token expired, secret rotated...), or the token is
      // already expired: end the session. Otherwise (e.g. a network glitch) keep the still-valid
      // token until it expires.
      if ((isAxiosError(error) && error.response) || current.expiresAt <= Date.now()) {
        this.clearSession();
      } else {
        this.schedule(current.expiresAt - Date.now(), () => this.clearSession());
      }
      return null;
    }
  }

  private toSession(response: AuthTokenResponse): StoredSession {
    return { token: response.token, expiresAt: Date.now() + response.expiresIn * 1000 };
  }

  private readSession(): StoredSession | null {
    const raw = this.storage.getItem(SESSION_STORAGE_KEY);
    if (!raw) return null;
    try {
      const value: unknown = JSON.parse(raw);
      return isStoredSession(value) ? value : null;
    } catch {
      return null;
    }
  }

  private setSession(session: StoredSession): void {
    const claims = decodeJwtPayload(session.token);
    if (!claims) {
      console.warn('[auth] Malformed token, ending the session');
      this.clearSession();
      return;
    }
    this.session = session;
    this.storage.setItem(SESSION_STORAGE_KEY, JSON.stringify(session));
    const { roles, isAdmin } = resolveRoles(readRolesClaim(claims, ROLES_CLAIM), ADMIN_ROLE);
    this.schedule(session.expiresAt - Date.now() - REFRESH_MARGIN_SECONDS * 1000, () => { void this.refresh(); });
    this.publish({
      initialized: true,
      authenticated: true,
      user: buildUser(claims, null),
      roles,
      isAdmin,
      error: null,
    });
  }

  private clearSession(): void {
    this.cancelTimer();
    this.session = null;
    this.storage.removeItem(SESSION_STORAGE_KEY);
    this.publish({ ...ANONYMOUS_STATE, initialized: true });
  }

  private schedule(delayMs: number, task: () => void): void {
    this.cancelTimer();
    this.timer = setTimeout(() => {
      this.timer = null;
      task();
    }, Math.max(0, delayMs));
  }

  private cancelTimer(): void {
    if (this.timer !== null) {
      clearTimeout(this.timer);
      this.timer = null;
    }
  }

  private publish(state: AuthState): void {
    this.state = state;
    this.listeners.forEach((listener) => listener());
  }
}
