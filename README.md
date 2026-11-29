# Fraud Rule Engine

## Table of Contents

- [Project Overview](#project-overview)
- [Problem Statement](#problem-statement)
- [Key Features](#key-features)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Transaction Processing Flow](#transaction-processing-flow)
- [Rule Evaluation and Scoring](#rule-evaluation-and-scoring)
- [Fraud Threshold Configuration](#fraud-threshold-configuration)
- [Database Design and Rule Versioning](#database-design-and-rule-versioning)
- [Kafka Integration and Failure Handling](#kafka-integration-and-failure-handling)
- [Security and Authorisation](#security-and-authorisation)
- [Installation and Setup](#installation-and-setup)
- [API Documentation](#api-documentation)
- [Automated Testing](#automated-testing)
- [Performance Testing](#performance-testing)
- [Monitoring and Observability](#monitoring-and-observability)
- [Environment Configuration and Secrets Management](#environment-configuration-and-secrets-management)
- [Kubernetes Deployment](#kubernetes-deployment)
- [AI Assistance Disclosure](#ai-assistance-disclosure)


## Project Overview

The Fraud Rule Engine is an event-driven backend service designed to identify potentially fraudulent financial transactions through configurable, score-based rules.

The application consumes transaction events through Apache Kafka and evaluates them against active fraud detection rules. Transactions are flagged when they satisfy a hard rule or when their accumulated fraud score is equal to or greater than the configured fraud threshold. The threshold is stored in PostgreSQL, initialised to 70, and can be changed at runtime by an authorised administrator without restarting the application.

The service supports dynamic rule configuration, nested logical conditions, concurrent rule evaluation and historical rule versioning, allowing fraud detection rules to be changed without modifying the application source code or redeploying the service.

Transaction evaluation results are stored in PostgreSQL, providing traceability into the rules applied and the reasoning behind each fraud detection decision.

The application is built using Java and Spring Boot, secured using OAuth 2.0 with Keycloak and containerised using Docker. A web-based rule administration interface allows authorised users to configure fraud detection rules without constructing JSON requests manually.

The service also makes use of structured logging, application health checks, Prometheus metrics and Grafana dashboards to support operational monitoring and observability.

Docker Compose provides a self-contained local demonstration environment, while a separate Kubernetes development environment demonstrates container orchestration, environment-specific configuration and external secrets management using HashiCorp Vault and External Secrets Operator.


## Problem Statement

Financial institutions process a large volume of transactions which need to be assessed for potentially fraudulent activity. Fraud detection requirements may change over time as new fraud patterns come up and business requirements change.

A fraud detection service must address several challenges:

- **Rule flexibility:** Fraud detection rules should be configurable without requiring changes to the application source code or redeployment of the service.
- **Completeness:** Transactions should not be lost or omitted from evaluation as a result of application failures or processing interruptions.
- **Timeliness:** Transactions should be evaluated efficiently, particularly when processing high transaction volumes.
- **Accuracy:** Rule definitions must be validated to reduce the risk of incorrect or invalid fraud detection configurations.
- **Duplicate processing:** Repeated delivery of the same transaction should not result in duplicate evaluations.
- **Traceability:** Historical evaluation results must remain explainable even when fraud detection rules are subsequently amended.
- **Resilience:** Failed transaction events should be identifiable and recoverable where appropriate.
- **Security:** Access to rule management functionality and transaction evaluation results should be restricted to authorised users and systems.
- **Observability:** Application health, transaction processing performance and processing failures should be observable to support operational monitoring and troubleshooting.
- **Secrets management:** Sensitive configuration should be managed independently of the application source code, with appropriate access restrictions and separation between deployment environments.

The Fraud Rule Engine addresses these challenges through configurable rule definitions, asynchronous event processing, concurrent rule evaluation, transactional persistence, historical rule versioning, duplicate detection, failure recovery mechanisms, role-based access control, operational monitoring and external secrets management.


## Key Features

### Dynamic Rule Management

- Create, retrieve and update fraud detection rules through REST API endpoints.
- Configure rules without modifying the application source code or redeploying the service.
- Support nested conditions using AND and OR logical operators.
- Validate rule definitions, including supported transaction fields, comparison operators and value types.
- Activate and deactivate fraud detection rules.

### Score-Based Fraud Detection

- Support hard rules that independently qualify a transaction for flagging when matched.
- Support weighted soft rules with individual weights ranging from 1 to 100 inclusive that contribute towards an accumulated fraud score.
- Flag transactions when the accumulated fraud score is equal to or greater than the configured fraud threshold (initialised to 70).
- Evaluate multiple active rules concurrently.
- Use 64-bit cumulative fraud scores to prevent integer overflow when aggregating individual rule weights.
- Record the reason behind each fraud detection decision.

### Configurable Fraud Threshold

- Store the fraud threshold in PostgreSQL, initialised to 70 on first startup.
- Change the threshold at runtime through a REST endpoint or the frontend, without restarting the application.
- Accept whole numbers from 1 to 9007199254740991 inclusive, with strict whole-number JSON validation and JavaScript safe-integer protection.
- Record every change as a new configuration version with a mandatory change reason and the authenticated user's identity.
- Protect concurrent updates with optimistic locking and an `expectedVersion` check, returning HTTP 409 JSON responses on conflict.
- Record the threshold applied to each evaluation so that historical decisions remain explainable after the threshold changes.
- Restrict updates to `RULE_ADMIN`, with read-only access for `RULE_VIEWER`.

### Event-Driven Transaction Processing

- Consume transaction events asynchronously through Apache Kafka.
- Validate incoming transaction data before evaluation.
- Detect duplicate transactions and conflicting transaction submissions.
- Prevent duplicate evaluations through idempotent transaction processing.
- Support retry mechanisms, dead-letter topics and controlled replay of eligible failed transaction events.
- Distinguish between recoverable processing failures and invalid transaction events.

### Data Integrity and Traceability

- Persist transactions, evaluation results and individual rule outcomes in PostgreSQL.
- Maintain historical versions of fraud detection rules.
- Record rule amendments and the identity of the user responsible for each change.
- Preserve rule configuration snapshots and version references at the time of evaluation.
- Use database constraints and transactional persistence to maintain data integrity.
- Retrieve evaluation summaries and detailed individual rule results through REST API endpoints.

### Authentication and Authorisation

- Secure protected API endpoints using OAuth 2.0 and JWT authentication.
- Use Keycloak for identity and access management.
- Support Authorisation Code Flow with PKCE for human users.
- Support Client Credentials Flow for system-to-system communication.
- Restrict functionality through role-based access control.
- Validate JWT issuer and audience claims.

### Rule Administration Frontend

- Provide a web-based interface for configuring fraud detection rules.
- Support the creation of hard rules, weighted soft rules and nested logical conditions.
- Provide a human-readable rule summary and JSON request preview.
- Validate rule configurations before submission.
- Display validation errors and submission outcomes.
- Restrict rule submission to authorised users, with access permissions enforced by the backend.
- Provide a Fraud Configuration tab for viewing the current threshold and its version history, with an update form for `RULE_ADMIN` and read-only access for `RULE_VIEWER`.
- Explain soft rule scoring in the Create Rule tab using the threshold retrieved from the backend.

### Monitoring and Observability

- Support structured logging for transaction processing, rule management and failure handling.
- Expose application metrics through Spring Boot Actuator and Micrometer.
- Collect application metrics using Prometheus.
- Visualise transaction processing performance, fraud decisions and processing failures through a provisioned Grafana dashboard.
- Provide application startup, liveness and readiness checks.
- Monitor the application's ability to retrieve fraud detection rules.

### Containerisation and Deployment

- Containerise the backend and frontend applications using multi-stage Docker builds.
- Run application containers using non-root users.
- Orchestrate the local demonstration environment using Docker Compose.
- Initialise required Kafka topics automatically.
- Provide persistent storage for PostgreSQL and Kafka.
- Provide Kubernetes manifests for deploying the backend service and its supporting infrastructure in a development environment.

### Environment Configuration and Secrets Management

- Separate local, development, production and testing configurations using Spring profiles.
- Externalise sensitive application configuration through environment variables.
- Provide a self-contained local demonstration environment with intentionally public demonstration credentials.
- Integrate HashiCorp Vault and External Secrets Operator within the Kubernetes development environment.
- Authenticate to Vault using Kubernetes service account identities.
- Restrict access to externally managed secrets through environment-specific Vault policies.
- Synchronise externally managed secrets into Kubernetes Secrets for injection into application containers.


## Technology Stack

| Category | Technology | Purpose |
|---|---|---|
| Programming language | Java 21 | Backend application and fraud rule evaluation |
| Application framework | Spring Boot | Application configuration, REST APIs and service orchestration |
| Build tool | Maven | Dependency management, application builds and automated testing |
| Database | PostgreSQL 17 | Persistent storage of rules, transactions, evaluation results and historical rule versions |
| Persistence | Spring Data JPA and Hibernate | Object-relational mapping and database access |
| JSON processing | Jackson | Serialisation and deserialisation of transaction events and dynamic rule definitions |
| Event streaming | Apache Kafka | Asynchronous transaction ingestion, retry handling and dead-letter topics |
| Authentication | Keycloak, OAuth 2.0 and JWT | Identity management, authentication and role-based access control |
| API documentation | Springdoc OpenAPI and Swagger UI | Interactive REST API documentation |
| Frontend | React, TypeScript and Vite | Web-based fraud rule administration |
| Web server | Nginx | Frontend hosting and reverse proxying of API requests |
| Backend testing | JUnit 5 and Mockito | Automated unit and integration testing |
| Frontend testing | Vitest | Automated frontend testing |
| Code coverage | JaCoCo | Backend test coverage reporting |
| Performance testing | Python | Transaction generation and reconciliation of evaluation results |
| Application metrics | Spring Boot Actuator and Micrometer | Health checks and application metric instrumentation |
| Metrics collection | Prometheus | Collection and storage of application metrics |
| Monitoring dashboards | Grafana | Visualisation of application performance and operational metrics |
| Containerisation | Docker | Container image creation and application packaging |
| Local orchestration | Docker Compose | Local demonstration environment |
| Container orchestration | Kubernetes | Development environment deployment and workload management |
| Secrets management | HashiCorp Vault | External storage and access control of sensitive configuration |
| Secret synchronisation | External Secrets Operator | Synchronisation of Vault secrets into Kubernetes Secrets |
| Version control | Git and GitHub | Source code management and repository hosting |


## System Architecture

The Fraud Rule Engine follows an event-driven, layered architecture that separates transaction ingestion, fraud rule evaluation, data persistence, rule administration, security and operational monitoring.

### High-Level Architecture

```mermaid
flowchart TD
    Admin["Rule Administrator"]
    Bank["External Banking System"]

    subgraph Local["Local Docker Compose Environment"]
        UI["React Frontend / Nginx"]
        KC["Keycloak"]
        API["Spring Boot REST API"]
        Kafka["Apache Kafka"]
        Consumer["Kafka Consumer"]
        Engine["Fraud Rule Engine"]
        DB[("PostgreSQL")]
        DLT["Dead-Letter Topics"]
        Prom["Prometheus"]
        Graf["Grafana"]

        UI -->|"REST requests + JWT"| API
        UI <-->|"Authentication"| KC
        API -->|"JWT verification"| KC
        API -->|"Rule management"| DB
        API -->|"Evaluation queries"| DB
        API -->|"Fraud threshold configuration"| DB
        Kafka --> Consumer
        Consumer --> Engine
        Engine -->|"Retrieve active rules"| DB
        Engine -->|"Read current threshold"| DB
        Engine -->|"Persist evaluation results"| DB
        Consumer -->|"Failed events"| DLT
        Prom -->|"Scrape metrics"| API
        Graf -->|"Query metrics"| Prom
    end

    Admin --> UI
    Bank -->|"Transaction events"| Kafka
```

The REST API, Kafka consumer and fraud rule evaluation components operate within the same Spring Boot application and are deployed as a single backend container.

### Architectural Components

| Component | Responsibility |
|---|---|
| External Banking System | Publishes financial transaction events to Kafka. Transaction generation and publication by upstream banking systems are outside the scope of the fraud rule engine. |
| Apache Kafka | Provides asynchronous transaction ingestion and decouples upstream transaction producers from the fraud evaluation service. |
| Kafka Consumer | Receives transaction events and initiates transaction processing. |
| Fraud Rule Engine | Evaluates transactions against active fraud detection rules, calculates fraud scores and determines whether transactions should be flagged. |
| REST API | Exposes endpoints for rule management, fraud threshold configuration, evaluation retrieval and controlled replay of eligible failed transaction events. |
| PostgreSQL | Stores fraud detection rules, historical rule versions, the fraud threshold configuration and its version history, transactions, evaluation results and individual rule outcomes. |
| Keycloak | Provides identity management, authentication and role-based authorisation. |
| Rule Administration Frontend | Provides a web-based interface for authorised users to construct and submit fraud detection rules, and to view or change the fraud threshold. |
| Dead-Letter Topics | Retain failed or invalid transaction events for investigation and controlled recovery where appropriate. |
| Prometheus | Collects application metrics exposed through Spring Boot Actuator. |
| Grafana | Visualises application metrics through a provisioned monitoring dashboard. |

### Architectural Design Decisions

- **Asynchronous processing:** Kafka decouples transaction producers from the fraud evaluation service, allowing transactions to be processed independently of the originating system.
- **Separation of rules from application code:** Fraud detection rules are stored in PostgreSQL and can be amended without requiring application redeployment.
- **Runtime-configurable threshold:** The fraud threshold is stored in PostgreSQL and read at the start of every evaluation, so changes apply to subsequent evaluations without restarting the application.
- **Separation of responsibilities:** Transaction ingestion, rule validation, rule evaluation, persistence and API functionality are separated into dedicated application components.
- **Concurrent rule evaluation:** Multiple active fraud detection rules can be evaluated concurrently against an individual transaction.
- **Transactional persistence:** Related transaction evaluation records are persisted within transactional boundaries to maintain consistency.
- **Idempotent processing:** Duplicate transaction detection protects against repeated evaluation of previously completed transactions.
- **Historical traceability:** Rule versions and evaluation snapshots preserve the context in which historical fraud decisions were made.
- **External identity management:** Keycloak separates identity management from the application's core fraud detection functionality.
- **Externalised configuration:** Environment-specific configuration and externally managed secrets allow the same backend application image to be used across different environments.

The architecture diagram represents the local Docker Compose demonstration environment. A separate Kubernetes development deployment, including Vault and External Secrets Operator integration, is documented in the [Kubernetes Deployment Guide](kubernetes/README.md).


## Transaction Processing Flow

Financial transactions are published to Apache Kafka by an external transaction-producing system. The Fraud Rule Engine consumes these events asynchronously, evaluates them against active fraud detection rules and stores the resulting fraud decisions.

### Transaction Lifecycle

1. **Transaction publication:** An external system publishes a transaction event to the `fraud-transactions` Kafka topic, using the transaction identifier as the message key.

2. **Transaction consumption:** The Kafka consumer receives the transaction event and initiates processing.

3. **Transaction validation:** Incoming transaction data is validated before fraud rule evaluation takes place.

4. **Duplicate and conflict detection:** The service checks whether the transaction identifier already exists. Previously completed transactions are protected against duplicate evaluation, while conflicting submissions using the same transaction identifier are rejected.

5. **Rule and threshold retrieval:** The current fraud threshold is read once for the evaluation, and active fraud detection rules are obtained from PostgreSQL.

6. **Concurrent rule evaluation:** Active rules are evaluated concurrently against the transaction. Nested logical conditions are evaluated recursively.

7. **Fraud score calculation:** The weights of matching soft rules are accumulated using a 64-bit fraud score. Matching hard rules are identified independently of the accumulated score.

8. **Fraud decision:** The transaction is flagged if a hard rule matches or if the accumulated fraud score is equal to or greater than the configured fraud threshold.

9. **Result persistence:** The transaction evaluation, fraud score, applied fraud threshold, flagging decision, decision reason and individual rule outcomes are stored in PostgreSQL. Rule snapshots and version references preserve the historical evaluation context.

10. **Processing completion:** Successful transaction processing is recorded, allowing Kafka consumption to continue. Processing outcomes are observable through structured logs and application metrics.

### Transaction Processing Diagram

```mermaid
flowchart TD
    A["External Transaction Producer"]
    B["Kafka: fraud-transactions"]
    C["Kafka Consumer"]
    D["Validate Transaction"]
    E["Duplicate and Conflict Detection"]
    F{"Processing Required?"}
    G["Read Current Threshold and Active Rules"]
    H["Concurrent Rule Evaluation"]
    I["Aggregate Fraud Score"]
    J{"Hard Rule Matched?"}
    K{"Fraud Score >= Configured Threshold?"}
    L["Flag: HARD_RULE_MATCH"]
    M["Flag: SCORE_THRESHOLD_EXCEEDED"]
    N["Not Flagged: BELOW_THRESHOLD"]
    O["Persist Evaluation and Rule Outcomes"]
    P["Processing Completed"]
    Q["Handle Existing Transaction"]
    R["Failure Handling"]

    A --> B --> C --> D --> E --> F
    F -->|Yes| G --> H --> I --> J
    F -->|No| Q
    J -->|Yes| L
    J -->|No| K
    K -->|Yes| M
    K -->|No| N
    L --> O
    M --> O
    N --> O
    O --> P
    D -.->|Invalid event| R
    E -.->|Conflicting submission| R
    H -.->|Evaluation failure| R
    O -.->|Persistence failure| R
```

### Transaction Processing Design

The transaction processing workflow is designed around the following principles:

- **Decoupling:** Transaction producers do not need to wait synchronously for fraud evaluation to complete.
- **Idempotency:** Repeated delivery of a previously processed transaction do not create duplicate evaluation results.
- **Concurrency:** Multiple active rules can be evaluated concurrently against the same transaction.
- **Consistency:** Related evaluation records are stored within transactional boundaries.
- **Explainability:** Fraud decisions include the accumulated score, decision reason and individual rule outcomes.
- **Recoverability:** Processing failures are handled through retry and dead-letter mechanisms, with controlled replay available for eligible failed events.

The diagram represents the primary transaction processing workflow. Detailed retry behaviour, failure classification and dead-letter replay are described separately in the [Kafka Resilience Testing Guide](docs/kafka-resilience-testing.md).


## Rule Evaluation and Scoring

### Dynamic Rule Configuration

Fraud detection rules are stored in PostgreSQL rather than being hard-coded into the application. This allows authorised users to create, amend, activate and deactivate rules without requiring changes to the application source code or redeployment.

Each rule has metadata and a condition structure that defines the criteria against which a transaction is evaluated.

### Rule Types

The engine supports two types of fraud detection rules:

| Rule Type | Behaviour | Weight |
|---|---|---|
| HARD | A matching rule independently qualifies a transaction for flagging. | Not applicable |
| SOFT | A matching rule contributes its assigned weight towards the accumulated fraud score. | Integer from 1 to 100 inclusive |

### Dynamic Condition Structure

Rule conditions are represented using a recursive tree structure based on the Composite design pattern.

The `RuleNode` interface provides a common abstraction for two implementations:

- `Condition`: Represents an individual comparison between a transaction field and a configured value.
- `ConditionGroup`: Represents a collection of child conditions or condition groups combined using an AND or OR logical operator.

A condition group can contain other condition groups, allowing complex fraud detection criteria to be represented without introducing additional hard-coded evaluation logic for each rule.

Jackson polymorphic deserialisation uses the `type` property to determine whether a JSON object represents a `Condition` or a `ConditionGroup`.

### Example: Hard Rule

The following rule flags transactions with an amount greater than 25,000.

```json
{
  "name": "High Value Transaction",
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

### Example: Soft Rule with Nested Conditions

The following rule contributes 40 points towards the fraud score when a transaction amount is greater than 25,000 and either the transaction country is Uganda or the transaction currency is USD.

```json
{
  "name": "Suspicious International Transaction",
  "active": true,
  "ruleType": "SOFT",
  "weight": 40,
  "conditions": {
    "type": "GROUP",
    "operator": "AND",
    "children": [
      {
        "type": "CONDITION",
        "field": "amount",
        "operator": "GT",
        "value": 25000
      },
      {
        "type": "GROUP",
        "operator": "OR",
        "children": [
          {
            "type": "CONDITION",
            "field": "country",
            "operator": "EQ",
            "value": "UG"
          },
          {
            "type": "CONDITION",
            "field": "currency",
            "operator": "EQ",
            "value": "USD"
          }
        ]
      }
    ]
  }
}
```

The equivalent logical expression is:

```text
amount > 25000 AND (country == UG OR currency == USD)
```

### Recursive Condition Evaluation

The rule evaluator traverses the condition tree recursively.

- Individual conditions are evaluated by comparing the relevant transaction field against the configured value.
- AND groups match when all their child nodes match.
- OR groups match when at least one of their child nodes matches.
- Nested condition groups are evaluated using the same recursive mechanism.

Short-circuit evaluation avoids unnecessary comparisons within logical groups. An AND group can return false when a child fails, while an OR group can return true when a child matches.

### Rule Validation

Rule definitions are validated before being stored.

Validation includes:

- Supported transaction fields.
- Supported comparison operators.
- Compatibility between transaction field types and configured values.
- Valid logical operators and condition group structures.
- Individual soft rule weights must be between 1 and 100 inclusive.
- The maximum weight restriction is enforced by the backend during both rule creation and rule updates.
- The administrative frontend validates the weight range before submitting a rule creation request.
- Absence of weights for hard rules.

This reduces the risk of invalid rule configurations causing runtime evaluation failures.

### Concurrent Rule Evaluation

Multiple active rules are evaluated concurrently against an individual transaction.

Individual rule evaluation outcomes are collected before the accumulated fraud score and final fraud decision are determined.

Concurrent evaluation separates individual rule processing from score aggregation, while preserving individual rule outcomes for historical traceability.

### Fraud Score Calculation

The accumulated fraud score is calculated as the sum of the weights of all matching soft rules.

For example:

| Rule | Type | Weight | Matched | Score Contribution |
|---|---|---:|---|---:|
| High Value Transaction | SOFT | 30 | Yes | 30 |
| Suspicious International Transaction | SOFT | 40 | Yes | 40 |
| Suspicious Device | SOFT | 20 | No | 0 |
| **Total Fraud Score** | | | | **70** |

With the default threshold of 70, this transaction is flagged with `SCORE_THRESHOLD_EXCEEDED`. With a configured threshold of 200, the same transaction would not be flagged.

Individual soft rule weights are represented using 32-bit integers and are restricted to a range of 1 to 100 inclusive. Cumulative fraud scores are calculated and persisted using 64-bit integers to prevent 32-bit integer overflow when aggregating matching rule weights.

The maximum individual rule weight is independent of the cumulative fraud score threshold. The accumulated fraud score may therefore exceed 100 when multiple soft rules match a transaction.

Individual soft rule weights are represented using 32-bit integers, while cumulative fraud scores are calculated and persisted using 64-bit integers. This prevents integer overflow when multiple high-weight rules contribute towards the accumulated score.

### Fraud Decision Logic

The final fraud decision follows the following order of precedence:

| Condition | Flagged | Decision Reason |
|---|---|---|
| At least one hard rule matches | Yes | `HARD_RULE_MATCH` |
| No hard rule matches and fraud score is greater than or equal to the configured threshold | Yes | `SCORE_THRESHOLD_EXCEEDED` |
| No hard rule matches and fraud score is below the configured threshold | No | `BELOW_THRESHOLD` |

A matching hard rule takes precedence over the accumulated soft rule score and is independent of the fraud threshold. However, individual rule evaluation outcomes and the accumulated soft rule score are still retained.

The fraud decision, score, individual rule outcomes, rule configuration snapshots and rule version references are stored so that subsequent investigation and historical traceability can be supported.

## Fraud Threshold Configuration

The fraud threshold is a single database-backed configuration value rather than a constant in the application code.

### Storage and Initialisation

- The current configuration is stored as a single row in the `fraud_configuration` table.
- On startup, the application inserts the default threshold of 70 as version 1, recorded as changed by `SYSTEM` with the reason `Initial configuration`, if no configuration exists. The insert is idempotent, so concurrent or repeated startups do not create duplicates.
- Startup fails if the current configuration has no matching entry in the version history, so that an inconsistent configuration is never used silently.

### Runtime Changes

The threshold is read from the database once at the start of each transaction evaluation and used for the whole of that evaluation. A change made through the API or frontend therefore applies to subsequent evaluations without an application restart or redeployment. Evaluations already in progress complete with the threshold they started with.

### Supported Values and Validation

| Constraint | Rule |
|---|---|
| Range | 1 to 9007199254740991 inclusive |
| Number format | Whole JSON numbers only. Decimals (including `70.0`), exponents, numeric strings and booleans are rejected. |
| JavaScript safety | The maximum equals JavaScript's `Number.MAX_SAFE_INTEGER`, so every accepted threshold is represented exactly in the browser. The frontend validates the raw input text and checks the range with `BigInt` before converting it to a number. |
| Change reason | Mandatory, not blank, at most 255 characters. Leading and trailing whitespace is removed before storage. |
| Expected version | Mandatory positive whole number matching the current configuration version. |

Malformed numbers are rejected during JSON deserialisation by strict deserialisers, and out-of-range values are rejected by Bean Validation. The service repeats the range checks, so direct service calls cannot bypass the maximum.

### Versioning, Audit and Optimistic Locking

- Every successful update increments the configuration version number and creates a row in `fraud_configuration_versions` with the threshold, timestamp, change reason and the authenticated user's JWT subject and `preferred_username`.
- The configuration and its history entry are written in the same transaction, so a failed history insert rolls back the configuration change.
- Clients must send the `expectedVersion` they last retrieved. A stale version is rejected with HTTP 409.
- A JPA `@Version` column protects against concurrent updates that pass the version check at the same time. Optimistic locking failures are translated into the same HTTP 409 configuration conflict response.

### Historical Threshold Preservation

Each evaluation stores the threshold used for its decision in `transaction_evaluations.fraud_threshold_applied`. Changing the threshold never recalculates existing evaluations: historical decisions keep their original score, applied threshold, flagged status and decision reason.

Evaluations created before the configurable threshold was introduced were backfilled with the threshold of 70 that was in force when they were evaluated (see [Fraud Threshold Configuration Verification](#fraud-threshold-configuration-verification)).

### Configuration Schema

```mermaid
erDiagram
    fraud_configuration ||--o{ fraud_configuration_versions : "history"
    fraud_configuration {
        bigint id PK "always 1"
        bigint fraud_threshold "greater than 0"
        integer version_number "greater than 0"
        bigint lock_version "optimistic locking"
        timestamptz updated_at
        varchar updated_by_subject
        varchar updated_by_username
    }
    fraud_configuration_versions {
        bigint id PK
        bigint configuration_id FK
        integer version_number "unique per configuration"
        bigint fraud_threshold
        timestamptz changed_at
        varchar changed_by_subject
        varchar changed_by_username
        varchar change_reason
    }
    transaction_evaluations {
        bigint id PK
        bigint fraud_score
        bigint fraud_threshold_applied "threshold used for the decision"
        boolean flagged
        varchar decision_reason
    }
```

`transaction_evaluations` is not linked to the configuration tables by a foreign key. The applied threshold is copied into each evaluation so that it remains accurate however the configuration later changes.

### Frontend

The rule administration frontend has two tabs:

- **Create Rule:** The existing rule creation form. Soft rule explanations use the threshold retrieved from the backend and are refreshed after an update. If the configuration cannot be retrieved, the frontend states that the threshold is unavailable rather than assuming 70. Hard rules are described as independent of the threshold.
- **Fraud Configuration:** Shows the current threshold, version, last update time and user, and the version history newest first. `RULE_ADMIN` users see an update form with threshold and change reason fields. `RULE_VIEWER` users see the configuration and history without an update form. Users with neither role do not see the tab.

After an HTTP 409 conflict, the frontend does not resubmit the change. The administrator must load the latest configuration before trying again, so another administrator's change is never overwritten.

Further details are provided in the [Frontend Documentation](frontend/README.md).

## Database Design and Rule Versioning

The Fraud Rule Engine uses PostgreSQL to persist fraud detection rules, financial transactions, evaluation results, historical rule versions and dead-letter replay records.

The database design separates rule configuration from transaction processing and evaluation results, allowing historical fraud decisions to remain traceable even when fraud detection rules are subsequently amended.

### Database Tables

| Table | Responsibility |
|---|---|
| `rules` | Stores current fraud detection rule definitions, metadata, activation status and condition structures. |
| `rule_versions` | Maintains historical rule configurations and associated audit information. |
| `transactions` | Stores financial transactions and their evaluation status. |
| `transaction_evaluations` | Stores accumulated fraud scores, the fraud threshold applied, flagging decisions and decision reasons. |
| `evaluation_rule_results` | Stores individual rule evaluation outcomes, applied weights, rule snapshots and version references. |
| `dlt_replay_requests` | Stores records associated with controlled dead-letter event replay requests. |
| `fraud_configuration` | Stores the current fraud threshold, its version number, optimistic locking version and last update audit information. |
| `fraud_configuration_versions` | Stores every fraud threshold version with its change reason and the identity of the user responsible. |

### Primary Keys and Business Identifiers

Database entities use generated numeric primary keys for internal identification and relational associations.

Financial transactions additionally contain a business transaction identifier supplied by the originating transaction-producing system.

The business transaction identifier is used for duplicate detection and transaction processing, independently of the internally generated database primary key.

This separation allows the service to identify repeated transaction submissions without exposing or relying on internal database identifiers.

### Dynamic Rule Storage

Rule metadata is stored in relational database columns, while the recursive condition structure is stored in JSONB format.

This hybrid approach combines relational storage for structured rule metadata with flexible storage for nested fraud detection conditions.

It allows complex condition trees to be persisted without requiring database schema changes whenever a new combination of logical conditions is configured.

### Rule Versioning and Auditability

Fraud detection rules may change over time as new fraud patterns emerge or business requirements evolve.

To preserve historical traceability, the application maintains historical rule versions separately from the current rule configuration.

Rule versioning records the configuration associated with a particular version, together with audit information identifying the change and the user responsible.

When a rule is amended, subsequent transaction evaluations use the updated rule configuration, while historical evaluation results retain their original evaluation context.

### Rule Snapshots

Individual rule evaluation results contain snapshots of the rule configurations used during transaction evaluation.

For example, consider the following sequence:

| Event | Rule Version | Condition | Weight |
|---|---:|---|---:|
| Rule created | 1 | Amount greater than 25,000 | 30 |
| Transaction A evaluated | 1 | Amount greater than 25,000 | 30 |
| Rule amended | 2 | Amount greater than 50,000 | 40 |
| Transaction B evaluated | 2 | Amount greater than 50,000 | 40 |

If Transaction A is subsequently investigated, its evaluation results retain the rule configuration and version applicable at the time of evaluation.

The investigation therefore does not depend solely on the current rule definition.

Historical rule versions provide a record of configuration changes, while evaluation snapshots preserve the specific rule configuration used to produce an individual fraud decision.

### Transactional Integrity

The application uses database transactions and constraints to maintain consistency between related records.

Key integrity measures include:

- Unique business transaction identifiers to support duplicate detection.
- Foreign key relationships between related database entities.
- Transactional persistence of evaluation results and individual rule outcomes.
- Validation of rule configurations before persistence.
- Evaluation status tracking to distinguish pending, completed and failed transaction evaluations.
- Historical rule version references and configuration snapshots.

These measures reduce the risk of inconsistent evaluation records and support recovery following processing failures.

### Database Performance Considerations

The database design incorporates several performance considerations:

- Numeric primary keys for internal entity relationships.
- Appropriately typed database columns for structured financial and operational data.
- Database indexes and uniqueness constraints supporting transaction identification and data retrieval.
- Retrieval of active fraud detection rules for transaction evaluation.
- JSONB storage for flexible rule condition structures.
- 64-bit integer storage for accumulated fraud scores.

Monetary transaction amounts use decimal representations rather than binary floating-point representations to preserve financial precision.

### Database Schema Management

Historical database migrations are retained under `src/main/resources/db/migration/`.

Flyway was used during earlier database migration and recovery exercises. Following these exercises, Hibernate schema updates were adopted for ongoing development.

The standard application configuration currently uses Hibernate's `ddl-auto=update` setting, with Flyway disabled during normal application startup.

A separate migration-test profile is retained for historical migration exercises.

The fraud threshold configuration tables (`fraud_configuration`, `fraud_configuration_versions`) and the `transaction_evaluations.fraud_threshold_applied` column were created through Hibernate schema updates, as intended for ongoing development. No Flyway migration was added for them. The historical `migration-test` profile runs Flyway with `ddl-auto=none`, so it does not create these objects. Because the application initialises the fraud configuration during startup, the `migration-test` profile is expected to fail at startup against a schema built only from the historical migrations. This profile is not used for normal operation.

When the configurable threshold was introduced in the demonstration database, the existing database was backed up first, and historical evaluations were backfilled with the threshold of 70 that applied at the time they were evaluated. Historical decisions were not recalculated.

The historical Flyway migrations do not independently reconstruct the latest application schema. They are retained as historical migration artefacts rather than as a complete migration path for the current application.

Database schema changes should be assessed and tested against existing data before being applied to persistent environments.

## Kafka Integration and Failure Handling

Apache Kafka provides asynchronous transaction ingestion and decouples upstream transaction-producing systems from the fraud evaluation service.

This allows transaction producers and the fraud evaluation service to operate independently, while Kafka retains transaction events according to its configured retention policy.

### Kafka Topics

| Topic | Purpose |
|---|---|
| `fraud-transactions` | Receives incoming financial transaction events for evaluation. |
| `fraud-transactions.DLT` | Retains failed transaction events routed to the dead-letter topic. |
| `fraud-transactions.DLT.INVALID` | Retains invalid transaction events separately for investigation. |

Each topic is configured with three partitions and a replication factor of one in the demonstration environments.

Required topics are initialised automatically as part of the deployment process.

### Idempotent Transaction Processing

Kafka supports at-least-once delivery, meaning that transaction events may be delivered more than once under certain failure and recovery scenarios.

The application uses the business transaction identifier to identify previously received transactions.

The processing logic distinguishes between:

- New transactions requiring evaluation.
- Previously completed transactions that do not require duplicate evaluation.
- Existing transactions requiring recovery or further processing.
- Conflicting submissions containing the same transaction identifier but different transaction data.

Database uniqueness constraints and transactional processing complement application-level duplicate detection.

### Retry and Failure Handling

Transaction processing failures are handled according to their nature.

Retry mechanisms allow eligible processing failures to be retried, while dead-letter topics retain events that cannot be processed successfully.

Invalid transaction events are separated from other failed events to support investigation and prevent inappropriate replay.

Structured logging and application metrics provide visibility into transaction processing failures and dead-letter activity.

### Controlled Dead-Letter Replay

The application provides protected REST API functionality for requesting the replay of eligible failed transaction events.

The replay mechanism incorporates:

- Replay eligibility validation.
- Authorisation checks.
- Persistent replay request records.
- Duplicate processing protection.
- Restrictions on replaying invalid or conflicting transaction events.

Replay is treated as a controlled recovery operation rather than automatically resubmitting every failed event.

### Resilience Verification

Kafka resilience testing was performed to assess the application's behaviour under failure and recovery scenarios, including duplicate delivery, processing interruptions, invalid events and controlled dead-letter replay.

The detailed testing methodology, execution steps, observed results and recovery procedures are documented in the [Kafka Resilience Testing Guide](docs/kafka-resilience-testing.md).

### Delivery Guarantees

The application does not assume exactly-once Kafka delivery. Instead, it combines Kafka's delivery mechanisms with idempotent transaction processing, database constraints and transactional persistence to protect against duplicate evaluation results.

The demonstration environments use a single Kafka broker and are not configured for broker-level high availability.

## Security and Authorisation

The Fraud Rule Engine uses OAuth 2.0, Keycloak and Spring Security to authenticate users and systems and restrict access to protected application functionality.

Authentication and identity management are delegated to Keycloak, allowing the fraud rule engine to focus on its core business functionality.

### Authentication Architecture

Keycloak acts as the identity provider and authorisation server, while the Spring Boot application operates as an OAuth 2.0 resource server.

The application validates incoming JSON Web Tokens (JWTs), including:

- Token signature.
- Token expiration.
- Issuer claim.
- Audience claim.

Access to protected functionality is determined by the authenticated identity and its assigned roles.

### Authentication Flows

The application supports different authentication flows depending on the type of client.

| Authentication Flow | Intended Use |
|---|---|
| Authorisation Code Flow with PKCE | Interactive authentication for human users, including the rule administration frontend. |
| Client Credentials Flow | Non-interactive, system-to-system authentication using confidential clients. |

The frontend uses a public Keycloak client with Proof Key for Code Exchange (PKCE), avoiding the need to embed a confidential client secret within the browser application.

### Authentication and Authorisation Flow

```mermaid
sequenceDiagram
    actor User
    participant Frontend
    participant Keycloak
    participant API as Fraud Rule Engine API

    User->>Frontend: Access rule administration interface
    Frontend->>Keycloak: Initiate authorisation with PKCE
    User->>Keycloak: Authenticate
    Keycloak-->>Frontend: Authorisation code
    Frontend->>Keycloak: Exchange code with PKCE verifier
    Keycloak-->>Frontend: Access token
    Frontend->>API: API request with Bearer token
    API->>API: Validate JWT and assigned roles
    API-->>Frontend: Authorised response or access denial
```

### Role-Based Access Control

The application uses role-based access control to separate responsibilities and restrict access according to the permissions assigned to an authenticated identity.

The application defines the following roles:

| Role | Intended Responsibility |
|---|---|
| `RULE_ADMIN` | Administration and configuration of fraud detection rules and the fraud threshold, and initiation of controlled replay of eligible dead-letter transactions. |
| `FRAUD_ANALYST` | Investigation and analysis of fraud detection results. |
| `RULE_VIEWER` | Read-only access to permitted rule information and the fraud threshold configuration. |
| `EVALUATION_VIEWER` | Read-only access to overall transaction evaluation results without access to detailed rule evaluation outcomes. |

The `EVALUATION_VIEWER` role is assigned to the banking system service account to support machine-to-machine retrieval of transaction evaluation summaries.

Authorisation is enforced by the backend rather than relying solely on restrictions implemented within the frontend.

Unauthenticated requests to protected endpoints are rejected, while authenticated requests without the required permissions are denied.

Dead-letter transaction replay is restricted to users with the `RULE_ADMIN` role. Unauthorised requests are rejected before reaching the reprocessing service.

Transaction ingestion is performed through Kafka. The application does not expose a REST endpoint for direct transaction submission, ensuring that incoming transactions follow the intended event-driven processing architecture.

### Security Measures

Additional security measures implemented within the application and its deployment configuration include:

- Validation of incoming transaction data and fraud rule definitions.
- Restricted access to rule management and dead-letter replay functionality.
- Audit information identifying users responsible for rule configuration changes.
- Suppression of internal stack traces and sensitive exception details in standard error responses.
- Non-root execution of backend and frontend application containers.
- Frontend HTTP security headers.
- Externalisation of sensitive configuration.
- Environment-specific secrets management.
- Restriction of published local demonstration service ports to the loopback interface.

### Secrets Management

The local demonstration environment uses intentionally public demonstration credentials to simplify installation and evaluation of the project.

These credentials are intended exclusively for local demonstration purposes and must not be reused in deployed environments.

The Kubernetes development environment demonstrates external secrets management using HashiCorp Vault, Kubernetes service account authentication and External Secrets Operator.

Further details are provided in the [Kubernetes Deployment Guide](kubernetes/README.md).

### Security Verification

Security verification includes automated tests and manual integration testing covering authentication, authorisation, invalid requests and access restrictions.

Frontend access restrictions were also verified against direct backend API requests to confirm that client-side restrictions cannot substitute for backend authorisation.

Automated security tests verify that only identities assigned the `RULE_ADMIN` role can initiate dead-letter transaction replay, that unauthorised requests do not invoke the reprocessing service, and that direct REST-based transaction submission is no longer available.

## Installation and Setup

### Prerequisites

The local demonstration environment requires:

- Git.
- Docker Engine or Docker Desktop.
- Docker Compose v2.
- An internet connection for downloading container images and application dependencies.
- Sufficient available memory and disk space to run the application and its supporting services.

Java, Maven, Node.js, PostgreSQL, Kafka and Keycloak do not need to be installed separately when running the containerised demonstration environment.

Kubernetes and Vault are not required for the local Docker Compose deployment.

The following command-line examples use Bash-compatible shell syntax.

### 1. Clone the Repository

```bash
git clone https://github.com/pmusoke/fraud-rule-engine.git
cd fraud-rule-engine
```

### 2. Build and Start the Application

Ensure Docker is running, then execute the following command from the project root:

```bash
docker compose up --build -d
```

Docker Compose builds the backend and frontend application images and starts the supporting infrastructure.

The deployment includes:

- PostgreSQL.
- Apache Kafka.
- Kafka topic initialisation.
- Keycloak.
- Fraud Rule Engine backend.
- Rule administration frontend.
- Prometheus.
- Grafana.

The initial build may take several minutes while container images and application dependencies are downloaded.

No `.env` file is required for a fresh local demonstration installation. Default demonstration credentials are provided through the Docker Compose configuration.

### 3. Verify Application Startup

Inspect the container status:

```bash
docker compose ps -a
```

PostgreSQL and Keycloak should report healthy status, while the Kafka initialisation container should complete successfully with exit code 0.

The remaining long-running services should be running.

Inspect the backend application logs:

```bash
docker compose logs -f fraud-engine
```

Wait for the Spring Boot application to complete startup. Press `Ctrl+C` to exit the log viewer without stopping the application.

Verify application liveness and readiness:

```bash
curl http://localhost:8080/livez
curl http://localhost:8080/readyz
```

Both endpoints should return a successful HTTP response once the application is operational and ready.

### 4. Local Service Addresses

| Service | Address |
|---|---|
| Rule Administration Frontend | http://localhost:8090 |
| Fraud Rule Engine API | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| Keycloak Administration Console | http://localhost:8081 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 |
| PostgreSQL | localhost:5433 |
| Kafka | localhost:9092 |

All published service ports are restricted to the local machine.

Access the frontend using `http://localhost:8090` rather than `http://127.0.0.1:8090`, as the Keycloak client is configured to allow redirects to the localhost origin.

### 5. Local Demonstration Credentials

The following credentials are intentionally public and are provided exclusively for local demonstration purposes.

#### Application Users

The `fraud-engine` Keycloak realm is automatically imported when Keycloak starts with a fresh data volume.

| Username | Password | Role |
|---|---|---|
| `fraud-admin` | `admin` | `RULE_ADMIN` |
| `fraud-analyst` | `analyst` | `FRAUD_ANALYST` |
| `fraud-viewer` | `viewer` | `RULE_VIEWER` |

Use the `fraud-admin` account to create fraud detection rules through the frontend.

#### Infrastructure Credentials

| Service | Username | Password |
|---|---|---|
| PostgreSQL | `frauduser` | `localdevpassword` |
| Keycloak Administration Console | `admin` | Default `KC_BOOTSTRAP_ADMIN_PASSWORD` in `compose.yaml` |
| Grafana | `admin` | Default `GRAFANA_ADMIN_PASSWORD` in `compose.yaml` |

The PostgreSQL application database is named `frauddb`.

Infrastructure credentials can be overridden through environment variables. The default values are defined in `compose.yaml`.

The Keycloak administration account is separate from the application-level `fraud-admin` account.

The `banking-system-client` confidential client is configured for system-to-system retrieval of transaction evaluation summaries. Its client secret can be retrieved from the client's Credentials tab within the Keycloak Administration Console.

These demonstration credentials must not be reused in deployed environments.

### 6. Create a Fraud Detection Rule

Open the rule administration frontend:

http://localhost:8090

Authenticate using:

- Username: `fraud-admin`
- Password: `admin`

Create a rule using the following configuration:

| Property | Value |
|---|---|
| Rule name | Demo - High Value Transaction |
| Active | Yes |
| Rule type | HARD |
| Transaction field | amount |
| Comparison operator | Greater than (GT) |
| Comparison value | 25000 |

The rule identifies transactions with an amount greater than 25,000.

The frontend provides a human-readable rule summary and JSON request preview before submission.

Submit the rule and confirm that the frontend displays a successful creation response.

The equivalent rule definition is:

```json
{
  "name": "Demo - High Value Transaction",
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

Further frontend documentation is available in the [Frontend Guide](frontend/README.md).

### 7. Publish a Sample Transaction

The fraud rule engine consumes transactions through Kafka rather than requiring transactions to be submitted through a REST API.

The following command simulates an external banking system publishing a transaction event:

```bash
docker exec -i fraud-kafka \
  /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:29092 \
  --topic fraud-transactions \
  --property parse.key=true \
  --property key.separator='|' <<'EOF'
TXN-DEMO-001|{"transactionId":"TXN-DEMO-001","customerId":"CUST-DEMO-001","amount":30000,"currency":"ZAR","transactionType":"TRANSFER","timestamp":"2026-11-28T12:30:00Z","deviceType":"MOBILE","country":"ZA"}
EOF
```

The transaction identifier is used as the Kafka message key.

The transaction amount of 30,000 satisfies the hard rule created in the preceding step.

When repeating the demonstration, use a new transaction identifier in both the message key and the JSON payload to trigger a new evaluation.

### 8. Verify Transaction Processing

Inspect the application logs for the sample transaction:

```bash
docker compose logs fraud-engine | grep -F 'TXN-DEMO-001'
```

Connect to PostgreSQL:

```bash
docker exec -it fraud-postgres \
  psql -U frauduser -d frauddb
```

Retrieve the persisted transaction evaluation:

```sql
SELECT
    t.transaction_id,
    t.amount,
    t.currency,
    te.fraud_score,
    te.fraud_threshold_applied,
    te.flagged,
    te.decision_reason
FROM transactions t
JOIN transaction_evaluations te
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-DEMO-001';
```

For a fresh installation containing only the demonstration hard rule, the expected result is:

| Transaction ID | Amount | Currency | Fraud Score | Fraud Threshold Applied | Flagged | Decision Reason |
|---|---:|---|---:|---:|---|---|
| TXN-DEMO-001 | 30000.0000 | ZAR | 0 | 70 | true | HARD_RULE_MATCH |

The fraud score is zero because hard rules do not contribute weighted points. The transaction is nevertheless flagged because the hard rule matched, independently of the fraud threshold. The applied threshold of 70 is the default configuration created on first startup.

Additional matching soft rules, if configured, may contribute towards the accumulated fraud score.

Retrieve the individual rule evaluation outcomes:

```sql
SELECT
    err.rule_id,
    err.rule_snapshot ->> 'name' AS rule_name,
    err.rule_snapshot ->> 'ruleType' AS rule_type,
    err.matched,
    err.weight_applied,
    err.rule_version_number
FROM evaluation_rule_results err
JOIN transaction_evaluations te
    ON err.transaction_evaluation_id = te.id
JOIN transactions t
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-DEMO-001'
ORDER BY err.rule_id;
```

The demonstration rule should have a matching result, a null applied weight and a rule version number of 1.

Exit PostgreSQL:

```sql
\q
```

### 9. View Application Monitoring

Open Grafana:

http://localhost:3000

Authenticate using the local Grafana administration credentials defined in `compose.yaml`.

The Prometheus data source and fraud rule engine monitoring dashboard are provisioned automatically.

The dashboard provides visibility into transaction processing, fraud decisions, processing failures and application performance.

### 10. Stop the Application

To stop and remove the application containers while retaining persistent data:

```bash
docker compose down
```

The named Docker volumes retain PostgreSQL data, Kafka data, Keycloak configuration, Prometheus data and Grafana data.

To restart the application:

```bash
docker compose up -d
```

Avoid using `docker compose down -v` unless a complete reset of the local demonstration environment is intended, as this removes the associated named volumes and their stored data.

### Troubleshooting

If the application does not start successfully, inspect the container status and service logs:

```bash
docker compose ps -a
docker compose logs --tail=100 fraud-engine
docker compose logs --tail=100 postgres
docker compose logs --tail=100 kafka
docker compose logs --tail=100 kafka-init
docker compose logs --tail=100 keycloak
```

Ensure that the required local ports are not already occupied by other applications.

The Docker Compose configuration uses explicit container names. Stop any existing deployment of the project before starting another instance.

Keycloak realm import and PostgreSQL initialisation apply to fresh data volumes. Changing bootstrap credentials or realm import configuration does not automatically update existing persisted users or database credentials.

For alternative deployment instructions, refer to the [Kubernetes Deployment Guide](kubernetes/README.md).

## API Documentation

The Fraud Rule Engine exposes REST endpoints for rule administration, transaction evaluation retrieval and controlled dead-letter transaction replay.

Transaction ingestion is performed through Kafka rather than through the REST API.

### Swagger and OpenAPI

Interactive API documentation is available through Swagger UI when the application is running locally:

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- OpenAPI specification: http://localhost:8080/v3/api-docs

The documentation provides information about available endpoints, request structures and response schemas.

Swagger documentation is publicly accessible within the local environment. Protected business endpoints require authentication and appropriate role-based authorisation.

### Rule Management Endpoints

| Method | Endpoint | Description | Required Role |
|---|---|---|---|
| POST | `/api/v1/rules` | Create a fraud rule | `RULE_ADMIN` |
| GET | `/api/v1/rules` | Retrieve all fraud rules | `RULE_ADMIN` or `RULE_VIEWER` |
| GET | `/api/v1/rules/{ruleId}` | Retrieve a specific fraud rule | `RULE_ADMIN` or `RULE_VIEWER` |
| PUT | `/api/v1/rules/{ruleId}` | Update an existing fraud rule | `RULE_ADMIN` |
| GET | `/api/v1/rules/{ruleId}/versions` | Retrieve historical versions of a fraud rule | `RULE_ADMIN` or `RULE_VIEWER` |

Rule creation and modification requests are subject to backend validation. Changes to existing rules are recorded through the rule versioning mechanism.

### Fraud Configuration Endpoints

| Method | Endpoint | Description | Required Role |
|---|---|---|---|
| GET | `/api/v1/fraud-configuration` | Retrieve the current fraud threshold configuration | `RULE_ADMIN` or `RULE_VIEWER` |
| PUT | `/api/v1/fraud-configuration` | Update the fraud threshold | `RULE_ADMIN` |
| GET | `/api/v1/fraud-configuration/versions` | Retrieve the configuration history, newest first | `RULE_ADMIN` or `RULE_VIEWER` |

Other HTTP methods on these paths are denied.

Example request to retrieve the current configuration:

```http
GET /api/v1/fraud-configuration
Authorization: Bearer <access_token>
```

Example response (`200 OK`):

```json
{
  "fraudThreshold": 70,
  "versionNumber": 1,
  "updatedAt": "2026-11-29T10:15:30.123456Z",
  "updatedBySubject": "SYSTEM",
  "updatedByUsername": "SYSTEM"
}
```

Example update request. `expectedVersion` must be the `versionNumber` most recently retrieved:

```http
PUT /api/v1/fraud-configuration
Authorization: Bearer <access_token>
Content-Type: application/json

{
  "fraudThreshold": 200,
  "expectedVersion": 1,
  "changeReason": "Adjust fraud risk appetite"
}
```

Example response (`200 OK`):

```json
{
  "fraudThreshold": 200,
  "versionNumber": 2,
  "updatedAt": "2026-11-29T11:02:14.482913Z",
  "updatedBySubject": "<keycloak-user-id>",
  "updatedByUsername": "fraud-admin"
}
```

Example history response (`200 OK`):

```json
[
  {
    "versionNumber": 2,
    "fraudThreshold": 200,
    "changedAt": "2026-11-29T11:02:14.482913Z",
    "changedBySubject": "<keycloak-user-id>",
    "changedByUsername": "fraud-admin",
    "changeReason": "Adjust fraud risk appetite"
  },
  {
    "versionNumber": 1,
    "fraudThreshold": 70,
    "changedAt": "2026-11-29T10:15:30.123456Z",
    "changedBySubject": "SYSTEM",
    "changedByUsername": "SYSTEM",
    "changeReason": "Initial configuration"
  }
]
```

Timestamps and subject identifiers in these examples are illustrative.

Validation failures return `400 Bad Request` with the invalid fields:

```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "Fraud configuration validation failed",
  "fieldErrors": {
    "fraudThreshold": "Fraud threshold must not exceed 9007199254740991"
  }
}
```

Malformed values such as `70.0`, `"70"`, `true` or numbers outside the 64-bit range are rejected with `400 Bad Request` before validation. Internal exception details are not included in the response.

A stale `expectedVersion` or a concurrent update returns `409 Conflict` as JSON:

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Fraud configuration version conflict. Expected version: 1, current version: 2"
}
```

On a conflict, the client should retrieve the latest configuration and submit its change again with the new version. The change is not applied automatically.

### Transaction Evaluation Endpoints

| Method | Endpoint | Description | Required Role |
|---|---|---|---|
| GET | `/api/v1/transactions/{transactionId}/evaluation` | Retrieve the overall transaction evaluation | `EVALUATION_VIEWER` or `FRAUD_ANALYST` |
| GET | `/api/v1/transactions/{transactionId}/evaluation/rule-results` | Retrieve individual rule evaluation outcomes | `FRAUD_ANALYST` |

The overall evaluation endpoint provides the transaction's cumulative fraud score, the fraud threshold applied (`fraudThresholdApplied`), flagged status, decision reason and evaluation timestamp.

The detailed rule results endpoint provides additional information about individual rule matches, applied weights, rule versions and historical rule snapshots.

Separating these endpoints allows external systems to retrieve fraud decisions without requiring access to the underlying fraud detection rules.

### Dead-Letter Replay Endpoint

| Method | Endpoint | Description | Required Role |
|---|---|---|---|
| POST | `/api/admin/dlt/reprocess` | Request controlled replay of an eligible dead-letter transaction | `RULE_ADMIN` |

The endpoint accepts two query parameters:

| Parameter | Type | Description |
|---|---|---|
| `partition` | Integer | Kafka partition containing the dead-letter record |
| `offset` | Long | Offset of the record within the partition |

Example request:

```http
POST /api/admin/dlt/reprocess?partition=0&offset=10
Authorization: Bearer <access_token>
```

The partition and offset must correspond to an existing dead-letter record.

Replay is restricted to eligible records associated with database unavailability. Additional checks are performed to verify database availability, transaction completion status and existing replay claims before republication.

Successful republication does not imply that the subsequent transaction evaluation has already completed.

For additional information, refer to the [Kafka Resilience Testing Guide](docs/kafka-resilience-testing.md).

### Role-Based Access Control Matrix

| Operation | RULE_ADMIN | RULE_VIEWER | FRAUD_ANALYST | EVALUATION_VIEWER |
|---|---|---|---|---|
| Create rules | Yes | No | No | No |
| Retrieve rules | Yes | Yes | No | No |
| Update rules | Yes | No | No | No |
| Retrieve rule versions | Yes | Yes | No | No |
| Retrieve fraud configuration | Yes | Yes | No | No |
| Update fraud threshold | Yes | No | No | No |
| Retrieve fraud configuration history | Yes | Yes | No | No |
| Retrieve evaluation summaries | No | No | Yes | Yes |
| Retrieve detailed rule results | No | No | Yes | No |
| Initiate DLT replay | Yes | No | No | No |

The matrix describes permissions associated with each individual role. An identity assigned multiple roles receives the corresponding combined permissions.

Authorisation is enforced by the backend independently of any frontend restrictions.

### API Authentication

Protected endpoints require a valid OAuth 2.0 access token issued by Keycloak.

The token must be supplied through the HTTP Authorization header:

```http
Authorization: Bearer <access_token>
```

The backend validates the token and enforces the required application roles.

#### Human User Authentication

Human users can authenticate using the OAuth 2.0 Authorization Code flow with Proof Key for Code Exchange (PKCE).

The local Keycloak configuration includes a public client for API testing through Postman.

| Setting | Value |
|---|---|
| Grant type | Authorization Code (With PKCE) |
| Client ID | `fraud-engine-client` |
| Client secret | Not required |
| Callback URL | `https://oauth.pstmn.io/v1/callback` |
| Authorization URL | `http://localhost:8081/realms/fraud-engine/protocol/openid-connect/auth` |
| Access token URL | `http://localhost:8081/realms/fraud-engine/protocol/openid-connect/token` |
| Code challenge method | S256 |
| Scope | `openid` |

Users authenticate using their assigned Keycloak credentials. The roles associated with the authenticated identity determine which endpoints can be accessed.

#### Machine-to-Machine Authentication

External systems can authenticate using the OAuth 2.0 Client Credentials flow.

The local Keycloak realm includes a confidential client named `banking-system-client`, whose service account is assigned the `EVALUATION_VIEWER` role.

| Setting | Value |
|---|---|
| Grant type | Client Credentials |
| Client ID | `banking-system-client` |
| Client secret | Retrieved from Keycloak |
| Access token URL | `http://localhost:8081/realms/fraud-engine/protocol/openid-connect/token` |

The client secret must not be committed to source control.

This authentication mechanism allows an external banking system to retrieve transaction evaluation summaries without requiring human user credentials or access to detailed fraud rules.

### Health and Monitoring Endpoints

| Method | Endpoint | Port | Description |
|---|---|---|---|
| GET | `/livez` | 8080 | Application liveness |
| GET | `/readyz` | 8080 | Application readiness |
| GET | `/actuator/health` | 8082 | Application health information |
| GET | `/actuator/health/liveness` | 8082 | Liveness health group |
| GET | `/actuator/health/readiness` | 8082 | Readiness health group |
| GET | `/actuator/prometheus` | 8082 | Prometheus metrics |

Health probes and Prometheus metrics do not require authentication. Other Actuator endpoints are restricted by the application security configuration.

The management port is not published to the host by the local Docker Compose configuration.

### HTTP Response Status Codes

| Status Code | Description |
|---|---|
| 200 OK | Successful retrieval, update or replay request |
| 201 Created | Successful rule creation |
| 400 Bad Request | Invalid request or validation failure |
| 401 Unauthorized | Missing or invalid authentication |
| 403 Forbidden | Authenticated identity lacks the required permissions |
| 404 Not Found | Requested resource or endpoint does not exist |
| 409 Conflict | Request conflicts with existing application state, such as a stale rule or fraud configuration version |
| 500 Internal Server Error | Unexpected application failure |

Internal stack traces and sensitive diagnostic messages are excluded from standard error responses.

Authentication, authorisation and endpoint behaviour are covered by automated security and integration tests.

## Automated Testing

The Fraud Rule Engine includes automated backend and frontend tests covering business logic, data persistence, security, failure handling and application behaviour.

The backend test suite uses JUnit, Mockito and Spring Boot's testing framework. The frontend test suite uses Vitest.

### Test Results

The latest successful automated test executions produced the following results:

| Test Suite | Tests Executed | Passed | Failed |
|---|---:|---:|---:|
| Backend | 541 | 541 | 0 |
| Frontend | 189 | 189 | 0 |
| **Total** | **730** | **730** | **0** |

The backend results were produced by `./mvnw clean verify` against the isolated `frauddb_test` database. The frontend test results above include the five Java source consistency tests executed in a development environment containing both the frontend and backend source code. During the frontend Docker image build, 184 tests pass and these five source consistency tests are skipped because the backend Java sources are outside the frontend build context.

### Backend Testing Scope

The backend test suite contains 34 test classes covering the following areas:

| Testing Area | Coverage |
|---|---|
| Rule evaluation | Individual conditions, nested condition groups, comparison operators and recursive evaluation. |
| Rule validation | Invalid fields, incompatible values, invalid rule definitions and validation exceptions. |
| Rule data structures | JSON deserialisation, object equality and deep copying of rule structures. |
| Fraud scoring | Hard and soft rule evaluation, cumulative scoring, threshold decisions and integer overflow prevention. |
| Fraud threshold configuration | Initialisation, strict numeric deserialisation and validation boundaries, versioning and audit, optimistic locking and conflict responses, concurrent updates, rollback, applied threshold persistence and endpoint security. |
| Transaction processing | Transaction persistence, evaluation outcomes, duplicate handling and transaction replay. |
| Database integration | PostgreSQL persistence, rule dirty checking, evaluation retrieval and replay claim management. |
| Kafka configuration | Consumer configuration and dead-letter listener behaviour. |
| Dead-letter reprocessing | Replay eligibility, replay claims and controlled republication. |
| API security | Authentication, role-based authorisation, restricted replay access and removal of direct REST transaction ingestion. |
| API validation | Invalid rule creation requests and exception handling. |
| Observability | Fraud metrics and application health indicators. |
| Application startup | Startup behaviour and application context initialisation. |

Unit tests verify individual components in isolation, while integration tests verify interactions between application components and the PostgreSQL database.

Security tests verify endpoint access using controlled authentication scenarios, including unauthenticated requests, invalid tokens and identities with insufficient permissions.

### Test Database Isolation

Backend integration tests use a dedicated Spring Boot `test` profile.

The test configuration is located at:

`src/test/resources/application-test.properties`

| Configuration | Value |
|---|---|
| Database | `frauddb_test` |
| Database host | `localhost` |
| Database port | `5433` |
| Database username | `frauduser` |
| Database password | Supplied through the `DB_PASSWORD` environment variable |
| Hibernate schema management | `create-drop` |
| Kafka listener automatic startup | Disabled |

The test database is separate from the demonstration database, `frauddb`.

Hibernate creates and drops the test schema during the test application lifecycle. The test profile must therefore never be configured to connect to a database containing operational or demonstration data.

Automatic Kafka listener startup is disabled in the test profile to prevent background consumers from interfering with automated test execution.

### Running Backend Tests

#### Prerequisites

- Java 21.
- Docker with Docker Compose.
- A running PostgreSQL instance using the local demonstration configuration.

The Maven Wrapper is included in the repository, so a separate Maven installation is not required.

From the repository root, start PostgreSQL if it is not already running:

```bash
docker compose up -d postgres
```

Wait until the PostgreSQL container is healthy:

```bash
docker compose ps postgres
```

Check whether the dedicated test database exists:

```bash
docker exec fraud-postgres psql -U frauduser -d postgres \
  -c "SELECT datname FROM pg_database WHERE datname = 'frauddb_test';"
```

If the database does not exist, create it:

```bash
docker exec fraud-postgres createdb -U frauduser frauddb_test
```

Configure the database password using the intentionally public local demonstration credential:

```bash
export DB_PASSWORD=localdevpassword
```

If the local PostgreSQL password has been overridden, supply the corresponding configured password instead.

Execute the complete backend test suite:

```bash
./mvnw clean test
```

Maven reports the number of tests executed, failures, errors and skipped tests.

Individual test classes can also be executed independently. For example:

```bash
./mvnw -Dtest=TransactionEvaluationServiceImplTest test
```

To execute the dead-letter replay security tests:

```bash
./mvnw -Dtest=DltReprocessingControllerSecurityTest test
```

### Code Coverage

JaCoCo is integrated into the Maven build to measure backend code coverage.

The JaCoCo agent collects coverage information during automated test execution, and the coverage report is generated during Maven's `verify` phase.

To execute the tests and generate the coverage report:

```bash
./mvnw clean verify
```

The generated HTML coverage report can be accessed at:

`target/site/jacoco/index.html`

The report provides instruction, branch, line, method and class coverage information.

Coverage reporting supplements functional testing by identifying areas of the codebase that may require additional test scenarios.

### Frontend Testing

The rule administration frontend includes automated tests covering:

- Rule definition construction.
- Nested condition group handling.
- Rule input validation.
- Hard and soft rule configuration.
- JSON payload generation.
- Fraud threshold validation and numeric boundaries, including unsafe integers.
- Mandatory change reasons.
- Fraud configuration API requests, responses and error handling, including conflicts.
- Administrator and viewer permissions.
- Dynamic threshold display and configuration history.
- Supporting frontend application logic.

Frontend testing is supplemented by TypeScript type checking, production build verification and manual integration testing against the backend and Keycloak.

#### Running Frontend Tests

Node.js version 22.12.0 or newer is required when running frontend tests directly outside Docker.

From the repository root:

```bash
cd frontend
npm ci
npm test
```

To perform TypeScript type checking:

```bash
npm run typecheck
```

To verify the production build:

```bash
npm run build
```

The frontend Docker build also incorporates automated testing and build verification.

Further frontend-specific instructions are provided in the [Frontend Documentation](frontend/README.md).

### End-to-End and Resilience Testing

Automated tests are supplemented by integration and manual end-to-end testing against running infrastructure.

These verification activities include:

- Authentication through Keycloak.
- Rule creation through the administration frontend.
- Transaction publication and consumption through Kafka.
- Fraud evaluation and PostgreSQL persistence.
- Duplicate transaction handling.
- Database unavailability and recovery.
- Dead-letter routing and controlled replay.
- Role-based access restrictions.
- Monitoring and health verification.
- Kubernetes development environment integration.

Detailed Kafka failure and recovery scenarios are documented in the [Kafka Resilience Testing Guide](docs/kafka-resilience-testing.md).

### Fraud Threshold Configuration Verification

The configurable fraud threshold was verified manually end to end in the local Docker Compose environment:

| Step | Result |
|---|---|
| 1 | The existing database was backed up before the schema change. |
| 2 | Hibernate created the configuration tables and the `fraud_threshold_applied` column. |
| 3 | 1,165 historical evaluations were backfilled with the threshold of 70. Reconciliation confirmed unchanged evaluation counts, flagged and unflagged counts and aggregate fraud scores. |
| 4 | The frontend rejected a zero threshold, fractional thresholds, unsafe integers and missing change reasons. |
| 5 | An administrator changed the threshold from 70 to 200. |
| 6 | `TXN-THRESHOLD-TEST-001` produced a score of 150 with an applied threshold of 200: not flagged, `BELOW_THRESHOLD`. |
| 7 | A viewer accessed the configuration and history without an update form. |
| 8 | The Create Rule tab displayed the updated threshold. |
| 9 | The administrator restored the threshold of 70, creating configuration version 3. |
| 10 | `TXN-THRESHOLD-TEST-002` produced a score of 150 with an applied threshold of 70: flagged, `SCORE_THRESHOLD_EXCEEDED`. |
| 11 | `TXN-THRESHOLD-TEST-001` retained its applied threshold of 200 and its original decision. |

The rebuilt frontend and Nginx images were also tested manually.

The configurable fraud threshold has not been verified in the Kubernetes development environment.

The automated test results and end-to-end verification activities provide complementary evidence of application correctness, security and resilience.

## Performance Testing

A Python-based performance testing framework was developed to assess the Fraud Rule Engine's ability to consume, evaluate and persist transactions under varying workloads.

The framework evaluates both processing performance and the integrity of transaction evaluation results.

### Testing Objectives

| Objective | Description |
|---|---|
| Completeness | Verify that published transactions are acknowledged, evaluated and persisted, including individual rule evaluation results. |
| Accuracy | Reconcile fraud scores, flagging decisions, rule matches, applied weights and rule versions against predetermined expected outcomes. |
| Validity | Identify duplicate or unexpected transactions, evaluations and individual rule results. |
| Timeliness | Measure publishing throughput, committed processing throughput and transaction latency. |

### Performance Testing Framework

The framework consists of two Python scripts:

| Script | Responsibility |
|---|---|
| `performance-tests/generate_transactions.py` | Generates synthetic transactions, establishes expected evaluation outcomes, publishes transactions to Kafka, records delivery acknowledgements and measures batch throughput. |
| `performance-tests/reconcile_results.py` | Reconciles expected outcomes against persisted PostgreSQL results, identifies discrepancies and calculates latency statistics. |

Each test run is assigned a unique identifier, allowing its transactions and evaluation results to be independently identified without resetting the database.

Database connections established by the performance testing scripts are configured as read-only.

### Testing Methodology

Performance testing was conducted on 26 November 2026 using the local Docker Compose environment on an Apple MacBook Air M2.

The testing configuration consisted of:

- One Fraud Rule Engine application instance.
- A single Kafka broker.
- Three transaction topic partitions assigned to a single consumer.
- PostgreSQL 17.
- Four active score-based fraud detection rules.
- A fraud score threshold of 70 (the tests predate the configurable threshold; 70 is the default configured value).
- Five deterministic synthetic transaction scenarios.
- Transaction batches of 10, 100 and 1,000 transactions.

Expected evaluation outcomes were established before transactions were published, allowing persisted results to be independently reconciled.

### Transaction Processing Results

| Metric | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Transactions published | 10 | 100 | 1,000 |
| Kafka acknowledgements | 10 | 100 | 1,000 |
| Completed evaluations | 10 | 100 | 1,000 |
| Completion rate | 100% | 100% | 100% |
| Flagged transactions | 8 | 80 | 800 |
| Unflagged transactions | 2 | 20 | 200 |
| Individual rule results | 40 | 400 | 4,000 |
| Reconciliation discrepancies | 0 | 0 | 0 |
| Reconciliation result | PASSED | PASSED | PASSED |

Across the three reported performance test runs, 1,110 transactions and 4,440 individual rule evaluation results were successfully reconciled without discrepancies.

The observed flagging rate of 80% reflects the deliberately constructed synthetic transaction scenarios and is not intended to represent a realistic banking fraud rate.

### Throughput Results

| Metric | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Publishing duration (seconds) | 0.658 | 0.567 | 0.583 |
| Publishing throughput (TPS) | 15.19 | 176.43 | 1,714.36 |
| Processing duration (seconds) | 1.701 | 1.255 | 6.323 |
| Committed processing throughput (TPS) | 5.88 | 79.69 | 158.16 |

TPS represents transactions per second.

Publishing throughput measures the rate at which transactions are published to and acknowledged by Kafka.

Committed processing throughput measures the rate at which transactions complete processing and their evaluation results become persisted in PostgreSQL, including publishing and database polling overhead.

The highest observed committed processing throughput was 158.16 transactions per second during the 1,000-transaction test.

### Latency Results

The following latency measurements were recorded during the 1,000-transaction performance test.

All measurements are expressed in milliseconds.

| Statistic | Ingestion Latency | Evaluation Latency | Decision Latency |
|---|---:|---:|---:|
| Minimum | 638.64 | 0.39 | 756.50 |
| Mean | 4,868.05 | 2.73 | 4,870.78 |
| Median | 5,273.80 | 0.61 | 5,274.75 |
| P95 | 6,120.49 | 4.95 | 6,121.04 |
| P99 | 6,194.35 | 9.67 | 6,194.89 |
| Maximum | 6,210.82 | 1,191.41 | 6,211.26 |

The latency measurements distinguish between:

- **Ingestion latency:** Time between transaction event creation and receipt by the Kafka listener.
- **Evaluation latency:** Time between receipt by the Kafka listener and determination of the fraud decision.
- **Decision latency:** Time between transaction event creation and determination of the fraud decision.

Decision latency excludes final evaluation result persistence and database transaction commit.

### Performance Findings

The performance tests identified the following observations:

- All three reported workloads completed without reconciliation discrepancies.
- Publishing throughput exceeded committed processing throughput, demonstrating the decoupling of transaction publication from evaluation.
- Observed committed processing throughput increased with transaction batch size.
- Ingestion latency accounted for the majority of decision latency during the 1,000-transaction workload.
- Post-test Kafka inspection confirmed zero outstanding consumer lag across all three transaction partitions.
- Both dead-letter topics had zero log-end offsets following performance testing.

An evaluation latency outlier of 1,191.41 milliseconds was observed during the 1,000-transaction test. The transaction was successfully evaluated and reconciled. The available evidence was insufficient to establish the root cause, and the outlier was retained in the reported statistics.

The results establish a performance baseline for the tested configuration rather than maximum sustainable processing capacity or production performance guarantees.

### Reproducing the Performance Tests

The performance testing framework is included in the repository under the `performance-tests/` directory.

Reproducing the reported results requires the documented rule configuration, including the expected rule identifiers, weights and version numbers.

A fresh installation does not automatically populate this exact rule configuration.

The detailed testing guide includes:

- Environment configuration and Python dependency installation.
- Required fraud rule definitions.
- Synthetic transaction scenarios.
- Expected evaluation outcomes.
- Transaction generation and reconciliation commands.
- Performance metric definitions.
- Detailed throughput and latency results.
- Kafka consumer lag and dead-letter verification.
- Performance analysis.

Refer to the [Performance Testing Guide](performance-tests/README.md) for complete execution instructions and detailed results.

## Monitoring and Observability

The Fraud Rule Engine incorporates monitoring and observability capabilities to provide visibility into application availability, transaction processing, fraud decisions, evaluation performance and resource utilisation.

The monitoring infrastructure uses Spring Boot Actuator, Micrometer, Prometheus and Grafana.

### Monitoring Architecture

```mermaid
flowchart LR
    A[Fraud Rule Engine] --> B[Micrometer]
    B --> C[Spring Boot Actuator]
    D[Prometheus] -->|Scrape metrics every 5 seconds| C
    E[Grafana] -->|Query metrics| D
    F[Application Operator] --> E
```

Micrometer records application and infrastructure metrics, which are exposed through the Spring Boot Actuator Prometheus endpoint.

Prometheus periodically collects and stores these metrics, while Grafana provides dashboard-based visualisation.

### Application Health Monitoring

Spring Boot Actuator provides application health monitoring through dedicated health endpoints.

| Endpoint | Purpose |
|---|---|
| `/livez` | Indicates whether the application is considered live. |
| `/readyz` | Indicates whether the application is considered ready. |
| `/actuator/health` | Provides overall application health status through the management interface. |
| `/actuator/prometheus` | Exposes application metrics in Prometheus format. |

The liveness and readiness endpoints are available through the application port, 8080.

The dedicated management interface operates on port 8082 and is accessible internally within the Docker Compose network.

A custom `FraudRuleHealthIndicator` is included in the application readiness health group.

The indicator attempts to retrieve active fraud rules from PostgreSQL and reports:

- `UP` when rule retrieval succeeds.
- `DOWN` when rule retrieval fails.

This provides an application-specific readiness check rather than relying solely on process availability.

The indicator verifies successful rule retrieval; it does not require active rules to exist or evaluate their correctness.

The Kubernetes development environment uses the application health endpoints for startup, liveness and readiness probes.

### Custom Application Metrics

The `FraudMetrics` component registers six custom application metrics through Micrometer.

| Micrometer Metric | Type | Description |
|---|---|---|
| `fraud.transactions.evaluated` | Counter | Successfully committed transaction evaluations. |
| `fraud.transactions.flagged` | Counter | Successfully committed flagged transactions. |
| `fraud.transactions.unflagged` | Counter | Successfully committed unflagged transactions. |
| `fraud.transactions.duplicates` | Counter | Identical duplicate transactions detected. |
| `fraud.dlt.records.received` | Counter | Dead-letter record deliveries received. |
| `fraud.evaluation.duration` | Timer | Duration measurements for successfully committed transaction evaluations. |

Successful evaluation metrics are recorded following successful database transaction commit, preventing rolled-back evaluations from being counted as successful processing outcomes.

The evaluation duration timer publishes histogram data, allowing percentile-based performance analysis through Prometheus.

The measured evaluation duration excludes Kafka queueing time and final database commit time. It should therefore not be interpreted as complete end-to-end transaction processing latency.

### Prometheus Configuration

Prometheus is configured to collect application metrics automatically.

| Configuration | Value |
|---|---|
| Job name | `fraud-rule-engine` |
| Scrape target | `fraud-engine:8082` |
| Metrics endpoint | `/actuator/prometheus` |
| Scrape interval | 5 seconds |
| Evaluation interval | 15 seconds |

The Prometheus configuration is stored at:

`monitoring/prometheus/prometheus.yml`

Prometheus is accessible in the local demonstration environment at:

http://localhost:9090

The configured application scrape target can be inspected through the Prometheus targets page:

http://localhost:9090/targets

### Grafana Dashboard

Grafana provides a preconfigured Fraud Rule Engine monitoring dashboard containing 13 visualisation panels.

The Prometheus datasource and dashboard are automatically provisioned when the local Docker Compose environment starts.

The dashboard is organised into three monitoring areas.

#### Fraud Monitoring

| Panel | Purpose |
|---|---|
| Evaluated | Displays successfully committed transaction evaluations. |
| Flagged | Displays successfully committed flagged transactions. |
| Unflagged | Displays successfully committed unflagged transactions. |
| Duplicates detected | Displays identical duplicate transaction detections. |
| DLT deliveries | Displays dead-letter record deliveries received. |
| Scrape availability | Indicates whether Prometheus can successfully collect application metrics. |
| Fraud decisions | Visualises the distribution of flagged and unflagged transactions. |
| Evaluation throughput | Displays evaluation and flagging rates over a five-minute window. |

#### Evaluation Performance

| Panel | Purpose |
|---|---|
| Average evaluation duration | Displays the average recorded evaluation duration. |
| Evaluation latency | Displays the rolling average and estimated 95th percentile evaluation duration. |

#### Application Resources

| Panel | Purpose |
|---|---|
| JVM heap | Displays used and committed JVM heap memory. |
| HikariCP connections | Displays active, idle and pending database connections. |
| Rule evaluation executor | Displays active threads, thread pool size and queued evaluation tasks. |

### Accessing the Monitoring Dashboard

Grafana is accessible at:

http://localhost:3000

Authenticate using the local demonstration credentials defined in `compose.yaml`.

The Fraud Rule Engine dashboard is provisioned within the Fraud Monitoring folder.

### Metric Interpretation

The monitoring metrics should be interpreted within the context of the application's instrumentation:

- Application counters represent activity over the application process lifecycle and may reset when the application restarts.
- Duplicate transaction detections and dead-letter deliveries represent observed events rather than necessarily unique transactions.
- Prometheus scrape availability indicates successful metric collection and is distinct from application readiness.
- Histogram-based percentile calculations provide estimated latency percentiles.
- Application evaluation duration metrics differ from the end-to-end latency measurements recorded by the performance testing framework.

PostgreSQL remains the authoritative source for persisted transaction evaluation results.

### Application Logging

Application logging supports operational troubleshooting and investigation of transaction processing outcomes.

Logging covers application startup, transaction processing, processing failures, fraud threshold configuration changes and conflicts, and controlled dead-letter replay operations. Completed evaluations log the fraud threshold applied.

Transaction identifiers support correlation of related processing events.

The production Spring Boot profile enables structured JSON console logging using the Logstash format.

Application logs can be inspected in the local Docker Compose environment using:

```bash
docker compose logs -f fraud-engine
```

### Monitoring Configuration

The monitoring configuration is maintained in the following directory:

```text
monitoring/
├── grafana/
│   ├── dashboards/
│   │   └── fraud-rule-engine-dashboard.json
│   └── provisioning/
│       ├── dashboards/
│       │   └── dashboard.yml
│       └── datasources/
│           └── prometheus.yml
└── prometheus/
    └── prometheus.yml
```


## Environment Configuration and Secrets Management

The Fraud Rule Engine separates application business logic from environment-specific configuration and credential management.

This allows the same application codebase and Docker image to be used across different environments without modifying Java business logic.

### Spring Boot Environment Profiles

The application supports three primary environment profiles.

| Profile | Purpose |
|---|---|
| `local` | Local development and demonstration using Docker Compose or direct application execution. |
| `dev` | Deployed development environment using Kubernetes and externally managed credentials. |
| `prod` | Production configuration profile requiring externally supplied connection settings and credentials. |

Configuration is maintained in the following files:

| Configuration File | Responsibility |
|---|---|
| `application.properties` | Shared application configuration. |
| `application-local.properties` | Local infrastructure connection defaults. |
| `application-dev.properties` | Externally supplied development environment configuration. |
| `application-prod.properties` | Externally supplied production environment configuration and structured console logging. |

The application defaults to the `local` profile when no active profile is explicitly specified.

Docker Compose explicitly activates the local profile, while the Kubernetes development Deployment activates the dev profile.

The active profile can be specified through the `SPRING_PROFILES_ACTIVE` environment variable.

### Local Development and Demonstration

The local Docker Compose environment is designed to allow the application to be evaluated without requiring an external secrets management service or manual credential provisioning.

The `compose.yaml` file provides intentionally public demonstration credentials and injects the required configuration into the application and infrastructure containers.

Docker Compose also overrides the local connection defaults with the appropriate internal container network addresses.

These credentials are provided exclusively for isolated local development and demonstration purposes and must not be reused in deployed environments.

Local credentials can optionally be overridden through environment variables or a `.env` file.

An example configuration file, `.env.example`, is included in the repository.

| Environment Variable | Purpose |
|---|---|
| `POSTGRES_PASSWORD` | PostgreSQL database password. |
| `KC_BOOTSTRAP_ADMIN_USERNAME` | Keycloak bootstrap administrator username. |
| `KC_BOOTSTRAP_ADMIN_PASSWORD` | Keycloak bootstrap administrator password. |
| `GRAFANA_ADMIN_PASSWORD` | Grafana administrator password. |

Docker Compose supplies the PostgreSQL password to the Fraud Rule Engine through the `DB_PASSWORD` environment variable.

An actual `.env` file is not required when using the default local demonstration configuration.

### Deployed Environment Configuration

The development and production profiles obtain their infrastructure connection settings and credentials externally.

| Environment Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Activates the appropriate Spring Boot environment profile. |
| `DB_URL` | PostgreSQL JDBC connection URL. |
| `DB_USERNAME` | PostgreSQL database username. |
| `DB_PASSWORD` | PostgreSQL database password. |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka broker connection addresses. |
| `JWT_ISSUER_URI` | Trusted OAuth 2.0 JWT issuer address. |

The database password is resolved through the shared application configuration.

The development and production profiles do not define fallback values for these externally supplied connection settings.

The production profile additionally enables structured JSON console logging using the Logstash format.

### External Secrets Management

The Kubernetes development environment demonstrates external secrets management using HashiCorp Vault and External Secrets Operator.

HashiCorp Vault acts as the external credential store, while External Secrets Operator retrieves authorized credentials and synchronizes them into Kubernetes Secrets.

Kubernetes subsequently injects the required credential values into application and infrastructure containers.

```mermaid
flowchart TD
    V[HashiCorp Vault]
    E[External Secrets Operator]
    D[Database Kubernetes Secret]
    K[Keycloak Kubernetes Secret]
    P[PostgreSQL]
    A[Fraud Rule Engine]
    I[Keycloak]

    E -->|Kubernetes authentication| V
    V -->|Authorized secret values| E
    E -->|Synchronize| D
    E -->|Synchronize| K
    D -->|Environment variables| P
    D -->|Environment variables| A
    K -->|Environment variables| I
```

The application does not require a Vault SDK, a Vault authentication token or a direct connection to Vault.

This separates application configuration from the underlying secrets management provider.

### Vault Secret Configuration

The following secret paths are used in the Kubernetes development environment.

| Secret | Vault Path |
|---|---|
| PostgreSQL credentials | `secret/fraud-engine/dev/database` |
| Keycloak bootstrap administrator credentials | `secret/fraud-engine/dev/keycloak` |

Credentials are generated during initial environment provisioning rather than being committed to the repository.

External Secrets Operator synchronizes these credentials into the following Kubernetes Secrets.

| Kubernetes Secret | Secret Keys |
|---|---|
| `fraud-engine-database-credentials` | `DB_USERNAME`, `DB_PASSWORD` |
| `fraud-engine-keycloak-credentials` | `KC_BOOTSTRAP_ADMIN_USERNAME`, `KC_BOOTSTRAP_ADMIN_PASSWORD` |

The PostgreSQL and Fraud Rule Engine workloads reference the same database credentials, while Keycloak references its dedicated bootstrap administrator credentials.

### Authentication and Access Control

External Secrets Operator authenticates with Vault using Kubernetes service account authentication.

The authentication configuration restricts access through:

- A dedicated Kubernetes service account.
- A designated development namespace.
- A specified authentication token audience.
- A Vault authentication role.
- A read-only Vault access policy restricted to the designated development secret paths.

The development identity is not granted access to production secret paths.

During integration testing, access to the development database secret was verified, and access to a production database secret path was confirmed as denied.

No actual production credentials were provisioned.

### Secret Synchronization

External Secrets Operator is configured to synchronize secret values from Vault at one-minute intervals.

Automatic synchronization was verified by updating a database secret in Vault and confirming that the corresponding Kubernetes Secret was updated without manual recreation.

Secret synchronization is distinct from complete credential rotation.

Updating a Kubernetes Secret does not automatically update environment variables within an existing running container. A controlled workload restart or supported credential reload mechanism is required.

Similarly, updating externally managed database credentials does not automatically change the password of an existing PostgreSQL database user.

Credential rotation must therefore coordinate changes to the underlying service credentials, Vault secret values and dependent workloads.

### Repository Credential Protection

The repository excludes local environment files, private key files, database backups and other designated sensitive or generated artifacts through `.gitignore`.

The committed `.env.example` file contains configuration placeholders.

Generated Kubernetes Secret resources, deployed environment credentials and authentication tokens are not intended to be committed to version control.

Gitleaks was used to scan the repository working files and Git history for potential credential exposure.

The scans performed on 28 November 2026 reported no detected leaks.

Automated secret scanning provides an additional verification control but does not guarantee the absence of sensitive information.

### Deployment Scope

The Kubernetes development environment demonstrates environment-specific configuration, external credential storage, restricted secret access and automated secret synchronization.

Vault runs in development mode for this isolated demonstration.

The production Spring Boot profile supports externally supplied configuration and credentials, but an actual production environment has not been provisioned.

For complete Vault configuration, External Secrets Operator installation, Kubernetes deployment and credential management instructions, refer to the [Kubernetes Development Environment Guide](kubernetes/README.md).


## Kubernetes Deployment

In addition to the local Docker Compose environment, the Fraud Rule Engine supports a Kubernetes-based development environment.

The Kubernetes implementation demonstrates container orchestration, persistent storage, service discovery, application health probes, environment-specific configuration and external secrets management.

The environment was implemented and tested using Docker Desktop Kubernetes.

### Kubernetes Architecture

```mermaid
flowchart TD
    Producer[External Transaction Producer]
    Client[Authenticated API Client]

    subgraph Kubernetes Cluster
        Vault[HashiCorp Vault]
        ESO[External Secrets Operator]
        Secrets[Kubernetes Secrets]

        subgraph fraud-engine-dev Namespace
            Engine[Fraud Rule Engine Deployment]
            Kafka[Kafka StatefulSet]
            DB[PostgreSQL StatefulSet]
            KC[Keycloak Deployment]
            Job[Kafka Initialization Job]
            DBStorage[(PostgreSQL Persistent Storage)]
            KafkaStorage[(Kafka Persistent Storage)]
        end

        Vault --> ESO
        ESO --> Secrets
        Secrets --> Engine
        Secrets --> DB
        Secrets --> KC

        Job --> Kafka
        Kafka --> Engine
        Engine --> DB
        Engine --> KC

        DB --> DBStorage
        Kafka --> KafkaStorage
    end

    Producer --> Kafka
    Client --> Engine
    Client --> KC
```

### Kubernetes Resources

| Component | Kubernetes Resources |
|---|---|
| Fraud Rule Engine | Deployment and Service |
| PostgreSQL | StatefulSet, Service and PersistentVolumeClaim |
| Kafka | StatefulSet, Service and PersistentVolumeClaim |
| Kafka topic initialization | ConfigMap and Job |
| Keycloak | Deployment, Service and ConfigMap |
| HashiCorp Vault | Helm-managed installation |
| External Secrets Operator | Helm-managed installation |
| External secret authentication | ServiceAccount and SecretStore |
| Secret synchronization | ExternalSecret |

Application and infrastructure workloads are deployed within the dedicated `fraud-engine-dev` namespace.

PostgreSQL and Kafka use persistent volume claims to preserve their stored data independently of individual pod lifecycles.

Kafka topics are initialized through a dedicated Kubernetes Job.

The Fraud Rule Engine Deployment activates the Spring Boot `dev` profile and receives externally managed credentials through Kubernetes Secrets.

### Application Health Probes

The Fraud Rule Engine Deployment defines three Kubernetes health probes.

| Probe | Endpoint | Purpose |
|---|---|---|
| Startup | `/readyz` | Allows the application sufficient time to initialize. |
| Liveness | `/livez` | Detects application liveness failures. |
| Readiness | `/readyz` | Determines whether the application is ready to receive service traffic. |

All three probes use application port 8080.

The readiness health group includes the custom fraud rule health indicator, which verifies that active fraud rules can be retrieved successfully.

### Deployment Verification

End-to-end integration testing was performed on 28 November 2026.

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

These tests verified the primary application processing flow within the Kubernetes development environment, including integration with externally managed credentials.

### Deployment Scope

The Kubernetes implementation is intended to demonstrate a deployed development environment rather than a complete production platform.

The environment includes the Fraud Rule Engine, PostgreSQL, Kafka, Keycloak, HashiCorp Vault and External Secrets Operator.

The rule administration frontend, Prometheus and Grafana remain available through the local Docker Compose environment and are not deployed as part of the Kubernetes demonstration.

The configurable fraud threshold has been verified in the local Docker Compose environment only. Its deployment in the Kubernetes development environment has not been verified.

### Deployment Instructions

The complete Kubernetes deployment procedure is documented in the dedicated [Kubernetes Development Environment Guide](kubernetes/README.md).

The guide covers:

- Environment prerequisites and tested software versions.
- Kubernetes cluster preparation.
- HashiCorp Vault installation and configuration.
- External Secrets Operator installation and secret synchronization.
- PostgreSQL, Kafka and Keycloak deployment.
- Application image creation and deployment.
- Application health verification.
- End-to-end integration testing.
- Credential management.
- Environment maintenance, troubleshooting and cleanup.

The local Docker Compose and Kubernetes environments maintain separate database and Kafka storage.

## AI Assistance Disclosure

AI-assisted development tools, specifically OpenAI's ChatGPT and Anthropic's Claude, were used extensively throughout the development of the Fraud Rule Engine.

### AI-Generated Implementations

The entire rule administration frontend was generated by Claude, based on requirements, functional specifications and constraints defined by the project author. This includes the Fraud Configuration tab and the dynamic threshold display in the Create Rule tab. The generated frontend was subsequently reviewed, integrated with the backend and subjected to automated and manual testing.

Other AI-generated implementations include:

| Component | AI Tool |
|---|---|
| Country and Currency enum creations | Claude |
| Python performance testing scripts | ChatGPT |
| Python results reconciliation scripts | ChatGPT |
| Fraud Configuration frontend tab, frontend configuration API client, validation and tests, and the related nginx proxy configuration | Claude |
| Fraud configuration backend test suites (request deserialisation and validation, REST API and security integration, service and exception handler tests) | Claude |
| OpenAPI documentation of the fraud configuration endpoints and the JSON HTTP 409 configuration conflict response | Claude |
| 64-bit cumulative fraud score overflow correction, implemented to the project author's specification | Claude |

### AI-Assisted Development

ChatGPT provided substantial development and implementation assistance in the following areas:

- Unit and integration test development.
- Keycloak configuration and integration.
- OAuth 2.0 authentication and role-based access control.
- Docker containerisation and Docker Compose configuration.
- Kubernetes architecture, configuration and deployment.
- External secrets management using HashiCorp Vault and External Secrets Operator.
- Application monitoring using Micrometer, Prometheus and Grafana.
- Performance testing methodology, execution and results analysis.
- Application logging and structured logging configuration.
- Technical research and architectural design.
- Implementation, debugging and code review.
- Technical documentation.

For the configurable fraud threshold feature, ChatGPT provided assistance with:

- Backend architecture.
- JPA entities, repositories and DTOs.
- The fraud configuration service implementation.
- Startup initialisation of the default configuration.
- Integration of the configured threshold into transaction evaluation.
- Strict JSON deserialisers for whole-number values.
- Exception handling.
- The testing strategy.
- The historical database backfill of applied thresholds.

Claude, used through Claude Code, provided development assistance in the following areas:

- Extension of the rule evaluation, rule validation, transaction evaluation and transaction service unit tests.
- Investigation of the Hibernate JSONB dirty-checking defect that caused unexpected rule version increments and optimistic locking failures.
- Review of the configurable fraud threshold implementation and identification of defects in its OpenAPI documentation and concurrency test.
- Documentation of the configurable fraud threshold feature.

### Review and Verification

AI-generated and AI-assisted implementations were incorporated into an iterative development process involving requirements definition, technical research, implementation, review, debugging and testing.

The project author participated in architectural and implementation decisions, executed automated and manual tests, investigated unexpected behaviour and verified application functionality through database queries, API requests, Kafka transaction processing and infrastructure integration testing.

This disclosure identifies the significant areas of AI involvement to provide transparency regarding the project's development process.