---
sidebar_position: 3
---

# Authentication

> Version française : [Authentification](./authentication-fr)

sE2EEnd does not manage user accounts itself. Two modes, selected with `AUTH_MODE` (the same variable feeds the backend and the frontend, so they cannot disagree):

| | OIDC (default) | Simple |
|---|---|---|
| `AUTH_MODE` | `oidc` (or empty) | `simple` |
| Who signs users in | Your OpenID Connect provider: Keycloak, Authentik, Pocket ID, Zitadel... | sE2EEnd itself |
| Users | Many, managed in the provider | **One** administrator |
| SSO, LDAP, MFA | Whatever your provider offers | No |
| Compose file | `compose.yml` | `compose.simple.yml` |
| Good for | Teams, any real deployment | A personal instance, not exposed to the internet |

`compose.yml` still ships a **bundled Keycloak**, so that `docker compose up` works out of the box. It is **deprecated**: it will leave `compose.yml` in 2.0. See [Bundled Keycloak (deprecated)](#bundled-keycloak-deprecated).

:::danger Switching provider or mode hides the transfer history
Each transfer belongs to the user id of its owner. That id comes from the identity provider: users of two different providers, and the simple-mode administrator, all have different ids. After switching, existing transfers no longer appear in anyone's dashboard. They are still stored, their links still work, and they still expire normally.

Pointing `OIDC_*` at the **same** Keycloak that `KEYCLOAK_*` used keeps the ids: nothing disappears.
:::

## OIDC mode

Any provider that issues **JWT access tokens** works. On the provider side, create:

- a **public** client (no client secret), with **PKCE** (S256), authorization code flow;
- the redirect URI `<app URL>/auth/callback`, e.g. `https://share.example.com/auth/callback` (see [Redirect URI](#redirect-uri));
- the post-logout redirect URI `<app URL>/` if your provider asks for one;
- a claim carrying the user's roles or groups **in the access token**, `groups` by default;
- a group or role named `admin` (or the value of `OIDC_ADMIN_ROLE`) for administrators.

Then, in `.env`:

| Variable | Required | Default | Description |
|---|---|---|---|
| `OIDC_ISSUER_URI` | **Yes** | | Issuer URL, exactly as in the `iss` claim of the tokens. Feeds both the backend and the frontend. |
| `OIDC_CLIENT_ID` | **Yes** in practice | `se2eend-frontend` | Client ID of the public client |
| `OIDC_SCOPE` | No | `openid profile email` | Scopes requested at sign-in. Add `offline_access` to get a refresh token (see [Refresh token](#refresh-token)). |
| `OIDC_ROLES_CLAIM` | No | `groups` | Dot-separated path to the roles claim in the access token, e.g. `realm_access.roles` |
| `OIDC_ADMIN_ROLE` | No | `admin` | Role (or group) that grants access to the admin page |
| `OIDC_JWK_SET_URI` | No | discovered | JWK set URI, only if the backend cannot reach `<issuer>/.well-known/openid-configuration` |
| `OIDC_AUTHORITY` | No | `OIDC_ISSUER_URI` | Issuer URL used by the browser, only if it differs from the backend's |

**One issuer, two names.** The backend calls it `OIDC_ISSUER_URI`, the frontend `OIDC_AUTHORITY` (the name used by OIDC client libraries). `compose.yml` feeds both from `OIDC_ISSUER_URI`, so you set it once. Set `OIDC_AUTHORITY` only to give the browser a different URL.

Copy the issuer from the provider's discovery document, `<issuer>/.well-known/openid-configuration` (field `issuer`). A missing or extra trailing slash is enough to break token validation.

:::note
Until 2.0, `compose.yml` starts the bundled Keycloak even when you use another provider. It is simply unused.
:::

### Keycloak

```dotenv
OIDC_ISSUER_URI=https://auth.example.com/realms/se2eend
OIDC_CLIENT_ID=se2eend-frontend
OIDC_ROLES_CLAIM=realm_access.roles
OIDC_ADMIN_ROLE=admin
```

Keycloak puts realm roles in `realm_access.roles`, not in `groups`: set `OIDC_ROLES_CLAIM` accordingly. It issues a refresh token by default, no need for `offline_access`. The realm shipped in `keycloak/realm-config/` can be imported into your own Keycloak as a starting point.

### Authentik

```dotenv
OIDC_ISSUER_URI=https://authentik.example.com/application/o/se2eend/
OIDC_CLIENT_ID=<client ID of the provider>
OIDC_SCOPE=openid profile email offline_access
OIDC_ROLES_CLAIM=groups
OIDC_ADMIN_ROLE=admin
```

The issuer is the URL of the application's provider (trailing slash included): check it in the discovery document. Members of the `admin` group get the admin page, provided the `groups` claim is in the access token.

### Pocket ID

```dotenv
OIDC_ISSUER_URI=https://id.example.com
OIDC_CLIENT_ID=<client ID>
OIDC_SCOPE=openid profile email offline_access
OIDC_ROLES_CLAIM=groups
OIDC_ADMIN_ROLE=admin
```

Mark the client as public (PKCE). Members of the `admin` group get the admin page, provided the `groups` claim is in the access token.

### Other providers

Same parameters: issuer, public client with PKCE, redirect URI, roles claim in the access token, and `offline_access` if the provider only issues refresh tokens for that scope.

## Simple mode

One built-in administrator, no identity provider. Use the dedicated Compose file.

Requires sE2EEnd 1.6 or later. Until 1.6.0 is released, add `SE2EEND_VERSION=next` to `.env` (after the `printf` below, which overwrites the file: `echo SE2EEND_VERSION=next >> .env`). `SE2EEND_VERSION` selects the tag of the sE2EEnd images: `latest` by default, `next` for the latest release candidate, or a precise version such as `1.6.0`.

```bash
curl -fsSLO https://raw.githubusercontent.com/sE2EEnd/sE2EEnd/main/compose.simple.yml
printf 'POSTGRES_PASSWORD=%s\nSIMPLE_AUTH_ADMIN_PASSWORD=%s\nSIMPLE_AUTH_JWT_SECRET=%s\n' \
  "$(openssl rand -hex 24)" "$(openssl rand -base64 18)" "$(openssl rand -base64 48)" > .env
docker compose -f compose.simple.yml up -d
```

Sign in at `http://localhost` with `admin` and the password from `.env` (`grep ADMIN_PASSWORD .env`).

| Variable | Required | Default | Description |
|---|---|---|---|
| `AUTH_MODE` | | | `simple` (already set by `compose.simple.yml`) |
| `SIMPLE_AUTH_ADMIN_PASSWORD` | **Yes** | | Administrator password, at most 72 bytes |
| `SIMPLE_AUTH_JWT_SECRET` | **Yes** | | Signing key of the tokens, at least 32 bytes. Generate it with `openssl rand -base64 48`. |
| `SIMPLE_AUTH_ADMIN_USERNAME` | No | `admin` | Administrator login |
| `SIMPLE_AUTH_ADMIN_EMAIL` | No | `admin@se2eend.local` | Shown on the profile page |
| `SIMPLE_AUTH_ADMIN_USER_ID` | No | derived from the username | Fixed UUID of the administrator. Changing the username without it changes the id, and hides the transfer history. |
| `SIMPLE_AUTH_TOKEN_TTL` | No | `3600` | Token lifetime, in seconds |
| `SE2EEND_VERSION` | No | `latest` | Tag of the sE2EEnd images (`next`, `1.6.0`...) |

The backend refuses to start if a required value is missing or too short, and says which one.

:::warning Limits of the simple mode
- **A single account**, the administrator. There is no way to add users.
- **Anyone can lock the administrator out.** After too many failed sign-ins on the username, the account is blocked for 15 minutes, whoever made the attempts. Keep the instance off the internet, or behind a VPN.
- **Logout does not revoke the token.** A token stays valid until it expires (`SIMPLE_AUTH_TOKEN_TTL`).
- **Changing `SIMPLE_AUTH_JWT_SECRET` signs everybody out.**
:::

## Bundled Keycloak (deprecated)

`compose.yml` starts a Keycloak with a ready-made realm (`se2eend`, users `admin` / `admin` and `demo` / `demo`), configured through the `KEYCLOAK_*` variables of `.env.example`. This is what you get with `cp .env.example .env && docker compose up -d`, and existing 1.5 deployments keep working unchanged. See [Bundled Keycloak](./keycloak) to manage its users.

It is **deprecated**, and so are the `KEYCLOAK_*` variables:

- they are only used when `OIDC_ISSUER_URI` is empty, and the backend logs a warning;
- in 2.0, `compose.yml` will no longer include Keycloak and the `KEYCLOAK_*` variables will be removed.

To prepare, keep the same Keycloak but configure it as any OIDC provider. In `.env`:

```dotenv
OIDC_ISSUER_URI=http://localhost:8090/realms/se2eend    # = KEYCLOAK_EXTERNAL_URL + /realms/ + KEYCLOAK_REALM
OIDC_JWK_SET_URI=http://keycloak:8080/realms/se2eend/protocol/openid-connect/certs
OIDC_ROLES_CLAIM=realm_access.roles
```

`OIDC_JWK_SET_URI` is needed here because the issuer URL (`localhost:8090`) is the one seen by the browser, which the backend container cannot reach.

:::danger Set OIDC_ROLES_CLAIM=realm_access.roles with Keycloak
With `KEYCLOAK_*`, roles are read from `realm_access.roles`. With `OIDC_*`, the default becomes `groups`, which Keycloak does not send. **Without `OIDC_ROLES_CLAIM=realm_access.roles`, the administrator silently loses admin access**: sign-in still works, the Admin menu is simply gone, and nothing is logged as an error.
:::

## Redirect URI

After sign-in, the provider sends the browser back to `<app URL>/auth/callback`, e.g. `https://share.example.com/auth/callback`.

- A wildcard `<app URL>/*` already covers it. This is the case of the bundled realm (`http://localhost/*`).
- If your provider lists redirect URIs one by one, **add this one**. Otherwise sign-in fails on the provider's page with an "invalid redirect URI" error.

## Refresh token

The frontend renews the session in the background with the refresh token.

- Keycloak issues one by default.
- Authentik, Pocket ID and others often issue one only for the `offline_access` scope. Set `OIDC_SCOPE=openid profile email offline_access` and allow that scope on the client.

Without a refresh token, users are sent back to the login page every time the access token expires (often after 5 to 15 minutes).

## Breaking change: an identity provider is required

Until 1.5, a backend without any Keycloak variable silently used `http://localhost:8090`. It now **refuses to start** when neither `OIDC_ISSUER_URI` nor any `KEYCLOAK_*` variable is set (in `oidc` mode). `compose.yml` always sets the `KEYCLOAK_*` variables: only custom deployments are affected.

## Static build (release zip)

Without Docker, the frontend reads its settings from `config.js`, in the `dist/` folder of the zip. Edit it by hand:

| Key | Description |
|---|---|
| `apiUrl` | Backend API base URL. Empty = same origin (`/api/v1`). |
| `authMode` | `oidc` (default) or `simple`, same value as the backend's `AUTH_MODE` |
| `oidcAuthority` | Issuer URL (the backend's `OIDC_ISSUER_URI`) |
| `oidcClientId` | Client ID of the public client |
| `oidcScope` | Scopes, `openid profile email` when empty |
| `oidcRolesClaim` | Path to the roles claim, `groups` when empty |
| `oidcAdminRole` | Admin role, `admin` when empty |

In `simple` mode, the `oidc*` keys are ignored. The old `keycloakUrl`, `keycloakRealm` and `keycloakClientId` keys are deprecated: they are only used when `oidcAuthority` is empty.
