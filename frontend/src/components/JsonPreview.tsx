import { useEffect, useMemo, useState } from 'react';
import type { RulePayload } from '../rule/ruleForm';

interface JsonPreviewProps {
  readonly payload: RulePayload;
  readonly isValid: boolean;
}

type CopyState = 'idle' | 'copied' | 'failed';

export function JsonPreview({ payload, isValid }: JsonPreviewProps) {
  const json = useMemo(() => JSON.stringify(payload, null, 2), [payload]);
  const [copyState, setCopyState] = useState<CopyState>('idle');

  useEffect(() => {
    if (copyState === 'idle') {
      return undefined;
    }
    const timer = window.setTimeout(() => setCopyState('idle'), 2500);
    return () => window.clearTimeout(timer);
  }, [copyState]);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(json);
      setCopyState('copied');
    } catch {
      setCopyState('failed');
    }
  };

  return (
    <section className="card card--json" aria-labelledby="json-heading">
      <header className="card__header">
        <div>
          <h3 id="json-heading" className="card__title">
            JSON payload
          </h3>
          <p className="card__meta">
            POST /api/v1/rules{isValid ? '' : ' · draft, incomplete values are shown as null'}
          </p>
        </div>
        <button type="button" className="button button--small button--secondary" onClick={() => void copy()}>
          {copyState === 'copied' ? 'Copied' : 'Copy JSON'}
        </button>
      </header>
      <span className="visually-hidden" aria-live="polite">
        {copyState === 'copied' ? 'JSON copied to clipboard' : copyState === 'failed' ? 'Copy failed' : ''}
      </span>
      {copyState === 'failed' && (
        <p className="field-error json-preview__error">Copying is not available here. Select the text and copy it manually.</p>
      )}
      <pre className="json-preview" tabIndex={0} aria-label="Generated JSON payload">
        <code>{json}</code>
      </pre>
    </section>
  );
}
