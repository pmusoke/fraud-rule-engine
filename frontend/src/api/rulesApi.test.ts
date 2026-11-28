import { describe, expect, it, vi } from 'vitest';
import type { RulePayload } from '../rule/ruleForm';
import { createRule } from './rulesApi';

const payload: RulePayload = {
  name: 'High value',
  ruleType: 'SOFT',
  weight: 40,
  active: true,
  conditions: { type: 'CONDITION', field: 'amount', operator: 'GT', value: 25000 },
};

function respond(status: number, body: string, contentType = 'application/json') {
  return vi.fn<typeof fetch>().mockResolvedValue(new Response(body, { status, headers: { 'Content-Type': contentType } }));
}

describe('createRule', () => {
  it('posts the payload as JSON with the bearer token to the relative rules endpoint', async () => {
    const fetchMock = respond(201, JSON.stringify(payload));
    const result = await createRule(payload, 'access-token', fetchMock);

    expect(result).toEqual({ ok: true, rule: { name: 'High value', ruleType: 'SOFT', weight: 40, active: true } });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe('/api/v1/rules');
    expect(init?.method).toBe('POST');
    expect(init?.credentials).toBe('omit');
    expect(init?.headers).toMatchObject({
      Authorization: 'Bearer access-token',
      'Content-Type': 'application/json',
      Accept: 'application/json',
    });
    expect(JSON.parse(String(init?.body))).toEqual(payload);
  });

  it('shows the backend rule validation message for 400 responses', async () => {
    const body = JSON.stringify({ status: 400, error: 'Bad Request', message: 'Hard rule should not have a weight' });
    const result = await createRule(payload, 't', respond(400, body));
    expect(result).toEqual({ ok: false, kind: 'validation', message: 'Hard rule should not have a weight' });
  });

  it('shows plain-text bean validation responses', async () => {
    const result = await createRule(payload, 't', respond(400, 'Request validation failed', 'text/plain'));
    expect(result).toEqual({ ok: false, kind: 'validation', message: 'Request validation failed' });
  });

  it('falls back to a generic message for 400 responses without a usable message', async () => {
    const result = await createRule(payload, 't', respond(400, JSON.stringify({ status: 400, error: 'Bad Request' })));
    expect(result.ok).toBe(false);
    expect(!result.ok && result.message).toMatch(/rejected by the server/);
  });

  it('maps 401 and 403 to session and authorisation messages', async () => {
    expect(await createRule(payload, 't', respond(401, ''))).toMatchObject({ ok: false, kind: 'unauthenticated' });
    const forbidden = await createRule(payload, 't', respond(403, ''));
    expect(forbidden).toMatchObject({ ok: false, kind: 'forbidden' });
    expect(!forbidden.ok && forbidden.message).toMatch(/RULE_ADMIN/);
  });

  it('does not expose server error bodies', async () => {
    const result = await createRule(payload, 't', respond(500, '{"trace":"java.lang.NullPointerException at com.fraudengine..."}'));
    expect(result).toMatchObject({ ok: false, kind: 'server' });
    expect(!result.ok && result.message).not.toMatch(/NullPointer|fraudengine/);
  });

  it('reports network failures', async () => {
    const fetchMock = vi.fn<typeof fetch>().mockRejectedValue(new TypeError('Failed to fetch'));
    expect(await createRule(payload, 't', fetchMock)).toMatchObject({ ok: false, kind: 'network' });
  });
});
