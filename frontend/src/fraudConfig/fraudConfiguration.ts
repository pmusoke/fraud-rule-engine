// Validation, permissions and display helpers for the global fraud threshold configuration.
//
// Limits mirror UpdateFraudConfigurationDto / FraudConfigurationServiceImpl:
//   fraudThreshold  whole JSON number, 1 to 9007199254740991 (Number.MAX_SAFE_INTEGER) inclusive
//   changeReason    mandatory, not blank, at most 255 characters (checked before the backend strips whitespace)

import type { FraudConfigurationError } from '../api/fraudConfigurationApi';
import type { AuthenticatedUser } from '../auth/keycloak';

export const MIN_FRAUD_THRESHOLD = 1;
/** Equal to Number.MAX_SAFE_INTEGER, so every accepted threshold is represented exactly as a JavaScript number. */
export const MAX_FRAUD_THRESHOLD = 9_007_199_254_740_991;
export const MAX_FRAUD_THRESHOLD_TEXT = '9007199254740991';
export const CHANGE_REASON_MAX_LENGTH = 255;

export interface FraudConfiguration {
  readonly fraudThreshold: number;
  readonly versionNumber: number;
  readonly updatedAt: string;
  readonly updatedBySubject: string;
  readonly updatedByUsername: string | null;
}

export interface FraudConfigurationVersion {
  readonly versionNumber: number;
  readonly fraudThreshold: number;
  readonly changedAt: string;
  readonly changedBySubject: string;
  readonly changedByUsername: string | null;
  readonly changeReason: string;
}

export interface FraudConfigurationUpdate {
  readonly fraudThreshold: number;
  readonly expectedVersion: number;
  readonly changeReason: string;
}

export type ThresholdValidation =
  | { readonly ok: true; readonly value: number }
  | { readonly ok: false; readonly error: string };

const WHOLE_NUMBER = /^[0-9]+$/;

export const THRESHOLD_TOO_LARGE_MESSAGE = 'Threshold exceeds the maximum supported value.';

/**
 * Validates the raw text of the threshold field before converting it to a number. Only plain decimal digits are
 * accepted, so fractions ("70.5", "70.0"), scientific notation ("7e1"), signs, separators and hexadecimal are
 * rejected rather than coerced. The range is checked with BigInt so that values beyond Number.MAX_SAFE_INTEGER
 * are rejected instead of being silently rounded.
 */
export function validateThreshold(raw: string): ThresholdValidation {
  const text = raw.trim();
  if (text === '') {
    return { ok: false, error: 'Enter a fraud threshold.' };
  }
  if (!WHOLE_NUMBER.test(text)) {
    return {
      ok: false,
      error: 'Enter a whole number using digits only (no decimals, signs, separators or exponents).',
    };
  }
  const value = BigInt(text);
  if (value < BigInt(MIN_FRAUD_THRESHOLD)) {
    return {
      ok: false,
      error: 'Enter a positive whole number.',
    };
  }
  if (value > BigInt(MAX_FRAUD_THRESHOLD)) {
    return { ok: false, error: THRESHOLD_TOO_LARGE_MESSAGE };
  }
  const number = Number(value);
  // Defensive: guaranteed by the range check, but never submit a value that differs from what was typed
  if (!Number.isSafeInteger(number) || BigInt(number) !== value) {
    return { ok: false, error: THRESHOLD_TOO_LARGE_MESSAGE };
  }
  return { ok: true, value: number };
}

export function validateChangeReason(raw: string): string | undefined {
  if (raw.trim() === '') {
    return 'Enter the reason for this change.';
  }
  if (raw.length > CHANGE_REASON_MAX_LENGTH) {
    return `The change reason must be ${CHANGE_REASON_MAX_LENGTH} characters or fewer (currently ${raw.length}).`;
  }
  return undefined;
}

export interface FraudConfigurationPermissions {
  /** May open the Fraud Configuration tab and read the current configuration and history. */
  readonly canView: boolean;
  /** May see and use the threshold editing form. */
  readonly canUpdate: boolean;
}

/** UI permissions only; Spring Security remains the authorisation boundary for every request. */
export function fraudConfigurationPermissions(user: Pick<AuthenticatedUser, 'isRuleAdmin' | 'isRuleViewer'>): FraudConfigurationPermissions {
  return {
    canView: user.isRuleAdmin || user.isRuleViewer,
    canUpdate: user.isRuleAdmin,
  };
}

const INTEGER_FORMAT = new Intl.NumberFormat('en-GB', { maximumFractionDigits: 0 });
const TIMESTAMP_FORMAT = new Intl.DateTimeFormat('en-GB', {
  year: 'numeric',
  month: 'short',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hour12: false,
  timeZone: 'UTC',
});

/** Formats a safe integer exactly, with thousands separators (e.g. 9,007,199,254,740,991). */
export function formatThreshold(value: number): string {
  return INTEGER_FORMAT.format(value);
}

export function formatTimestamp(value: string): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : `${TIMESTAMP_FORMAT.format(date)} UTC`;
}

/** Prefers the human-readable username and falls back to the JWT subject. */
export function describeActor(username: string | null, subject: string): string {
  return username && username.trim() !== '' ? username : subject;
}

/** History rows newest first, independent of the order the backend returned them in. */
export function sortHistoryNewestFirst(versions: readonly FraudConfigurationVersion[]): FraudConfigurationVersion[] {
  return [...versions].sort((a, b) => b.versionNumber - a.versionNumber);
}

/** Current threshold as used across the UI; "unavailable" is never replaced by a default value. */
export type ThresholdState =
  | { readonly status: 'loading' }
  | { readonly status: 'loaded'; readonly value: number }
  | { readonly status: 'unavailable' };

export function describeThreshold(threshold: ThresholdState): string {
  switch (threshold.status) {
    case 'loaded':
      return formatThreshold(threshold.value);
    case 'loading':
      return 'the configured fraud threshold (loading…)';
    case 'unavailable':
      return 'the configured fraud threshold (currently unavailable)';
  }
}

export type PreparedUpdate =
  | { readonly ok: true; readonly update: FraudConfigurationUpdate }
  | { readonly ok: false; readonly thresholdError: string | undefined; readonly reasonError: string | undefined };

/**
 * Builds the PUT request from the raw form input. expectedVersion always comes from the configuration last
 * retrieved from the backend, never from user input, so a stale form can never overwrite a newer version.
 */
export function prepareUpdate(thresholdInput: string, reasonInput: string, current: FraudConfiguration): PreparedUpdate {
  const threshold = validateThreshold(thresholdInput);
  const reasonError = validateChangeReason(reasonInput);
  if (!threshold.ok || reasonError !== undefined) {
    return { ok: false, thresholdError: threshold.ok ? undefined : threshold.error, reasonError };
  }
  return {
    ok: true,
    update: { fraudThreshold: threshold.value, expectedVersion: current.versionNumber, changeReason: reasonInput },
  };
}

/** Outcome of the most recent update attempt on the threshold form. */
export type UpdateStatus =
  | { readonly kind: 'idle' }
  | { readonly kind: 'submitting' }
  | { readonly kind: 'success'; readonly configuration: FraudConfiguration }
  | { readonly kind: 'error'; readonly error: FraudConfigurationError; readonly atVersion: number };

/**
 * After a 409 the form stays blocked until the administrator has retrieved a different version from the backend.
 * Nothing is ever resubmitted automatically.
 *   none      no unresolved conflict
 *   blocking  conflict reported for the version still displayed: submission is disabled
 *   resolved  a newer version has since been loaded: the administrator may review it and submit again
 */
export function conflictState(status: UpdateStatus, currentVersion: number): 'none' | 'blocking' | 'resolved' {
  if (status.kind !== 'error' || status.error.kind !== 'conflict') {
    return 'none';
  }
  return status.atVersion === currentVersion ? 'blocking' : 'resolved';
}
