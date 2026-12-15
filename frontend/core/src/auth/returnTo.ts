/** Login page of the simple authentication mode, relative to the app base path. */
export const LOGIN_PATH = 'login';

/** Base origin used to parse paths; never compared to the real origin. */
const PARSE_ORIGIN = 'http://return-to.invalid';

/** Normalizes a base path to the `/…/` form (`/`, `/app/`). */
export function normalizeBasePath(basePath: string): string {
  const withLeading = basePath.startsWith('/') ? basePath : `/${basePath}`;
  return withLeading.endsWith('/') ? withLeading : `${withLeading}/`;
}

function hasControlCharacter(value: string): boolean {
  for (let i = 0; i < value.length; i++) {
    const code = value.charCodeAt(i);
    if (code < 0x20 || code === 0x7f) return true;
  }
  return false;
}

/** `true` for the login page itself (with or without a trailing slash). */
export function isLoginPath(pathname: string, basePath: string): boolean {
  const login = `${normalizeBasePath(basePath)}${LOGIN_PATH}`;
  return pathname === login || pathname === `${login}/`;
}

/**
 * Validates a post-login target: only same-origin paths under the app base path are accepted,
 * anything else (absolute or protocol-relative URL, backslash tricks, the login page itself)
 * yields the base path. Prevents an open redirect through `/login?returnTo=…`.
 */
export function sanitizeReturnTo(value: string | null | undefined, basePath: string): string {
  const base = normalizeBasePath(basePath);
  if (!value || !value.startsWith('/') || value.startsWith('//')) return base;
  if (value.includes('\\') || hasControlCharacter(value)) return base;

  let url: URL;
  try {
    url = new URL(value, PARSE_ORIGIN);
  } catch {
    return base;
  }
  // `/..//evil.example` normalizes to `//evil.example`: check the normalized path too.
  if (url.origin !== PARSE_ORIGIN || url.pathname.startsWith('//')) return base;

  const underBase = url.pathname === base.slice(0, -1) || url.pathname.startsWith(base);
  if (!underBase || isLoginPath(url.pathname, base)) return base;
  return `${url.pathname}${url.search}${url.hash}`;
}

/** The target without its `#fragment`, which may hold a decryption key. */
export function stripHash(target: string): string {
  const index = target.indexOf('#');
  return index === -1 ? target : target.slice(0, index);
}

/**
 * Post-login target. The `returnTo` query parameter never carries the `#fragment` (it would reach
 * the server in the request line); the full target, fragment included, is kept in sessionStorage
 * and only used when it matches the query parameter.
 */
export function resolveReturnTo(query: string | null, pending: string | null, basePath: string): string {
  const target = sanitizeReturnTo(query, basePath);
  if (pending) {
    const full = sanitizeReturnTo(pending, basePath);
    if (stripHash(full) === stripHash(target)) return full;
  }
  return target;
}

/** Converts an absolute app path to a router path (relative to the router's basename). */
export function toRouterPath(target: string, basePath: string): string {
  const base = normalizeBasePath(basePath);
  if (base === '/') return target;
  const rest = target.slice(base.length - 1);
  return rest.startsWith('/') ? rest : `/${rest}`;
}
