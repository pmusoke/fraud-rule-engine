import type { CreateRuleErrorKind, CreatedRule } from '../api/rulesApi';

export type SubmitStatus =
  | { readonly kind: 'idle' }
  | { readonly kind: 'submitting' }
  | { readonly kind: 'success'; readonly rule: CreatedRule }
  | { readonly kind: 'error'; readonly errorKind: CreateRuleErrorKind; readonly message: string };

interface StatusBannerProps {
  readonly status: SubmitStatus;
  readonly onDismiss: () => void;
  readonly onSignIn: () => void;
}

const ERROR_TITLES: Record<CreateRuleErrorKind, string> = {
  validation: 'The rule could not be created',
  unauthenticated: 'Session expired',
  forbidden: 'Not authorised',
  server: 'Something went wrong',
  network: 'Service unavailable',
};

export function StatusBanner({ status, onDismiss, onSignIn }: StatusBannerProps) {
  return (
    <div className="status-region" aria-live="polite" aria-atomic="true">
      {status.kind === 'submitting' && (
        <div className="notice notice--info" role="status">
          <span className="spinner" aria-hidden="true" /> Submitting the rule to the rule service…
        </div>
      )}

      {status.kind === 'success' && (
        <div className="notice notice--success" role="status">
          <div className="notice__body">
            <strong>Rule created.</strong> “{status.rule.name}” was saved as a {status.rule.ruleType.toLowerCase()} rule
            {status.rule.weight !== null ? ` with weight ${status.rule.weight}` : ''} and is{' '}
            {status.rule.active ? 'active' : 'inactive'}. The form has been cleared for the next rule.
          </div>
          <button type="button" className="notice__dismiss" onClick={onDismiss} aria-label="Dismiss message">
            ×
          </button>
        </div>
      )}

      {status.kind === 'error' && (
        <div className="notice notice--error" role="alert">
          <div className="notice__body">
            <strong>{ERROR_TITLES[status.errorKind]}.</strong> {status.message}
            {status.errorKind === 'unauthenticated' && (
              <div className="notice__actions">
                <button type="button" className="button button--small button--secondary" onClick={onSignIn}>
                  Sign in again
                </button>
                <span className="notice__hint">Copy the JSON preview first if you want to keep this draft.</span>
              </div>
            )}
          </div>
          <button type="button" className="notice__dismiss" onClick={onDismiss} aria-label="Dismiss message">
            ×
          </button>
        </div>
      )}
    </div>
  );
}
