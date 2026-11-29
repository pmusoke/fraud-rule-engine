import type { ThresholdState } from '../fraudConfig/fraudConfiguration';
import type { RuleFormState } from '../rule/ruleForm';
import { describeCondition, describeGroupHeading, describeOutcome, describeScoreContext, describeStatus } from '../rule/ruleSummary';
import type { GroupNode, RuleNode } from '../rule/ruleTree';
import type { ValidationResult } from '../rule/validateRule';

interface RuleSummaryProps {
  readonly form: RuleFormState;
  readonly validation: ValidationResult;
  readonly threshold: ThresholdState;
}

export function RuleSummary({ form, validation, threshold }: RuleSummaryProps) {
  const scoreContext = describeScoreContext(form, threshold);

  return (
    <section className="card card--summary" aria-labelledby="summary-heading">
      <header className="card__header">
        <h3 id="summary-heading" className="card__title">
          Rule summary
        </h3>
        <span className={`pill ${validation.isValid ? 'pill--ready' : 'pill--draft'}`}>
          {validation.isValid
            ? 'Ready to create'
            : `${validation.errorCount} issue${validation.errorCount === 1 ? '' : 's'} to resolve`}
        </span>
      </header>
      <div className="card__body summary">
        <p className="summary__name">{form.name.trim() || 'Untitled rule'}</p>
        <p className="summary__outcome">{describeOutcome(form)}:</p>
        <SummaryGroup group={form.conditions} />
        <ul className="summary__facts">
          <li>{describeStatus(form)}</li>
          {scoreContext && <li>{scoreContext}</li>}
        </ul>
      </div>
    </section>
  );
}

function SummaryGroup({ group }: { readonly group: GroupNode }) {
  return (
    <div className={`summary-group summary-group--${group.operator.toLowerCase()}`}>
      <p className="summary-group__heading">
        {group.children.length > 1 && (
          <span className={`chip chip--${group.operator.toLowerCase()}`}>{group.operator === 'AND' ? 'ALL' : 'ANY'}</span>
        )}
        {describeGroupHeading(group)}
      </p>
      {group.children.length > 0 ? (
        <ul className="summary-group__list">
          {group.children.map((child) => (
            <SummaryItem key={child.id} node={child} />
          ))}
        </ul>
      ) : (
        <p className="summary-group__empty">Add at least one condition to this group.</p>
      )}
    </div>
  );
}

function SummaryItem({ node }: { readonly node: RuleNode }) {
  if (node.type === 'GROUP') {
    return (
      <li className="summary-group__item summary-group__item--group">
        <SummaryGroup group={node} />
      </li>
    );
  }
  return <li className="summary-group__item">{describeCondition(node)}</li>;
}
