// Keycloak authentication using the Authorization Code Flow with PKCE (S256) for the public client
// "fraud-rule-admin-ui".
//
// Tokens are held only in memory by the keycloak-js instance: they are never written to localStorage,
// sessionStorage or cookies by this application, and are never logged. A page reload starts a new login round trip
// (served silently from the Keycloak SSO session when one exists).

import Keycloak from 'keycloak-js';
import { config, RULE_ADMIN_ROLE, RULE_VIEWER_ROLE } from '../config';

const keycloak = new Keycloak({
  url: config.keycloakUrl,
  realm: config.keycloakRealm,
  clientId: config.keycloakClientId,
});

/** Minimum remaining token validity (seconds) before an API call; access tokens in this realm last 300 seconds. */
const MIN_TOKEN_VALIDITY_SECONDS = 30;

export interface AuthenticatedUser {
  readonly username: string;
  readonly displayName: string;
  readonly roles: readonly string[];
  readonly isRuleAdmin: boolean;
  readonly isRuleViewer: boolean;
}

let initialised: Promise<void> | undefined;

/** Redirects to the Keycloak login page if there is no session; resolves once the user is authenticated. */
export function initAuth(): Promise<void> {
  initialised ??= keycloak
    .init({
      onLoad: 'login-required',
      pkceMethod: 'S256',
      responseMode: 'fragment',
      checkLoginIframe: false,
    })
    .then((authenticated) => {
      if (!authenticated) {
        throw new Error('Authentication did not complete.');
      }
    });
  return initialised;
}

export function getUser(): AuthenticatedUser {
  const token = keycloak.tokenParsed as
    | { preferred_username?: string; name?: string; realm_access?: { roles?: unknown } }
    | undefined;
  const rawRoles = token?.realm_access?.roles;
  const roles = Array.isArray(rawRoles) ? rawRoles.filter((role): role is string => typeof role === 'string') : [];
  const username = token?.preferred_username ?? 'unknown';
  return {
    username,
    displayName: token?.name?.trim() || username,
    roles,
    isRuleAdmin: roles.includes(RULE_ADMIN_ROLE),
    isRuleViewer: roles.includes(RULE_VIEWER_ROLE),
  };
}

export class SessionExpiredError extends Error {
  constructor() {
    super('Your session has expired. Please sign in again.');
    this.name = 'SessionExpiredError';
  }
}

/** Returns a valid access token, refreshing it first when it is close to expiry. */
export async function getAccessToken(): Promise<string> {
  try {
    await keycloak.updateToken(MIN_TOKEN_VALIDITY_SECONDS);
  } catch {
    throw new SessionExpiredError();
  }
  if (!keycloak.token) {
    throw new SessionExpiredError();
  }
  return keycloak.token;
}

export function login(): Promise<void> {
  return keycloak.login();
}

export function logout(): Promise<void> {
  return keycloak.logout({ redirectUri: `${window.location.origin}/` });
}
