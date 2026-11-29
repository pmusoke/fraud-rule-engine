import { describe, expect, it, vi } from 'vitest';
import {
  CONFLICT_MESSAGE,
  getFraudConfiguration,
  getFraudConfigurationHistory,
  updateFraudConfiguration,
} from './fraudConfigurationApi';

const configurationBody = {
  fraudThreshold: 70,
  versionNumber: 1,
  updatedAt: '2026-11-29T10:15:30.123456Z',
  updatedBySubject: 'SYSTEM',
  updatedByUsername: 'SYSTEM',
};

const historyBody = [
  {
    versionNumber: 2,
    fraudThreshold: 100,
    changedAt: '2026-11-29T11:00:00Z',
    changedBySubject: 'admin-subject',
    changedByUsername: 'admin',
    changeReason: 'Adjust fraud risk appetite',
  },
  {
    versionNumber: 1,
    fraudThreshold: 70,
    changedAt: '2026-11-29T10:15:30Z',
    changedBySubject: 'SYSTEM',
    changedByUsername: null,
    changeReason: 'Initial configuration',
  },
];

const update = { fraudThreshold: 100, expectedVersion: 1, changeReason: 'Adjust fraud risk appetite' };

function respond(status: number, body: string, contentType = 'application/json') {
  return vi.fn<typeof fetch>().mockResolvedValue(new Response(body, { status, headers: { 'Content-Type': contentType } }));
}

function json(status: number, body: unknown) {
  return respond(status, JSON.stringify(body));
}

describe('getFraudConfiguration', () => {
  it('sends an authenticated GET to the relative configuration endpoint', async () => {
    const fetchMock = json(200, configurationBody);
    const result = await getFraudConfiguration('access-token', fetchMock);

    expect(result).toEqual({ ok: true, value: configurationBody });
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe('/api/v1/fraud-configuration');
    expect(init?.method).toBe('GET');
    expect(init?.body).toBeUndefined();
    expect(init?.credentials).toBe('omit');
    expect(init?.cache).toBe('no-store');
    expect(init?.headers).toEqual({ Accept: 'application/json', Authorization: 'Bearer access-token' });
  });

  it('reads the maximum threshold exactly', async () => {
    const result = await getFraudConfiguration('t', respond(200, '{"fraudThreshold":9007199254740991,"versionNumber":2,"updatedAt":"x","updatedBySubject":"s","updatedByUsername":null}'));
    expect(result.ok && result.value.fraudThreshold).toBe(9_007_199_254_740_991);
    expect(result.ok && result.value.updatedByUsername).toBeNull();
  });

  it.each([
    ['an unsafe threshold', { ...configurationBody, fraudThreshold: 9_007_199_254_740_992 }],
    ['a fractional threshold', { ...configurationBody, fraudThreshold: 70.5 }],
    ['a string threshold', { ...configurationBody, fraudThreshold: '70' }],
    ['a missing version', { ...configurationBody, versionNumber: undefined }],
    ['a non-object body', [configurationBody]],
  ])('treats %s as an unexpected response instead of displaying it', async (_name, body) => {
    const result = await getFraudConfiguration('t', json(200, body));
    expect(result).toMatchObject({ ok: false, kind: 'server' });
  });

  it('treats a non-JSON success body as unexpected', async () => {
    const result = await getFraudConfiguration('t', respond(200, '<html>', 'text/html'));
    expect(result).toMatchObject({ ok: false, kind: 'server' });
  });

  it('explains a 403 for a user without a configuration role', async () => {
    const result = await getFraudConfiguration('t', respond(403, ''));
    expect(result).toEqual({
      ok: false,
      kind: 'forbidden',
      message: 'Your account is not allowed to view the fraud configuration. The RULE_ADMIN or RULE_VIEWER role is required.',
      fieldErrors: {},
    });
  });
});

describe('getFraudConfigurationHistory', () => {
  it('sends an authenticated GET and returns every version', async () => {
    const fetchMock = json(200, historyBody);
    const result = await getFraudConfigurationHistory('access-token', fetchMock);

    expect(result).toEqual({ ok: true, value: historyBody });
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe('/api/v1/fraud-configuration/versions');
    expect(init?.method).toBe('GET');
  });

  it('rejects a history containing a malformed version', async () => {
    const result = await getFraudConfigurationHistory('t', json(200, [historyBody[0], { versionNumber: 1 }]));
    expect(result).toMatchObject({ ok: false, kind: 'server' });
  });

  it('rejects a non-array history', async () => {
    const result = await getFraudConfigurationHistory('t', json(200, { versions: historyBody }));
    expect(result).toMatchObject({ ok: false, kind: 'server' });
  });
});

describe('updateFraudConfiguration', () => {
  it('sends the threshold, backend version and reason as a JSON PUT', async () => {
    const saved = { ...configurationBody, fraudThreshold: 100, versionNumber: 2, updatedBySubject: 'admin-subject', updatedByUsername: 'admin' };
    const fetchMock = json(200, saved);
    const result = await updateFraudConfiguration(update, 'access-token', fetchMock);

    expect(result).toEqual({ ok: true, value: saved });
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe('/api/v1/fraud-configuration');
    expect(init?.method).toBe('PUT');
    expect(init?.headers).toEqual({
      Accept: 'application/json',
      Authorization: 'Bearer access-token',
      'Content-Type': 'application/json',
    });
    expect(init?.body).toBe('{"fraudThreshold":100,"expectedVersion":1,"changeReason":"Adjust fraud risk appetite"}');
  });

  it('writes the maximum threshold as an exact whole JSON number', async () => {
    const fetchMock = json(200, { ...configurationBody, fraudThreshold: 9_007_199_254_740_991, versionNumber: 2 });
    await updateFraudConfiguration({ ...update, fraudThreshold: 9_007_199_254_740_991 }, 't', fetchMock);
    expect(String(fetchMock.mock.calls[0]?.[1]?.body)).toContain('"fraudThreshold":9007199254740991,');
  });

  it('returns backend fieldErrors from bean validation', async () => {
    const body = {
      status: 400,
      error: 'Bad Request',
      message: 'Fraud configuration validation failed',
      fieldErrors: { fraudThreshold: 'Fraud threshold must not exceed 9007199254740991', changeReason: 'must not be blank' },
    };
    const result = await updateFraudConfiguration(update, 't', json(400, body));
    expect(result).toEqual({
      ok: false,
      kind: 'validation',
      message: 'Fraud configuration validation failed',
      fieldErrors: { fraudThreshold: 'Fraud threshold must not exceed 9007199254740991', changeReason: 'must not be blank' },
    });
  });

  it('returns the message from service validation', async () => {
    const body = { status: 400, error: 'Bad Request', message: 'Fraud threshold must be positive' };
    const result = await updateFraudConfiguration(update, 't', json(400, body));
    expect(result).toEqual({ ok: false, kind: 'validation', message: 'Fraud threshold must be positive', fieldErrors: {} });
  });

  it("handles Spring Boot's default malformed-request response, which has no message", async () => {
    const body = { timestamp: '2026-11-29T10:00:00.000+00:00', status: 400, error: 'Bad Request', path: '/api/v1/fraud-configuration' };
    const result = await updateFraudConfiguration(update, 't', json(400, body));
    expect(result).toEqual({
      ok: false,
      kind: 'validation',
      message: 'The change was rejected by the server. Check the threshold and change reason and try again.',
      fieldErrors: {},
    });
  });

  it.each([
    ['an empty body', ''],
    ['plain text', 'Request validation failed'],
    ['invalid JSON', '{"status":400'],
  ])('falls back to a generic message for a 400 with %s', async (_name, body) => {
    const result = await updateFraudConfiguration(update, 't', respond(400, body, 'text/plain'));
    expect(result).toMatchObject({ ok: false, kind: 'validation', fieldErrors: {} });
  });

  it('strips control characters and bounds backend messages', async () => {
    const body = { status: 400, message: `Bad\r\nvalue ${'x'.repeat(400)}`, fieldErrors: { changeReason: 'too\nlong', ignored: 5 } };
    const result = await updateFraudConfiguration(update, 't', json(400, body));
    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.message).not.toMatch(/[\r\n]/);
      expect(result.message.length).toBe(301);
      expect(result.fieldErrors).toEqual({ changeReason: 'too long' });
    }
  });

  it('explains a 409 conflict without retrying', async () => {
    const fetchMock = json(409, { status: 409, error: 'Conflict', message: 'Fraud configuration version conflict. Expected version: 1, current version: 2' });
    const result = await updateFraudConfiguration(update, 't', fetchMock);

    expect(result).toEqual({ ok: false, kind: 'conflict', message: CONFLICT_MESSAGE, fieldErrors: {} });
    expect(CONFLICT_MESSAGE).toContain('Load the latest configuration');
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('maps 401 to an expired session', async () => {
    const result = await updateFraudConfiguration(update, 't', respond(401, ''));
    expect(result).toMatchObject({ ok: false, kind: 'unauthenticated', message: 'Your session is no longer valid. Please sign in again.' });
  });

  it('explains that updates need RULE_ADMIN on 403', async () => {
    const result = await updateFraudConfiguration(update, 't', respond(403, ''));
    expect(result).toMatchObject({
      ok: false,
      kind: 'forbidden',
      message: 'Your account is not allowed to change the fraud configuration. The RULE_ADMIN role is required.',
    });
  });

  it.each([500, 502, 503])('reports HTTP %i as a server error without exposing the body', async (status) => {
    const result = await updateFraudConfiguration(update, 't', respond(status, 'java.lang.IllegalStateException: boom', 'text/plain'));
    expect(result).toEqual({
      ok: false,
      kind: 'server',
      message: `The fraud configuration service could not save the change (HTTP ${status}). Please try again later.`,
      fieldErrors: {},
    });
  });

  it('reports network failures', async () => {
    const fetchMock = vi.fn<typeof fetch>().mockRejectedValue(new TypeError('Failed to fetch'));
    const result = await updateFraudConfiguration(update, 't', fetchMock);
    expect(result).toMatchObject({ ok: false, kind: 'network' });
  });
});
