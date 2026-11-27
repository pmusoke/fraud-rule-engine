import type { Dispatch } from 'react';
import { MAX_GROUP_DEPTH } from '../rule/fieldSchema';
import type { RuleFormAction } from '../rule/ruleForm';
import { countConditions, maxGroupDepth, type GroupNode } from '../rule/ruleTree';
import { GroupEditor } from './GroupEditor';

interface ConditionBuilderProps {
  readonly root: GroupNode;
  readonly dispatch: Dispatch<RuleFormAction>;
  readonly errors: Readonly<Record<string, string>>;
  readonly showAllErrors: boolean;
  readonly disabled: boolean;
}

export function ConditionBuilder({ root, dispatch, errors, showAllErrors, disabled }: ConditionBuilderProps) {
  const conditions = countConditions(root);
  const depth = maxGroupDepth(root);

  return (
    <section className="card" aria-labelledby="conditions-heading">
      <header className="card__header">
        <h3 id="conditions-heading" className="card__title">
          2. Conditions
        </h3>
        <p className="card__meta">
          {conditions} condition{conditions === 1 ? '' : 's'} · {depth} of {MAX_GROUP_DEPTH} nesting levels
        </p>
      </header>
      <div className="card__body">
        <div className="legend" aria-hidden="true">
          <span className="legend__item legend__item--and">ALL · AND</span>
          <span className="legend__text">every condition must match</span>
          <span className="legend__item legend__item--or">ANY · OR</span>
          <span className="legend__text">at least one must match</span>
        </div>
        <GroupEditor
          group={root}
          depth={1}
          isRoot
          dispatch={dispatch}
          errors={errors}
          showAllErrors={showAllErrors}
          disabled={disabled}
        />
      </div>
    </section>
  );
}
