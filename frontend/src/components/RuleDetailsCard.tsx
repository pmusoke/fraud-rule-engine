import type { Dispatch } from 'react';
import { FRAUD_SCORE_THRESHOLD, MAX_SOFT_RULE_WEIGHT, MIN_SOFT_RULE_WEIGHT, RULE_NAME_MAX_LENGTH } from '../rule/fieldSchema';
import type { RuleFormAction, RuleFormState, RuleType } from '../rule/ruleForm';

interface RuleDetailsCardProps {
  readonly form: RuleFormState;
  readonly dispatch: Dispatch<RuleFormAction>;
  readonly nameError: string | undefined;
  readonly weightError: string | undefined;
  readonly showAllErrors: boolean;
  readonly disabled: boolean;
}

const RULE_TYPE_OPTIONS: readonly { value: RuleType; title: string; description: string }[] = [
  {
    value: 'SOFT',
    title: 'Soft rule',
    description: `Adds a weight to the fraud score. Transactions are flagged at a combined score of ${FRAUD_SCORE_THRESHOLD}.`,
  },
  {
    value: 'HARD',
    title: 'Hard rule',
    description: 'Flags the transaction immediately when it matches. Hard rules have no weight.',
  },
];

export function RuleDetailsCard({ form, dispatch, nameError, weightError, showAllErrors, disabled }: RuleDetailsCardProps) {
  const visibleNameError = showAllErrors || form.name !== '' ? nameError : undefined;
  const visibleWeightError = showAllErrors || form.weight !== '' ? weightError : undefined;

  return (
    <section className="card" aria-labelledby="rule-details-heading">
      <header className="card__header">
        <h3 id="rule-details-heading" className="card__title">
          1. Rule details
        </h3>
      </header>
      <div className="card__body">
        <div className="form-field">
          <label className="form-field__label" htmlFor="rule-name">
            Rule name
          </label>
          <input
            id="rule-name"
            className={`input ${visibleNameError ? 'input--invalid' : ''}`}
            type="text"
            value={form.name}
            maxLength={RULE_NAME_MAX_LENGTH}
            placeholder="e.g. High value transfer from new device"
            autoComplete="off"
            disabled={disabled}
            aria-invalid={visibleNameError ? true : undefined}
            aria-describedby={visibleNameError ? 'rule-name-error' : undefined}
            onChange={(event) => dispatch({ type: 'setName', name: event.target.value })}
          />
          {visibleNameError && (
            <p id="rule-name-error" className="field-error">
              {visibleNameError}
            </p>
          )}
        </div>

        <fieldset className="form-field" disabled={disabled}>
          <legend className="form-field__label">Rule type</legend>
          <div className="choice-cards">
            {RULE_TYPE_OPTIONS.map((option) => (
              <label
                key={option.value}
                className={`choice-card ${form.ruleType === option.value ? 'choice-card--selected' : ''}`}
              >
                <input
                  type="radio"
                  name="rule-type"
                  value={option.value}
                  checked={form.ruleType === option.value}
                  onChange={() => dispatch({ type: 'setRuleType', ruleType: option.value })}
                />
                <span className="choice-card__title">{option.title}</span>
                <span className="choice-card__description">{option.description}</span>
              </label>
            ))}
          </div>
        </fieldset>

        <div className="form-row">
          {form.ruleType === 'SOFT' && (
            <div className="form-field form-field--weight">
              <label className="form-field__label" htmlFor="rule-weight">
                Weight
              </label>
              <input
                id="rule-weight"
                className={`input ${visibleWeightError ? 'input--invalid' : ''}`}
                type="text"
                inputMode="numeric"
                maxLength={String(MAX_SOFT_RULE_WEIGHT).length + 1}
                value={form.weight}
                placeholder="e.g. 40"
                autoComplete="off"
                disabled={disabled}
                aria-invalid={visibleWeightError ? true : undefined}
                aria-describedby={visibleWeightError ? 'rule-weight-error' : 'rule-weight-hint'}
                onChange={(event) => dispatch({ type: 'setWeight', weight: event.target.value })}
              />
              {visibleWeightError ? (
                <p id="rule-weight-error" className="field-error">
                  {visibleWeightError}
                </p>
              ) : (
                <p id="rule-weight-hint" className="field-hint">
                  Whole number from {MIN_SOFT_RULE_WEIGHT} to {MAX_SOFT_RULE_WEIGHT}.
                </p>
              )}
            </div>
          )}

          <div className="form-field">
            <span className="form-field__label">Status</span>
            <label className="toggle">
              <input
                type="checkbox"
                checked={form.active}
                disabled={disabled}
                onChange={(event) => dispatch({ type: 'setActive', active: event.target.checked })}
              />
              <span className="toggle__track" aria-hidden="true">
                <span className="toggle__thumb" />
              </span>
              <span className="toggle__label">{form.active ? 'Active' : 'Inactive'}</span>
            </label>
            <p className="field-hint">
              {form.active ? 'Applied to new transactions once created.' : 'Saved but not applied until activated.'}
            </p>
          </div>
        </div>
      </div>
    </section>
  );
}
