import { getField, STRING_VALUE_MAX_LENGTH } from '../rule/fieldSchema';
import type { ConditionNode } from '../rule/ruleTree';

interface ValueInputProps {
  readonly condition: ConditionNode;
  readonly invalid: boolean;
  readonly describedBy: string | undefined;
  readonly disabled: boolean;
  readonly onChange: (value: string) => void;
}

/** Renders the input appropriate to the selected field's data type. */
export function ValueInput({ condition, invalid, describedBy, disabled, onChange }: ValueInputProps) {
  const field = getField(condition.field);
  const className = `input ${invalid ? 'input--invalid' : ''}`;
  const common = {
    className,
    disabled,
    'aria-invalid': invalid || undefined,
    'aria-describedby': describedBy,
  } as const;

  let control;
  switch (field.valueType) {
    case 'number':
      // A text input (rather than type="number") keeps exactly what was typed so it can be validated precisely
      control = (
        <input
          {...common}
          type="text"
          inputMode="decimal"
          autoComplete="off"
          placeholder={field.placeholder}
          value={condition.value}
          onChange={(event) => onChange(event.target.value)}
        />
      );
      break;
    case 'timestamp':
      control = (
        <input
          {...common}
          type="datetime-local"
          step={1}
          value={condition.value}
          onChange={(event) => onChange(event.target.value)}
        />
      );
      break;
    case 'enum':
      control = (
        <select {...common} value={condition.value} onChange={(event) => onChange(event.target.value)}>
          <option value="">Select…</option>
          {field.options?.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label.toUpperCase() === option.value ? option.label : `${option.label} (${option.value})`}
            </option>
          ))}
        </select>
      );
      break;
    case 'string':
      control = (
        <input
          {...common}
          type="text"
          autoComplete="off"
          spellCheck={false}
          maxLength={STRING_VALUE_MAX_LENGTH}
          placeholder={field.placeholder}
          value={condition.value}
          onChange={(event) => onChange(event.target.value)}
        />
      );
      break;
  }

  return (
    <label className="value-input">
      <span className="condition__label">{field.valueType === 'timestamp' ? 'Value (UTC)' : 'Value'}</span>
      {control}
    </label>
  );
}
