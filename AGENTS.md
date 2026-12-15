# AGENTS.md — Context for AI Agents

> This file is the AI equivalent of README.md. If you are an AI agent working on this repository, read this file first.

---

## What is sE2EEnd?

**sE2EEnd** is an open-source, end-to-end encrypted (E2EE) file transfer solution. The core invariant: **the server never sees encryption keys or plaintext data**. Encryption happens entirely in the browser using the native Web Crypto API (AES-256-GCM). The server stores only ciphertext and metadata.

Key capabilities:
- E2EE file transfers (AES-256-GCM, client-side only)
- Authentication via any OpenID Connect provider (`AUTH_MODE=oidc`, default), or a built-in simple mode (`AUTH_MODE=simple`, one administrator, no IdP). `compose.yml` still bundles a Keycloak, deprecated, removed in 2.0
- Password-protected transfers
- Per-transfer download limits and expiration dates
- Instant revocation
- Admin dashboard
- Multi-language UI (EN, FR)

**License:** AGPL-3.0

---

## Architecture Overview

```
Browser (React)
  ├── Encrypts files locally (Web Crypto API)
  ├── Authenticates via the OIDC provider (oidc-client-ts, PKCE) or the backend's simple login (JWT Bearer)
  └── Sends ciphertext to backend

Backend (Spring Boot)
  ├── Stores ciphertext + file metadata
  ├── Validates JWTs (OIDC provider JWKS, or its own HS256 key in simple mode)
  └── Exposes REST API at /api/v1

Identity provider (AUTH_MODE=oidc only)
  └── Any OIDC provider (the Keycloak bundled in compose.yml, realm se2eend, is deprecated)

PostgreSQL
  └── Persists sends + file metadata
```

**Key architectural rule:** The backend must never decrypt data. Any change that causes the server to handle plaintext or encryption keys violates the zero-knowledge guarantee.

---

## Tech Stack

| Layer       | Technology                                                                |
|-------------|---------------------------------------------------------------------------|
| Backend     | Java 21, Spring Boot 3.5.6, Maven 3.9                                     |
| Database    | PostgreSQL 18.1, Spring Data JPA / Hibernate                              |
| Migrations  | Flyway (SQL migrations in `db/migration/`)                                |
| Security    | Spring Security, OAuth2 Resource Server, JWT                              |
| API Docs    | SpringDoc OpenAPI (disabled by default, `SWAGGER_ENABLED=true` to enable) |
| Frontend    | React 19, TypeScript 5, Vite 7                                            |
| Styling     | Tailwind CSS 3.4                                                          |
| Auth (FE)   | oidc-client-ts (OIDC mode), own login form (simple mode), see `src/auth/` |
| HTTP Client | Axios (with JWT interceptor)                                              |
| i18n        | i18next (EN + FR)                                                         |
| Crypto      | Web Crypto API (browser-native, no lib)                                   |
| IdP         | Any OIDC provider; Keycloak 26.8 bundled in compose.yml (deprecated)      |
| Containers  | Docker + Docker Compose                                                   |
| CI/CD       | GitHub Actions → GHCR                                                     |

---

## Repository Structure

```
sE2EEnd/
├── backend/                          # Spring Boot application
│   └── src/main/
│       ├── java/fr/se2eend/backend/
│       │   ├── controller/           # REST endpoints
│       │   ├── service/              # Business logic
│       │   ├── model/                # JPA entities
│       │   ├── repository/           # Spring Data repos
│       │   ├── dto/                  # Request/response DTOs
│       │   ├── config/               # Security, CORS, OpenAPI
│       │   ├── storage/              # File storage abstraction
│       │   ├── scheduler/            # Cleanup cron (daily at 2 AM)
│       │   └── exception/            # Custom exceptions
│       └── resources/
│           └── db/migration/         # Flyway SQL migrations (V1__, V2__, ...)
├── frontend/core/                    # React application
│   └── src/
│       ├── features/                 # upload/, download/, dashboard/, admin/, profile/
│       ├── components/               # Shared components
│       ├── lib/
│       │   ├── crypto.ts             # ALL encryption logic lives here
│       │   └── sendKeysDB.ts         # Local key persistence (IndexedDB)
│       ├── services/api.ts           # Axios client + JWT interceptor
│       ├── contexts/                 # ThemeContext
│       ├── hooks/
│       └── locales/en/ + locales/fr/ # i18n translations
├── keycloak/
│   ├── realm-config/                 # Realm import JSON
│   └── themes/                       # Custom Keycloak theme CSS
├── docs/
│   └── encryption-flow.mermaid       # E2EE flow diagram (read this)
├── .github/workflows/
│   ├── backend.yml                   # CI: Maven build + tests
│   ├── frontend.yml                  # CI: lint + build
│   └── release.yml                   # Release: Docker → GHCR
├── compose.yml                       # Default stack (bundled Keycloak, deprecated)
├── compose.simple.yml                # Simple mode, no Keycloak
├── compose.build.yml                 # Override: build images from local sources
├── .env.example                      # All required env vars
├── README.md                         # Human-facing documentation
├── CONTRIBUTING.md
├── SECURITY.md
└── CODE_OF_CONDUCT.md
```

---

## Running the Project Locally

### Prerequisites
- Java 21
- Node.js 25+
- Docker & Docker Compose

### 1. Configure environment

```bash
cp .env.example .env
# Edit .env with your values
```

### 2. Start infrastructure (PostgreSQL + bundled Keycloak)

```bash
docker compose up -d
```

Services started:
- PostgreSQL on port `5432`
- Keycloak on port `8090`

### 3. Run backend

```bash
cd backend
mvn spring-boot:run
# Starts on port 8081 with the "dev" profile (application-dev.yml → local Keycloak on :8090)
# Flyway runs migrations automatically on startup
# Swagger UI (if SWAGGER_ENABLED=true): http://localhost:8081/swagger-ui.html
```

### 4. Run frontend

```bash
cd frontend/core
npm install
npm run dev
# Starts on port 3000, proxies /api → http://localhost:8081
```

### 5. Access

- App: `http://localhost:3000`
- Keycloak admin: `http://localhost:8090`
- Swagger: `http://localhost:8081/swagger-ui.html`

---

## Running Tests

### Backend

```bash
cd backend
mvn test
```

Tests use H2 in-memory database. Key test classes:
- `SendExpirationAndRevocationTest`
- `SendPasswordProtectionTest`
- `SendDownloadLimitTest`
- `SE2EEndApplicationTests`

### Frontend

```bash
cd frontend/core
npm run lint    # ESLint
npm run build   # Type check + build
```

There are currently no frontend unit tests (only lint + build check in CI).

---

## API Design

**Base URL:** `/api/v1`

**Authentication:** Bearer JWT, issued by the OIDC provider (`AUTH_MODE=oidc`) or by the backend itself (`AUTH_MODE=simple`, `POST /api/v1/auth/login` and `/refresh`, see `controller/AuthController.java`). The frontend injects it automatically via the Axios interceptor in `services/http.ts`.

### Public routes (no auth required)

| Method | Path                                | Description                                                                                           |
|--------|-------------------------------------|-------------------------------------------------------------------------------------------------------|
| GET    | `/api/v1/sends/{accessId}`          | Get send metadata                                                                                     |
| GET    | `/api/v1/sends/{accessId}/download` | Download file(s) — single file or ZIP archive; enforces password/revocation/expiration/download-limit |
| GET    | `/api/v1/config/theme`              | Get theme configuration                                                                               |

### Protected routes (JWT required)

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/v1/sends` | List user's sends |
| POST | `/api/v1/sends` | Create a new send |
| DELETE | `/api/v1/sends/{id}` | Delete / revoke a send |
| POST | `/api/v1/files` | Upload encrypted file |
| GET | `/api/v1/admin/*` | Admin operations |

---

## Database Schema

### `sends` table

| Column | Type | Notes |
|--------|------|-------|
| id | UUID (PK) | Internal ID |
| access_id | VARCHAR (unique) | 22-char public identifier |
| owner_id / owner_name / owner_email | VARCHAR | From JWT claims |
| type | ENUM | FILE or TEXT |
| encrypted_metadata | TEXT | Client-side encrypted |
| expires_at | TIMESTAMP | Nullable |
| max_downloads / download_count | INT | Download limiting |
| password_protected | BOOLEAN | |
| password_hash | VARCHAR | BCrypt |
| revoked | BOOLEAN | |
| created_at | TIMESTAMP | |

### `files` table

| Column | Type | Notes |
|--------|------|-------|
| id | UUID (PK) | |
| send_id | UUID (FK) | |
| filename | VARCHAR | Original filename |
| storage_path | VARCHAR | Path in `/app/uploads/` |
| size_bytes | BIGINT | |
| checksum | VARCHAR | |

---

## E2EE Implementation — Critical Context

**All crypto code lives in `frontend/core/src/lib/crypto.ts`.**

- Algorithm: AES-256-GCM
- Key generation: `crypto.subtle.generateKey`
- The encryption key is serialized and placed in the **URL fragment** (`#key=...`) — it is never sent to the server
- `sendKeysDB.ts` persists keys locally (IndexedDB) so the sender can re-access their own sends
- `encrypted_metadata` in the database is ciphertext — the server cannot read filenames or other metadata

**When working on upload/download flows, always verify that encryption keys do not appear in request bodies, headers, or server logs.**

---

## Security Configuration

- **Sessions:** Stateless (JWT only, no server-side sessions)
- **CSRF:** Disabled (stateless API)
- **CORS:** Configurable via environment variable
- **Security headers:** CSP (strict), `X-Frame-Options: DENY`, HSTS (31536000s)
- **Password hashing:** BCrypt

Relevant file: `backend/src/main/java/fr/se2eend/backend/config/SecurityConfig.java`

---

## Code Conventions

### Backend (Java/Spring Boot)

- Package root: `fr.se2eend.backend`
- Lombok is used extensively: `@Getter`, `@Setter`, `@Builder`, `@RequiredArgsConstructor`, etc.
- DTOs for all request/response objects — never expose entities directly
- Custom exceptions in `exception/` package
- Spring Security context used to extract the current user (not a custom thread-local)
- OpenAPI annotations on controllers (`@Operation`, `@Tag`)

### Frontend (TypeScript/React)

- Functional components only (no class components)
- React Context API for shared state (no Redux or Zustand)
- Tailwind CSS utility classes — no CSS modules, no inline styles
- All API calls go through `services/api.ts` — do not call `fetch` directly
- i18n: use `t('key')` from `useTranslation()` — never hardcode user-facing strings
- Add translations for both `locales/en/` and `locales/fr/` when adding new strings
- TypeScript strict mode — do not use `any`

---

## CI/CD

| Workflow | Trigger | What it does |
|----------|---------|--------------|
| `backend.yml` | Push/PR on `backend/**` | `mvn clean install` |
| `frontend.yml` | Push/PR on `frontend/**` | lint + `npm run build` |
| `release.yml` | Tag push (`v*`) | Build + push Docker images to GHCR |

Docker images published to:
- `ghcr.io/se2eend/se2eend-backend:{version}`
- `ghcr.io/se2eend/se2eend-frontend:{version}`

---

## Environment Variables

See `.env.example` for the full list. Key variables:

| Variable | Description |
|----------|-------------|
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | Database credentials |
| `AUTH_MODE` | `oidc` (default, also when empty) or `simple`; one variable for both backend and frontend |
| `OIDC_ISSUER_URI` | Expected token issuer (any OIDC provider). Compose also feeds it to the frontend as `OIDC_AUTHORITY` |
| `OIDC_AUTHORITY` | Frontend: issuer URL for the browser (defaults to `OIDC_ISSUER_URI` in compose) |
| `OIDC_CLIENT_ID` / `OIDC_SCOPE` | Frontend: public client ID (default `se2eend-frontend`) / scopes (default `openid profile email`) |
| `OIDC_JWK_SET_URI` | Backend: JWK set URI (optional, discovered from the issuer if empty) |
| `OIDC_ROLES_CLAIM` / `OIDC_ADMIN_ROLE` | Roles claim path (default `groups`) / admin role (default `admin`), backend and frontend |
| `SIMPLE_AUTH_ADMIN_PASSWORD` / `SIMPLE_AUTH_JWT_SECRET` | Simple mode: required admin password / HS256 secret (32+ bytes) |
| `SIMPLE_AUTH_ADMIN_USERNAME` / `SIMPLE_AUTH_TOKEN_TTL` | Simple mode: admin login (default `admin`) / token lifetime (default 3600 s) |
| `KEYCLOAK_ADMIN` / `KEYCLOAK_ADMIN_PASSWORD` | Bundled Keycloak admin console |
| `FRONTEND_URL` | Allowed CORS origin for backend |
| `THEME_COLOR_PRIMARY` | Brand color (hex) |

Deprecated: `KEYCLOAK_URL` / `KEYCLOAK_EXTERNAL_URL` / `KEYCLOAK_REALM` (backend) and `KEYCLOAK_URL` / `KEYCLOAK_REALM` / `KEYCLOAK_CLIENT_ID` (frontend) are an alias, used only when `OIDC_ISSUER_URI` (backend) / `oidcAuthority` (frontend) is unset; they imply `realm_access.roles` as roles claim. The backend logs a warning; removed in 2.0. See `config/OidcSettings.java` and `frontend/core/src/config.ts`.

Compose files: `compose.yml` (default; its bundled Keycloak is deprecated, removed in 2.0), `compose.simple.yml` (simple mode, no Keycloak), `compose.build.yml` (override to build from local sources). User-facing auth docs: `docs/site/docs/deployment/authentication.md`.

Frontend runtime config: `/config.js` (`window.__config`), written by `docker-entrypoint.sh` from the variables above, or edited by hand for the static build. Keys: `apiUrl`, `authMode`, `oidcAuthority`, `oidcClientId`, `oidcScope`, `oidcRolesClaim`, `oidcAdminRole`. The only Vite build-time variable is `VITE_DEMO_MODE`.
---

## What NOT to Do

- **Do not move encryption to the backend.** The zero-knowledge guarantee is the core value proposition.
- **Do not expose JPA entities in API responses.** Always use DTOs.
- **Do not add user-facing strings without i18n keys** in both EN and FR.
- **Do not add `any` types in TypeScript** — use proper types or generics.
- **Do not store session tokens server-side** — the app is intentionally stateless.
- **Do not skip CI checks** — both lint and tests must pass before merging.