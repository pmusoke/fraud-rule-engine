// Transaction fields, operators and value constraints accepted by the backend.
//
// Mirrors src/main/java/com/fraudengine/fraudruleengine/ruleengine/RuleValidator.java:
//   validateField    -> FIELD_NAMES
//   validateOperator -> FieldDefinition.operators
//   validateValue    -> FieldDefinition.valueType (+ enum options from enums.generated.ts)
// javaSourceSync.test.ts checks these against the Java sources so that drift is detected.
//
// The backend remains the authoritative validator; these definitions only drive the UI and pre-submit checks.

import {
  CATEGORIES,
  COUNTRIES,
  CURRENCIES,
  DEVICE_TYPES,
  TRANSACTION_TYPES,
  type EnumOption,
} from './enums.generated';

export type { EnumOption };

export const FIELD_NAMES = [
  'customerId',
  'amount',
  'currency',
  'transactionType',
  'timestamp',
  'deviceId',
  'deviceType',
  'location',
  'country',
  'ipAddress',
  'merchantId',
  'category',
] as const;

export type FieldName = (typeof FIELD_NAMES)[number];

export const OPERATORS = ['GT', 'GTE', 'EQ', 'NEQ', 'LT', 'LTE'] as const;
export type Operator = (typeof OPERATORS)[number];

export const GROUP_OPERATORS = ['AND', 'OR'] as const;
export type GroupOperator = (typeof GROUP_OPERATORS)[number];

/** Operators RuleValidator accepts for "amount" and "timestamp". */
export const COMPARISON_OPERATORS: readonly Operator[] = ['GT', 'GTE', 'EQ', 'LT', 'LTE'];
/** Operators RuleValidator accepts for every other field. */
export const EQUALITY_OPERATORS: readonly Operator[] = ['EQ', 'NEQ'];

export type ValueType = 'number' | 'timestamp' | 'string' | 'enum';

export interface FieldDefinition {
  readonly name: FieldName;
  readonly label: string;
  readonly valueType: ValueType;
  readonly operators: readonly Operator[];
  readonly options?: readonly EnumOption[];
  readonly placeholder?: string;
  readonly hint?: string;
}

// Limits derived from the backend types:
//   Transaction.amount is BigDecimal(precision = 19, scale = 4) -> at most 4 decimal places, 15 integer digits.
//   Rule values travel as JSON numbers (IEEE-754 doubles in the browser), which are only exact up to 15 significant
//   digits, so values are limited to 15 significant digits to guarantee they are sent exactly as typed.
//   Transaction string columns are VARCHAR(255), so longer comparison values could never match.
export const AMOUNT_MAX_DECIMAL_PLACES = 4;
export const AMOUNT_MAX_INTEGER_DIGITS = 15;
export const AMOUNT_MAX_SIGNIFICANT_DIGITS = 15;
export const STRING_VALUE_MAX_LENGTH = 255;

// Rule.name is VARCHAR(255) NOT NULL; RuleDto.name is @NotBlank.
export const RULE_NAME_MAX_LENGTH = 255;

// SOFT rule weights must be whole numbers from 1 to 100 (RuleValidator.validateRuleMetadata, MAX_SOFT_RULE_WEIGHT).
// HARD rules have no weight and always send null.
export const MIN_SOFT_RULE_WEIGHT = 1;
export const MAX_SOFT_RULE_WEIGHT = 100;

// The fraud score threshold is configurable at runtime (GET /api/v1/fraud-configuration); it is loaded from the
// backend rather than defined here. See fraudConfig/fraudConfiguration.ts.

// Jackson 3 limits JSON nesting to 500 levels by default (StreamReadConstraints.DEFAULT_MAX_DEPTH), and every group
// adds two levels (object + children array). The UI applies a much lower practical limit to keep rules readable.
export const MAX_GROUP_DEPTH = 10;

const FIELD_DEFINITIONS: readonly FieldDefinition[] = [
  {
    name: 'amount',
    label: 'Amount',
    valueType: 'number',
    operators: COMPARISON_OPERATORS,
    placeholder: 'e.g. 25000',
    hint: 'Compared with the transaction amount regardless of currency. Up to 4 decimal places.',
  },
  { name: 'currency', label: 'Currency', valueType: 'enum', operators: EQUALITY_OPERATORS, options: CURRENCIES },
  { name: 'country', label: 'Country', valueType: 'enum', operators: EQUALITY_OPERATORS, options: COUNTRIES },
  {
    name: 'transactionType',
    label: 'Transaction type',
    valueType: 'enum',
    operators: EQUALITY_OPERATORS,
    options: TRANSACTION_TYPES,
  },
  { name: 'category', label: 'Merchant category', valueType: 'enum', operators: EQUALITY_OPERATORS, options: CATEGORIES },
  { name: 'deviceType', label: 'Device type', valueType: 'enum', operators: EQUALITY_OPERATORS, options: DEVICE_TYPES },
  {
    name: 'timestamp',
    label: 'Transaction time',
    valueType: 'timestamp',
    operators: COMPARISON_OPERATORS,
    hint: 'Interpreted as UTC and sent as an ISO-8601 instant.',
  },
  { name: 'customerId', label: 'Customer ID', valueType: 'string', operators: EQUALITY_OPERATORS, placeholder: 'e.g. CUST-1001' },
  { name: 'merchantId', label: 'Merchant ID', valueType: 'string', operators: EQUALITY_OPERATORS, placeholder: 'e.g. MERCH-42' },
  { name: 'deviceId', label: 'Device ID', valueType: 'string', operators: EQUALITY_OPERATORS, placeholder: 'e.g. DEV-7781' },
  { name: 'ipAddress', label: 'IP address', valueType: 'string', operators: EQUALITY_OPERATORS, placeholder: 'e.g. 203.0.113.10' },
  { name: 'location', label: 'Location', valueType: 'string', operators: EQUALITY_OPERATORS, placeholder: 'e.g. Kampala' },
];

const FIELDS_BY_NAME: ReadonlyMap<FieldName, FieldDefinition> = new Map(
  FIELD_DEFINITIONS.map((definition) => [definition.name, definition]),
);

/** Field definitions in the order they are offered in the UI. */
export const FIELDS: readonly FieldDefinition[] = FIELD_DEFINITIONS;

export function getField(name: FieldName): FieldDefinition {
  const definition = FIELDS_BY_NAME.get(name);
  if (!definition) {
    throw new Error(`Unknown field: ${name}`);
  }
  return definition;
}

export function isFieldName(value: string): value is FieldName {
  return (FIELD_NAMES as readonly string[]).includes(value);
}

export function isOperatorSupported(field: FieldName, operator: Operator): boolean {
  return getField(field).operators.includes(operator);
}

export function defaultOperatorFor(field: FieldName): Operator {
  // GT for amount/timestamp (COMPARISON_OPERATORS), EQ for all other fields (EQUALITY_OPERATORS)
  return getField(field).operators[0] ?? 'EQ';
}

const OPERATOR_LABELS: Record<Operator, string> = {
  GT: 'is greater than',
  GTE: 'is greater than or equal to',
  EQ: 'equals',
  NEQ: 'does not equal',
  LT: 'is less than',
  LTE: 'is less than or equal to',
};

const TIMESTAMP_OPERATOR_LABELS: Partial<Record<Operator, string>> = {
  GT: 'is after',
  GTE: 'is at or after',
  EQ: 'is exactly',
  LT: 'is before',
  LTE: 'is at or before',
};

/** Human-readable operator label for a field; the JSON always carries the backend operator code. */
export function operatorLabel(field: FieldName, operator: Operator): string {
  if (getField(field).valueType === 'timestamp') {
    return TIMESTAMP_OPERATOR_LABELS[operator] ?? OPERATOR_LABELS[operator];
  }
  return OPERATOR_LABELS[operator];
}

export function enumOptionLabel(field: FieldName, value: string): string | undefined {
  return getField(field).options?.find((option) => option.value === value)?.label;
}
