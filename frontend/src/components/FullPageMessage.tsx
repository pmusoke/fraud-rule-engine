interface FullPageMessageProps {
  readonly title: string;
  readonly message: string;
  readonly busy?: boolean;
  readonly actionLabel?: string;
  readonly onAction?: () => void;
}

export function FullPageMessage({ title, message, busy = false, actionLabel, onAction }: FullPageMessageProps) {
  return (
    <main className="full-page" aria-busy={busy}>
      <div className="full-page__card" role={busy ? 'status' : 'alert'}>
        {busy && <span className="spinner spinner--large" aria-hidden="true" />}
        <h1 className="full-page__title">{title}</h1>
        <p className="full-page__message">{message}</p>
        {actionLabel && onAction && (
          <button type="button" className="button button--primary" onClick={onAction}>
            {actionLabel}
          </button>
        )}
      </div>
    </main>
  );
}
