---
title: Authentification (FR)
---

# Authentification

> English version: [Authentication](./authentication)

sE2EEnd ne gère pas les comptes lui-même. Deux modes, choisis avec `AUTH_MODE` (la même variable alimente le backend et le frontend, pour qu'ils ne puissent pas diverger) :

| | OIDC (défaut) | Simple |
|---|---|---|
| `AUTH_MODE` | `oidc` (ou vide) | `simple` |
| Qui connecte les utilisateurs | Votre fournisseur OpenID Connect : Keycloak, Authentik, Pocket ID, Zitadel... | sE2EEnd lui-même |
| Utilisateurs | Plusieurs, gérés dans le fournisseur | **Un seul** administrateur |
| SSO, LDAP, MFA | Selon votre fournisseur | Non |
| Fichier Compose | `compose.yml` | `compose.simple.yml` |
| Pour qui | Équipes, tout vrai déploiement | Instance personnelle, non exposée à internet |

`compose.yml` embarque encore un **Keycloak fourni**, pour que `docker compose up` marche tel quel. Il est **déprécié** : il sortira de `compose.yml` en 2.0. Voir [Keycloak fourni (déprécié)](#keycloak-fourni-déprécié).

:::danger Changer de fournisseur ou de mode masque l'historique des envois
Chaque envoi appartient à l'identifiant de son propriétaire. Cet identifiant vient du fournisseur d'identité : les utilisateurs de deux fournisseurs différents, et l'administrateur du mode simple, ont tous des identifiants différents. Après un changement, les envois existants n'apparaissent plus dans aucun tableau de bord. Ils restent stockés, leurs liens marchent toujours et ils expirent normalement.

Pointer `OIDC_*` sur le **même** Keycloak que `KEYCLOAK_*` garde les identifiants : rien ne disparaît.
:::

## Mode OIDC

Tout fournisseur qui émet des **access tokens JWT** convient. Côté fournisseur, créez :

- un client **public** (sans secret), avec **PKCE** (S256), flux authorization code ;
- la redirect URI `<URL de l'app>/auth/callback`, par ex. `https://share.example.com/auth/callback` (voir [Redirect URI](#redirect-uri)) ;
- la redirect URI de déconnexion `<URL de l'app>/` si votre fournisseur en demande une ;
- un claim qui porte les rôles ou groupes de l'utilisateur **dans l'access token**, `groups` par défaut ;
- un groupe ou rôle `admin` (ou la valeur de `OIDC_ADMIN_ROLE`) pour les administrateurs.

Puis, dans `.env` :

| Variable | Obligatoire | Défaut | Description |
|---|---|---|---|
| `OIDC_ISSUER_URI` | **Oui** | | URL de l'issuer, exactement comme dans le claim `iss` des tokens. Alimente le backend et le frontend. |
| `OIDC_CLIENT_ID` | **Oui** en pratique | `se2eend-frontend` | Client ID du client public |
| `OIDC_SCOPE` | Non | `openid profile email` | Scopes demandés à la connexion. Ajoutez `offline_access` pour obtenir un refresh token (voir [Refresh token](#refresh-token)). |
| `OIDC_ROLES_CLAIM` | Non | `groups` | Chemin (séparé par des points) du claim des rôles dans l'access token, par ex. `realm_access.roles` |
| `OIDC_ADMIN_ROLE` | Non | `admin` | Rôle (ou groupe) qui donne accès à la page d'administration |
| `OIDC_JWK_SET_URI` | Non | découvert | URI du JWK set, seulement si le backend ne peut pas joindre `<issuer>/.well-known/openid-configuration` |
| `OIDC_AUTHORITY` | Non | `OIDC_ISSUER_URI` | URL de l'issuer utilisée par le navigateur, seulement si elle diffère de celle du backend |

**Un issuer, deux noms.** Le backend l'appelle `OIDC_ISSUER_URI`, le frontend `OIDC_AUTHORITY` (le nom utilisé par les bibliothèques clientes OIDC). `compose.yml` alimente les deux depuis `OIDC_ISSUER_URI` : vous ne le renseignez qu'une fois. Ne mettez `OIDC_AUTHORITY` que pour donner une autre URL au navigateur.

Copiez l'issuer depuis le document de découverte du fournisseur, `<issuer>/.well-known/openid-configuration` (champ `issuer`). Un slash final en trop ou en moins suffit à faire échouer la validation des tokens.

:::note
Jusqu'en 2.0, `compose.yml` démarre le Keycloak fourni même si vous utilisez un autre fournisseur. Il ne sert simplement pas.
:::

### Keycloak

```dotenv
OIDC_ISSUER_URI=https://auth.example.com/realms/se2eend
OIDC_CLIENT_ID=se2eend-frontend
OIDC_ROLES_CLAIM=realm_access.roles
OIDC_ADMIN_ROLE=admin
```

Keycloak met les rôles de realm dans `realm_access.roles`, pas dans `groups` : réglez `OIDC_ROLES_CLAIM` en conséquence. Il fournit un refresh token par défaut, `offline_access` est inutile. Le realm fourni dans `keycloak/realm-config/` peut être importé dans votre propre Keycloak comme point de départ.

### Authentik

```dotenv
OIDC_ISSUER_URI=https://authentik.example.com/application/o/se2eend/
OIDC_CLIENT_ID=<client ID du provider>
OIDC_SCOPE=openid profile email offline_access
OIDC_ROLES_CLAIM=groups
OIDC_ADMIN_ROLE=admin
```

L'issuer est l'URL du provider de l'application (slash final compris) : vérifiez-la dans le document de découverte. Les membres du groupe `admin` ont accès à la page d'administration, à condition que le claim `groups` figure dans l'access token.

### Pocket ID

```dotenv
OIDC_ISSUER_URI=https://id.example.com
OIDC_CLIENT_ID=<client ID>
OIDC_SCOPE=openid profile email offline_access
OIDC_ROLES_CLAIM=groups
OIDC_ADMIN_ROLE=admin
```

Déclarez le client comme public (PKCE). Les membres du groupe `admin` ont accès à la page d'administration, à condition que le claim `groups` figure dans l'access token.

### Autres fournisseurs

Mêmes paramètres : issuer, client public avec PKCE, redirect URI, claim des rôles dans l'access token, et `offline_access` si le fournisseur ne délivre de refresh token qu'avec ce scope.

## Mode simple

Un administrateur intégré, sans fournisseur d'identité. Utilisez le fichier Compose dédié.

Nécessite sE2EEnd 1.6 ou plus. Tant que la 1.6.0 n'est pas sortie, ajoutez `SE2EEND_VERSION=next` au `.env` (après le `printf` ci-dessous, qui écrase le fichier : `echo SE2EEND_VERSION=next >> .env`). `SE2EEND_VERSION` choisit le tag des images sE2EEnd : `latest` par défaut, `next` pour la dernière release candidate, ou une version précise comme `1.6.0`.

```bash
curl -fsSLO https://raw.githubusercontent.com/sE2EEnd/sE2EEnd/main/compose.simple.yml
printf 'POSTGRES_PASSWORD=%s\nSIMPLE_AUTH_ADMIN_PASSWORD=%s\nSIMPLE_AUTH_JWT_SECRET=%s\n' \
  "$(openssl rand -hex 24)" "$(openssl rand -base64 18)" "$(openssl rand -base64 48)" > .env
docker compose -f compose.simple.yml up -d
```

Connectez-vous sur `http://localhost` avec `admin` et le mot de passe du `.env` (`grep ADMIN_PASSWORD .env`).

| Variable | Obligatoire | Défaut | Description |
|---|---|---|---|
| `AUTH_MODE` | | | `simple` (déjà fixé par `compose.simple.yml`) |
| `SIMPLE_AUTH_ADMIN_PASSWORD` | **Oui** | | Mot de passe de l'administrateur, 72 octets au plus |
| `SIMPLE_AUTH_JWT_SECRET` | **Oui** | | Clé de signature des tokens, 32 octets au moins. À générer avec `openssl rand -base64 48`. |
| `SIMPLE_AUTH_ADMIN_USERNAME` | Non | `admin` | Identifiant de l'administrateur |
| `SIMPLE_AUTH_ADMIN_EMAIL` | Non | `admin@se2eend.local` | Affiché sur la page de profil |
| `SIMPLE_AUTH_ADMIN_USER_ID` | Non | dérivé du username | UUID fixe de l'administrateur. Sans lui, changer de username change l'identifiant et masque l'historique des envois. |
| `SIMPLE_AUTH_TOKEN_TTL` | Non | `3600` | Durée de vie d'un token, en secondes |
| `SE2EEND_VERSION` | Non | `latest` | Tag des images sE2EEnd (`next`, `1.6.0`...) |

Le backend refuse de démarrer si une valeur obligatoire manque ou est trop courte, et dit laquelle.

:::warning Limites du mode simple
- **Un seul compte**, l'administrateur. Impossible d'ajouter des utilisateurs.
- **N'importe qui peut bloquer l'administrateur.** Après trop d'échecs de connexion sur le username, le compte est bloqué 15 minutes, quel que soit l'auteur des tentatives. Gardez l'instance hors d'internet, ou derrière un VPN.
- **La déconnexion ne révoque pas le token.** Un token reste valable jusqu'à son expiration (`SIMPLE_AUTH_TOKEN_TTL`).
- **Changer `SIMPLE_AUTH_JWT_SECRET` déconnecte tout le monde.**
:::

## Keycloak fourni (déprécié)

`compose.yml` démarre un Keycloak avec un realm prêt à l'emploi (`se2eend`, utilisateurs `admin` / `admin` et `demo` / `demo`), configuré par les variables `KEYCLOAK_*` de `.env.example`. C'est ce qu'on obtient avec `cp .env.example .env && docker compose up -d`, et les déploiements 1.5 existants marchent sans changement. Voir [Keycloak fourni](./keycloak) pour gérer ses utilisateurs.

Il est **déprécié**, comme les variables `KEYCLOAK_*` :

- elles ne servent que si `OIDC_ISSUER_URI` est vide, et le backend journalise un avertissement ;
- en 2.0, `compose.yml` n'embarquera plus Keycloak et les variables `KEYCLOAK_*` disparaîtront.

Pour s'y préparer, gardez le même Keycloak mais configurez-le comme n'importe quel fournisseur OIDC. Dans `.env` :

```dotenv
OIDC_ISSUER_URI=http://localhost:8090/realms/se2eend    # = KEYCLOAK_EXTERNAL_URL + /realms/ + KEYCLOAK_REALM
OIDC_JWK_SET_URI=http://keycloak:8080/realms/se2eend/protocol/openid-connect/certs
OIDC_ROLES_CLAIM=realm_access.roles
```

`OIDC_JWK_SET_URI` est nécessaire ici parce que l'URL de l'issuer (`localhost:8090`) est celle vue par le navigateur, que le conteneur backend ne peut pas joindre.

:::danger Avec Keycloak, mettez OIDC_ROLES_CLAIM=realm_access.roles
Avec `KEYCLOAK_*`, les rôles sont lus dans `realm_access.roles`. Avec `OIDC_*`, le défaut devient `groups`, que Keycloak n'envoie pas. **Sans `OIDC_ROLES_CLAIM=realm_access.roles`, l'administrateur perd ses droits sans aucune erreur** : la connexion marche, le menu Admin a simplement disparu, et rien n'est journalisé comme erreur.
:::

## Redirect URI

Après la connexion, le fournisseur renvoie le navigateur sur `<URL de l'app>/auth/callback`, par ex. `https://share.example.com/auth/callback`.

- Un wildcard `<URL de l'app>/*` la couvre déjà. C'est le cas du realm fourni (`http://localhost/*`).
- Si votre fournisseur liste les redirect URIs une par une, **ajoutez celle-ci**. Sinon la connexion échoue sur la page du fournisseur avec une erreur « redirect URI invalide ».

## Refresh token

Le frontend renouvelle la session en arrière-plan avec le refresh token.

- Keycloak en fournit un par défaut.
- Authentik, Pocket ID et d'autres n'en fournissent souvent qu'avec le scope `offline_access`. Mettez `OIDC_SCOPE=openid profile email offline_access` et autorisez ce scope sur le client.

Sans refresh token, l'utilisateur est renvoyé au login à chaque expiration de l'access token (souvent après 5 à 15 minutes).

## Changement incompatible : un fournisseur d'identité est obligatoire

Jusqu'en 1.5, un backend sans aucune variable Keycloak utilisait `http://localhost:8090` sans rien dire. Il **refuse maintenant de démarrer** quand ni `OIDC_ISSUER_URI` ni aucune variable `KEYCLOAK_*` n'est définie (en mode `oidc`). `compose.yml` définit toujours les `KEYCLOAK_*` : seuls les déploiements personnalisés sont concernés.

## Build statique (zip de la release)

Sans Docker, le frontend lit sa configuration dans `config.js`, dans le dossier `dist/` du zip. Modifiez-le à la main :

| Clé | Description |
|---|---|
| `apiUrl` | URL de base de l'API du backend. Vide = même origine (`/api/v1`). |
| `authMode` | `oidc` (défaut) ou `simple`, même valeur que l'`AUTH_MODE` du backend |
| `oidcAuthority` | URL de l'issuer (l'`OIDC_ISSUER_URI` du backend) |
| `oidcClientId` | Client ID du client public |
| `oidcScope` | Scopes, `openid profile email` si vide |
| `oidcRolesClaim` | Chemin du claim des rôles, `groups` si vide |
| `oidcAdminRole` | Rôle admin, `admin` si vide |

En mode `simple`, les clés `oidc*` sont ignorées. Les anciennes clés `keycloakUrl`, `keycloakRealm` et `keycloakClientId` sont dépréciées : elles ne servent que si `oidcAuthority` est vide.
