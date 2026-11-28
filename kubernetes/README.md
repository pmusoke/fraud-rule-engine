# Kubernetes Development Environment

## 1. Overview

The Fraud Rule Engine supports separate environment configurations:

- `local`: Local development and demonstration using Docker Compose.
- `dev`: Kubernetes-based development environment with externally managed credentials.
- `prod`: Production configuration profile requiring externally supplied connection settings and credentials.

This guide describes the Kubernetes development environment implemented and tested using Docker Desktop Kubernetes.

The purpose of this environment is to demonstrate:

- Container orchestration using Kubernetes.
- Environment-specific Spring Boot configuration.
- External secrets management using HashiCorp Vault.
- Automated secret synchronization using External Secrets Operator (ESO).
- Persistent storage for PostgreSQL and Kafka.
- Automated Kafka topic initialization.
- Kubernetes startup, liveness and readiness probes.
- Integration between the Fraud Rule Engine, PostgreSQL, Kafka and Keycloak.

This is an isolated demonstration of a deployed development environment, not a production-ready Kubernetes platform.

## 2. Architecture

```mermaid
flowchart TD
    Vault[HashiCorp Vault] --> ESO[External Secrets Operator]
    ESO --> DBSecret[Database Kubernetes Secret]
    ESO --> KCSecret[Keycloak Kubernetes Secret]

    DBSecret --> PostgreSQL
    DBSecret --> Engine[Fraud Rule Engine]
    KCSecret --> Keycloak

    Producer[External Transaction Producer] --> Kafka
    Kafka --> Engine
    Engine --> PostgreSQL
    Engine --> Keycloak

    Client[Authenticated API Client] --> Engine
    Client --> Keycloak
```

### Kubernetes resources

| Component | Kubernetes resource |
|---|---|
| Fraud Rule Engine | Deployment and Service |
| PostgreSQL | StatefulSet, Service and PersistentVolumeClaim |
| Kafka | StatefulSet, Service and PersistentVolumeClaim |
| Kafka topic initialization | ConfigMap and Job |
| Keycloak | Deployment, Service and ConfigMap |
| Vault | Helm-managed installation |
| External Secrets Operator | Helm-managed installation |
| Secret authentication identity | ServiceAccount |
| Vault connection configuration | SecretStore |
| Secret synchronization | ExternalSecret |

### Directory structure

```text
kubernetes/
├── application/
│   ├── fraud-engine-deployment.yaml
│   └── fraud-engine-service.yaml
├── database/
│   ├── postgres-service.yaml
│   └── postgres-statefulset.yaml
├── kafka/
│   ├── kafka-service.yaml
│   ├── kafka-statefulset.yaml
│   ├── kafka-init-configmap.yaml
│   └── kafka-init-job.yaml
├── keycloak/
│   ├── keycloak-service.yaml
│   ├── keycloak-deployment.yaml
│   └── keycloak-realm-configmap.yaml
├── secrets/
│   ├── service-account.yaml
│   ├── secret-store.yaml
│   ├── external-secret.yaml
│   └── keycloak-external-secret.yaml
├── health-probes.yaml
└── README.md
```

## 3. Prerequisites

The following software is required:

- Docker with Kubernetes enabled.
- kubectl.
- Helm 3.
- OpenSSL.
- Git.

The following versions were used during development and testing:

| Component | Tested version |
|---|---|
| Docker Engine | 27.4.0 |
| Kubernetes | 1.30.5 |
| Helm | 3.18.6 |
| Java | 21 |
| PostgreSQL | 17 |
| Apache Kafka | 4.0.0 |
| Keycloak | 26.4.7 |
| Vault Helm chart | 0.30.1 |
| HashiCorp Vault | 1.20.1 |
| External Secrets Operator Helm chart | 0.14.4 |

The Helm chart versions are pinned to reproduce the tested
environment. They should not be interpreted as recommendations
for a new production deployment.

Ensure sufficient CPU, memory and disk space are allocated
to Docker Desktop.

All commands in this guide should be executed from the root
of the project repository unless otherwise stated.

The commands use `helm`. If Helm 3 is installed under a
different executable name, such as `helm3`, substitute that
executable accordingly.

## 4. Prepare the Kubernetes cluster

Enable Kubernetes in Docker Desktop.

Verify the active Kubernetes context:

```bash
kubectl config current-context
```

For Docker Desktop, the expected context is:

```text
docker-desktop
```

Verify cluster connectivity:

```bash
kubectl get nodes
kubectl get pods -n kube-system
```

Verify that a default storage class is available:

```bash
kubectl get storageclass
```

Create the development namespace:

```bash
kubectl create namespace fraud-engine-dev
```

If the Docker Compose environment is already running,
stop it to avoid unnecessary resource consumption and
local port conflicts:

```bash
docker compose stop
```

Do not remove Docker Compose volumes.

## 5. Install and configure HashiCorp Vault

### 5.1 Install Vault

Add the HashiCorp Helm repository:

```bash
helm repo add hashicorp https://helm.releases.hashicorp.com
helm repo update
```

Create the Vault namespace:

```bash
kubectl create namespace vault
```

Install Vault in development mode with a randomly generated
root token:

```bash
helm install vault hashicorp/vault \
  --namespace vault \
  --version 0.30.1 \
  --set server.dev.enabled=true \
  --set injector.enabled=false \
  --set server.dev.devRootToken="$(openssl rand -hex 32)"
```

Wait for Vault to become ready:

```bash
kubectl wait --for=condition=Ready pod/vault-0 \
  -n vault --timeout=180s
```

Verify Vault status:

```bash
kubectl exec -n vault vault-0 -- vault status
```

Vault should be initialized and unsealed.

> WARNING: Vault development mode uses in-memory storage,
> automatic initialization and unsealing, and HTTP communication.
> It is used exclusively for this demonstration.
> Restarting or recreating Vault may result in the loss of
> stored secrets and authentication configuration.

### 5.2 Create development secrets

The Vault development server provides a KV version 2
secrets engine mounted at `secret/`.

Create the database credentials:

```bash
openssl rand -hex 24 | tr -d '\n' | \
  kubectl exec -i -n vault vault-0 -- \
  vault kv put secret/fraud-engine/dev/database \
  username=frauduser password=-
```

Create the Keycloak bootstrap administrator credentials:

```bash
openssl rand -hex 24 | tr -d '\n' | \
  kubectl exec -i -n vault vault-0 -- \
  vault kv put secret/fraud-engine/dev/keycloak \
  username=admin password=-
```

Passwords are generated at runtime and passed to Vault
through standard input rather than being committed to
the repository.

The development secrets are stored at:

| Secret | Vault path |
|---|---|
| Database credentials | `secret/fraud-engine/dev/database` |
| Keycloak bootstrap credentials | `secret/fraud-engine/dev/keycloak` |

These commands are intended for initial provisioning.

Do not regenerate database credentials against an existing
PostgreSQL persistent volume without coordinating the
database password change.

### 5.3 Enable Kubernetes authentication

Enable the Kubernetes authentication method:

```bash
kubectl exec -n vault vault-0 -- \
  vault auth enable kubernetes
```

Configure Vault to communicate with the Kubernetes API:

```bash
kubectl exec -n vault vault-0 -- \
  vault write auth/kubernetes/config \
  kubernetes_host="https://kubernetes.default.svc:443"
```

Verify that Vault's service account can perform
Kubernetes token reviews:

```bash
kubectl auth can-i create tokenreviews.authentication.k8s.io \
  --as=system:serviceaccount:vault:vault
```

Expected result:

```text
yes
```

### 5.4 Create the development service account

```bash
kubectl apply -f kubernetes/secrets/service-account.yaml
```

The service account provides the Kubernetes identity
used by External Secrets Operator to authenticate with Vault.

### 5.5 Create the Vault access policy

Create a read-only policy restricted to the development
database and Keycloak secret paths:

```bash
kubectl exec -i -n vault vault-0 -- \
  vault policy write fraud-engine-dev-read - <<'EOF'
path "secret/data/fraud-engine/dev/database" {
    capabilities = ["read"]
}

path "secret/data/fraud-engine/dev/keycloak" {
    capabilities = ["read"]
}
EOF
```

The `/data/` segment is required when defining policies
for the KV version 2 secrets engine.

Verify the policy:

```bash
kubectl exec -n vault vault-0 -- \
  vault policy read fraud-engine-dev-read
```

The policy does not grant write or delete access to these
secrets and does not grant access to production secret paths.

### 5.6 Create the Vault authentication role

Bind the Vault policy to the development service account:

```bash
kubectl exec -n vault vault-0 -- \
  vault write auth/kubernetes/role/fraud-engine-dev \
  bound_service_account_names=fraud-engine-secrets \
  bound_service_account_namespaces=fraud-engine-dev \
  audience=vault \
  token_policies=fraud-engine-dev-read \
  token_ttl=1h
```

Verify the role configuration:

```bash
kubectl exec -n vault vault-0 -- \
  vault read auth/kubernetes/role/fraud-engine-dev
```

The role restricts authentication to the specified service
account, namespace and token audience.

The application itself does not require a Vault token,
Vault SDK or direct connection to Vault.


## 6. Install and configure External Secrets Operator

### 6.1 Install External Secrets Operator

Add the External Secrets Helm repository:

```bash
helm repo add external-secrets https://charts.external-secrets.io
helm repo update
```

Install External Secrets Operator and its Custom Resource
Definitions (CRDs):

```bash
helm install external-secrets external-secrets/external-secrets \
  --namespace external-secrets \
  --create-namespace \
  --version 0.14.4 \
  --set installCRDs=true
```

Wait for the operator components to be ready:

```bash
kubectl wait --for=condition=Ready pod --all \
  -n external-secrets --timeout=120s
```

Confirm the installation:

```bash
kubectl get pods -n external-secrets
```

The operator, webhook and certificate controller should
all be running and ready.

### 6.2 Configure the Vault SecretStore

Apply the SecretStore manifest:

```bash
kubectl apply -f kubernetes/secrets/secret-store.yaml
```

Confirm the SecretStore:

```bash
kubectl get secretstore -n fraud-engine-dev
```

The SecretStore should report a valid configuration
and a Ready status of True.

The SecretStore defines:

- The internal Vault server address.
- The KV version 2 secrets engine.
- The Kubernetes authentication method.
- The Vault authentication role.
- The Kubernetes service account.
- The authentication token audience.

External Secrets Operator uses this configuration to
authenticate with Vault and retrieve authorized secrets.

### 6.3 Synchronize external secrets

Apply the database and Keycloak ExternalSecret manifests:

```bash
kubectl apply -f kubernetes/secrets/external-secret.yaml
kubectl apply -f kubernetes/secrets/keycloak-external-secret.yaml
```

Wait for synchronization:

```bash
kubectl wait --for=condition=Ready externalsecret \
  --all -n fraud-engine-dev --timeout=120s
```

Verify the synchronization status:

```bash
kubectl get externalsecret -n fraud-engine-dev
```

Both ExternalSecret resources should report
SecretSynced and a Ready status of True.

The following Kubernetes Secrets should now exist:

| Kubernetes Secret | Keys |
|---|---|
| fraud-engine-database-credentials | DB_USERNAME, DB_PASSWORD |
| fraud-engine-keycloak-credentials | KC_BOOTSTRAP_ADMIN_USERNAME, KC_BOOTSTRAP_ADMIN_PASSWORD |

Verify the generated Secrets without displaying their values:

```bash
kubectl describe secret fraud-engine-database-credentials \
  -n fraud-engine-dev

kubectl describe secret fraud-engine-keycloak-credentials \
  -n fraud-engine-dev
```

These commands display secret metadata, key names and
value sizes without displaying the credential values.

Do not print decoded credentials or commit generated
Kubernetes Secret resources to the repository.

### 6.4 Secret retrieval flow

The credential retrieval process is:

1. External Secrets Operator requests a Kubernetes service
   account token.
2. The operator authenticates with Vault using that token.
3. Vault validates the Kubernetes identity.
4. Vault grants access according to the associated policy.
5. The operator retrieves the authorized secret values.
6. The operator creates or updates the Kubernetes Secrets.
7. Kubernetes injects the secret values into container
   environment variables when containers start.
8. Spring Boot resolves the environment variables through
   its application configuration.

The application does not directly communicate with Vault.

This separates application business logic from
infrastructure-specific secrets management.

## 7. Deploy infrastructure

### 7.1 PostgreSQL

Apply the PostgreSQL Service and StatefulSet:

```bash
kubectl apply -f kubernetes/database/
```

Wait for PostgreSQL to become ready:

```bash
kubectl wait --for=condition=Ready pod/postgres-0 \
  -n fraud-engine-dev --timeout=180s
```

Confirm the resources:

```bash
kubectl get pods,svc,pvc -n fraud-engine-dev
```

PostgreSQL uses:

- PostgreSQL 17.
- A single StatefulSet replica.
- A headless Service.
- A 2Gi persistent volume.
- Database credentials synchronized from Vault.
- A readiness probe using pg_isready.

The database is accessible within the namespace at:

```text
postgres:5432
```

Verify database authentication without displaying
the password:

```bash
kubectl exec -n fraud-engine-dev postgres-0 -- \
  sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql \
  -h postgres \
  -U "$POSTGRES_USER" \
  -d "$POSTGRES_DB" \
  -c "SELECT current_user, current_database();"'
```

Expected database and user:

```text
current_user: frauduser
current_database: frauddb
```

### 7.2 Kafka

Apply the Kafka manifests:

```bash
kubectl apply -f kubernetes/kafka/
```

Wait for the Kafka broker to become ready:

```bash
kubectl wait --for=condition=Ready pod/kafka-0 \
  -n fraud-engine-dev --timeout=120s
```

Wait for the topic initialization Job to complete:

```bash
kubectl wait --for=condition=complete job/kafka-init \
  -n fraud-engine-dev --timeout=300s
```

Confirm the initialization logs:

```bash
kubectl logs job/kafka-init -n fraud-engine-dev
```

Verify the Kafka topics:

```bash
kubectl exec -n fraud-engine-dev kafka-0 -- \
  /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server kafka:9092 \
  --describe
```

The following topics should exist:

| Topic | Partitions | Replication factor |
|---|---:|---:|
| fraud-transactions | 3 | 1 |
| fraud-transactions.DLT | 3 | 1 |
| fraud-transactions.DLT.INVALID | 3 | 1 |

Kafka uses:

- Apache Kafka 4.0.0.
- KRaft mode.
- A single broker and controller.
- A headless Service.
- A 2Gi persistent volume.
- Explicit topic initialization.
- Disabled automatic topic creation.

The broker is accessible within the namespace at:

```text
kafka:9092
```

### 7.3 Keycloak

Apply the Keycloak manifests:

```bash
kubectl apply -f kubernetes/keycloak/
```

Wait for the deployment to become ready:

```bash
kubectl rollout status deployment/keycloak \
  -n fraud-engine-dev --timeout=300s
```

Inspect the startup logs:

```bash
kubectl logs deployment/keycloak \
  -n fraud-engine-dev --tail=100
```

Verify that:

- Keycloak started successfully.
- The fraud-engine realm was imported.
- The bootstrap administrator was created.
- No fatal startup errors occurred.

Keycloak obtains its bootstrap administrator credentials
from the Kubernetes Secret synchronized from Vault.

The realm configuration is mounted through a read-only
ConfigMap generated from the local demonstration realm.

Keycloak is accessible within the namespace at:

```text
http://keycloak:8080
```

The configured JWT issuer is:

```text
http://keycloak:8080/realms/fraud-engine
```

Keycloak runs in development mode using its embedded
development database.

The imported realm contains intentionally public
demonstration user credentials. These accounts must
not be used in a real deployed environment.

## 8. Deploy the Fraud Rule Engine

### 8.1 Build the application image

Build the Docker image from the project root:

```bash
docker build -t fraud-rule-engine:k8s-dev .
```

Verify that the image exists:

```bash
docker image ls fraud-rule-engine
```

The Kubernetes Deployment uses the locally built image
with imagePullPolicy set to Never.

This configuration is intended for the tested local
Docker Desktop Kubernetes environment, where the image
is available to the Kubernetes node.

A remote Kubernetes cluster would require an accessible
container registry or another image distribution mechanism.

### 8.2 Apply the application manifests

```bash
kubectl apply -f kubernetes/application/
```

Wait for the application deployment:

```bash
kubectl rollout status deployment/fraud-engine \
  -n fraud-engine-dev --timeout=300s
```

Verify all application namespace resources:

```bash
kubectl get pods,svc,pvc,jobs -n fraud-engine-dev
```

Expected workload status:

| Workload | Expected status |
|---|---|
| Fraud Rule Engine | Running and Ready |
| PostgreSQL | Running and Ready |
| Kafka | Running and Ready |
| Kafka initialization Job | Completed |
| Keycloak | Running and Ready |

### 8.3 Environment configuration

The Kubernetes Deployment explicitly activates the
Spring Boot dev profile.

The application receives the following environment variables:

| Environment variable | Source |
|---|---|
| SPRING_PROFILES_ACTIVE | Deployment manifest |
| DB_URL | Deployment manifest |
| DB_USERNAME | Kubernetes Secret |
| DB_PASSWORD | Kubernetes Secret |
| KAFKA_BOOTSTRAP_SERVERS | Deployment manifest |
| JWT_ISSUER_URI | Deployment manifest |

The dev profile requires externally supplied database,
Kafka and JWT issuer configuration.

The database password is resolved through the shared
application.properties configuration.

No changes to Java business logic are required to switch
between the local and deployed development environments.

### 8.4 Verify application startup

Inspect the application logs:

```bash
kubectl logs deployment/fraud-engine \
  -n fraud-engine-dev --tail=150
```

Verify that:

- The dev Spring Boot profile is active.
- The database connection pool initializes successfully.
- Hibernate initializes successfully.
- The application starts on port 8080.
- The management server starts on port 8082.
- The Kafka consumers join their consumer group.
- The Kafka consumers receive partition assignments.

Transient Kafka coordinator warnings may occur during
initial startup. Verify that the consumers subsequently
join their group and receive partition assignments.

### 8.5 Health probes

The application Deployment defines three Kubernetes
health probes:

| Probe | Endpoint | Purpose |
|---|---|---|
| Startup | /readyz | Allows application initialization |
| Liveness | /livez | Detects an unhealthy application |
| Readiness | /readyz | Determines readiness to receive traffic |

All three probes use application port 8080.

The management server uses port 8082, which is not
exposed through the application Service.

This does not constitute network isolation of the
management port from other Kubernetes workloads.

## 9. Access the development environment

The application and Keycloak use internal ClusterIP Services.

For local testing, use Kubernetes port forwarding.

In a separate terminal, expose the Fraud Rule Engine:

```bash
kubectl port-forward -n fraud-engine-dev \
  service/fraud-engine 8080:8080
```

In another terminal, expose Keycloak:

```bash
kubectl port-forward -n fraud-engine-dev \
  service/keycloak 8081:8080
```

The following endpoints are then accessible locally:

| Component | Local address |
|---|---|
| Fraud Rule Engine | http://localhost:8080 |
| Keycloak | http://localhost:8081 |
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| Application liveness | http://localhost:8080/livez |
| Application readiness | http://localhost:8080/readyz |

Verify the application health endpoints:

```bash
curl -fsS http://localhost:8080/livez
curl -fsS http://localhost:8080/readyz
```

Verify the Keycloak OpenID Connect discovery endpoint:

```bash
curl -fsS \
  http://localhost:8081/realms/fraud-engine/.well-known/openid-configuration
```

The advertised JWT issuer should remain:

```text
http://keycloak:8080/realms/fraud-engine
```

The internal issuer must match the issuer configured
in the Fraud Rule Engine.

Because Keycloak advertises its internal Kubernetes
hostname, browser-based OAuth redirects may not work
directly through localhost port forwarding.

The integration testing procedure described in the next
section accounts for this limitation.

The frontend, Prometheus and Grafana are not deployed
as part of this Kubernetes demonstration. They remain
available through the Docker Compose environment.

## 10. End-to-end integration testing

The Kubernetes development environment was tested
end-to-end to verify that the application could:

- Retrieve externally managed database credentials.
- Establish a PostgreSQL connection.
- Authenticate and authorize API requests using Keycloak.
- Create and persist fraud detection rules.
- Maintain rule version history.
- Consume transactions from Kafka.
- Evaluate transactions against active rules.
- Persist transaction evaluation results.
- Persist historical rule evaluation snapshots.

### 10.1 Verify the database schema

Inspect the database tables:

```bash
kubectl exec -n fraud-engine-dev postgres-0 -- \
  sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql \
  -h postgres \
  -U "$POSTGRES_USER" \
  -d "$POSTGRES_DB" \
  -c "\dt"'
```

The following tables should exist:

- rules
- rule_versions
- transactions
- transaction_evaluations
- evaluation_rule_results
- dlt_replay_requests

The current application configuration uses Hibernate
schema management with ddl-auto=update.

Historical Flyway migrations are retained in the repository,
but Flyway is disabled during normal application startup.

Controlled, versioned database migrations would be required
for a production deployment.

### 10.2 Obtain an access token

The demonstration realm includes the following public
test accounts:

| Username | Password | Application role |
|---|---|---|
| fraud-admin | admin | RULE_ADMIN |
| fraud-analyst | analyst | FRAUD_ANALYST |
| fraud-viewer | viewer | RULE_VIEWER |

These credentials are intentionally public and must never
be used outside isolated demonstration environments.

The fraud-engine-client normally uses Authorization Code
Flow with PKCE S256.

Because the Kubernetes demonstration advertises an
internal Keycloak hostname, Direct Access Grants were
temporarily enabled during integration testing.

This is a demonstration-only testing workaround and is
not a recommended production authentication flow.

Authenticate the Keycloak administration CLI using the
externally managed bootstrap administrator credentials:

```bash
kubectl exec -n fraud-engine-dev deployment/keycloak -- \
  sh -c '/opt/keycloak/bin/kcadm.sh config credentials \
  --server http://localhost:8080 \
  --realm master \
  --user "$KC_BOOTSTRAP_ADMIN_USERNAME" \
  --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" \
  --config /tmp/kcadm-integration-test.config'
```

Retrieve the client identifier:

```bash
kubectl exec -n fraud-engine-dev deployment/keycloak -- \
  /opt/keycloak/bin/kcadm.sh get clients \
  -r fraud-engine \
  -q clientId=fraud-engine-client \
  --fields id,clientId,directAccessGrantsEnabled \
  --config /tmp/kcadm-integration-test.config
```

Record the returned internal client ID.

Verify that directAccessGrantsEnabled is initially false.

Temporarily enable Direct Access Grants:

```bash
kubectl exec -n fraud-engine-dev deployment/keycloak -- \
  /opt/keycloak/bin/kcadm.sh update clients/<CLIENT_ID> \
  -r fraud-engine \
  -s directAccessGrantsEnabled=true \
  --config /tmp/kcadm-integration-test.config
```

Replace <CLIENT_ID> with the internal client ID returned
by the previous command.

Using Postman, submit the following request:

```text
POST http://localhost:8081/realms/fraud-engine/protocol/openid-connect/token
```

Content-Type:

```text
application/x-www-form-urlencoded
```

Request body:

| Key | Value |
|---|---|
| grant_type | password |
| client_id | fraud-engine-client |
| username | fraud-admin |
| password | admin |

Expected response: HTTP 200 OK.

Use the returned access token as a Bearer token when
submitting authenticated API requests.

Do not commit access tokens or include them in screenshots,
logs or documentation.

### 10.3 Create a fraud detection rule

Submit an authenticated request using Postman:

```text
POST http://localhost:8080/api/v1/rules
```

Authorization:

```text
Bearer <ACCESS_TOKEN>
```

Content-Type:

```text
application/json
```

Request body:

```json
{
  "name": "Kubernetes Integration Test - High Value Transaction",
  "active": true,
  "ruleType": "HARD",
  "conditions": {
    "type": "CONDITION",
    "field": "amount",
    "operator": "GT",
    "value": 25000
  }
}
```

Expected response: HTTP 201 Created.

The rule flags transactions with an amount greater
than 25000.

Connect to PostgreSQL:

```bash
kubectl exec -it -n fraud-engine-dev postgres-0 -- \
  sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql \
  -h postgres \
  -U "$POSTGRES_USER" \
  -d "$POSTGRES_DB"'
```

Verify that the rule was persisted:

```sql
SELECT id, name, rule_type, weight, active
FROM rules;
```

Verify the associated rule version:

```sql
SELECT
    rule_id,
    version_number,
    change_type,
    change_reason,
    changed_by_username
FROM rule_versions;
```

The integration test confirmed that:

- The HARD rule was persisted successfully.
- The rule weight was NULL.
- The rule was active.
- An initial rule version was created.
- The authenticated user was recorded as fraud-admin.

Exit the PostgreSQL session using:

```text
\q
```

### 10.4 Publish a transaction to Kafka

Publish a sample transaction using the Kafka console
producer:

```bash
kubectl exec -i -n fraud-engine-dev kafka-0 -- \
  /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:9092 \
  --topic fraud-transactions \
  --property parse.key=true \
  --property key.separator='|' <<'EOF'
TXN-K8S-001|{"transactionId":"TXN-K8S-001","customerId":"CUST-K8S-001","amount":30000,"currency":"ZAR","transactionType":"TRANSFER","timestamp":"2026-11-28T12:30:00Z"}
EOF
```

The Kafka console producer represents an external
transaction-producing system.

Transaction publishing is not a responsibility of
the Fraud Rule Engine.

Use a new transaction ID when repeating this test
against an existing database, because the application
implements duplicate transaction detection.

Verify that the transaction was consumed:

```bash
kubectl logs deployment/fraud-engine \
  -n fraud-engine-dev --since=10m | \
  grep -F 'TXN-K8S-001'
```

The application should log that transaction processing
returned successfully from the transaction service.

### 10.5 Verify transaction evaluation

Reconnect to PostgreSQL using the command in
Section 10.3.

Execute:

```sql
SELECT
    t.transaction_id,
    t.amount,
    te.fraud_score,
    te.flagged,
    te.decision_reason
FROM transaction_evaluations te
JOIN transactions t
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-K8S-001';
```

The following result was observed during integration
testing:

| Field | Result |
|---|---|
| transaction_id | TXN-K8S-001 |
| amount | 30000.0000 |
| fraud_score | 0 |
| flagged | true |
| decision_reason | HARD_RULE_MATCH |

The transaction was flagged because it matched the
active HARD rule.

A HARD rule does not require a weighted fraud score
to exceed the configured score threshold.

### 10.6 Verify historical rule evaluation results

Execute:

```sql
SELECT err.*
FROM evaluation_rule_results err
JOIN transaction_evaluations te
    ON err.transaction_evaluation_id = te.id
JOIN transactions t
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-K8S-001';
```

The integration test confirmed that:

- The rule evaluation result was persisted.
- The rule was recorded as matched.
- The evaluated rule version was recorded.
- The rule configuration snapshot was persisted.
- The applied weight was NULL for the HARD rule.

The snapshot preserves the rule configuration used
during the original transaction evaluation, even if
the rule is subsequently modified.

### 10.7 Restore the authentication configuration

After completing the integration test, disable Direct
Access Grants again:

```bash
kubectl exec -n fraud-engine-dev deployment/keycloak -- \
  /opt/keycloak/bin/kcadm.sh update clients/<CLIENT_ID> \
  -r fraud-engine \
  -s directAccessGrantsEnabled=false \
  --config /tmp/kcadm-integration-test.config
```

Verify that Direct Access Grants are disabled:

```bash
kubectl exec -n fraud-engine-dev deployment/keycloak -- \
  /opt/keycloak/bin/kcadm.sh get clients \
  -r fraud-engine \
  -q clientId=fraud-engine-client \
  --fields id,clientId,directAccessGrantsEnabled \
  --config /tmp/kcadm-integration-test.config
```

Expected result:

```text
directAccessGrantsEnabled: false
```

Remove the temporary Keycloak authentication file:

```bash
kubectl exec -n fraud-engine-dev deployment/keycloak -- \
  rm -f /tmp/kcadm-integration-test.config
```

Remove temporary access and refresh tokens from Postman.

Disabling Direct Access Grants prevents further token
requests using that grant type. It does not necessarily
invalidate previously issued access tokens immediately.

The committed realm configuration remains unchanged.

### 10.8 Integration test summary

| Verification | Result |
|---|---|
| Vault Kubernetes authentication | Passed |
| External secret synchronization | Passed |
| PostgreSQL authentication | Passed |
| Keycloak bootstrap authentication | Passed |
| Spring Boot dev profile activation | Passed |
| Application startup and readiness | Passed |
| Authenticated rule creation | Passed |
| Rule persistence | Passed |
| Rule version and audit persistence | Passed |
| Kafka transaction consumption | Passed |
| HARD rule evaluation | Passed |
| Transaction evaluation persistence | Passed |
| Historical rule snapshot persistence | Passed |

This integration test verifies the primary application
flow within Kubernetes.

It does not replace the application regression test suite,
Kafka resilience tests, security testing or performance
testing.

## 11. Secret synchronization and credential rotation

ExternalSecret resources are configured with a refresh
interval of one minute.

External Secrets Operator periodically retrieves the
authorized values from Vault and synchronizes them into
the corresponding Kubernetes Secrets.

Automatic synchronization was verified by updating a
database secret in Vault before PostgreSQL was deployed.

The resulting Kubernetes Secret was subsequently updated
without manually recreating it.

However, secret synchronization is not equivalent to
complete credential rotation.

### 11.1 Environment variable limitations

Kubernetes injects Secret-backed environment variables
when a container starts.

Updating a Kubernetes Secret does not automatically
update the environment variables of an existing
running container.

A controlled workload restart or another supported
credential reload mechanism is required.

### 11.2 PostgreSQL credential rotation

The PostgreSQL container uses POSTGRES_USER and
POSTGRES_PASSWORD during initial database provisioning.

Changing these environment variables does not
automatically change the password of an existing
PostgreSQL database user.

A coordinated rotation process must account for:

1. Changing the actual database user password.
2. Updating the corresponding secret in Vault.
3. Waiting for External Secrets Operator synchronization.
4. Restarting or reconfiguring dependent application
   workloads.
5. Verifying successful database authentication.

This process must be coordinated to minimize service
disruption and authentication failures.

### 11.3 Keycloak credential rotation

Keycloak bootstrap administrator credentials are used
during initial administrator provisioning.

Updating the corresponding Vault secret does not
automatically change the password of an already
initialized Keycloak administrator.

Administrator credential rotation requires a separate
Keycloak administration operation.

### 11.4 Security boundaries

The development Vault policy grants read access only
to the designated development secret paths.

Access to a production database secret path was
verified as denied using Vault token capabilities.

No actual production secrets were provisioned.

Kubernetes Secrets are not inherently encrypted simply
because their values are base64 encoded.

Production deployments require appropriate Kubernetes
RBAC, encryption at rest, audit controls and restricted
access to workloads and Secrets.

## 12. Maintenance and cleanup

### 12.1 Deploy an updated application image

After modifying the application, rebuild the Docker image:

```bash
docker build -t fraud-rule-engine:k8s-dev .
```

Restart the application deployment:

```bash
kubectl rollout restart deployment/fraud-engine \
  -n fraud-engine-dev
```

Wait for the updated deployment:

```bash
kubectl rollout status deployment/fraud-engine \
  -n fraud-engine-dev --timeout=300s
```

Rebuilding an image with the same tag does not
automatically restart existing Kubernetes pods.

For production deployments, immutable image tags or
image digests should be used.

### 12.2 Update the Kafka initialization ConfigMap

The source Kafka initialization script is located at:

```text
docker/kafka/init-topics.sh
```

If this script changes, regenerate the Kubernetes ConfigMap:

```bash
kubectl create configmap kafka-init-script \
  --from-file=init-topics.sh=docker/kafka/init-topics.sh \
  --namespace=fraud-engine-dev \
  --dry-run=client -o yaml \
  > kubernetes/kafka/kafka-init-configmap.yaml
```

Apply the updated ConfigMap:

```bash
kubectl apply -f kubernetes/kafka/kafka-init-configmap.yaml
```

If topic initialization needs to run again, recreate
the completed Job:

```bash
kubectl delete job kafka-init -n fraud-engine-dev

kubectl apply -f kubernetes/kafka/kafka-init-job.yaml
```

Wait for completion:

```bash
kubectl wait --for=condition=complete job/kafka-init \
  -n fraud-engine-dev --timeout=300s
```

The initialization script creates missing topics.
It does not reconcile the configuration of existing
Kafka topics.

### 12.3 Update the Keycloak realm ConfigMap

The source demonstration realm is located at:

```text
docker/keycloak/fraud-engine-local-realm.json
```

If the source realm changes, regenerate the ConfigMap:

```bash
kubectl create configmap keycloak-realm \
  --from-file=fraud-engine-realm.json=docker/keycloak/fraud-engine-local-realm.json \
  --namespace=fraud-engine-dev \
  --dry-run=client -o yaml \
  > kubernetes/keycloak/keycloak-realm-configmap.yaml
```

Apply the updated ConfigMap:

```bash
kubectl apply -f kubernetes/keycloak/keycloak-realm-configmap.yaml
```

Keycloak startup realm import does not automatically
overwrite an existing realm.

The current demonstration uses an embedded development
database without persistent storage. Recreating the
Keycloak pod can therefore result in the loss of runtime
configuration changes, sessions and generated credentials.

A persistent Keycloak deployment requires a controlled
realm configuration update process.

### 12.4 Inspect Kubernetes resources

Useful troubleshooting commands:

```bash
kubectl get pods,svc,pvc,jobs -n fraud-engine-dev

kubectl get secretstore,externalsecret -n fraud-engine-dev

kubectl describe deployment fraud-engine -n fraud-engine-dev

kubectl logs deployment/fraud-engine -n fraud-engine-dev

kubectl get events -n fraud-engine-dev \
  --sort-by=.metadata.creationTimestamp
```

### 12.5 Return to the Docker Compose environment

Stop the Kubernetes port-forwarding processes using Ctrl+C.

The Kubernetes application workloads may be scaled down
to reduce local resource consumption:

```bash
kubectl scale deployment fraud-engine keycloak \
  --replicas=0 -n fraud-engine-dev

kubectl scale statefulset postgres kafka \
  --replicas=0 -n fraud-engine-dev
```

Scaling down these workloads does not delete the
PostgreSQL and Kafka persistent volume claims.

However, runtime Keycloak state may be lost.

Keep Vault running if the existing development secrets
must be preserved.

Restart the Docker Compose environment:

```bash
docker compose up --build -d
```

The Docker Compose and Kubernetes environments use
separate database and Kafka storage.

### 12.6 Resume the Kubernetes environment

Stop the Docker Compose environment if necessary:

```bash
docker compose stop
```

Verify that Vault remains available and that the
ExternalSecret resources are synchronized.

Restore the infrastructure workloads:

```bash
kubectl scale statefulset postgres kafka \
  --replicas=1 -n fraud-engine-dev

kubectl scale deployment keycloak \
  --replicas=1 -n fraud-engine-dev
```

Wait for PostgreSQL, Kafka and Keycloak to become ready
before restoring the application:

```bash
kubectl wait --for=condition=Ready pod/postgres-0 \
  -n fraud-engine-dev --timeout=180s

kubectl wait --for=condition=Ready pod/kafka-0 \
  -n fraud-engine-dev --timeout=180s

kubectl rollout status deployment/keycloak \
  -n fraud-engine-dev --timeout=300s
```

Restore the application deployment:

```bash
kubectl scale deployment fraud-engine \
  --replicas=1 -n fraud-engine-dev

kubectl rollout status deployment/fraud-engine \
  -n fraud-engine-dev --timeout=300s
```

Re-establish port forwarding as described in Section 9.

### 12.7 Remove the demonstration environment

WARNING: The following commands are destructive.

Only execute them when the Kubernetes demonstration
environment and its stored data are no longer needed.

Delete the application namespace:

```bash
kubectl delete namespace fraud-engine-dev
```

This deletes the namespaced application resources,
Secrets and persistent volume claims.

With the tested storage class, deleting the persistent
volume claims also results in deletion of the associated
persistent storage.

Remove External Secrets Operator:

```bash
helm uninstall external-secrets -n external-secrets

kubectl delete namespace external-secrets
```

Remove Vault:

```bash
helm uninstall vault -n vault

kubectl delete namespace vault
```

Removing Vault destroys its in-memory secrets.

Do not uninstall shared infrastructure components if
they are used by other applications.

External Secrets Operator CRDs may remain installed
after Helm uninstallation.

Do not delete shared CRDs without verifying that no
other workloads depend on them.

### 12.8 Vault development mode recovery

Vault development mode does not provide durable secret
storage.

If Vault is restarted or recreated, its stored secrets,
authentication methods, roles and policies may be lost.

PostgreSQL persistent storage may still contain a
database initialized using the previous credentials.

Generating a new database password in Vault will not
automatically update that existing database.

Recovery therefore requires either:

- Restoring the original database credentials and
  reconstructing the Vault configuration.
- Coordinating a database credential reset.
- Recreating the disposable demonstration environment
  if its stored data is no longer required.

Do not delete persistent storage containing data that
must be retained.

## 13. Deployment Scope

The Kubernetes development environment demonstrates
container orchestration, environment-specific configuration
and external secrets management using HashiCorp Vault
and External Secrets Operator.

The implementation separates application business logic
from infrastructure-specific configuration and credential
management.

The production Spring Boot profile supports externally
supplied connection settings and credentials, allowing
the application to integrate with infrastructure
provisioned for its target deployment environment.

The Kubernetes environment documented in this guide
is intended for development and demonstration purposes.