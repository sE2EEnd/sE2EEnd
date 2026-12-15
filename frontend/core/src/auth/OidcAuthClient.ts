import { ErrorResponse, UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';
import type { AuthConfig } from '@/config';
import { buildUser, decodeJwtPayload, readRolesClaim, resolveRoles } from './claims';
import { ANONYMOUS_STATE, type AuthClient, type AuthState, type AuthUser } from './types';

/** Route the identity provider redirects to after login, relative to the app base path. */
export const CALLBACK_PATH = 'auth/callback';
/** Access tokens expiring within this delay are refreshed before use. */
const REFRESH_MARGIN_SECONDS = 30;

interface LoginState {
  returnTo: string;
}

function isLoginState(value: unknown): value is LoginState {
  return value !== null && typeof value === 'object' && typeof (value as LoginState).returnTo === 'string';
}

/**
 * Authorization code flow with PKCE (oidc-client-ts), for any OpenID Connect provider.
 *
 * Tokens live in sessionStorage: a page reload keeps the session without a round trip to the
 * provider, while closing the tab drops them. A new tab goes through a login redirect, which the
 * provider's SSO session completes without asking for credentials.
 */
export class OidcAuthClient implements AuthClient {
  private readonly manager: UserManager;
  private readonly config: AuthConfig;
  private readonly basePath: string;
  private state: AuthState = ANONYMOUS_STATE;
  private readonly listeners = new Set<() => void>();
  private oidcUser: User | null = null;
  private refreshing: Promise<User | null> | null = null;

  constructor(config: AuthConfig, basePath: string = import.meta.env.BASE_URL) {
    this.config = config;
    this.basePath = basePath.endsWith('/') ? basePath : `${basePath}/`;
    const origin = window.location.origin;
    this.manager = new UserManager({
      authority: config.authority,
      client_id: config.clientId,
      scope: config.scope,
      response_type: 'code',
      redirect_uri: `${origin}${this.basePath}${CALLBACK_PATH}`,
      post_logout_redirect_uri: `${origin}${this.basePath}`,
      userStore: new WebStorageStateStore({ store: window.sessionStorage }),
      stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
      // Renewal is driven by this class so that concurrent refreshes are coalesced.
      automaticSilentRenew: false,
      accessTokenExpiringNotificationTimeInSeconds: REFRESH_MARGIN_SECONDS,
      monitorSession: false,
      loadUserInfo: false,
      // Keep auth_time & co. in the profile (shown on the profile page).
      filterProtocolClaims: false,
    });
    this.manager.events.addAccessTokenExpiring(() => {
      void this.refresh();
    });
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
    if (this.isCallback()) {
      await this.completeLogin();
      return;
    }
    await this.manager.clearStaleState().catch(() => undefined);
    this.oidcUser = await this.manager.getUser();
    if (this.oidcUser && this.expiresSoon(this.oidcUser)) {
      await this.refresh();
    }
    this.setUser(this.oidcUser);
  }

  async getToken(): Promise<string | undefined> {
    const user = this.oidcUser;
    if (!user) return undefined;
    if (!this.expiresSoon(user)) return user.access_token;
    const refreshed = await this.refresh();
    if (refreshed) return refreshed.access_token;
    // Refresh failed for a transient reason: the current token may still be usable.
    return user.expired ? undefined : user.access_token;
  }

  async login(returnTo?: string): Promise<void> {
    const target = returnTo ?? `${window.location.pathname}${window.location.search}${window.location.hash}`;
    // The state is kept in sessionStorage; only its random id is sent to the provider, so a
    // decryption key in the URL fragment never leaves the browser.
    const state: LoginState = { returnTo: target };
    await this.manager.signinRedirect({ state });
  }

  async logout(): Promise<void> {
    const { origin, pathname, search } = window.location;
    try {
      await this.manager.signoutRedirect({ post_logout_redirect_uri: `${origin}${pathname}${search}` });
    } catch (error) {
      // Provider without an end_session_endpoint: end the session locally.
      console.warn('[auth] Provider logout failed, signing out locally', error);
      await this.manager.removeUser();
      this.setUser(null);
      window.location.assign(`${origin}${this.basePath}`);
    }
  }

  private isCallback(): boolean {
    return window.location.pathname === `${this.basePath}${CALLBACK_PATH}`;
  }

  private async completeLogin(): Promise<void> {
    try {
      const user = await this.manager.signinRedirectCallback();
      window.history.replaceState(null, '', this.safeReturnTo(user.state));
      this.setUser(user);
    } catch (error) {
      console.error('[auth] Login callback failed', error);
      window.history.replaceState(null, '', this.basePath);
      const message = error instanceof Error ? error.message : String(error);
      this.setUser(null, message);
    }
  }

  /** Only same-origin paths under the app base path are accepted as a return target. */
  private safeReturnTo(state: unknown): string {
    if (!isLoginState(state)) return this.basePath;
    const target = state.returnTo;
    const isLocalPath = target.startsWith('/') && !target.startsWith('//') && !target.startsWith('/\\');
    const underBase = target === this.basePath.slice(0, -1) || target.startsWith(this.basePath);
    if (!isLocalPath || !underBase || target.startsWith(`${this.basePath}${CALLBACK_PATH}`)) {
      return this.basePath;
    }
    return target;
  }

  private expiresSoon(user: User): boolean {
    return user.expires_in !== undefined && user.expires_in < REFRESH_MARGIN_SECONDS;
  }

  /** Refreshes the tokens; concurrent calls share the same request. */
  private refresh(): Promise<User | null> {
    if (!this.refreshing) {
      this.refreshing = this.doRefresh().finally(() => { this.refreshing = null; });
    }
    return this.refreshing;
  }

  private async doRefresh(): Promise<User | null> {
    try {
      const user = await this.manager.signinSilent();
      this.setUser(user);
      return user;
    } catch (error) {
      console.warn('[auth] Token refresh failed', error);
      const current = this.oidcUser;
      // The provider rejected the refresh (session ended, refresh token expired or revoked), or
      // the token is already expired: drop the session so that the app sends the user back to
      // the login page. Otherwise (e.g. a network glitch) keep the still-valid token.
      if (error instanceof ErrorResponse || !current || current.expired) {
        await this.manager.removeUser();
        this.setUser(null);
      }
      return null;
    }
  }

  private setUser(user: User | null, error: string | null = null): void {
    this.oidcUser = user;
    if (!user) {
      this.state = { ...ANONYMOUS_STATE, initialized: true, error };
    } else {
      const accessClaims = decodeJwtPayload(user.access_token);
      const { roles, isAdmin } = resolveRoles(readRolesClaim(accessClaims, this.config.rolesClaim), this.config.adminRole);
      this.state = {
        initialized: true,
        authenticated: true,
        user: buildUser(user.profile, accessClaims),
        roles,
        isAdmin,
        error: null,
      };
    }
    this.listeners.forEach((listener) => listener());
  }
}
