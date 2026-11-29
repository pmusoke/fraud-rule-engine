# Fraud Rule Engine
## Project Overview
## Project Overview

The Fraud Rule Engine is an event-driven backend service designed to identify potentially fraudulent financial transactions through configurable, score-based rules.

The application consumes transaction events through Apache Kafka and evaluates them against active fraud detection rules. Transactions are flagged when they satisfy a hard rule or when their accumulated fraud score is equal to or greater than a predefined threshold.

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
- Support weighted soft rules that contribute towards an accumulated fraud score.
- Flag transactions when the accumulated fraud score is equal to or greater than the predefined threshold of 70.
- Evaluate multiple active rules concurrently.
- Use 64-bit cumulative fraud scores to prevent integer overflow when aggregating individual rule weights.
- Record the reason behind each fraud detection decision.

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
        Kafka --> Consumer
        Consumer --> Engine
        Engine -->|"Retrieve active rules"| DB
        Engine -->|"Persist evaluation results"| DB
        Consumer -->|"Failed events"| DLT
        Prom -->|"Scrape metrics"| API
        Graf -->|"Query metrics"| Prom
    end

    Admin --> UI
    Bank -->|"Transaction events"| Kafka
```

### Architectural Components

| Component | Responsibility |
|---|---|
| External Banking System | Publishes financial transaction events to Kafka. Transaction generation and publication by upstream banking systems are outside the scope of the fraud rule engine. |
| Apache Kafka | Provides asynchronous transaction ingestion and decouples upstream transaction producers from the fraud evaluation service. |
| Kafka Consumer | Receives transaction events and initiates transaction processing. |
| Fraud Rule Engine | Evaluates transactions against active fraud detection rules, calculates fraud scores and determines whether transactions should be flagged. |
| REST API | Exposes endpoints for rule management, evaluation retrieval and controlled replay of eligible failed transaction events. |
| PostgreSQL | Stores fraud detection rules, historical rule versions, transactions, evaluation results and individual rule outcomes. |
| Keycloak | Provides identity management, authentication and role-based authorisation. |
| Rule Administration Frontend | Provides a web-based interface for authorised users to construct and submit fraud detection rules. |
| Dead-Letter Topics | Retain failed or invalid transaction events for investigation and controlled recovery where appropriate. |
| Prometheus | Collects application metrics exposed through Spring Boot Actuator. |
| Grafana | Visualises application metrics through a provisioned monitoring dashboard. |

### Architectural Design Decisions

- **Asynchronous processing:** Kafka decouples transaction producers from the fraud evaluation service, allowing transactions to be processed independently of the originating system.
- **Separation of rules from application code:** Fraud detection rules are stored in PostgreSQL and can be amended without requiring application redeployment.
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

5. **Rule retrieval:** Active fraud detection rules are obtained from PostgreSQL.

6. **Concurrent rule evaluation:** Active rules are evaluated concurrently against the transaction. Nested logical conditions are evaluated recursively.

7. **Fraud score calculation:** The weights of matching soft rules are accumulated using a 64-bit fraud score. Matching hard rules are identified independently of the accumulated score.

8. **Fraud decision:** The transaction is flagged if a hard rule matches or if the accumulated fraud score is equal to or greater than the predefined threshold of 70.

9. **Result persistence:** The transaction evaluation, fraud score, flagging decision, decision reason and individual rule outcomes are stored in PostgreSQL. Rule snapshots and version references preserve the historical evaluation context.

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
    G["Retrieve Active Rules"]
    H["Concurrent Rule Evaluation"]
    I["Aggregate Fraud Score"]
    J{"Hard Rule Matched?"}
    K{"Fraud Score >= 70?"}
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
| SOFT | A matching rule contributes its assigned weight towards the accumulated fraud score. | Positive integer |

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
- Positive weights for soft rules.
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

The predefined fraud score threshold is 70. In this example, the transaction is flagged because the accumulated score is equal to the threshold.

Individual soft rule weights are represented using 32-bit integers, while cumulative fraud scores are calculated and persisted using 64-bit integers. This prevents integer overflow when multiple high-weight rules contribute towards the accumulated score.

### Fraud Decision Logic

The final fraud decision follows the following order of precedence:

| Condition | Flagged | Decision Reason |
|---|---|---|
| At least one hard rule matches | Yes | `HARD_RULE_MATCH` |
| No hard rule matches and fraud score is greater than or equal to 70 | Yes | `SCORE_THRESHOLD_EXCEEDED` |
| No hard rule matches and fraud score is below 70 | No | `BELOW_THRESHOLD` |

A matching hard rule takes precedence over the accumulated soft rule score. However, individual rule evaluation outcomes and the accumulated soft rule score are still retained.

The fraud decision, score, individual rule outcomes, rule configuration snapshots and rule version references are stored so that subsequent investigation and historical traceability can be supported.

## Database Design and Rule Versioning

The Fraud Rule Engine uses PostgreSQL to persist fraud detection rules, financial transactions, evaluation results, historical rule versions and dead-letter replay records.

The database design separates rule configuration from transaction processing and evaluation results, allowing historical fraud decisions to remain traceable even when fraud detection rules are subsequently amended.

### Database Tables

| Table | Responsibility |
|---|---|
| `rules` | Stores current fraud detection rule definitions, metadata, activation status and condition structures. |
| `rule_versions` | Maintains historical rule configurations and associated audit information. |
| `transactions` | Stores financial transactions and their evaluation status. |
| `transaction_evaluations` | Stores accumulated fraud scores, flagging decisions and decision reasons. |
| `evaluation_rule_results` | Stores individual rule evaluation outcomes, applied weights, rule snapshots and version references. |
| `dlt_replay_requests` | Stores records associated with controlled dead-letter event replay requests. |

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

The historical Flyway migrations do not independently reconstruct the latest application schema. They are retained as historical migration artefacts rather than as a complete migration path for the current application.

Database schema changes should be assessed and tested against existing data before being applied to persistent environments.

## Database Design and Rule Versioning

The Fraud Rule Engine uses PostgreSQL to store fraud detection rules, financial transactions, evaluation results, historical rule versions and dead-letter replay records.

The database design separates rule configuration from transaction processing and evaluation results, allowing historical fraud decisions to remain traceable even when fraud detection rules are subsequently changed.

### Database Tables

| Table | Responsibility |
|---|---|
| `rules` | Stores current fraud detection rule definitions, metadata, activation status and condition structures. |
| `rule_versions` | Maintains historical rule configurations and associated audit information. |
| `transactions` | Stores financial transactions and their evaluation status. |
| `transaction_evaluations` | Stores accumulated fraud scores, flagging decisions and decision reasons. |
| `evaluation_rule_results` | Stores individual rule evaluation outcomes, applied weights, rule snapshots and version references. |
| `dlt_replay_requests` | Stores records associated with controlled dead-letter event replay requests. |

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

The human-user roles include:

| Role | Intended Responsibility |
|---|---|
| `RULE_ADMIN` | Administration and configuration of fraud detection rules. |
| `FRAUD_ANALYST` | Investigation and analysis of fraud detection results. |
| `RULE_VIEWER` | Read-only access to permitted rule information. |

Authorisation is enforced by the backend rather than relying solely on restrictions implemented within the frontend.

Unauthenticated requests to protected endpoints are rejected, while authenticated requests without the required permissions are denied.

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
    te.flagged,
    te.decision_reason
FROM transactions t
JOIN transaction_evaluations te
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-DEMO-001';
```

For a fresh installation containing only the demonstration hard rule, the expected result is:

| Transaction ID | Amount | Currency | Fraud Score | Flagged | Decision Reason |
|---|---:|---|---:|---|---|
| TXN-DEMO-001 | 30000.0000 | ZAR | 0 | true | HARD_RULE_MATCH |

The fraud score is zero because hard rules do not contribute weighted points. The transaction is nevertheless flagged because the hard rule matched.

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