#!/usr/bin/env node
// Regenerates src/rule/enums.generated.ts from the backend's Java enum sources so that the values offered in the UI
// are exactly the constants accepted by RuleValidator (Enum.valueOf). Run with: npm run sync-enums
//
// The drift test (src/rule/javaSourceSync.test.ts) fails if the generated file falls out of sync with the Java code.

import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const enumDir = resolve(here, '../../src/main/java/com/fraudengine/fraudruleengine/enums');
const outFile = resolve(here, '../src/rule/enums.generated.ts');

// Java enum name -> exported TypeScript constant name
const ENUMS = {
  RuleType: 'RULE_TYPES',
  Currency: 'CURRENCIES',
  Country: 'COUNTRIES',
  TransactionType: 'TRANSACTION_TYPES',
  DeviceType: 'DEVICE_TYPES',
  Category: 'CATEGORIES',
};

/** Parses `CONSTANT, // Label` lines from a simple Java enum. */
function parseJavaEnum(source) {
  const body = source.slice(source.indexOf('{') + 1, source.lastIndexOf('}'));
  const constants = [];
  for (const rawLine of body.split('\n')) {
    const match = rawLine.match(/^\s*([A-Z][A-Z0-9_]*)\s*[,;]?\s*(?:\/\/\s*(.*?))?\s*$/);
    if (match) {
      constants.push({ value: match[1], label: match[2] ? match[2].trim() : null });
    }
  }
  return constants;
}

// Labels for constants that should not be sentence-cased (acronyms)
const LABEL_OVERRIDES = { ATM: 'ATM' };

function humanise(value) {
  if (LABEL_OVERRIDES[value]) {
    return LABEL_OVERRIDES[value];
  }
  return value.charAt(0) + value.slice(1).toLowerCase().replace(/_/g, ' ');
}

const lines = [
  '// GENERATED FILE - do not edit by hand.',
  '// Source: src/main/java/com/fraudengine/fraudruleengine/enums/*.java',
  '// Regenerate with: npm run sync-enums',
  '',
  'export interface EnumOption {',
  '  readonly value: string;',
  '  readonly label: string;',
  '}',
  '',
];

for (const [javaName, tsName] of Object.entries(ENUMS)) {
  const constants = parseJavaEnum(readFileSync(resolve(enumDir, `${javaName}.java`), 'utf8'));
  if (constants.length === 0) {
    throw new Error(`No constants parsed from ${javaName}.java`);
  }
  lines.push(`// ${javaName}.java`);
  lines.push(`export const ${tsName}: readonly EnumOption[] = [`);
  for (const { value, label } of constants) {
    lines.push(`  { value: ${JSON.stringify(value)}, label: ${JSON.stringify(label ?? humanise(value))} },`);
  }
  lines.push('];', '');
}

writeFileSync(outFile, lines.join('\n'));
console.log(`Wrote ${outFile}`);
