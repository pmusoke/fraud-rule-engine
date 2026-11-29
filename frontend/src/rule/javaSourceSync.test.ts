// Drift detection: verifies that the frontend's field, operator and enum definitions match the Java implementation.
// Runs when the backend sources are available (the repository checkout); skipped when only frontend/ is present,
// e.g. inside the frontend Docker build context.

import { existsSync, readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { CATEGORIES, COUNTRIES, CURRENCIES, DEVICE_TYPES, RULE_TYPES, TRANSACTION_TYPES } from './enums.generated';
import { COMPARISON_OPERATORS, EQUALITY_OPERATORS, FIELD_NAMES, FIELDS, MAX_SOFT_RULE_WEIGHT, getField } from './fieldSchema';

const javaRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../src/main/java/com/fraudengine/fraudruleengine');
const available = existsSync(resolve(javaRoot, 'ruleengine/RuleValidator.java'));

function read(relative: string): string {
  return readFileSync(resolve(javaRoot, relative), 'utf8');
}

function javaEnumConstants(name: string): string[] {
  const source = read(`enums/${name}.java`);
  const body = source.slice(source.indexOf('{') + 1, source.lastIndexOf('}'));
  return body
    .split('\n')
    .map((line) => line.replace(/\/\/.*$/, '').trim())
    .flatMap((line) => line.split(','))
    .map((token) => token.replace(/;$/, '').trim())
    .filter((token) => /^[A-Z][A-Z0-9_]*$/.test(token));
}

/** Extracts the body of a Java method by brace matching. */
function methodBody(source: string, signature: string): string {
  const start = source.indexOf(signature);
  if (start < 0) {
    throw new Error(`Method not found: ${signature}`);
  }
  let depth = 0;
  for (let index = source.indexOf('{', start); index < source.length; index += 1) {
    if (source[index] === '{') depth += 1;
    if (source[index] === '}') {
      depth -= 1;
      if (depth === 0) return source.slice(start, index + 1);
    }
  }
  throw new Error(`Unbalanced braces in ${signature}`);
}

function quotedStrings(text: string): string[] {
  return [...text.matchAll(/"([A-Za-z]+)"/g)].map((match) => match[1] ?? '');
}

describe.skipIf(!available)('frontend definitions match the Java implementation', () => {
  it('enum options match the Java enums exactly and in order', () => {
    const expectations: [string, readonly { value: string }[]][] = [
      ['RuleType', RULE_TYPES],
      ['Currency', CURRENCIES],
      ['Country', COUNTRIES],
      ['TransactionType', TRANSACTION_TYPES],
      ['DeviceType', DEVICE_TYPES],
      ['Category', CATEGORIES],
    ];
    for (const [javaName, options] of expectations) {
      expect(options.map((option) => option.value), `${javaName} is out of sync; run npm run sync-enums`).toEqual(
        javaEnumConstants(javaName),
      );
    }
  });

  it('supported fields match RuleValidator.validateField', () => {
    const body = methodBody(read('ruleengine/RuleValidator.java'), 'private void validateField(');
    const caseLine = body.slice(body.indexOf('case '), body.indexOf('return;'));
    expect([...FIELD_NAMES].sort()).toEqual(quotedStrings(caseLine).sort());
    expect(FIELDS.map((field) => field.name).sort()).toEqual([...FIELD_NAMES].sort());
  });

  it('operators match RuleValidator.validateOperator', () => {
    const body = methodBody(read('ruleengine/RuleValidator.java'), 'private void validateOperator(');
    const comparisonSection = body.slice(body.indexOf('case "amount"'), body.indexOf('default:'));
    const comparisonFields = quotedStrings(comparisonSection.slice(0, comparisonSection.indexOf(':')));
    const comparisonOperators = quotedStrings(comparisonSection.slice(comparisonSection.indexOf('switch (operator)')));
    const equalitySection = body.slice(body.lastIndexOf('default:', body.lastIndexOf('switch (operator)')));
    const equalityOperators = quotedStrings(equalitySection.slice(0, equalitySection.indexOf('return;')));

    expect(comparisonFields.sort()).toEqual(['amount', 'timestamp']);
    expect([...COMPARISON_OPERATORS].sort()).toEqual(comparisonOperators.sort());
    expect([...EQUALITY_OPERATORS].sort()).toEqual(equalityOperators.sort());
    for (const field of FIELD_NAMES) {
      const expected = comparisonFields.includes(field) ? COMPARISON_OPERATORS : EQUALITY_OPERATORS;
      expect(getField(field).operators, field).toEqual(expected);
    }
  });

  it('maximum SOFT rule weight matches RuleValidator.MAX_SOFT_RULE_WEIGHT', () => {
    const source = read('ruleengine/RuleValidator.java');
    const match = /MAX_SOFT_RULE_WEIGHT\s*=\s*(\d+)\s*;/.exec(source);
    expect(match, 'MAX_SOFT_RULE_WEIGHT not found in RuleValidator').not.toBeNull();
    expect(MAX_SOFT_RULE_WEIGHT).toBe(Number(match?.[1]));
    expect(methodBody(source, 'public void validateRuleMetadata(')).toContain('weight > MAX_SOFT_RULE_WEIGHT');
  });

  it('value types match RuleValidator.validateValue', () => {
    const body = methodBody(read('ruleengine/RuleValidator.java'), 'private void validateValue(');
    const enumFieldsByJavaEnum: Record<string, string> = {
      Category: 'category',
      DeviceType: 'deviceType',
      TransactionType: 'transactionType',
      Country: 'country',
      Currency: 'currency',
    };
    for (const [javaEnum, field] of Object.entries(enumFieldsByJavaEnum)) {
      expect(body).toContain(`${javaEnum}.valueOf(valueString)`);
      expect(getField(field as (typeof FIELD_NAMES)[number]).valueType, field).toBe('enum');
    }
    const stringCase = body.slice(body.indexOf('case "customerId"'), body.indexOf('instanceof String)'));
    for (const field of quotedStrings(stringCase)) {
      expect(getField(field as (typeof FIELD_NAMES)[number]).valueType, field).toBe('string');
    }
    expect(body).toMatch(/case "amount":\s*if \(value instanceof Number/);
    expect(getField('amount').valueType).toBe('number');
    expect(body).toMatch(/case "timestamp":[\s\S]*?Instant\.parse/);
    expect(getField('timestamp').valueType).toBe('timestamp');
  });
});
