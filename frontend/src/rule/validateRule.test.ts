import { describe, expect, it } from 'vitest';
import { MAX_GROUP_DEPTH, WEIGHT_MAX } from './fieldSchema';
import { initialFormState, type RuleFormState } from './ruleForm';
import { createCondition, createGroup, type ConditionNode, type GroupNode, type RuleNode } from './ruleTree';
import { validateAmount, validateCondition, validateName, validateRuleForm, validateWeight } from './validateRule';

function condition(field: ConditionNode['field'], operator: ConditionNode['operator'], value: string): ConditionNode {
  return { ...createCondition(field), operator, value };
}

function form(overrides: Partial<RuleFormState> = {}, children?: RuleNode[]): RuleFormState {
  return {
    ...initialFormState(),
    name: 'Rule',
    weight: '40',
    conditions: createGroup('AND', children ?? [condition('amount', 'GT', '1000')]),
    ...overrides,
  };
}

describe('HARD / SOFT weight validation', () => {
  it('requires a positive whole-number weight for soft rules', () => {
    expect(validateRuleForm(form({ ruleType: 'SOFT', weight: '40' })).isValid).toBe(true);
    expect(validateRuleForm(form({ ruleType: 'SOFT', weight: '' })).weightError).toBe('Soft rules need a weight.');
    expect(validateWeight('0')).toBe('Weight must be greater than 0.');
    expect(validateWeight('-5')).toBe('Weight must be a whole number.');
    expect(validateWeight('2.5')).toBe('Weight must be a whole number.');
    expect(validateWeight('ten')).toBe('Weight must be a whole number.');
  });

  it('enforces the Java Integer range', () => {
    expect(validateWeight(String(WEIGHT_MAX))).toBeUndefined();
    expect(validateWeight(String(WEIGHT_MAX + 1))).toMatch(/or less/);
  });

  it('ignores the weight input for hard rules (weight is sent as null)', () => {
    const result = validateRuleForm(form({ ruleType: 'HARD', weight: 'not a number' }));
    expect(result.weightError).toBeUndefined();
    expect(result.isValid).toBe(true);
  });
});

describe('rule name validation', () => {
  it('requires a non-blank name of at most 255 characters', () => {
    expect(validateName('   ')).toBe('Enter a rule name.');
    expect(validateName('a'.repeat(255))).toBeUndefined();
    expect(validateName('a'.repeat(256))).toMatch(/255 characters/);
  });
});

describe('numeric validation', () => {
  it('accepts plain decimal amounts within the backend precision', () => {
    for (const value of ['0', '25000', '1999.99', '0.0001', '123456789012345', '12345678901.2345']) {
      expect(validateAmount(value)).toBeUndefined();
    }
  });

  it('rejects non-numeric input and exponent notation', () => {
    for (const value of ['abc', '1e5', '1,000', '12.', '.5', '']) {
      expect(validateAmount(value)).toBeDefined();
    }
  });

  it('rejects negative amounts', () => {
    expect(validateAmount('-1')).toMatch(/negative/);
  });

  it('limits decimal places to the transaction amount scale (4)', () => {
    expect(validateAmount('1.12345')).toMatch(/4 decimal places/);
  });

  it('limits integer digits to the transaction amount precision (15)', () => {
    expect(validateAmount('1234567890123456')).toMatch(/15 digits before/);
  });

  it('limits significant digits so the JSON number is sent exactly', () => {
    expect(validateAmount('12345678901234.56')).toMatch(/significant digits/);
    expect(validateAmount('000123.4500')).toBeUndefined();
  });
});

describe('enum validation', () => {
  it('requires a selection from the backend enum', () => {
    expect(validateCondition(condition('currency', 'EQ', ''))).toBe('Select a currency.');
    expect(validateCondition(condition('currency', 'EQ', 'USD'))).toBeUndefined();
    expect(validateCondition(condition('country', 'NEQ', 'UG'))).toBeUndefined();
    expect(validateCondition(condition('deviceType', 'EQ', 'ATM'))).toBeUndefined();
  });

  it('rejects values that are not enum constants', () => {
    expect(validateCondition(condition('currency', 'EQ', 'ABC'))).toMatch(/not a valid currency/);
    expect(validateCondition(condition('country', 'EQ', 'ug'))).toMatch(/not a valid country/);
    expect(validateCondition(condition('category', 'EQ', 'GAMBLING'))).toMatch(/not a valid merchant category/);
  });

  it('rejects operators the backend does not allow for the field', () => {
    expect(validateCondition(condition('country', 'GT', 'UG'))).toMatch(/cannot be used/);
    expect(validateCondition(condition('amount', 'NEQ', '10'))).toMatch(/cannot be used/);
  });
});

describe('string and timestamp validation', () => {
  it('requires non-blank, exact string values within the column length', () => {
    expect(validateCondition(condition('customerId', 'EQ', ''))).toBe('Enter a Customer ID.');
    expect(validateCondition(condition('customerId', 'EQ', ' CUST-1'))).toMatch(/leading or trailing spaces/);
    expect(validateCondition(condition('customerId', 'EQ', 'x'.repeat(256)))).toMatch(/255 characters/);
    expect(validateCondition(condition('ipAddress', 'NEQ', '203.0.113.10'))).toBeUndefined();
  });

  it('requires a valid date-time', () => {
    expect(validateCondition(condition('timestamp', 'GT', ''))).toBe('Enter a date and time.');
    expect(validateCondition(condition('timestamp', 'GT', '2026-02-30T10:00'))).toBe('Enter a valid date and time.');
    expect(validateCondition(condition('timestamp', 'LT', '2026-11-27T10:00'))).toBeUndefined();
  });
});

describe('empty groups and nesting', () => {
  it('flags an empty root group', () => {
    const state = form({}, []);
    const result = validateRuleForm(state);
    expect(result.isValid).toBe(false);
    expect(result.nodeErrors[state.conditions.id]).toMatch(/empty/);
  });

  it('flags an empty nested group', () => {
    const empty: GroupNode = { id: 'empty', type: 'GROUP', operator: 'OR', children: [] };
    const result = validateRuleForm(form({}, [condition('amount', 'GT', '1'), empty]));
    expect(result.isValid).toBe(false);
    expect(result.nodeErrors.empty).toMatch(/empty/);
    expect(result.errorCount).toBe(1);
  });

  it('collects errors from deeply nested conditions', () => {
    const bad = condition('currency', 'EQ', '');
    const nested = createGroup('OR', [createGroup('AND', [bad])]);
    const result = validateRuleForm(form({}, [condition('amount', 'GT', '1'), nested]));
    expect(result.nodeErrors[bad.id]).toBe('Select a currency.');
  });

  it(`rejects groups nested deeper than ${MAX_GROUP_DEPTH} levels`, () => {
    let node: GroupNode = createGroup('AND', [condition('amount', 'GT', '1')]);
    for (let level = 1; level < MAX_GROUP_DEPTH; level += 1) {
      node = createGroup('AND', [node]);
    }
    expect(validateRuleForm(form({ conditions: node })).isValid).toBe(true);

    const tooDeep = createGroup('AND', [node]);
    expect(validateRuleForm(form({ conditions: tooDeep })).isValid).toBe(false);
  });
});
