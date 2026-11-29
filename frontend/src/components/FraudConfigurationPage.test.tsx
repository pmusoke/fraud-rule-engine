// Static rendering tests (react-dom/server in the Node test environment, no DOM library required).

import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it, vi } from 'vitest';
import type { LoadState } from '../api/fraudConfigurationApi';
import type { FraudConfiguration, FraudConfigurationVersion } from '../fraudConfig/fraudConfiguration';
import { initialFormState } from '../rule/ruleForm';
import { FraudConfigurationPage } from './FraudConfigurationPage';
import { RuleDetailsCard } from './RuleDetailsCard';

const configuration: LoadState<FraudConfiguration> = {
  status: 'loaded',
  value: {
    fraudThreshold: 9_007_199_254_740_991,
    versionNumber: 4,
    updatedAt: '2026-11-29T10:15:30Z',
    updatedBySubject: 'admin-subject',
    updatedByUsername: 'alice',
  },
};

const history: LoadState<FraudConfigurationVersion[]> = {
  status: 'loaded',
  value: [
    { versionNumber: 1, fraudThreshold: 70, changedAt: '2026-11-01T09:00:00Z', changedBySubject: 'SYSTEM', changedByUsername: 'SYSTEM', changeReason: 'Initial configuration' },
    { versionNumber: 4, fraudThreshold: 9_007_199_254_740_991, changedAt: '2026-11-29T10:15:30Z', changedBySubject: 'admin-subject', changedByUsername: 'alice', changeReason: 'Raise to <maximum>' },
    { versionNumber: 2, fraudThreshold: 100, changedAt: '2026-11-10T09:00:00Z', changedBySubject: 'subject-only', changedByUsername: null, changeReason: 'Adjust fraud risk appetite' },
  ],
};

const unavailable = (message: string) =>
  ({ status: 'error', error: { ok: false, kind: 'network', message, fieldErrors: {} } }) as const;

function render(overrides: Partial<Parameters<typeof FraudConfigurationPage>[0]> = {}) {
  return renderToStaticMarkup(
    <FraudConfigurationPage
      permissions={{ canView: true, canUpdate: true }}
      configuration={configuration}
      history={history}
      onReload={vi.fn()}
      onUpdate={vi.fn()}
      onSignIn={vi.fn()}
      {...overrides}
    />,
  );
}

describe('FraudConfigurationPage', () => {
  it('shows the current threshold, version, timestamp and user', () => {
    const html = render();
    expect(html).toContain('data-testid="current-threshold">9,007,199,254,740,991<');
    expect(html).toContain('<dd>4</dd>');
    expect(html).toContain('29 Nov 2026, 10:15:30 UTC');
    expect(html).toContain('<dd>alice</dd>');
  });

  it('shows the editing form to RULE_ADMIN', () => {
    const html = render({ permissions: { canView: true, canUpdate: true } });
    expect(html).toContain('id="fraud-threshold"');
    expect(html).toContain('id="change-reason"');
    expect(html).toContain('Update threshold');
    expect(html).toContain('Enter a positive whole number.');
    expect(html).not.toContain('9007199254740991.');
    expect(html).not.toContain('Read-only access');
  });

  it('hides every editing control from RULE_VIEWER', () => {
    const html = render({ permissions: { canView: true, canUpdate: false } });
    expect(html).not.toContain('id="fraud-threshold"');
    expect(html).not.toContain('id="change-reason"');
    expect(html).not.toContain('Update threshold');
    expect(html).not.toContain('<form');
    expect(html).toContain('Read-only access');
    // Viewers still see the configuration and its history
    expect(html).toContain('9,007,199,254,740,991');
    expect(html).toContain('Configuration history');
  });

  it('renders history newest first with username or subject, escaping reasons', () => {
    const html = render();
    const rows = [...html.matchAll(/<tr><td>(\d+)<\/td>/g)].map((match) => match[1]);
    expect(rows).toEqual(['4', '2', '1']);
    expect(html).toContain('<td>subject-only</td>');
    expect(html).toContain('<td>alice</td>');
    expect(html).toContain('Raise to &lt;maximum&gt;');
    expect(html).toContain('<td class="table__numeric">100</td>');
  });

  it('shows loading states', () => {
    const html = render({ configuration: { status: 'loading' }, history: { status: 'loading' } });
    expect(html).toContain('Loading the fraud configuration…');
    expect(html).toContain('Loading the configuration history…');
    expect(html).not.toContain('id="fraud-threshold"');
  });

  it('shows an unavailable state instead of a default threshold', () => {
    const html = render({ configuration: unavailable('The service could not be reached.'), history: unavailable('History down.') });
    expect(html).toContain('Fraud threshold unavailable.');
    expect(html).toContain('The service could not be reached.');
    expect(html).toContain('History unavailable.');
    expect(html).toContain('Try again');
    expect(html).not.toContain('data-testid="current-threshold"');
    expect(html).not.toContain('>70<');
    // Without a configuration from the backend there is no version to send, so no form is offered
    expect(html).not.toContain('id="fraud-threshold"');
  });

  it('offers sign-in when the session has expired', () => {
    const html = render({
      configuration: { status: 'error', error: { ok: false, kind: 'unauthenticated', message: 'Please sign in again.', fieldErrors: {} } },
    });
    expect(html).toContain('Sign in again');
  });

  it('states that HARD rules are independent of the threshold', () => {
    expect(render()).toContain('Hard rules are independent of the threshold');
  });
});

describe('RuleDetailsCard threshold explanation', () => {
  function renderCard(threshold: Parameters<typeof RuleDetailsCard>[0]['threshold']) {
    return renderToStaticMarkup(
      <RuleDetailsCard
        form={initialFormState()}
        dispatch={vi.fn()}
        nameError={undefined}
        weightError={undefined}
        showAllErrors={false}
        disabled={false}
        threshold={threshold}
      />,
    );
  }

  it('explains soft rules with the threshold from the backend', () => {
    expect(renderCard({ status: 'loaded', value: 120 })).toContain('Transactions are flagged at a combined score of 120.');
  });

  it('does not fall back to 70 when the threshold is unavailable', () => {
    const html = renderCard({ status: 'unavailable' });
    expect(html).toContain('the configured fraud threshold (currently unavailable)');
    expect(html).not.toContain('score of 70');
  });
});
