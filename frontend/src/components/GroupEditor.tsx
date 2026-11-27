import { Fragment, type Dispatch } from 'react';
import { GROUP_OPERATORS, MAX_GROUP_DEPTH, type GroupOperator } from '../rule/fieldSchema';
import type { RuleFormAction } from '../rule/ruleForm';
import type { GroupNode } from '../rule/ruleTree';
import { ConditionEditor } from './ConditionEditor';

interface GroupEditorProps {
  readonly group: GroupNode;
  /** Nesting level, root group = 1. */
  readonly depth: number;
  readonly isRoot?: boolean;
  readonly dispatch: Dispatch<RuleFormAction>;
  readonly errors: Readonly<Record<string, string>>;
  readonly showAllErrors: boolean;
  readonly disabled: boolean;
}

const OPERATOR_TEXT: Record<GroupOperator, { short: string; long: string }> = {
  AND: { short: 'ALL', long: 'Match ALL of these' },
  OR: { short: 'ANY', long: 'Match ANY of these' },
};

/** Recursive editor for a condition group: renders conditions and nested groups (via itself). */
export function GroupEditor({ group, depth, isRoot = false, dispatch, errors, showAllErrors, disabled }: GroupEditorProps) {
  const operatorClass = group.operator === 'AND' ? 'group--and' : 'group--or';
  const canNest = depth < MAX_GROUP_DEPTH;
  const groupError = errors[group.id];
  const labelId = `group-${group.id}-label`;

  return (
    <div
      className={`group ${operatorClass} ${depth % 2 === 0 ? 'group--even' : 'group--odd'}`}
      role="group"
      aria-labelledby={labelId}
    >
      <div className="group__header">
        <div className="group__title">
          <span id={labelId} className="group__label">
            {isRoot ? 'Rule matches when' : `Nested group · level ${depth}`}
          </span>
          <div className="segmented" role="radiogroup" aria-label="Group logic">
            {GROUP_OPERATORS.map((operator) => (
              <button
                key={operator}
                type="button"
                role="radio"
                aria-checked={group.operator === operator}
                className={`segmented__option segmented__option--${operator.toLowerCase()} ${
                  group.operator === operator ? 'segmented__option--selected' : ''
                }`}
                disabled={disabled}
                onClick={() => dispatch({ type: 'setGroupOperator', groupId: group.id, operator })}
              >
                {OPERATOR_TEXT[operator].short} <span className="segmented__code">{operator}</span>
              </button>
            ))}
          </div>
          <span className="group__description">{OPERATOR_TEXT[group.operator].long}</span>
        </div>
        {!isRoot && (
          <button
            type="button"
            className="button button--icon button--danger-ghost"
            disabled={disabled}
            onClick={() => dispatch({ type: 'removeNode', id: group.id })}
            aria-label={`Remove nested group at level ${depth}`}
            title="Remove group"
          >
            Remove group
          </button>
        )}
      </div>

      <div className="group__children">
        {group.children.map((child, index) => (
          <Fragment key={child.id}>
            {index > 0 && (
              <div className={`connector connector--${group.operator.toLowerCase()}`} aria-hidden="true">
                <span>{group.operator}</span>
              </div>
            )}
            {child.type === 'GROUP' ? (
              <GroupEditor
                group={child}
                depth={depth + 1}
                dispatch={dispatch}
                errors={errors}
                showAllErrors={showAllErrors}
                disabled={disabled}
              />
            ) : (
              <ConditionEditor
                condition={child}
                dispatch={dispatch}
                error={errors[child.id]}
                showAllErrors={showAllErrors}
                disabled={disabled}
              />
            )}
          </Fragment>
        ))}

        {group.children.length === 0 && (
          <p className="group__empty" role={groupError ? 'alert' : undefined}>
            {groupError ?? 'This group is empty.'}
          </p>
        )}
        {groupError && group.children.length > 0 && <p className="field-error">{groupError}</p>}
      </div>

      <div className="group__footer">
        <button
          type="button"
          className="button button--small button--secondary"
          disabled={disabled}
          onClick={() => dispatch({ type: 'addCondition', groupId: group.id })}
        >
          + Add condition
        </button>
        <button
          type="button"
          className="button button--small button--secondary"
          disabled={disabled || !canNest}
          title={canNest ? undefined : `Groups can be nested at most ${MAX_GROUP_DEPTH} levels deep`}
          onClick={() => dispatch({ type: 'addGroup', groupId: group.id })}
        >
          + Add nested group
        </button>
      </div>
    </div>
  );
}
