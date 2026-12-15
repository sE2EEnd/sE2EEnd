---
sidebar_position: 2
---

# Installation

## 1. Get the deployment files

You don't need the source code — Docker images are published to GHCR. Fetch only the files needed to run the stack:

```bash
git clone --depth=1 --filter=blob:none --sparse https://github.com/sE2EEnd/sE2EEnd.git
cd sE2EEnd
git sparse-checkout set --no-cone /compose.yml /.env.example /init-databases.sql keycloak/
```

:::info
`--filter=blob:none --sparse` ensures only the files you need are downloaded — no source code, no build artifacts.
:::

This gives you the Compose file, environment template, database init script, and the realm/theme of the bundled Keycloak (deprecated) - nothing else.

:::tip Sign-in
Users sign in with your OpenID Connect provider (Keycloak, Authentik, Pocket ID...): set `OIDC_ISSUER_URI` and `OIDC_CLIENT_ID` in `.env`, see [Authentication](../deployment/authentication). Without them, `compose.yml` falls back to its **bundled Keycloak**, handy for a local test but **deprecated** (removed in 2.0). For a personal instance with a single administrator and no provider, see the [simple mode](../deployment/authentication#simple-mode).
:::

## 2. Start the stack

```bash
docker compose up -d
```

Docker Compose will pull the images and start PostgreSQL, the bundled Keycloak (which imports its realm on first boot), the backend and the frontend.

:::tip
With the bundled Keycloak, wait ~30 seconds on first boot for the realm import before opening your browser.
:::

## 3. Verify

```bash
docker compose ps
```

All four services (`postgres`, `keycloak`, `backend`, `frontend`) should be `Up`.

Open `http://localhost` — you should see the sE2EEnd login page.

## Updating

```bash
docker compose pull
docker compose up -d
```
