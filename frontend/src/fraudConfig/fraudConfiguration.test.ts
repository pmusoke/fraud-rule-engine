import { describe, expect, it } from 'vitest';
import type { FraudConfigurationError } from '../api/fraudConfigurationApi';
import { initialFormState } from '../rule/ruleForm';
import { describeRuleTypeOptions, describeScoreContext } from '../rule/ruleSummary';
import {
  CHANGE_REASON_MAX_LENGTH,
  MAX_FRAUD_THRESHOLD,
  conflictState,
  describeActor,
  describeThreshold,
  formatThreshold,
  formatTimestamp,
  fraudConfigurationPermissions,
  prepareUpdate,
  sortHistoryNewestFirst,
  validateChangeReason,
  validateThreshold,
  type FraudConfiguration,
  type FraudConfigurationVersion,
} from './fraudConfiguration';

const current: FraudConfiguration = {
  fraudThreshold: 70,
  versionNumber: 3,
  updatedAt: '2026-11-29T10:15:30Z',
  updatedBySubject: 'subject-1',
  updatedByUsername: 'alice',
};

describe('validateThreshold', () => {
  it.each([
    ['1', 1],
    ['70', 70],
    ['100', 100],
    ['9007199254740991', 9_007_199_254_740_991],
    ['  250  ', 250],
  ])('accepts %j', (raw, expected) => {
    expect(validateThreshold(raw)).toEqual({ ok: true, value: expected });
  });

  it('uses the largest safe integer as the maximum', () => {
    expect(MAX_FRAUD_THRESHOLD).toBe(Number.MAX_SAFE_INTEGER);
  });

  it.each(['0', '00', '-1', '-70'])('rejects %j as out of range or signed', (raw) => {
    expect(validateThreshold(raw).ok).toBe(false);
  });

  it.each([
    '9007199254740992', // MAX_SAFE_INTEGER + 1: Number() would silently round it to ...992
    '9007199254740993', // Number() would round this to ...992
    '9223372036854775807',
    '99999999999999999999999999',
  ])('rejects unsafe integer %j instead of rounding it', (raw) => {
    const result = validateThreshold(raw);
    expect(result).toEqual({ ok: false, error: 'Threshold exceeds the maximum supported value.' });
  });

  it.each(['0', '00', '000'])('keeps the range message for %j, which is below the minimum', (raw) => {
    expect(validateThreshold(raw)).toEqual({ ok: false, error: 'Enter a positive whole number.' });
  });

  it.each(['70.5', '70.0', '70.', '.5', '7e1', '1E2', '1e21', '+70', '0x46', '1,000', '1_000', '7 0', 'seventy', 'Infinity', 'NaN'])(
    'rejects non-digit input %j before conversion',
    (raw) => {
      expect(validateThreshold(raw)).toEqual({
        ok: false,
        error: 'Enter a whole number using digits only (no decimals, signs, separators or exponents).',
      });
    },
  );

  it.each(['', '   '])('requires a value (%j)', (raw) => {
    expect(validateThreshold(raw)).toEqual({ ok: false, error: 'Enter a fraud threshold.' });
  });
});

describe('validateChangeReason', () => {
  it('accepts a reason of up to 255 characters', () => {
    expect(validateChangeReason('Adjust fraud risk appetite')).toBeUndefined();
    expect(validateChangeReason('x'.repeat(CHANGE_REASON_MAX_LENGTH))).toBeUndefined();
  });

  it.each(['', '   ', '\n\t'])('requires a non-blank reason (%j)', (raw) => {
    expect(validateChangeReason(raw)).toBe('Enter the reason for this change.');
  });

  it('rejects reasons longer than 255 characters without truncating them', () => {
    expect(validateChangeReason('x'.repeat(256))).toBe('The change reason must be 255 characters or fewer (currently 256).');
  });

  it('counts surrounding whitespace, matching the backend check before it strips the reason', () => {
    expect(validateChangeReason(` ${'x'.repeat(254)} `)).toBe(
      'The change reason must be 255 characters or fewer (currently 256).',
    );
  });
});

describe('prepareUpdate', () => {
  it('builds the PUT body using the version retrieved from the backend', () => {
    expect(prepareUpdate('100', 'Adjust fraud risk appetite', current)).toEqual({
      ok: true,
      update: { fraudThreshold: 100, expectedVersion: 3, changeReason: 'Adjust fraud risk appetite' },
    });
  });

  it('submits the maximum threshold exactly', () => {
    const prepared = prepareUpdate('9007199254740991', 'Maximum', current);
    expect(prepared.ok).toBe(true);
    expect(prepared.ok && JSON.stringify(prepared.update)).toBe(
      '{"fraudThreshold":9007199254740991,"expectedVersion":3,"changeReason":"Maximum"}',
    );
  });

  it('reports both field errors and builds no request when input is invalid', () => {
    expect(prepareUpdate('70.0', '', current)).toEqual({
      ok: false,
      thresholdError: 'Enter a whole number using digits only (no decimals, signs, separators or exponents).',
      reasonError: 'Enter the reason for this change.',
    });
    expect(prepareUpdate('100', ' ', current)).toEqual({
      ok: false,
      thresholdError: undefined,
      reasonError: 'Enter the reason for this change.',
    });
  });
});

describe('fraudConfigurationPermissions', () => {
  it('lets RULE_ADMIN view and update', () => {
    expect(fraudConfigurationPermissions({ isRuleAdmin: true, isRuleViewer: false })).toEqual({ canView: true, canUpdate: true });
  });

  it('lets RULE_VIEWER view but not update', () => {
    expect(fraudConfigurationPermissions({ isRuleAdmin: false, isRuleViewer: true })).toEqual({ canView: true, canUpdate: false });
  });

  it('gives other users neither permission', () => {
    expect(fraudConfigurationPermissions({ isRuleAdmin: false, isRuleViewer: false })).toEqual({ canView: false, canUpdate: false });
  });
});

describe('conflictState', () => {
  const conflict: FraudConfigurationError = { ok: false, kind: 'conflict', message: 'changed', fieldErrors: {} };

  it('blocks resubmission until a different version has been loaded', () => {
    expect(conflictState({ kind: 'error', error: conflict, atVersion: 3 }, 3)).toBe('blocking');
    expect(conflictState({ kind: 'error', error: conflict, atVersion: 3 }, 4)).toBe('resolved');
  });

  it('does not treat other outcomes as conflicts', () => {
    expect(conflictState({ kind: 'idle' }, 3)).toBe('none');
    expect(conflictState({ kind: 'submitting' }, 3)).toBe('none');
    expect(conflictState({ kind: 'success', configuration: current }, 3)).toBe('none');
    expect(conflictState({ kind: 'error', error: { ...conflict, kind: 'validation' }, atVersion: 3 }, 3)).toBe('none');
  });
});

describe('history and display helpers', () => {
  const version = (versionNumber: number): FraudConfigurationVersion => ({
    versionNumber,
    fraudThreshold: versionNumber * 10,
    changedAt: '2026-11-29T10:15:30Z',
    changedBySubject: `subject-${versionNumber}`,
    changedByUsername: null,
    changeReason: `reason ${versionNumber}`,
  });

  it('orders history newest first without mutating the input', () => {
    const input = [version(1), version(3), version(2)];
    expect(sortHistoryNewestFirst(input).map((v) => v.versionNumber)).toEqual([3, 2, 1]);
    expect(input.map((v) => v.versionNumber)).toEqual([1, 3, 2]);
  });

  it('shows the username, falling back to the subject', () => {
    expect(describeActor('alice', 'subject-1')).toBe('alice');
    expect(describeActor(null, 'subject-1')).toBe('subject-1');
    expect(describeActor('  ', 'subject-1')).toBe('subject-1');
  });

  it('formats thresholds exactly and timestamps in UTC', () => {
    expect(formatThreshold(9_007_199_254_740_991)).toBe('9,007,199,254,740,991');
    expect(formatThreshold(70)).toBe('70');
    expect(formatTimestamp('2026-11-29T12:15:30+02:00')).toBe('29 Nov 2026, 10:15:30 UTC');
    expect(formatTimestamp('not a date')).toBe('not a date');
  });
});

describe('dynamic threshold in rule explanations', () => {
  const soft = { ...initialFormState(), ruleType: 'SOFT' as const };
  const hard = { ...initialFormState(), ruleType: 'HARD' as const };

  it('uses the threshold loaded from the backend', () => {
    expect(describeScoreContext(soft, { status: 'loaded', value: 120 })).toBe(
      'Transactions are flagged when the combined weight of matching soft rules reaches 120.',
    );
    expect(describeRuleTypeOptions({ status: 'loaded', value: 1500 }).SOFT).toBe(
      'Adds a weight to the fraud score. Transactions are flagged at a combined score of 1,500.',
    );
  });

  it('never falls back to 70 when the configuration is loading or unavailable', () => {
    const unavailable = describeScoreContext(soft, { status: 'unavailable' });
    expect(unavailable).toBe(
      'Transactions are flagged when the combined weight of matching soft rules reaches the configured fraud threshold (currently unavailable).',
    );
    expect(describeThreshold({ status: 'loading' })).toBe('the configured fraud threshold (loading…)');
    for (const text of [unavailable, describeRuleTypeOptions({ status: 'unavailable' }).SOFT]) {
      expect(text).not.toContain('70');
    }
  });

  it('keeps HARD rules independent of the threshold', () => {
    expect(describeScoreContext(hard, { status: 'loaded', value: 120 })).toBeUndefined();
    const descriptions = [describeRuleTypeOptions({ status: 'loaded', value: 120 }).HARD, describeRuleTypeOptions({ status: 'unavailable' }).HARD];
    for (const text of descriptions) {
      expect(text).toBe('Flags the transaction immediately when it matches, regardless of the fraud threshold. Hard rules have no weight.');
    }
  });
});
