// Rule form state, reducer and RuleDto payload generation.

import { MAX_GROUP_DEPTH, type FieldName, type GroupOperator, type Operator } from './fieldSchema';
import {
  addChild,
  createCondition,
  createGroup,
  findNode,
  groupDepth,
  removeNode,
  setConditionField,
  setConditionOperator,
  setConditionValue,
  setGroupOperator,
  toNodePayload,
  type GroupNode,
  type RuleNodePayload,
} from './ruleTree';

export type RuleType = 'HARD' | 'SOFT';

export interface RuleFormState {
  readonly name: string;
  readonly ruleType: RuleType;
  /** Raw weight input; only sent for SOFT rules. */
  readonly weight: string;
  readonly active: boolean;
  /** The root of the condition tree is always a group. */
  readonly conditions: GroupNode;
}

/** JSON body for POST /api/v1/rules (RuleDto). */
export interface RulePayload {
  name: string;
  ruleType: RuleType;
  weight: number | null;
  active: boolean;
  conditions: RuleNodePayload;
}

export function initialFormState(): RuleFormState {
  return {
    name: '',
    ruleType: 'SOFT',
    weight: '',
    // RuleDto.active defaults to false; new rules start inactive so they do not affect live decisions by accident
    active: false,
    conditions: createGroup('AND'),
  };
}

export type RuleFormAction =
  | { type: 'setName'; name: string }
  | { type: 'setRuleType'; ruleType: RuleType }
  | { type: 'setWeight'; weight: string }
  | { type: 'setActive'; active: boolean }
  | { type: 'addCondition'; groupId: string }
  | { type: 'addGroup'; groupId: string }
  | { type: 'removeNode'; id: string }
  | { type: 'setGroupOperator'; groupId: string; operator: GroupOperator }
  | { type: 'setField'; conditionId: string; field: FieldName }
  | { type: 'setOperator'; conditionId: string; operator: Operator }
  | { type: 'setValue'; conditionId: string; value: string }
  | { type: 'reset' };

export function ruleFormReducer(state: RuleFormState, action: RuleFormAction): RuleFormState {
  switch (action.type) {
    case 'setName':
      return { ...state, name: action.name };
    case 'setRuleType':
      return { ...state, ruleType: action.ruleType };
    case 'setWeight':
      return { ...state, weight: action.weight };
    case 'setActive':
      return { ...state, active: action.active };
    case 'addCondition':
      return { ...state, conditions: addChild(state.conditions, action.groupId, createCondition()) };
    case 'addGroup': {
      const depth = groupDepth(state.conditions, action.groupId);
      if (depth === undefined || depth >= MAX_GROUP_DEPTH) {
        return state;
      }
      const parent = findNode(state.conditions, action.groupId);
      // A nested group usually expresses the opposite logic of its parent, e.g. AND( ..., OR( ... ) )
      const operator: GroupOperator = parent?.type === 'GROUP' && parent.operator === 'AND' ? 'OR' : 'AND';
      return { ...state, conditions: addChild(state.conditions, action.groupId, createGroup(operator)) };
    }
    case 'removeNode':
      return { ...state, conditions: removeNode(state.conditions, action.id) };
    case 'setGroupOperator':
      return { ...state, conditions: setGroupOperator(state.conditions, action.groupId, action.operator) };
    case 'setField':
      return { ...state, conditions: setConditionField(state.conditions, action.conditionId, action.field) };
    case 'setOperator':
      return { ...state, conditions: setConditionOperator(state.conditions, action.conditionId, action.operator) };
    case 'setValue':
      return { ...state, conditions: setConditionValue(state.conditions, action.conditionId, action.value) };
    case 'reset':
      return initialFormState();
  }
}

const INTEGER_PATTERN = /^\d+$/;

/** Parses the weight input as a whole number, or null when it is empty or not an integer. */
export function parseWeight(weight: string): number | null {
  const trimmed = weight.trim();
  if (!INTEGER_PATTERN.test(trimmed)) {
    return null;
  }
  const value = Number(trimmed);
  return Number.isSafeInteger(value) ? value : null;
}

/**
 * Builds the exact RuleDto JSON. HARD rules always send `weight: null` (RuleValidator rejects a weight on HARD
 * rules); numeric values are JSON numbers and timestamps are UTC ISO-8601 strings.
 */
export function toPayload(state: RuleFormState): RulePayload {
  return {
    name: state.name.trim(),
    ruleType: state.ruleType,
    weight: state.ruleType === 'SOFT' ? parseWeight(state.weight) : null,
    active: state.active,
    conditions: toNodePayload(state.conditions),
  };
}
