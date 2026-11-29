import { describe, expect, it } from 'vitest';
import { initialFormState } from './ruleForm';
import { createCondition, createGroup, type ConditionNode } from './ruleTree';
import { describeCondition, describeGroupHeading, describeOutcome, describeStatus } from './ruleSummary';

function condition(field: ConditionNode['field'], operator: ConditionNode['operator'], value: string): ConditionNode {
  return { ...createCondition(field), operator, value };
}

describe('rule summary', () => {
  it('describes conditions with human-readable labels', () => {
    expect(describeCondition(condition('amount', 'GT', '25000'))).toBe('Amount is greater than 25,000');
    expect(describeCondition(condition('country', 'EQ', 'UG'))).toBe('Country equals Uganda (UG)');
    expect(describeCondition(condition('currency', 'NEQ', 'USD'))).toBe('Currency does not equal US Dollar (USD)');
    expect(describeCondition(condition('deviceType', 'EQ', 'ATM'))).toBe('Device type equals ATM');
    expect(describeCondition(condition('timestamp', 'LT', '2026-11-27T10:30'))).toBe(
      'Transaction time is before 2026-11-27 10:30:00 UTC',
    );
    expect(describeCondition(condition('customerId', 'EQ', 'CUST-1'))).toBe('Customer ID equals "CUST-1"');
    expect(describeCondition(condition('merchantId', 'EQ', ''))).toBe('Merchant ID equals …');
    expect(describeCondition(condition('amount', 'GT', '1999.99'))).toBe('Amount is greater than 1,999.99');
    // Invalid amounts are shown verbatim rather than rounded
    expect(describeCondition(condition('amount', 'LT', '12.345678'))).toBe('Amount is less than "12.345678"');
  });

  it('describes group logic', () => {
    expect(describeGroupHeading(createGroup('AND', [createCondition(), createCondition()]))).toBe('ALL of the following are true:');
    expect(describeGroupHeading(createGroup('OR', [createCondition(), createCondition()]))).toBe('ANY of the following is true:');
    expect(describeGroupHeading(createGroup('OR', [createCondition()]))).toBe('The following is true:');
    expect(describeGroupHeading(createGroup('OR', []))).toBe('No conditions yet');
  });

  it('describes the outcome and status of hard and soft rules', () => {
    const soft = { ...initialFormState(), weight: '40' };
    expect(describeOutcome(soft)).toBe('This soft rule adds 40 points to the fraud score when');
    expect(describeOutcome({ ...soft, weight: '100' })).toBe('This soft rule adds 100 points to the fraud score when');
    expect(describeOutcome({ ...soft, weight: '1' })).toBe('This soft rule adds 1 point to the fraud score when');
    // A weight the backend would reject is not presented as a real score
    expect(describeOutcome({ ...soft, weight: '101' })).toBe('This soft rule adds a weighted number of points to the fraud score when');
    expect(describeOutcome({ ...soft, ruleType: 'HARD' })).toBe('This hard rule flags the transaction immediately when');
    expect(describeOutcome({ ...soft, ruleType: 'HARD', weight: '2147483647' })).toBe(
      'This hard rule flags the transaction immediately when',
    );
    expect(describeStatus({ ...soft, active: false })).toMatch(/^Inactive/);
    expect(describeStatus({ ...soft, active: true })).toMatch(/^Active/);
  });
});
