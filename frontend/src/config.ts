// Public, non-secret runtime configuration supplied at build time (Vite VITE_* variables).
// The frontend is a public OIDC client: there is no client secret, and no credentials or tokens are configured here.

export const config = {
  keycloakUrl: import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:8081',
  keycloakRealm: import.meta.env.VITE_KEYCLOAK_REALM || 'fraud-engine',
  keycloakClientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'fraud-rule-admin-ui',
  /** Relative path: requests go to the same origin and are proxied to the backend by nginx / the Vite dev server. */
  rulesApiPath: '/api/v1/rules',
  /** GET (RULE_ADMIN, RULE_VIEWER) and PUT (RULE_ADMIN) the global fraud threshold. */
  fraudConfigurationApiPath: '/api/v1/fraud-configuration',
  /** GET (RULE_ADMIN, RULE_VIEWER) the fraud configuration history, newest first. */
  fraudConfigurationVersionsApiPath: '/api/v1/fraud-configuration/versions',
} as const;

/** Realm role required by SecurityConfig for POST /api/v1/rules. */
export const RULE_ADMIN_ROLE = 'RULE_ADMIN';

/** Realm role allowed by SecurityConfig to read rules and the fraud configuration, but not to change them. */
export const RULE_VIEWER_ROLE = 'RULE_VIEWER';
