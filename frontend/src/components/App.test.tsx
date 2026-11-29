// Static rendering of the application shell and the existing rule creation page (no DOM library required).

import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it, vi } from 'vitest';
import type { AuthenticatedUser } from '../auth/keycloak';

vi.mock('../auth/keycloak', () => ({
  getAccessToken: vi.fn(),
  login: vi.fn(),
  logout: vi.fn(),
  SessionExpiredError: class SessionExpiredError extends Error {},
}));

const { App } = await import('./App');
const { CreateRulePage } = await import('./CreateRulePage');

const user = (roles: { isRuleAdmin: boolean; isRuleViewer: boolean }): AuthenticatedUser => ({
  username: 'user',
  displayName: 'Test User',
  roles: [],
  ...roles,
});

const admin = user({ isRuleAdmin: true, isRuleViewer: false });
const viewer = user({ isRuleAdmin: false, isRuleViewer: true });
const noRoles = user({ isRuleAdmin: false, isRuleViewer: false });

describe('App tabs', () => {
  it('shows Create Rule and Fraud Configuration tabs to RULE_ADMIN, with Create Rule selected', () => {
    const html = renderToStaticMarkup(<App user={admin} />);
    expect(html).toContain('role="tablist"');
    expect(html).toMatch(/aria-selected="true"[^>]*>Create Rule</);
    expect(html).toMatch(/aria-selected="false"[^>]*>Fraud Configuration</);
    expect(html).toContain('id="panel-fraud-configuration"');
  });

  it('shows the Fraud Configuration tab to RULE_VIEWER without editing controls', () => {
    const html = renderToStaticMarkup(<App user={viewer} />);
    expect(html).toContain('>Fraud Configuration<');
    expect(html).not.toContain('id="fraud-threshold"');
  });

  it('hides the Fraud Configuration tab from users without a configuration role', () => {
    const html = renderToStaticMarkup(<App user={noRoles} />);
    expect(html).toContain('>Create Rule<');
    expect(html).not.toContain('Fraud Configuration<');
    expect(html).not.toContain('id="panel-fraud-configuration"');
    // Their scoring explanation says the threshold is unavailable rather than assuming 70
    expect(html).toContain('the configured fraud threshold (currently unavailable)');
  });

  it('explains scoring as loading while the configuration is being retrieved', () => {
    const html = renderToStaticMarkup(<App user={admin} />);
    expect(html).toContain('the configured fraud threshold (loading…)');
    expect(html).not.toContain('combined score of 70');
  });
});

describe('CreateRulePage regression', () => {
  it('keeps the rule creation form for RULE_ADMIN', () => {
    const html = renderToStaticMarkup(<CreateRulePage user={admin} threshold={{ status: 'loaded', value: 85 }} />);
    expect(html).toContain('Create a fraud rule');
    expect(html).toContain('id="rule-name"');
    expect(html).toContain('Rule summary');
    expect(html).toContain('Clear form');
    expect(html).toMatch(/<button type="submit" class="button button--primary">Create rule<\/button>/);
    expect(html).toContain('Transactions are flagged at a combined score of 85.');
    expect(html).not.toContain('Read-only access');
  });

  it('keeps creation disabled for users without RULE_ADMIN', () => {
    const html = renderToStaticMarkup(<CreateRulePage user={viewer} threshold={{ status: 'loaded', value: 85 }} />);
    expect(html).toContain('Read-only access');
    expect(html).toMatch(/<button type="submit" class="button button--primary" disabled="" title="Requires the RULE_ADMIN role">Create rule<\/button>/);
  });
});
