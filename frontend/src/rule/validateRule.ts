// Pre-submit validation mirroring RuleValidator, RuleDto's bean validation and the backend column types.
// It gives immediate feedback in the editor; the backend remains the authoritative validator.

import {
  AMOUNT_MAX_DECIMAL_PLACES,
  AMOUNT_MAX_INTEGER_DIGITS,
  AMOUNT_MAX_SIGNIFICANT_DIGITS,
  MAX_GROUP_DEPTH,
  RULE_NAME_MAX_LENGTH,
  STRING_VALUE_MAX_LENGTH,
  MAX_SOFT_RULE_WEIGHT,
  MIN_SOFT_RULE_WEIGHT,
  getField,
  isOperatorSupported,
} from './fieldSchema';
import type { RuleFormState } from './ruleForm';
import { isDecimalString, toUtcInstant, type ConditionNode, type RuleNode } from './ruleTree';

export interface ValidationResult {
  readonly nameError?: string;
  readonly weightError?: string;
  /** Errors keyed by condition/group id. */
  readonly nodeErrors: Readonly<Record<string, string>>;
  readonly errorCount: number;
  readonly isValid: boolean;
}

export function validateRuleForm(state: RuleFormState): ValidationResult {
  const nameError = validateName(state.name);
  const weightError = state.ruleType === 'SOFT' ? validateWeight(state.weight) : undefined;
  const nodeErrors: Record<string, string> = {};
  collectNodeErrors(state.conditions, 1, nodeErrors);

  const errorCount = (nameError ? 1 : 0) + (weightError ? 1 : 0) + Object.keys(nodeErrors).length;
  return {
    ...(nameError ? { nameError } : {}),
    ...(weightError ? { weightError } : {}),
    nodeErrors,
    errorCount,
    isValid: errorCount === 0,
  };
}

export function validateName(name: string): string | undefined {
  if (name.trim() === '') {
    return 'Enter a rule name.';
  }
  if (name.trim().length > RULE_NAME_MAX_LENGTH) {
    return `Rule name must be ${RULE_NAME_MAX_LENGTH} characters or fewer.`;
  }
  return undefined;
}

export function validateWeight(weight: string): string | undefined {
  const trimmed = weight.trim();
  if (trimmed === '') {
    return 'Soft rules need a weight.';
  }
  if (!/^\d+$/.test(trimmed)) {
    return 'Weight must be a whole number.';
  }
  const value = Number(trimmed);
  if (value < MIN_SOFT_RULE_WEIGHT) {
    return 'Weight must be greater than 0.';
  }
  if (value > MAX_SOFT_RULE_WEIGHT) {
    return `Weight must be ${MAX_SOFT_RULE_WEIGHT} or less.`;
  }
  return undefined;
}

function collectNodeErrors(node: RuleNode, depth: number, errors: Record<string, string>): void {
  if (node.type === 'CONDITION') {
    const error = validateCondition(node);
    if (error) {
      errors[node.id] = error;
    }
    return;
  }
  if (depth > MAX_GROUP_DEPTH) {
    errors[node.id] = `Groups can be nested at most ${MAX_GROUP_DEPTH} levels deep.`;
  } else if (node.children.length === 0) {
    errors[node.id] = 'This group is empty. Add a condition or remove the group.';
  }
  for (const child of node.children) {
    collectNodeErrors(child, depth + 1, errors);
  }
}

export function validateCondition(condition: ConditionNode): string | undefined {
  const field = getField(condition.field);
  if (!isOperatorSupported(condition.field, condition.operator)) {
    return `"${condition.operator}" cannot be used with ${field.label}.`;
  }
  switch (field.valueType) {
    case 'number':
      return validateAmount(condition.value);
    case 'timestamp':
      if (condition.value.trim() === '') {
        return 'Enter a date and time.';
      }
      return toUtcInstant(condition.value) === undefined ? 'Enter a valid date and time.' : undefined;
    case 'enum':
      if (condition.value === '') {
        return `Select a ${field.label.toLowerCase()}.`;
      }
      return field.options?.some((option) => option.value === condition.value)
        ? undefined
        : `"${condition.value}" is not a valid ${field.label.toLowerCase()}.`;
    case 'string':
      if (condition.value.trim() === '') {
        return `Enter a ${field.label}.`;
      }
      if (condition.value !== condition.value.trim()) {
        return 'Remove leading or trailing spaces; values are matched exactly.';
      }
      if (condition.value.length > STRING_VALUE_MAX_LENGTH) {
        return `Value must be ${STRING_VALUE_MAX_LENGTH} characters or fewer.`;
      }
      return undefined;
  }
}

export function validateAmount(raw: string): string | undefined {
  const value = raw.trim();
  if (value === '') {
    return 'Enter an amount.';
  }
  if (!isDecimalString(value)) {
    return 'Amount must be a number, e.g. 25000 or 1999.99.';
  }
  if (value.startsWith('-')) {
    return 'Amount cannot be negative; transaction amounts are always positive.';
  }
  const [integerPart = '', fractionPart = ''] = value.split('.');
  if (fractionPart.length > AMOUNT_MAX_DECIMAL_PLACES) {
    return `Amount can have at most ${AMOUNT_MAX_DECIMAL_PLACES} decimal places.`;
  }
  const integerDigits = integerPart.replace(/^0+(?=\d)/, '');
  if (integerDigits.length > AMOUNT_MAX_INTEGER_DIGITS) {
    return `Amount can have at most ${AMOUNT_MAX_INTEGER_DIGITS} digits before the decimal point.`;
  }
  const significant = (integerDigits + fractionPart).replace(/^0+/, '').replace(/0+$/, '');
  if (significant.length > AMOUNT_MAX_SIGNIFICANT_DIGITS) {
    return `Amount can have at most ${AMOUNT_MAX_SIGNIFICANT_DIGITS} significant digits.`;
  }
  return undefined;
}
