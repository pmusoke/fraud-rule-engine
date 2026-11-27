import { useCallback, useMemo, useReducer, useRef, useState, type FormEvent } from 'react';
import { createRule } from '../api/rulesApi';
import { getAccessToken, login, logout, SessionExpiredError, type AuthenticatedUser } from '../auth/keycloak';
import { RULE_ADMIN_ROLE } from '../config';
import { initialFormState, ruleFormReducer, toPayload } from '../rule/ruleForm';
import { validateRuleForm } from '../rule/validateRule';
import { ConditionBuilder } from './ConditionBuilder';
import { JsonPreview } from './JsonPreview';
import { RuleDetailsCard } from './RuleDetailsCard';
import { RuleSummary } from './RuleSummary';
import { StatusBanner, type SubmitStatus } from './StatusBanner';

interface AppProps {
  readonly user: AuthenticatedUser;
}

export function App({ user }: AppProps) {
  const [form, dispatch] = useReducer(ruleFormReducer, undefined, initialFormState);
  const [status, setStatus] = useState<SubmitStatus>({ kind: 'idle' });
  const [showAllErrors, setShowAllErrors] = useState(false);
  // Synchronous guard against double submission (state updates are not visible until the next render)
  const inFlight = useRef(false);

  const validation = useMemo(() => validateRuleForm(form), [form]);
  const payload = useMemo(() => toPayload(form), [form]);
  const submitting = status.kind === 'submitting';

  const handleSubmit = useCallback(
    async (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      if (inFlight.current || !user.isRuleAdmin) {
        return;
      }
      if (!validation.isValid) {
        setShowAllErrors(true);
        setStatus({
          kind: 'error',
          errorKind: 'validation',
          message: `Resolve ${validation.errorCount} issue${validation.errorCount === 1 ? '' : 's'} highlighted in the form before creating the rule.`,
        });
        return;
      }

      inFlight.current = true;
      setStatus({ kind: 'submitting' });
      try {
        const token = await getAccessToken();
        const result = await createRule(payload, token);
        if (result.ok) {
          setStatus({ kind: 'success', rule: result.rule });
          setShowAllErrors(false);
          dispatch({ type: 'reset' });
        } else {
          setStatus({ kind: 'error', errorKind: result.kind, message: result.message });
        }
      } catch (error) {
        setStatus(
          error instanceof SessionExpiredError
            ? { kind: 'error', errorKind: 'unauthenticated', message: error.message }
            : { kind: 'error', errorKind: 'server', message: 'An unexpected error occurred. Please try again.' },
        );
      } finally {
        inFlight.current = false;
      }
    },
    [payload, user.isRuleAdmin, validation],
  );

  const handleReset = () => {
    dispatch({ type: 'reset' });
    setShowAllErrors(false);
    setStatus({ kind: 'idle' });
  };

  return (
    <div className="app">
      <header className="app-header">
        <div className="app-header__inner">
          <div className="brand">
            <img className="brand__mark" src="/favicon.svg" alt="" width="32" height="32" />
            <div>
              <p className="brand__product">Fraud Rule Engine</p>
              <h1 className="brand__title">Rule administration</h1>
            </div>
          </div>
          <div className="user">
            <div className="user__details">
              <span className="user__name">{user.displayName}</span>
              <span className={`role-badge ${user.isRuleAdmin ? 'role-badge--admin' : 'role-badge--limited'}`}>
                {user.isRuleAdmin ? RULE_ADMIN_ROLE : 'View only'}
              </span>
            </div>
            <button type="button" className="button button--ghost-light" onClick={() => void logout()}>
              Sign out
            </button>
          </div>
        </div>
      </header>

      <main className="page">
        <div className="page__intro">
          <h2 className="page__title">Create a fraud rule</h2>
          <p className="page__lead">
            Define when a transaction should be treated as suspicious. Combine conditions with ALL (AND) and ANY (OR)
            groups, review the plain-language summary, then create the rule.
          </p>
        </div>

        {!user.isRuleAdmin && (
          <div className="notice notice--warning" role="note">
            <strong>Read-only access.</strong> Your account does not have the {RULE_ADMIN_ROLE} role, so rules cannot be
            created. You can still build a rule and copy its JSON.
          </div>
        )}

        <form className="layout" onSubmit={handleSubmit} noValidate aria-busy={submitting}>
          <div className="layout__main">
            <RuleDetailsCard
              form={form}
              dispatch={dispatch}
              nameError={validation.nameError}
              weightError={validation.weightError}
              showAllErrors={showAllErrors}
              disabled={submitting}
            />
            <ConditionBuilder
              root={form.conditions}
              dispatch={dispatch}
              errors={validation.nodeErrors}
              showAllErrors={showAllErrors}
              disabled={submitting}
            />

            <div className="action-bar">
              <StatusBanner
                status={status}
                onDismiss={() => setStatus({ kind: 'idle' })}
                onSignIn={() => void login()}
              />
              <div className="action-bar__buttons">
                <button type="button" className="button button--secondary" onClick={handleReset} disabled={submitting}>
                  Clear form
                </button>
                <button
                  type="submit"
                  className="button button--primary"
                  disabled={submitting || !user.isRuleAdmin}
                  title={user.isRuleAdmin ? undefined : `Requires the ${RULE_ADMIN_ROLE} role`}
                >
                  {submitting && <span className="spinner" aria-hidden="true" />}
                  {submitting ? 'Creating rule…' : 'Create rule'}
                </button>
              </div>
            </div>
          </div>

          <aside className="layout__side" aria-label="Rule preview">
            <RuleSummary form={form} validation={validation} />
            <JsonPreview payload={payload} isValid={validation.isValid} />
          </aside>
        </form>
      </main>
    </div>
  );
}
