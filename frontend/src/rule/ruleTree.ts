// Client-side representation of a rule's condition tree and pure operations on it.
//
// Nodes carry a client-only `id` (used for React keys and for targeting updates). Values are kept as the strings the
// user typed; toPayload() converts them to the exact JSON types RuleValidator expects and strips the ids.

import {
  defaultOperatorFor,
  getField,
  isOperatorSupported,
  type FieldName,
  type GroupOperator,
  type Operator,
} from './fieldSchema';

export interface ConditionNode {
  readonly id: string;
  readonly type: 'CONDITION';
  readonly field: FieldName;
  readonly operator: Operator;
  /** Raw input value: a decimal string, a UTC "YYYY-MM-DDTHH:mm[:ss]" string, an enum constant or free text. */
  readonly value: string;
}

export interface GroupNode {
  readonly id: string;
  readonly type: 'GROUP';
  readonly operator: GroupOperator;
  readonly children: readonly RuleNode[];
}

export type RuleNode = ConditionNode | GroupNode;

let fallbackCounter = 0;

export function newId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  fallbackCounter += 1;
  return `node-${Date.now().toString(36)}-${fallbackCounter}`;
}

export function createCondition(field: FieldName = 'amount'): ConditionNode {
  return { id: newId(), type: 'CONDITION', field, operator: defaultOperatorFor(field), value: '' };
}

export function createGroup(operator: GroupOperator = 'AND', children?: readonly RuleNode[]): GroupNode {
  return { id: newId(), type: 'GROUP', operator, children: children ?? [createCondition()] };
}

/** Applies `update` to the node with `id`, returning a new tree (unchanged branches are shared). */
export function updateNode(root: GroupNode, id: string, update: (node: RuleNode) => RuleNode): GroupNode {
  const result = updateRecursive(root, id, update);
  if (result.type !== 'GROUP') {
    throw new Error('The root of a rule must remain a group');
  }
  return result;
}

function updateRecursive(node: RuleNode, id: string, update: (node: RuleNode) => RuleNode): RuleNode {
  if (node.id === id) {
    return update(node);
  }
  if (node.type === 'CONDITION') {
    return node;
  }
  let changed = false;
  const children = node.children.map((child) => {
    const next = updateRecursive(child, id, update);
    if (next !== child) {
      changed = true;
    }
    return next;
  });
  return changed ? { ...node, children } : node;
}

/** Removes the node with `id`. The root group itself cannot be removed. */
export function removeNode(root: GroupNode, id: string): GroupNode {
  if (root.id === id) {
    return root;
  }
  return removeRecursive(root, id);
}

function removeRecursive(group: GroupNode, id: string): GroupNode {
  let changed = false;
  const children: RuleNode[] = [];
  for (const child of group.children) {
    if (child.id === id) {
      changed = true;
      continue;
    }
    if (child.type === 'GROUP') {
      const next = removeRecursive(child, id);
      if (next !== child) {
        changed = true;
      }
      children.push(next);
    } else {
      children.push(child);
    }
  }
  return changed ? { ...group, children } : group;
}

/** Appends `child` to the group with `groupId`. */
export function addChild(root: GroupNode, groupId: string, child: RuleNode): GroupNode {
  return updateNode(root, groupId, (node) =>
    node.type === 'GROUP' ? { ...node, children: [...node.children, child] } : node,
  );
}

export function setGroupOperator(root: GroupNode, groupId: string, operator: GroupOperator): GroupNode {
  return updateNode(root, groupId, (node) => (node.type === 'GROUP' ? { ...node, operator } : node));
}

/**
 * Changes a condition's field. The value is always cleared because value types differ between fields; the operator
 * is kept when the new field supports it, otherwise it is reset to the new field's default.
 */
export function setConditionField(root: GroupNode, conditionId: string, field: FieldName): GroupNode {
  return updateNode(root, conditionId, (node) => {
    if (node.type !== 'CONDITION' || node.field === field) {
      return node;
    }
    const operator = isOperatorSupported(field, node.operator) ? node.operator : defaultOperatorFor(field);
    return { ...node, field, operator, value: '' };
  });
}

export function setConditionOperator(root: GroupNode, conditionId: string, operator: Operator): GroupNode {
  return updateNode(root, conditionId, (node) =>
    node.type === 'CONDITION' && isOperatorSupported(node.field, operator) ? { ...node, operator } : node,
  );
}

export function setConditionValue(root: GroupNode, conditionId: string, value: string): GroupNode {
  return updateNode(root, conditionId, (node) => (node.type === 'CONDITION' ? { ...node, value } : node));
}

export function findNode(root: RuleNode, id: string): RuleNode | undefined {
  if (root.id === id) {
    return root;
  }
  if (root.type === 'GROUP') {
    for (const child of root.children) {
      const found = findNode(child, id);
      if (found) {
        return found;
      }
    }
  }
  return undefined;
}

/** Nesting depth of the group with `groupId` (root group = 1), or undefined when it is not in the tree. */
export function groupDepth(root: GroupNode, groupId: string, depth = 1): number | undefined {
  if (root.id === groupId) {
    return depth;
  }
  for (const child of root.children) {
    if (child.type === 'GROUP') {
      const found = groupDepth(child, groupId, depth + 1);
      if (found !== undefined) {
        return found;
      }
    }
  }
  return undefined;
}

/** Deepest group nesting level in the tree (root group = 1). */
export function maxGroupDepth(node: RuleNode): number {
  if (node.type === 'CONDITION') {
    return 0;
  }
  return 1 + node.children.reduce((max, child) => Math.max(max, maxGroupDepth(child)), 0);
}

export function countConditions(node: RuleNode): number {
  return node.type === 'CONDITION' ? 1 : node.children.reduce((sum, child) => sum + countConditions(child), 0);
}

// ---------------------------------------------------------------------------------------------------------------
// Value conversion

const DECIMAL_PATTERN = /^-?\d+(\.\d+)?$/;
const LOCAL_DATE_TIME_PATTERN = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?$/;

export function isDecimalString(value: string): boolean {
  return DECIMAL_PATTERN.test(value);
}

/**
 * Converts a UTC "YYYY-MM-DDTHH:mm[:ss]" input value into an ISO-8601 instant accepted by java.time.Instant.parse,
 * e.g. "2026-11-27T10:30" -> "2026-11-27T10:30:00.000Z". Returns undefined for malformed or impossible dates.
 */
export function toUtcInstant(value: string): string | undefined {
  const match = LOCAL_DATE_TIME_PATTERN.exec(value.trim());
  if (!match) {
    return undefined;
  }
  const [, year, month, day, hour, minute, second = '00'] = match;
  const millis = Date.UTC(Number(year), Number(month) - 1, Number(day), Number(hour), Number(minute), Number(second));
  const date = new Date(millis);
  // Reject dates that Date.UTC silently rolled over (e.g. 2026-02-30 or 25:00)
  if (
    Number.isNaN(millis) ||
    date.getUTCFullYear() !== Number(year) ||
    date.getUTCMonth() !== Number(month) - 1 ||
    date.getUTCDate() !== Number(day) ||
    date.getUTCHours() !== Number(hour) ||
    date.getUTCMinutes() !== Number(minute) ||
    date.getUTCSeconds() !== Number(second)
  ) {
    return undefined;
  }
  return date.toISOString();
}

/** JSON value sent to the backend for a condition, or undefined when the input cannot be converted. */
export function toJsonValue(condition: ConditionNode): number | string | undefined {
  const { valueType } = getField(condition.field);
  switch (valueType) {
    case 'number': {
      const trimmed = condition.value.trim();
      if (!isDecimalString(trimmed)) {
        return undefined;
      }
      const number = Number(trimmed);
      return Number.isFinite(number) ? number : undefined;
    }
    case 'timestamp':
      return toUtcInstant(condition.value);
    case 'enum':
    case 'string':
      return condition.value === '' ? undefined : condition.value;
  }
}

// ---------------------------------------------------------------------------------------------------------------
// Payload generation (matches RuleDto / RuleNode JSON exactly)

export type ConditionPayload = {
  type: 'CONDITION';
  field: FieldName;
  operator: Operator;
  value: number | string | null;
};

export type GroupPayload = {
  type: 'GROUP';
  operator: GroupOperator;
  children: RuleNodePayload[];
};

export type RuleNodePayload = ConditionPayload | GroupPayload;

/** Converts the editor tree to RuleNode JSON. Values that cannot be converted are sent as null (shown in preview). */
export function toNodePayload(node: RuleNode): RuleNodePayload {
  if (node.type === 'CONDITION') {
    return { type: 'CONDITION', field: node.field, operator: node.operator, value: toJsonValue(node) ?? null };
  }
  return { type: 'GROUP', operator: node.operator, children: node.children.map(toNodePayload) };
}
