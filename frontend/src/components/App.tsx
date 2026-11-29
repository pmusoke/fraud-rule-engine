import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  getFraudConfiguration,
  getFraudConfigurationHistory,
  updateFraudConfiguration,
  type ApiResult,
  type LoadState,
} from '../api/fraudConfigurationApi';
import { getAccessToken, login, logout, SessionExpiredError, type AuthenticatedUser } from '../auth/keycloak';
import { RULE_ADMIN_ROLE, RULE_VIEWER_ROLE } from '../config';
import {
  fraudConfigurationPermissions,
  type FraudConfiguration,
  type FraudConfigurationUpdate,
  type FraudConfigurationVersion,
  type ThresholdState,
} from '../fraudConfig/fraudConfiguration';
import { CreateRulePage } from './CreateRulePage';
import { FraudConfigurationPage } from './FraudConfigurationPage';

interface AppProps {
  readonly user: AuthenticatedUser;
}

type Tab = 'create-rule' | 'fraud-configuration';

const TABS: readonly { id: Tab; label: string }[] = [
  { id: 'create-rule', label: 'Create Rule' },
  { id: 'fraud-configuration', label: 'Fraud Configuration' },
];

const NOT_PERMITTED: LoadState<never> = {
  status: 'error',
  error: {
    ok: false,
    kind: 'forbidden',
    message: `Your account cannot view the fraud configuration. The ${RULE_ADMIN_ROLE} or ${RULE_VIEWER_ROLE} role is required.`,
    fieldErrors: {},
  },
};

/** Obtains a fresh access token and runs the request, mapping an expired session to an "unauthenticated" result. */
async function withToken<T>(request: (token: string) => Promise<ApiResult<T>>): Promise<ApiResult<T>> {
  try {
    return await request(await getAccessToken());
  } catch (error) {
    return error instanceof SessionExpiredError
      ? { ok: false, kind: 'unauthenticated', message: error.message, fieldErrors: {} }
      : { ok: false, kind: 'server', message: 'An unexpected error occurred. Please try again.', fieldErrors: {} };
  }
}

function toLoadState<T>(result: ApiResult<T>): LoadState<T> {
  return result.ok ? { status: 'loaded', value: result.value } : { status: 'error', error: result };
}

export function App({ user }: AppProps) {
  const permissions = useMemo(() => fraudConfigurationPermissions(user), [user]);
  const visibleTabs = permissions.canView ? TABS : TABS.filter((tab) => tab.id === 'create-rule');
  const [activeTab, setActiveTab] = useState<Tab>('create-rule');

  const [configuration, setConfiguration] = useState<LoadState<FraudConfiguration>>(
    permissions.canView ? { status: 'loading' } : NOT_PERMITTED,
  );
  const [history, setHistory] = useState<LoadState<FraudConfigurationVersion[]>>(
    permissions.canView ? { status: 'loading' } : NOT_PERMITTED,
  );
  // Ignores responses from superseded loads so an older response can never overwrite a newer one
  const loadGeneration = useRef(0);

  const reload = useCallback(() => {
    if (!permissions.canView) {
      return;
    }
    const generation = ++loadGeneration.current;
    setConfiguration({ status: 'loading' });
    setHistory({ status: 'loading' });
    void withToken((token) => getFraudConfiguration(token)).then((result) => {
      if (generation === loadGeneration.current) setConfiguration(toLoadState(result));
    });
    void withToken((token) => getFraudConfigurationHistory(token)).then((result) => {
      if (generation === loadGeneration.current) setHistory(toLoadState(result));
    });
  }, [permissions.canView]);

  useEffect(() => {
    reload();
  }, [reload]);

  const handleUpdate = useCallback(
    async (update: FraudConfigurationUpdate) => {
      const result = await withToken((token) => updateFraudConfiguration(update, token));
      if (result.ok) {
        // Show the saved version from the PUT response immediately, then refresh the history from the backend
        const generation = ++loadGeneration.current;
        setConfiguration({ status: 'loaded', value: result.value });
        void withToken((token) => getFraudConfigurationHistory(token)).then((historyResult) => {
          if (generation === loadGeneration.current) setHistory(toLoadState(historyResult));
        });
      }
      return result;
    },
    [],
  );

  // The threshold explained on the Create Rule tab; an unavailable configuration is never replaced by a default
  const threshold: ThresholdState =
    configuration.status === 'loaded'
      ? { status: 'loaded', value: configuration.value.fraudThreshold }
      : configuration.status === 'loading'
        ? { status: 'loading' }
        : { status: 'unavailable' };

  return (
    <div className="app">
      <header className="app-header">
        <div className="app-header__inner">
          <div className="brand">
            <img className="brand__mark" src="/favicon.svg" alt="" width="32" height="32" />
            <div>
              <p className="brand__product">Fraud Rule Engine</p>
              <h1 className="brand__title">Rule administration</h1>
            </div>
          </div>
          <div className="user">
            <div className="user__details">
              <span className="user__name">{user.displayName}</span>
              <span className={`role-badge ${user.isRuleAdmin ? 'role-badge--admin' : 'role-badge--limited'}`}>
                {user.isRuleAdmin ? RULE_ADMIN_ROLE : 'View only'}
              </span>
            </div>
            <button type="button" className="button button--ghost-light" onClick={() => void logout()}>
              Sign out
            </button>
          </div>
        </div>
        <nav className="tabs" aria-label="Sections">
          <div className="tabs__inner" role="tablist">
            {visibleTabs.map((tab) => (
              <button
                key={tab.id}
                id={`tab-${tab.id}`}
                type="button"
                role="tab"
                className={`tabs__tab ${activeTab === tab.id ? 'tabs__tab--active' : ''}`}
                aria-selected={activeTab === tab.id}
                aria-controls={`panel-${tab.id}`}
                onClick={() => setActiveTab(tab.id)}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </nav>
      </header>

      <main className="page">
        {/* Both panels stay mounted so a rule draft survives switching tabs */}
        <div id="panel-create-rule" role="tabpanel" aria-labelledby="tab-create-rule" hidden={activeTab !== 'create-rule'}>
          <CreateRulePage user={user} threshold={threshold} />
        </div>
        {permissions.canView && (
          <div
            id="panel-fraud-configuration"
            role="tabpanel"
            aria-labelledby="tab-fraud-configuration"
            hidden={activeTab !== 'fraud-configuration'}
          >
            <FraudConfigurationPage
              permissions={permissions}
              configuration={configuration}
              history={history}
              onReload={reload}
              onUpdate={handleUpdate}
              onSignIn={() => void login()}
            />
          </div>
        )}
      </main>
    </div>
  );
}
