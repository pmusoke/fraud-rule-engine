// Plain-language description of a rule for non-technical reviewers.

import { describeThreshold, type ThresholdState } from '../fraudConfig/fraudConfiguration';
import { enumOptionLabel, getField, operatorLabel } from './fieldSchema';
import { parseWeight, type RuleFormState } from './ruleForm';
import { toUtcInstant, type ConditionNode, type GroupNode } from './ruleTree';
import { validateAmount, validateWeight } from './validateRule';

const NUMBER_FORMAT = new Intl.NumberFormat('en-GB', { maximumFractionDigits: 4 });

export function describeCondition(condition: ConditionNode): string {
  const field = getField(condition.field);
  return `${field.label} ${operatorLabel(condition.field, condition.operator)} ${describeValue(condition)}`;
}

function describeValue(condition: ConditionNode): string {
  const { valueType } = getField(condition.field);
  const value = condition.value.trim();
  if (value === '') {
    return '…';
  }
  switch (valueType) {
    case 'number':
      // Only format valid amounts; formatting an invalid one (e.g. too many decimals) would misrepresent it
      return validateAmount(value) === undefined ? NUMBER_FORMAT.format(Number(value)) : `"${value}"`;
    case 'timestamp': {
      const instant = toUtcInstant(value);
      return instant ? `${instant.slice(0, 10)} ${instant.slice(11, 19)} UTC` : `"${value}"`;
    }
    case 'enum': {
      const label = enumOptionLabel(condition.field, value);
      return label && label.toUpperCase() !== value ? `${label} (${value})` : (label ?? value);
    }
    case 'string':
      return `"${condition.value}"`;
  }
}

export function describeGroupHeading(group: GroupNode): string {
  if (group.children.length === 0) {
    return 'No conditions yet';
  }
  if (group.children.length === 1) {
    return 'The following is true:';
  }
  return group.operator === 'AND' ? 'ALL of the following are true:' : 'ANY of the following is true:';
}

/** One-sentence outcome description, e.g. "adds 40 points to the fraud score". */
export function describeOutcome(state: RuleFormState): string {
  if (state.ruleType === 'HARD') {
    return 'This hard rule flags the transaction immediately when';
  }
  // Only state the points for a weight the backend will accept
  const weight = validateWeight(state.weight) === undefined ? parseWeight(state.weight) : null;
  const points = weight === null ? 'a weighted number of' : NUMBER_FORMAT.format(weight);
  return `This soft rule adds ${points} point${weight === 1 ? '' : 's'} to the fraud score when`;
}

export function describeStatus(state: RuleFormState): string {
  return state.active
    ? 'Active: the rule will be applied to new transactions as soon as it is created.'
    : 'Inactive: the rule will be saved but not applied to transactions until it is activated.';
}

/** Explains SOFT rule scoring using the threshold loaded from the backend; HARD rules do not depend on it. */
export function describeScoreContext(state: RuleFormState, threshold: ThresholdState): string | undefined {
  if (state.ruleType !== 'SOFT') {
    return undefined;
  }
  return `Transactions are flagged when the combined weight of matching soft rules reaches ${describeThreshold(threshold)}.`;
}

export function describeRuleTypeOptions(threshold: ThresholdState): Record<'SOFT' | 'HARD', string> {
  return {
    SOFT: `Adds a weight to the fraud score. Transactions are flagged at a combined score of ${describeThreshold(threshold)}.`,
    HARD: 'Flags the transaction immediately when it matches, regardless of the fraud threshold. Hard rules have no weight.',
  };
}
