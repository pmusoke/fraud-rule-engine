// Client for the fraud configuration endpoints. Maps HTTP outcomes to user-facing messages without exposing
// response internals, and validates response shapes so that a malformed body is never shown as real data.

import { config } from '../config';
import type {
  FraudConfiguration,
  FraudConfigurationUpdate,
  FraudConfigurationVersion,
} from '../fraudConfig/fraudConfiguration';

export type FraudConfigurationErrorKind =
  | 'validation'
  | 'unauthenticated'
  | 'forbidden'
  | 'conflict'
  | 'server'
  | 'network';

export interface FraudConfigurationError {
  readonly ok: false;
  readonly kind: FraudConfigurationErrorKind;
  readonly message: string;
  /** Per-field messages from backend bean validation, keyed by request field name. */
  readonly fieldErrors: Readonly<Record<string, string>>;
}

export type ApiResult<T> = { readonly ok: true; readonly value: T } | FraudConfigurationError;

/** Longest backend message shown to the user (the backend already bounds its messages). */
const MAX_MESSAGE_LENGTH = 300;

export const CONFLICT_MESSAGE =
  'The fraud configuration has been changed by another administrator since you loaded it. ' +
  'Your change was not saved. Load the latest configuration, review it, and then submit your change again.';

type Fetch = typeof fetch;

export async function getFraudConfiguration(accessToken: string, fetchImpl: Fetch = fetch): Promise<ApiResult<FraudConfiguration>> {
  return send(config.fraudConfigurationApiPath, 'GET', accessToken, undefined, toConfiguration, 'read', fetchImpl);
}

export async function getFraudConfigurationHistory(
  accessToken: string,
  fetchImpl: Fetch = fetch,
): Promise<ApiResult<FraudConfigurationVersion[]>> {
  return send(config.fraudConfigurationVersionsApiPath, 'GET', accessToken, undefined, toHistory, 'read', fetchImpl);
}

export async function updateFraudConfiguration(
  update: FraudConfigurationUpdate,
  accessToken: string,
  fetchImpl: Fetch = fetch,
): Promise<ApiResult<FraudConfiguration>> {
  return send(config.fraudConfigurationApiPath, 'PUT', accessToken, update, toConfiguration, 'update', fetchImpl);
}

type Purpose = 'read' | 'update';

async function send<T>(
  path: string,
  method: 'GET' | 'PUT',
  accessToken: string,
  body: FraudConfigurationUpdate | undefined,
  parse: (value: unknown) => T | undefined,
  purpose: Purpose,
  fetchImpl: Fetch,
): Promise<ApiResult<T>> {
  const headers: Record<string, string> = { Accept: 'application/json', Authorization: `Bearer ${accessToken}` };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  let response: Response;
  try {
    response = await fetchImpl(path, {
      method,
      headers,
      // Thresholds are safe integers, so JSON.stringify writes exactly the digits that were validated
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'omit',
      cache: 'no-store',
    });
  } catch {
    return failure('network', 'The fraud configuration service could not be reached. Check that the backend is running and try again.');
  }

  if (response.ok) {
    const value = parse(await readJson(response));
    return value === undefined
      ? failure('server', 'The fraud configuration service returned an unexpected response. Please try again later.')
      : { ok: true, value };
  }

  switch (response.status) {
    case 400:
      return readValidationError(response);
    case 401:
      return failure('unauthenticated', 'Your session is no longer valid. Please sign in again.');
    case 403:
      return failure(
        'forbidden',
        purpose === 'update'
          ? 'Your account is not allowed to change the fraud configuration. The RULE_ADMIN role is required.'
          : 'Your account is not allowed to view the fraud configuration. The RULE_ADMIN or RULE_VIEWER role is required.',
      );
    case 409:
      return failure('conflict', CONFLICT_MESSAGE);
    default:
      return failure(
        'server',
        `The fraud configuration service could not ${purpose === 'update' ? 'save the change' : 'load the configuration'} (HTTP ${response.status}). Please try again later.`,
      );
  }
}

function failure(
  kind: FraudConfigurationErrorKind,
  message: string,
  fieldErrors: Readonly<Record<string, string>> = {},
): FraudConfigurationError {
  return { ok: false, kind, message, fieldErrors };
}

async function readJson(response: Response): Promise<unknown> {
  try {
    return await response.json();
  } catch {
    return undefined;
  }
}

/**
 * Handles the three 400 shapes the backend produces:
 *   bean validation    {"status":400,"error":"Bad Request","message":"Fraud configuration validation failed","fieldErrors":{...}}
 *   service validation {"status":400,"error":"Bad Request","message":"Fraud threshold must be positive"}
 *   malformed JSON     Spring Boot's default {"timestamp":...,"status":400,"error":"Bad Request","path":...} (no message)
 */
async function readValidationError(response: Response): Promise<FraudConfigurationError> {
  const fallback = 'The change was rejected by the server. Check the threshold and change reason and try again.';
  const body = await readJson(response);
  if (!isRecord(body)) {
    return failure('validation', fallback);
  }

  const fieldErrors: Record<string, string> = {};
  if (isRecord(body.fieldErrors)) {
    for (const [field, message] of Object.entries(body.fieldErrors)) {
      if (typeof message === 'string' && message.trim() !== '') {
        fieldErrors[field] = clean(message);
      }
    }
  }

  const message = typeof body.message === 'string' && body.message.trim() !== '' ? clean(body.message) : fallback;
  return failure('validation', message, fieldErrors);
}

function clean(message: string): string {
  const text = message.replace(/\p{Cc}/gu, ' ').trim();
  return text.length > MAX_MESSAGE_LENGTH ? `${text.slice(0, MAX_MESSAGE_LENGTH)}…` : text;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isPositiveSafeInteger(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value > 0;
}

function optionalString(value: unknown): string | null | undefined {
  if (value === null || value === undefined) {
    return null;
  }
  return typeof value === 'string' ? value : undefined;
}

function toConfiguration(value: unknown): FraudConfiguration | undefined {
  if (
    !isRecord(value) ||
    !isPositiveSafeInteger(value.fraudThreshold) ||
    !isPositiveSafeInteger(value.versionNumber) ||
    typeof value.updatedAt !== 'string' ||
    typeof value.updatedBySubject !== 'string'
  ) {
    return undefined;
  }
  const updatedByUsername = optionalString(value.updatedByUsername);
  if (updatedByUsername === undefined) {
    return undefined;
  }
  return {
    fraudThreshold: value.fraudThreshold,
    versionNumber: value.versionNumber,
    updatedAt: value.updatedAt,
    updatedBySubject: value.updatedBySubject,
    updatedByUsername,
  };
}

function toVersion(value: unknown): FraudConfigurationVersion | undefined {
  if (
    !isRecord(value) ||
    !isPositiveSafeInteger(value.versionNumber) ||
    !isPositiveSafeInteger(value.fraudThreshold) ||
    typeof value.changedAt !== 'string' ||
    typeof value.changedBySubject !== 'string' ||
    typeof value.changeReason !== 'string'
  ) {
    return undefined;
  }
  const changedByUsername = optionalString(value.changedByUsername);
  if (changedByUsername === undefined) {
    return undefined;
  }
  return {
    versionNumber: value.versionNumber,
    fraudThreshold: value.fraudThreshold,
    changedAt: value.changedAt,
    changedBySubject: value.changedBySubject,
    changedByUsername,
    changeReason: value.changeReason,
  };
}

function toHistory(value: unknown): FraudConfigurationVersion[] | undefined {
  if (!Array.isArray(value)) {
    return undefined;
  }
  const versions: FraudConfigurationVersion[] = [];
  for (const item of value) {
    const version = toVersion(item);
    if (version === undefined) {
      return undefined;
    }
    versions.push(version);
  }
  return versions;
}

/** Loading state of a configuration resource; an error is shown as such and never replaced by default data. */
export type LoadState<T> =
  | { readonly status: 'loading' }
  | { readonly status: 'loaded'; readonly value: T }
  | { readonly status: 'error'; readonly error: FraudConfigurationError };
