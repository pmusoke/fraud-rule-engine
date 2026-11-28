// Public, non-secret runtime configuration supplied at build time (Vite VITE_* variables).
// The frontend is a public OIDC client: there is no client secret, and no credentials or tokens are configured here.

export const config = {
  keycloakUrl: import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:8081',
  keycloakRealm: import.meta.env.VITE_KEYCLOAK_REALM || 'fraud-engine',
  keycloakClientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'fraud-rule-admin-ui',
  /** Relative path: requests go to the same origin and are proxied to the backend by nginx / the Vite dev server. */
  rulesApiPath: '/api/v1/rules',
} as const;

/** Realm role required by SecurityConfig for POST /api/v1/rules. */
export const RULE_ADMIN_ROLE = 'RULE_ADMIN';
