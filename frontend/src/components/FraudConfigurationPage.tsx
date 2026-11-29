import { useRef, useState, type FormEvent } from 'react';
import type { ApiResult, FraudConfigurationError, LoadState } from '../api/fraudConfigurationApi';
import { RULE_ADMIN_ROLE, RULE_VIEWER_ROLE } from '../config';
import {
  CHANGE_REASON_MAX_LENGTH,
  describeActor,
  formatThreshold,
  formatTimestamp,
  prepareUpdate,
  conflictState,
  sortHistoryNewestFirst,
  type FraudConfiguration,
  type FraudConfigurationPermissions,
  type FraudConfigurationUpdate,
  type FraudConfigurationVersion,
  type UpdateStatus,
} from '../fraudConfig/fraudConfiguration';

interface FraudConfigurationPageProps {
  readonly permissions: FraudConfigurationPermissions;
  readonly configuration: LoadState<FraudConfiguration>;
  readonly history: LoadState<FraudConfigurationVersion[]>;
  /** Re-fetches the current configuration and history from the backend. */
  readonly onReload: () => void;
  /** Sends the update; on success the caller refreshes the configuration and history. */
  readonly onUpdate: (update: FraudConfigurationUpdate) => Promise<ApiResult<FraudConfiguration>>;
  readonly onSignIn: () => void;
}

const ERROR_TITLES: Record<FraudConfigurationError['kind'], string> = {
  validation: 'The change could not be saved',
  unauthenticated: 'Session expired',
  forbidden: 'Not authorised',
  conflict: 'Configuration changed',
  server: 'Something went wrong',
  network: 'Service unavailable',
};

export function FraudConfigurationPage({
  permissions,
  configuration,
  history,
  onReload,
  onUpdate,
  onSignIn,
}: FraudConfigurationPageProps) {
  return (
    <>
      <div className="page__intro">
        <h2 className="page__title">Fraud configuration</h2>
        <p className="page__lead">
          The fraud threshold is compared with the combined weight of matching soft rules: a transaction is flagged when
          its score reaches the threshold. Hard rules are independent of the threshold and always flag a matching
          transaction.
        </p>
      </div>

      {!permissions.canUpdate && (
        <div className="notice notice--warning" role="note">
          <strong>Read-only access.</strong> Your account has the {RULE_VIEWER_ROLE} role, so you can view the fraud
          configuration and its history but not change it. Changes require the {RULE_ADMIN_ROLE} role.
        </div>
      )}

      <div className="config-layout">
        <CurrentConfigurationCard configuration={configuration} onReload={onReload} onSignIn={onSignIn} />
        {permissions.canUpdate && configuration.status === 'loaded' && (
          <UpdateThresholdCard
            current={configuration.value}
            onReload={onReload}
            onUpdate={onUpdate}
            onSignIn={onSignIn}
          />
        )}
      </div>

      <HistoryCard history={history} onReload={onReload} onSignIn={onSignIn} />
    </>
  );
}

function CurrentConfigurationCard({
  configuration,
  onReload,
  onSignIn,
}: {
  readonly configuration: LoadState<FraudConfiguration>;
  readonly onReload: () => void;
  readonly onSignIn: () => void;
}) {
  return (
    <section className="card" aria-labelledby="current-configuration-heading" aria-busy={configuration.status === 'loading'}>
      <header className="card__header">
        <h3 id="current-configuration-heading" className="card__title">
          Current configuration
        </h3>
        {configuration.status === 'loaded' && (
          <span className="card__meta">Version {configuration.value.versionNumber}</span>
        )}
      </header>
      <div className="card__body">
        {configuration.status === 'loading' && (
          <p className="notice notice--info" role="status">
            <span className="spinner" aria-hidden="true" /> Loading the fraud configuration…
          </p>
        )}
        {configuration.status === 'error' && (
          <LoadError title="Fraud threshold unavailable" error={configuration.error} onReload={onReload} onSignIn={onSignIn} />
        )}
        {configuration.status === 'loaded' && (
          <dl className="config-facts">
            <div className="config-facts__item">
              <dt>Fraud threshold</dt>
              <dd className="config-facts__threshold" data-testid="current-threshold">
                {formatThreshold(configuration.value.fraudThreshold)}
              </dd>
            </div>
            <div className="config-facts__item">
              <dt>Version</dt>
              <dd>{configuration.value.versionNumber}</dd>
            </div>
            <div className="config-facts__item">
              <dt>Last updated</dt>
              <dd>{formatTimestamp(configuration.value.updatedAt)}</dd>
            </div>
            <div className="config-facts__item">
              <dt>Updated by</dt>
              <dd>{describeActor(configuration.value.updatedByUsername, configuration.value.updatedBySubject)}</dd>
            </div>
          </dl>
        )}
      </div>
    </section>
  );
}

function UpdateThresholdCard({
  current,
  onReload,
  onUpdate,
  onSignIn,
}: {
  readonly current: FraudConfiguration;
  readonly onReload: () => void;
  readonly onUpdate: (update: FraudConfigurationUpdate) => Promise<ApiResult<FraudConfiguration>>;
  readonly onSignIn: () => void;
}) {
  const [thresholdInput, setThresholdInput] = useState('');
  const [reasonInput, setReasonInput] = useState('');
  const [showErrors, setShowErrors] = useState(false);
  const [status, setStatus] = useState<UpdateStatus>({ kind: 'idle' });
  // Synchronous guard against double submission (state updates are not visible until the next render)
  const inFlight = useRef(false);

  const prepared = prepareUpdate(thresholdInput, reasonInput, current);
  const submitting = status.kind === 'submitting';
  // After a 409 the administrator must load the latest version before another attempt is possible
  const conflict = conflictState(status, current.versionNumber);
  const conflicted = conflict === 'blocking';
  const conflictResolved = conflict === 'resolved';
  const serverFieldErrors = status.kind === 'error' ? status.error.fieldErrors : {};

  const thresholdError =
    (!prepared.ok && (showErrors || thresholdInput !== '') ? prepared.thresholdError : undefined) ??
    serverFieldErrors.fraudThreshold;
  const reasonError =
    (!prepared.ok && (showErrors || reasonInput !== '') ? prepared.reasonError : undefined) ??
    serverFieldErrors.changeReason;

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (inFlight.current || conflicted) {
      return;
    }
    if (!prepared.ok) {
      setShowErrors(true);
      return;
    }
    inFlight.current = true;
    setStatus({ kind: 'submitting' });
    try {
      const result = await onUpdate(prepared.update);
      if (result.ok) {
        setStatus({ kind: 'success', configuration: result.value });
        setThresholdInput('');
        setReasonInput('');
        setShowErrors(false);
      } else {
        setStatus({ kind: 'error', error: result, atVersion: prepared.update.expectedVersion });
      }
    } finally {
      inFlight.current = false;
    }
  };

  return (
    <section className="card" aria-labelledby="update-threshold-heading">
      <header className="card__header">
        <h3 id="update-threshold-heading" className="card__title">
          Change the fraud threshold
        </h3>
      </header>
      <form className="card__body" onSubmit={handleSubmit} noValidate aria-busy={submitting}>
        <div className="form-field">
          <label className="form-field__label" htmlFor="fraud-threshold">
            New fraud threshold
          </label>
          <input
            id="fraud-threshold"
            className={`input ${thresholdError ? 'input--invalid' : ''}`}
            type="text"
            inputMode="numeric"
            autoComplete="off"
            value={thresholdInput}
            placeholder={`Currently ${current.fraudThreshold}`}
            disabled={submitting}
            aria-invalid={thresholdError ? true : undefined}
            aria-describedby={thresholdError ? 'fraud-threshold-error' : 'fraud-threshold-hint'}
            onChange={(event) => setThresholdInput(event.target.value)}
          />
          {thresholdError ? (
            <p id="fraud-threshold-error" className="field-error">
              {thresholdError}
            </p>
          ) : (
            <p id="fraud-threshold-hint" className="field-hint">
              Enter a positive whole number.
            </p>
          )}
        </div>

        <div className="form-field">
          <label className="form-field__label" htmlFor="change-reason">
            Reason for change
          </label>
          <textarea
            id="change-reason"
            className={`input textarea ${reasonError ? 'input--invalid' : ''}`}
            rows={3}
            value={reasonInput}
            placeholder="e.g. Adjust fraud risk appetite"
            disabled={submitting}
            aria-invalid={reasonError ? true : undefined}
            aria-describedby={reasonError ? 'change-reason-error' : 'change-reason-hint'}
            onChange={(event) => setReasonInput(event.target.value)}
          />
          {reasonError ? (
            <p id="change-reason-error" className="field-error">
              {reasonError}
            </p>
          ) : (
            <p id="change-reason-hint" className="field-hint">
              Required. Recorded in the configuration history. {reasonInput.length}/{CHANGE_REASON_MAX_LENGTH} characters.
            </p>
          )}
        </div>

        <div className="status-region" aria-live="polite" aria-atomic="true">
          {status.kind === 'submitting' && (
            <div className="notice notice--info" role="status">
              <span className="spinner" aria-hidden="true" /> Saving the new fraud threshold…
            </div>
          )}
          {status.kind === 'success' && (
            <div className="notice notice--success" role="status">
              <div className="notice__body">
                <strong>Threshold updated.</strong> The fraud threshold is now{' '}
                {formatThreshold(status.configuration.fraudThreshold)} (version {status.configuration.versionNumber}).
              </div>
            </div>
          )}
          {conflictResolved && (
            <div className="notice notice--info" role="status">
              <div className="notice__body">
                <strong>Latest configuration loaded.</strong> The current threshold is{' '}
                {formatThreshold(current.fraudThreshold)} (version {current.versionNumber}). Review it before submitting
                your change again.
              </div>
            </div>
          )}
          {status.kind === 'error' && !conflictResolved && (
            <div className="notice notice--error" role="alert">
              <div className="notice__body">
                <strong>{ERROR_TITLES[status.error.kind]}.</strong> {status.error.message}
                {status.error.kind === 'conflict' && (
                  <div className="notice__actions">
                    <button type="button" className="button button--small button--secondary" onClick={onReload}>
                      Load latest configuration
                    </button>
                  </div>
                )}
                {status.error.kind === 'unauthenticated' && (
                  <div className="notice__actions">
                    <button type="button" className="button button--small button--secondary" onClick={onSignIn}>
                      Sign in again
                    </button>
                  </div>
                )}
              </div>
            </div>
          )}
        </div>

        <div className="action-bar__buttons">
          <button
            type="submit"
            className="button button--primary"
            disabled={submitting || conflicted}
            title={conflicted ? 'Load the latest configuration before trying again' : undefined}
          >
            {submitting && <span className="spinner" aria-hidden="true" />}
            {submitting ? 'Saving…' : 'Update threshold'}
          </button>
        </div>
      </form>
    </section>
  );
}

function HistoryCard({
  history,
  onReload,
  onSignIn,
}: {
  readonly history: LoadState<FraudConfigurationVersion[]>;
  readonly onReload: () => void;
  readonly onSignIn: () => void;
}) {
  return (
    <section className="card config-history" aria-labelledby="history-heading" aria-busy={history.status === 'loading'}>
      <header className="card__header">
        <h3 id="history-heading" className="card__title">
          Configuration history
        </h3>
        <span className="card__meta">Newest first</span>
      </header>
      <div className="card__body">
        {history.status === 'loading' && (
          <p className="notice notice--info" role="status">
            <span className="spinner" aria-hidden="true" /> Loading the configuration history…
          </p>
        )}
        {history.status === 'error' && (
          <LoadError title="History unavailable" error={history.error} onReload={onReload} onSignIn={onSignIn} />
        )}
        {history.status === 'loaded' &&
          (history.value.length === 0 ? (
            <p className="field-hint">No configuration versions have been recorded.</p>
          ) : (
            <div className="table-scroll">
              <table className="table">
                <thead>
                  <tr>
                    <th scope="col">Version</th>
                    <th scope="col" className="table__numeric">
                      Threshold
                    </th>
                    <th scope="col">Changed</th>
                    <th scope="col">Changed by</th>
                    <th scope="col">Reason</th>
                  </tr>
                </thead>
                <tbody>
                  {sortHistoryNewestFirst(history.value).map((version) => (
                    <tr key={version.versionNumber}>
                      <td>{version.versionNumber}</td>
                      <td className="table__numeric">{formatThreshold(version.fraudThreshold)}</td>
                      <td>{formatTimestamp(version.changedAt)}</td>
                      <td>{describeActor(version.changedByUsername, version.changedBySubject)}</td>
                      <td className="table__reason">{version.changeReason}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))}
      </div>
    </section>
  );
}

function LoadError({
  title,
  error,
  onReload,
  onSignIn,
}: {
  readonly title: string;
  readonly error: FraudConfigurationError;
  readonly onReload: () => void;
  readonly onSignIn: () => void;
}) {
  return (
    <div className="notice notice--error" role="alert">
      <div className="notice__body">
        <strong>{title}.</strong> {error.message}
        <div className="notice__actions">
          {error.kind === 'unauthenticated' ? (
            <button type="button" className="button button--small button--secondary" onClick={onSignIn}>
              Sign in again
            </button>
          ) : (
            <button type="button" className="button button--small button--secondary" onClick={onReload}>
              Try again
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
