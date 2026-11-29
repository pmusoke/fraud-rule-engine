# Fraud Rule Admin UI

A lightweight browser interface that lets a rule administrator create fraud rules and manage the global fraud
threshold for the Fraud Rule Engine. It replaces building `RuleDto` JSON by hand in Postman. It has two tabs:
**Create Rule** and **Fraud Configuration**.

- React 19, TypeScript and Vite. Plain CSS with no UI framework.
- A recursive AND/OR condition builder with unlimited nesting, subject to a practical limit of 10 levels.
- Inputs that match each field's data type. Labels are human-readable; the JSON keeps the exact backend values.
- A live plain-language rule summary and a live JSON preview with a copy button.
- Authentication through Keycloak, using the Authorization Code Flow with PKCE (S256) and the public client
  `fraud-rule-admin-ui`.
- A Fraud Configuration tab showing the current fraud threshold and its version history, with an update form for
  `RULE_ADMIN`.
- Served by unprivileged nginx. nginx also proxies the rule creation and fraud configuration endpoints to the backend,
  so the browser uses a single origin and no CORS configuration is needed.

## Fraud configuration

The threshold is compared with the combined weight of matching SOFT rules: a transaction is flagged when its score
reaches the threshold. HARD rules are independent of the threshold.

| Endpoint                                  | Method | Roles                       |
|-------------------------------------------|--------|-----------------------------|
| `/api/v1/fraud-configuration`             | GET    | `RULE_ADMIN`, `RULE_VIEWER` |
| `/api/v1/fraud-configuration`             | PUT    | `RULE_ADMIN`                |
| `/api/v1/fraud-configuration/versions`    | GET    | `RULE_ADMIN`, `RULE_VIEWER` |

- **Who sees what.** `RULE_ADMIN` sees the configuration, the history and the update form. `RULE_VIEWER` sees the
  configuration and history only; the update form is not rendered. Users with neither role do not see the tab. These
  checks only control what is displayed: Spring Security enforces the roles on every request.
- **Threshold input.** The raw text is validated before it is converted to a number: digits only, from 1 to
  9007199254740991 (`Number.MAX_SAFE_INTEGER`) inclusive. Decimals (including `70.0`), signs, separators, exponents
  and larger values are rejected rather than rounded or truncated. The range check uses `BigInt`.
- **Change reason.** Required, not blank, at most 255 characters (including surrounding whitespace, which the backend
  strips after its length check).
- **Optimistic concurrency.** `expectedVersion` is always the `versionNumber` last retrieved from the backend. On HTTP
  409 the change is not saved and the form is blocked until the administrator loads the latest configuration; nothing
  is resubmitted automatically, so another administrator's change is never overwritten.
- **Dynamic threshold.** The Create Rule tab explains SOFT rule scoring with the threshold loaded from the backend and
  refreshes it after an update. If the configuration cannot be loaded (or the user may not read it), the UI says the
  threshold is unavailable; it never falls back to a default value.
- **Errors.** 400 responses show the backend message and per-field `fieldErrors`; Spring Boot's default
  malformed-request body (no message) shows a generic message. 401, 403, 409, server and network errors each have
  their own message. Other response bodies are never shown.

## Running with Docker Compose

```bash
docker compose up -d --build frontend
```

Open **http://localhost:8090**. Use `localhost`, not `127.0.0.1`, because the Keycloak client only allows redirects to
`http://localhost:8090` and `http://localhost:5173`.

Sign in as a user with the `RULE_ADMIN` realm role (for example `fraud-admin`) to create rules. Users without that
role (for example `fraud-viewer`) can build a rule and copy its JSON. Submitting is disabled for them, and the backend
would reject the request with HTTP 403 anyway.

> **Existing Keycloak installations:** the `fraud-rule-admin-ui` client is defined in
> `../docker/keycloak/fraud-engine-local-realm.json`. However, Keycloak's `--import-realm` **skips realms that already exist**
> in the `keycloak_data` volume. If your realm was imported before this client was added, add the client manually as
> described below. Do not delete the Keycloak volume.

## Adding the Keycloak client to an existing realm

Both options below add only the new client. Existing clients, users, roles and audience configuration are unchanged.

Sign in to the Keycloak admin console at http://localhost:8081/admin with your bootstrap admin account, then switch to
the **fraud-engine** realm.

### Option A: partial import (recommended)

1. Go to **Realm settings** and open the **Action** menu (top right). Choose **Partial import**.
2. Select the file `docker/keycloak/fraud-rule-admin-ui-client.json`.
3. Tick **Clients** only. Set **If a resource exists** to **Skip**.
4. Click **Import**. The result should list one added client, `fraud-rule-admin-ui`.

### Option B: create the client by hand

1. **Clients → Create client**
   - Client type: `OpenID Connect`. Client ID: `fraud-rule-admin-ui`. Name: `Fraud Rule Admin UI`. Click **Next**.
   - Client authentication: **Off** (public client). Authorization: **Off**.
   - Authentication flow: tick **Standard flow** only. Untick Direct access grants, Implicit flow, Service accounts
     and OAuth 2.0 Device Authorization Grant. Click **Next**.
   - Valid redirect URIs: `http://localhost:8090/*` and `http://localhost:5173/*`
   - Valid post logout redirect URIs: `http://localhost:8090/*` and `http://localhost:5173/*`
   - Web origins: `http://localhost:8090` and `http://localhost:5173`
   - Click **Save**.
2. **Advanced** tab → **Advanced settings** → set *Proof Key for Code Exchange Code Challenge Method* to **S256**, then
   click **Save**.
3. **Client scopes** tab → `fraud-rule-admin-ui-dedicated` → **Configure a new mapper** → **Audience**
   - Name: `fraud-api-audience`
   - Included Client Audience: `fraud-rule-engine-api`
   - Add to access token: **On**. Add to ID token: **Off**. Add to lightweight access token: **Off**.
     Add to token introspection: **On**.
   - Click **Save**.

The backend requires the `fraud-rule-engine-api` audience (`spring.security.oauth2.resourceserver.jwt.audiences`).
Without the mapper, every API call returns HTTP 401.

## Local development

Node.js 22.12 or later is required. The Vite dev server runs on http://localhost:5173 and proxies `/api/v1/rules` and
`/api/v1/fraud-configuration` to the backend at `http://127.0.0.1:8080`.

```bash
cd frontend
npm ci
npm run dev          # development server
npm test             # unit tests (Vitest)
npm run typecheck    # TypeScript
npm run build        # type-check and production build into dist/
```

If Node is not installed locally, the same commands can run in the pinned Node image:

```bash
docker run --rm -it -v "$PWD/src:/repo/src:ro" -v "$PWD/frontend:/repo/frontend" -w /repo/frontend \
  node:22.23.5-alpine3.24 sh -c "npm ci && npm test && npm run build"
```

Run this from the repository root. The Java source mount lets the drift tests run.

### Build-time configuration

These values are public and non-secret: the client is a public OIDC client with no secret.

| Variable                  | Default                 | Used for                    |
|---------------------------|-------------------------|-----------------------------|
| `VITE_KEYCLOAK_URL`       | `http://localhost:8081` | Keycloak base URL (browser) |
| `VITE_KEYCLOAK_REALM`     | `fraud-engine`          | Realm                       |
| `VITE_KEYCLOAK_CLIENT_ID` | `fraud-rule-admin-ui`   | OIDC client                 |

The nginx container reads `KEYCLOAK_URL`, which is used in the Content-Security-Policy, and `API_UPSTREAM`, the
backend address. Both are set in `compose.yaml`.

## How the rule definitions are kept correct

The backend's `RuleValidator` remains the authoritative validator. The UI repeats its rules so that problems are
reported before submission.

| Concern | Source of truth | Frontend |
|---|---|---|
| Fields, operators, value types | `RuleValidator.validateField / validateOperator / validateValue` | `src/rule/fieldSchema.ts` |
| Enum values (currency, country, …) | `enums/*.java` | `src/rule/enums.generated.ts` (generated by `npm run sync-enums`) |
| Name: not blank, ≤ 255 characters | `RuleDto @NotBlank`, `rules.name VARCHAR(255)` | `validateName` |
| SOFT weight: integer from 1 to 100. HARD: `null` | `RuleValidator.validateRuleMetadata` (`MAX_SOFT_RULE_WEIGHT`) | `MAX_SOFT_RULE_WEIGHT`, `validateWeight`, `toPayload` |
| Amount: JSON number, ≤ 4 decimals, ≤ 15 integer digits | `Transaction.amount BigDecimal(19,4)` | `validateAmount` |
| Amount: ≤ 15 significant digits | JSON numbers are IEEE-754 doubles | `validateAmount` |
| Timestamp: UTC ISO-8601 instant | `Instant.parse` | `toUtcInstant`, e.g. `2026-11-27T10:30:00.000Z` |
| String values: ≤ 255 characters, matched exactly | Transaction columns are `VARCHAR(255)` | `validateCondition` |
| Groups: AND/OR, non-empty | `RuleValidator.validateRule` | Empty groups block submission |
| Nesting | Jackson 3 default max depth 500, with 2 levels per group | UI limit of 10 group levels |

`src/rule/javaSourceSync.test.ts` reads the Java sources and fails if any of the fields, operators, value types or enum
values drift. If an enum changes, run `npm run sync-enums`. These tests are skipped inside the frontend Docker build,
where the backend sources are not in the build context.

## Security notes

- **Tokens.** Tokens live only in memory in the `keycloak-js` instance. They are never written to storage or logged.
  During the login redirect, keycloak-js briefly stores a `kc-callback-<state>` entry in `localStorage` holding the
  OAuth `state`, nonce and PKCE verifier. It removes that entry once the callback has been processed. A page reload
  starts a new login round trip, which is silent while the Keycloak SSO session is active.
- **No secrets or credentials.** The frontend contains no client secret, credentials or tokens.
- **Authorisation stays in the backend.** Spring Security enforces `RULE_ADMIN` for `POST /api/v1/rules` and
  `PUT /api/v1/fraud-configuration`, and `RULE_ADMIN` or `RULE_VIEWER` for reading the configuration. The role checks
  in the UI only control what is displayed.
- **Limited proxy.** nginx exposes only `POST /api/v1/rules`, `GET`/`PUT /api/v1/fraud-configuration` and
  `GET /api/v1/fraud-configuration/versions` (exact paths; `GET` also permits `HEAD`). Other methods are refused with
  403 and other API paths with 404.
- **HTTP headers.** Responses send a strict Content-Security-Policy with no inline scripts or styles, `X-Frame-Options:
  DENY`, `nosniff` and `Referrer-Policy: no-referrer`.
- **Error messages.** The UI shows backend validation messages (and fraud configuration `fieldErrors`) for HTTP 400
  only. Other error bodies are never shown.

## Project layout

```
src/
  main.tsx                    bootstraps Keycloak login, then renders the app
  config.ts                   public build-time configuration
  auth/keycloak.ts            keycloak-js setup, token refresh, roles
  api/rulesApi.ts             POST /api/v1/rules and error mapping
  api/fraudConfigurationApi.ts  fraud configuration GET/PUT/history, response validation and error mapping
  fraudConfig/fraudConfiguration.ts  threshold and reason validation, permissions, conflict state, formatting
  rule/fieldSchema.ts         fields, operators, value types, limits
  rule/enums.generated.ts     enum values generated from the Java enums
  rule/ruleTree.ts            condition tree model, pure tree operations, JSON conversion
  rule/ruleForm.ts            form state, reducer, RuleDto payload
  rule/validateRule.ts        pre-submit validation
  rule/ruleSummary.ts         plain-language summary text
  components/                 App (tabs, configuration loading), CreateRulePage, FraudConfigurationPage,
                              RuleDetailsCard, ConditionBuilder, GroupEditor (recursive), ConditionEditor,
                              ValueInput, RuleSummary, JsonPreview, StatusBanner
nginx/default.conf.template   static hosting, API proxy, security headers
scripts/sync-enums.mjs        regenerates enums.generated.ts from the Java enums
```
