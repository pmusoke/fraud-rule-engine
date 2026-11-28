import type { Dispatch } from 'react';
import { FIELDS, getField, isFieldName, operatorLabel, type Operator } from '../rule/fieldSchema';
import type { RuleFormAction } from '../rule/ruleForm';
import type { ConditionNode } from '../rule/ruleTree';
import { ValueInput } from './ValueInput';

interface ConditionEditorProps {
  readonly condition: ConditionNode;
  readonly dispatch: Dispatch<RuleFormAction>;
  readonly error: string | undefined;
  readonly showAllErrors: boolean;
  readonly disabled: boolean;
}

export function ConditionEditor({ condition, dispatch, error, showAllErrors, disabled }: ConditionEditorProps) {
  const field = getField(condition.field);
  // Avoid flagging untouched conditions as errors until the user tries to submit
  const visibleError = showAllErrors || condition.value !== '' ? error : undefined;
  const errorId = `condition-${condition.id}-error`;
  const hintId = `condition-${condition.id}-hint`;

  return (
    <div className={`condition ${visibleError ? 'condition--invalid' : ''}`}>
      <div className="condition__row">
        <label className="condition__cell">
          <span className="condition__label">Field</span>
          <select
            className="input"
            value={condition.field}
            disabled={disabled}
            onChange={(event) => {
              const value = event.target.value;
              if (isFieldName(value)) {
                dispatch({ type: 'setField', conditionId: condition.id, field: value });
              }
            }}
          >
            {FIELDS.map((definition) => (
              <option key={definition.name} value={definition.name}>
                {definition.label}
              </option>
            ))}
          </select>
        </label>

        <label className="condition__cell">
          <span className="condition__label">Operator</span>
          <select
            className="input"
            value={condition.operator}
            disabled={disabled}
            onChange={(event) =>
              dispatch({ type: 'setOperator', conditionId: condition.id, operator: event.target.value as Operator })
            }
          >
            {field.operators.map((operator) => (
              <option key={operator} value={operator}>
                {operatorLabel(condition.field, operator)}
              </option>
            ))}
          </select>
        </label>

        <div className="condition__cell condition__cell--value">
          <ValueInput
            condition={condition}
            invalid={Boolean(visibleError)}
            describedBy={visibleError ? errorId : field.hint ? hintId : undefined}
            disabled={disabled}
            onChange={(value) => dispatch({ type: 'setValue', conditionId: condition.id, value })}
          />
        </div>

        <button
          type="button"
          className="button button--icon button--danger-ghost condition__remove"
          disabled={disabled}
          onClick={() => dispatch({ type: 'removeNode', id: condition.id })}
          aria-label={`Remove condition on ${field.label}`}
          title="Remove condition"
        >
          ×
        </button>
      </div>
      {visibleError ? (
        <p id={errorId} className="field-error">
          {visibleError}
        </p>
      ) : (
        field.hint && (
          <p id={hintId} className="field-hint">
            {field.hint}
          </p>
        )
      )}
    </div>
  );
}
