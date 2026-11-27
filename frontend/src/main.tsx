import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './components/App';
import { FullPageMessage } from './components/FullPageMessage';
import { getUser, initAuth } from './auth/keycloak';
import { config } from './config';
import './styles.css';

const container = document.getElementById('root');
if (!container) {
  throw new Error('Root element #root not found');
}
const root = createRoot(container);

function start(): void {
  root.render(<FullPageMessage title="Signing in…" message="Redirecting to the secure sign-in page." busy />);

  initAuth()
    .then(() => {
      root.render(
        <StrictMode>
          <App user={getUser()} />
        </StrictMode>,
      );
    })
    .catch(() => {
      root.render(
        <FullPageMessage
          title="Unable to sign in"
          message={`The sign-in service at ${config.keycloakUrl} could not be reached, or the "${config.keycloakClientId}" client is not configured in the "${config.keycloakRealm}" realm.`}
          actionLabel="Try again"
          onAction={() => window.location.reload()}
        />,
      );
    });
}

start();
