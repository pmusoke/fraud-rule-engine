// Client for POST /api/v1/rules. Maps HTTP outcomes to user-facing messages without exposing response internals.

import { config } from '../config';
import type { RulePayload } from '../rule/ruleForm';

export interface CreatedRule {
  readonly name: string;
  readonly ruleType: string;
  readonly weight: number | null;
  readonly active: boolean;
}

export type CreateRuleResult =
  | { readonly ok: true; readonly rule: CreatedRule }
  | { readonly ok: false; readonly kind: CreateRuleErrorKind; readonly message: string };

export type CreateRuleErrorKind = 'validation' | 'unauthenticated' | 'forbidden' | 'server' | 'network';

/** Longest backend message shown to the user (the backend already bounds its messages). */
const MAX_MESSAGE_LENGTH = 300;

type Fetch = typeof fetch;

export async function createRule(
  payload: RulePayload,
  accessToken: string,
  fetchImpl: Fetch = fetch,
): Promise<CreateRuleResult> {
  let response: Response;
  try {
    response = await fetchImpl(config.rulesApiPath, {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: `Bearer ${accessToken}`,
      },
      body: JSON.stringify(payload),
      credentials: 'omit',
      cache: 'no-store',
    });
  } catch {
    return { ok: false, kind: 'network', message: 'The rule service could not be reached. Check that the backend is running and try again.' };
  }

  if (response.ok) {
    const body = await readJson(response);
    return { ok: true, rule: toCreatedRule(body, payload) };
  }

  switch (response.status) {
    case 400:
      return { ok: false, kind: 'validation', message: await readValidationMessage(response) };
    case 401:
      return { ok: false, kind: 'unauthenticated', message: 'Your session is no longer valid. Please sign in again.' };
    case 403:
      return {
        ok: false,
        kind: 'forbidden',
        message: 'Your account is not allowed to create rules. The RULE_ADMIN role is required.',
      };
    default:
      return {
        ok: false,
        kind: 'server',
        message: `The rule service could not create the rule (HTTP ${response.status}). Please try again later.`,
      };
  }
}

async function readJson(response: Response): Promise<unknown> {
  try {
    return await response.json();
  } catch {
    return undefined;
  }
}

/**
 * Extracts the validation message from a 400 response. Rule validation failures return
 * {"status":400,"error":"Bad Request","message":"..."}; bean validation failures return plain text.
 */
async function readValidationMessage(response: Response): Promise<string> {
  const fallback = 'The rule was rejected by the server. Check the rule details and try again.';
  let text: string;
  try {
    text = (await response.text()).trim();
  } catch {
    return fallback;
  }
  if (text === '') {
    return fallback;
  }
  let message: unknown = text;
  if (text.startsWith('{')) {
    try {
      const parsed: unknown = JSON.parse(text);
      message = isRecord(parsed) ? parsed.message : undefined;
    } catch {
      message = undefined;
    }
  }
  if (typeof message !== 'string' || message.trim() === '') {
    return fallback;
  }
  const clean = message.replace(/\p{Cc}/gu, ' ').trim();
  return clean.length > MAX_MESSAGE_LENGTH ? `${clean.slice(0, MAX_MESSAGE_LENGTH)}…` : clean;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function toCreatedRule(body: unknown, payload: RulePayload): CreatedRule {
  if (isRecord(body) && typeof body.name === 'string') {
    return {
      name: body.name,
      ruleType: typeof body.ruleType === 'string' ? body.ruleType : payload.ruleType,
      weight: typeof body.weight === 'number' ? body.weight : null,
      active: typeof body.active === 'boolean' ? body.active : payload.active,
    };
  }
  return { name: payload.name, ruleType: payload.ruleType, weight: payload.weight, active: payload.active };
}
