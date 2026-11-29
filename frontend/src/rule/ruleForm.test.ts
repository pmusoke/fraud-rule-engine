import { describe, expect, it } from 'vitest';
import { MAX_GROUP_DEPTH } from './fieldSchema';
import { initialFormState, parseWeight, ruleFormReducer, toPayload, type RuleFormAction, type RuleFormState } from './ruleForm';
import { findNode, groupDepth, type ConditionNode, type GroupNode } from './ruleTree';

function apply(state: RuleFormState, ...actions: RuleFormAction[]): RuleFormState {
  return actions.reduce(ruleFormReducer, state);
}

function firstCondition(group: GroupNode): ConditionNode {
  const child = group.children[0];
  if (!child || child.type !== 'CONDITION') {
    throw new Error('expected a condition');
  }
  return child;
}

function lastGroup(group: GroupNode): GroupNode {
  const child = group.children[group.children.length - 1];
  if (!child || child.type !== 'GROUP') {
    throw new Error('expected a group');
  }
  return child;
}

describe('initial state', () => {
  it('starts as an inactive soft rule with a root AND group containing one condition', () => {
    const state = initialFormState();
    expect(state).toMatchObject({ name: '', ruleType: 'SOFT', weight: '', active: false });
    expect(state.conditions.type).toBe('GROUP');
    expect(state.conditions.operator).toBe('AND');
    expect(state.conditions.children).toHaveLength(1);
  });
});

describe('reducer', () => {
  it('builds the nested rule from test-data/nested-rule.json and generates the identical payload', () => {
    let state = initialFormState();
    const root = state.conditions;
    const amount = firstCondition(root);

    state = apply(
      state,
      { type: 'setName', name: 'High Value And (Uganda Or USD)' },
      { type: 'setRuleType', ruleType: 'SOFT' },
      { type: 'setWeight', weight: '40' },
      { type: 'setActive', active: true },
      { type: 'setOperator', conditionId: amount.id, operator: 'GT' },
      { type: 'setValue', conditionId: amount.id, value: '25000' },
      { type: 'addGroup', groupId: root.id },
    );

    const orGroup = lastGroup(state.conditions);
    expect(orGroup.operator).toBe('OR'); // nested groups default to the opposite operator of their parent
    const country = firstCondition(orGroup);

    state = apply(
      state,
      { type: 'setField', conditionId: country.id, field: 'country' },
      { type: 'setValue', conditionId: country.id, value: 'UG' },
      { type: 'addCondition', groupId: orGroup.id },
    );
    const currency = (findNode(state.conditions, orGroup.id) as GroupNode).children[1] as ConditionNode;
    state = apply(
      state,
      { type: 'setField', conditionId: currency.id, field: 'currency' },
      { type: 'setValue', conditionId: currency.id, value: 'USD' },
    );

    expect(toPayload(state)).toEqual({
      name: 'High Value And (Uganda Or USD)',
      ruleType: 'SOFT',
      weight: 40,
      active: true,
      conditions: {
        type: 'GROUP',
        operator: 'AND',
        children: [
          { type: 'CONDITION', field: 'amount', operator: 'GT', value: 25000 },
          {
            type: 'GROUP',
            operator: 'OR',
            children: [
              { type: 'CONDITION', field: 'country', operator: 'EQ', value: 'UG' },
              { type: 'CONDITION', field: 'currency', operator: 'EQ', value: 'USD' },
            ],
          },
        ],
      },
    });
  });

  it('clears the value and adjusts the operator when a field changes', () => {
    let state = initialFormState();
    const id = firstCondition(state.conditions).id;
    state = apply(
      state,
      { type: 'setOperator', conditionId: id, operator: 'LTE' },
      { type: 'setValue', conditionId: id, value: '500' },
      { type: 'setField', conditionId: id, field: 'deviceType' },
    );
    expect(findNode(state.conditions, id)).toMatchObject({ field: 'deviceType', operator: 'EQ', value: '' });
  });

  it('removes nested groups and conditions', () => {
    let state = initialFormState();
    state = apply(state, { type: 'addGroup', groupId: state.conditions.id });
    expect(state.conditions.children).toHaveLength(2);
    const nested = lastGroup(state.conditions);
    state = apply(state, { type: 'removeNode', id: nested.id });
    expect(state.conditions.children).toHaveLength(1);

    state = apply(state, { type: 'removeNode', id: firstCondition(state.conditions).id });
    expect(state.conditions.children).toHaveLength(0);
  });

  it(`limits group nesting to ${MAX_GROUP_DEPTH} levels`, () => {
    let state = initialFormState();
    let groupId = state.conditions.id;
    for (let level = 2; level <= MAX_GROUP_DEPTH + 3; level += 1) {
      state = apply(state, { type: 'addGroup', groupId });
      const parent = findNode(state.conditions, groupId) as GroupNode;
      const child = parent.children[parent.children.length - 1];
      if (child?.type === 'GROUP') {
        groupId = child.id;
      }
    }
    expect(groupDepth(state.conditions, groupId)).toBe(MAX_GROUP_DEPTH);
  });

  it('resets to a fresh form', () => {
    const state = apply(initialFormState(), { type: 'setName', name: 'x' }, { type: 'reset' });
    expect(state.name).toBe('');
  });
});

describe('payload metadata', () => {
  it('sends weight as a JSON number for soft rules', () => {
    const state = apply(initialFormState(), { type: 'setWeight', weight: '40' });
    expect(toPayload(state).weight).toBe(40);
    expect(typeof toPayload(state).weight).toBe('number');
  });

  it.each([['1', 1], ['99', 99], ['100', 100]])('sends the boundary weight %j as the JSON number %d', (weight, expected) => {
    const state = apply(initialFormState(), { type: 'setWeight', weight });
    expect(JSON.parse(JSON.stringify(toPayload(state)))).toHaveProperty('weight', expected);
  });

  it('always sends weight null for hard rules, even if a weight was typed earlier', () => {
    const state = apply(initialFormState(), { type: 'setWeight', weight: '40' }, { type: 'setRuleType', ruleType: 'HARD' });
    expect(toPayload(state).weight).toBeNull();
    expect(JSON.parse(JSON.stringify(toPayload(state)))).toHaveProperty('weight', null);
  });

  it('trims the rule name and sends the active flag explicitly', () => {
    const state = apply(initialFormState(), { type: 'setName', name: '  Velocity check  ' });
    expect(toPayload(state)).toMatchObject({ name: 'Velocity check', active: false });
  });

  it('parses only whole-number weights', () => {
    expect(parseWeight('40')).toBe(40);
    expect(parseWeight(' 7 ')).toBe(7);
    for (const value of ['', '4.5', '-3', 'abc', '1e3', '99999999999999999999']) {
      expect(parseWeight(value)).toBeNull();
    }
  });
});
