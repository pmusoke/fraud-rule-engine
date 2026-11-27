import { describe, expect, it } from 'vitest';
import {
  addChild,
  countConditions,
  createCondition,
  createGroup,
  findNode,
  groupDepth,
  maxGroupDepth,
  removeNode,
  setConditionField,
  setConditionOperator,
  setConditionValue,
  setGroupOperator,
  toJsonValue,
  toNodePayload,
  toUtcInstant,
  type ConditionNode,
  type GroupNode,
} from './ruleTree';

function condition(field: ConditionNode['field'], operator: ConditionNode['operator'], value: string, id?: string): ConditionNode {
  return { ...createCondition(field), operator, value, ...(id ? { id } : {}) };
}

/** root(AND) -> [c1, inner(OR) -> [c2, deep(AND) -> [c3]]] */
function sampleTree() {
  const c1 = condition('amount', 'GT', '25000', 'c1');
  const c2 = condition('country', 'EQ', 'UG', 'c2');
  const c3 = condition('currency', 'EQ', 'USD', 'c3');
  const deep: GroupNode = { id: 'deep', type: 'GROUP', operator: 'AND', children: [c3] };
  const inner: GroupNode = { id: 'inner', type: 'GROUP', operator: 'OR', children: [c2, deep] };
  const root: GroupNode = { id: 'root', type: 'GROUP', operator: 'AND', children: [c1, inner] };
  return { root, inner, deep, c1, c2, c3 };
}

describe('node creation', () => {
  it('creates conditions with the default operator for the field and an empty value', () => {
    expect(createCondition('amount')).toMatchObject({ type: 'CONDITION', field: 'amount', operator: 'GT', value: '' });
    expect(createCondition('country')).toMatchObject({ field: 'country', operator: 'EQ', value: '' });
    expect(createCondition('timestamp').operator).toBe('GT');
  });

  it('creates groups containing one empty condition by default and unique ids', () => {
    const group = createGroup('OR');
    expect(group.operator).toBe('OR');
    expect(group.children).toHaveLength(1);
    expect(group.children[0]?.type).toBe('CONDITION');
    expect(createCondition().id).not.toBe(createCondition().id);
  });
});

describe('recursive tree operations', () => {
  it('adds a child to a deeply nested group without mutating the original tree', () => {
    const { root } = sampleTree();
    const added = createCondition('deviceType');
    const next = addChild(root, 'deep', added);

    const deep = findNode(next, 'deep') as GroupNode;
    expect(deep.children.map((child) => child.id)).toEqual(['c3', added.id]);
    expect((findNode(root, 'deep') as GroupNode).children).toHaveLength(1);
    expect(countConditions(next)).toBe(4);
  });

  it('shares untouched branches between versions (structural sharing)', () => {
    const { root, c1 } = sampleTree();
    const next = addChild(root, 'deep', createCondition());
    expect(next).not.toBe(root);
    expect(next.children[0]).toBe(c1);
  });

  it('removes nested conditions and whole nested groups', () => {
    const { root } = sampleTree();
    const withoutC3 = removeNode(root, 'c3');
    expect((findNode(withoutC3, 'deep') as GroupNode).children).toHaveLength(0);

    const withoutInner = removeNode(root, 'inner');
    expect(withoutInner.children.map((child) => child.id)).toEqual(['c1']);
    expect(findNode(withoutInner, 'c2')).toBeUndefined();
    expect(findNode(withoutInner, 'deep')).toBeUndefined();
  });

  it('never removes the root group', () => {
    const { root } = sampleTree();
    expect(removeNode(root, 'root')).toBe(root);
  });

  it('returns the same tree when removing an unknown id', () => {
    const { root } = sampleTree();
    expect(removeNode(root, 'missing')).toBe(root);
  });

  it('changes the operator of a nested group only', () => {
    const { root } = sampleTree();
    const next = setGroupOperator(root, 'deep', 'OR');
    expect((findNode(next, 'deep') as GroupNode).operator).toBe('OR');
    expect(next.operator).toBe('AND');
    expect((findNode(next, 'inner') as GroupNode).operator).toBe('OR');
  });

  it('reports group depth and maximum nesting depth', () => {
    const { root } = sampleTree();
    expect(groupDepth(root, 'root')).toBe(1);
    expect(groupDepth(root, 'inner')).toBe(2);
    expect(groupDepth(root, 'deep')).toBe(3);
    expect(groupDepth(root, 'c1')).toBeUndefined();
    expect(maxGroupDepth(root)).toBe(3);
  });
});

describe('field changes', () => {
  it('clears the value and resets an unsupported operator when the field changes', () => {
    const { root } = sampleTree();
    const next = setConditionField(root, 'c1', 'country');
    expect(findNode(next, 'c1')).toMatchObject({ field: 'country', operator: 'EQ', value: '' });
  });

  it('keeps an operator that the new field also supports', () => {
    const root = createGroup('AND', [condition('country', 'NEQ', 'UG', 'x')]);
    const next = setConditionField(root, 'x', 'currency');
    expect(findNode(next, 'x')).toMatchObject({ field: 'currency', operator: 'NEQ', value: '' });

    const toTimestamp = setConditionField(createGroup('AND', [condition('amount', 'LTE', '5', 'y')]), 'y', 'timestamp');
    expect(findNode(toTimestamp, 'y')).toMatchObject({ field: 'timestamp', operator: 'LTE', value: '' });
  });

  it('does nothing when the same field is selected again', () => {
    const { root } = sampleTree();
    expect(setConditionField(root, 'c1', 'amount')).toBe(root);
  });

  it('ignores operators that are not supported by the field', () => {
    const { root } = sampleTree();
    expect(findNode(setConditionOperator(root, 'c2', 'GT'), 'c2')).toMatchObject({ operator: 'EQ' });
    expect(findNode(setConditionOperator(root, 'c1', 'LTE'), 'c1')).toMatchObject({ operator: 'LTE' });
  });

  it('updates a condition value', () => {
    const { root } = sampleTree();
    expect(findNode(setConditionValue(root, 'c2', 'KE'), 'c2')).toMatchObject({ value: 'KE' });
  });
});

describe('value conversion', () => {
  it('serialises amounts as JSON numbers', () => {
    expect(toJsonValue(condition('amount', 'GT', '25000'))).toBe(25000);
    expect(toJsonValue(condition('amount', 'GT', '1999.99'))).toBe(1999.99);
    expect(toJsonValue(condition('amount', 'GT', ' 10 '))).toBe(10);
    expect(typeof toJsonValue(condition('amount', 'GT', '0.0001'))).toBe('number');
  });

  it('does not convert malformed amounts', () => {
    for (const value of ['', 'abc', '1e5', '1,000', '12.', '.5', 'Infinity', '0x10']) {
      expect(toJsonValue(condition('amount', 'GT', value))).toBeUndefined();
    }
  });

  it('converts UTC date-times to ISO-8601 instants', () => {
    expect(toUtcInstant('2026-11-27T10:30')).toBe('2026-11-27T10:30:00.000Z');
    expect(toUtcInstant('2026-11-27T10:30:45')).toBe('2026-11-27T10:30:45.000Z');
    expect(toJsonValue(condition('timestamp', 'GT', '2026-01-01T00:00'))).toBe('2026-01-01T00:00:00.000Z');
  });

  it('rejects impossible or malformed date-times', () => {
    for (const value of ['', '2026-02-30T10:00', '2026-13-01T10:00', '2026-11-27T24:00', '2026-11-27', 'yesterday', '2026-11-27T10:30Z']) {
      expect(toUtcInstant(value)).toBeUndefined();
    }
  });

  it('passes enum and string values through unchanged', () => {
    expect(toJsonValue(condition('currency', 'EQ', 'USD'))).toBe('USD');
    expect(toJsonValue(condition('customerId', 'EQ', 'CUST-1'))).toBe('CUST-1');
    expect(toJsonValue(condition('customerId', 'EQ', ''))).toBeUndefined();
  });
});

describe('nested payload generation', () => {
  it('produces RuleNode JSON with type discriminators and no client ids', () => {
    const { root } = sampleTree();
    expect(toNodePayload(root)).toEqual({
      type: 'GROUP',
      operator: 'AND',
      children: [
        { type: 'CONDITION', field: 'amount', operator: 'GT', value: 25000 },
        {
          type: 'GROUP',
          operator: 'OR',
          children: [
            { type: 'CONDITION', field: 'country', operator: 'EQ', value: 'UG' },
            { type: 'GROUP', operator: 'AND', children: [{ type: 'CONDITION', field: 'currency', operator: 'EQ', value: 'USD' }] },
          ],
        },
      ],
    });
    expect(JSON.stringify(toNodePayload(root))).not.toContain('"id"');
  });

  it('serialises incomplete values as null so the preview never shows a wrong type', () => {
    const root = createGroup('AND', [condition('amount', 'GT', 'abc', 'a')]);
    expect(toNodePayload(root)).toEqual({
      type: 'GROUP',
      operator: 'AND',
      children: [{ type: 'CONDITION', field: 'amount', operator: 'GT', value: null }],
    });
  });

  it('keeps empty groups in the payload (they are blocked by validation, not silently dropped)', () => {
    const root: GroupNode = { id: 'r', type: 'GROUP', operator: 'OR', children: [] };
    expect(toNodePayload(root)).toEqual({ type: 'GROUP', operator: 'OR', children: [] });
  });
});
