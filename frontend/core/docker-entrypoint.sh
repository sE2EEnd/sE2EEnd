#!/bin/sh
set -e

cat > /usr/share/nginx/html/config.js << EOF
window.__config = {
  authMode: "${AUTH_MODE:-oidc}",
  oidcAuthority: "${OIDC_AUTHORITY:-}",
  oidcClientId: "${OIDC_CLIENT_ID:-}",
  oidcScope: "${OIDC_SCOPE:-}",
  oidcRolesClaim: "${OIDC_ROLES_CLAIM:-}",
  oidcAdminRole: "${OIDC_ADMIN_ROLE:-}",
  keycloakUrl: "${KEYCLOAK_URL:-}",
  keycloakRealm: "${KEYCLOAK_REALM:-}",
  keycloakClientId: "${KEYCLOAK_CLIENT_ID:-}"
};
EOF

BACKEND_URL="${BACKEND_URL:-http://backend:8081}" \
  envsubst '${BACKEND_URL}' \
  < /etc/nginx/conf.d/default.conf.template \
  > /etc/nginx/conf.d/default.conf

exec nginx -g "daemon off;"
