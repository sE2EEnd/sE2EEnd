// Runtime configuration — overridden at container startup by docker-entrypoint.sh.
// For the static build (release zip), edit these values to match your deployment.
window.__config = {
  // Backend API base URL; empty = same origin, "/api/v1".
  apiUrl: "",
  // "oidc" (default): sign in with an OpenID Connect provider (settings below).
  // "simple": built-in login of the backend (AUTH_MODE=simple), the oidc* settings are ignored.
  authMode: "oidc",
  // OpenID Connect provider (issuer URL). Its redirect URIs must allow <app URL>/auth/callback.
  oidcAuthority: "http://localhost:8090/realms/se2eend",
  oidcClientId: "se2eend-frontend",
  // Default: "openid profile email".
  oidcScope: "",
  // Dot-separated path to the roles claim in the access token ("groups" when empty).
  oidcRolesClaim: "realm_access.roles",
  // Role granting access to the admin page ("admin" when empty).
  oidcAdminRole: ""
};
