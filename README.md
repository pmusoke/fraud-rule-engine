# Fraud Rule Engine
## Project Overview
The Fraud Rule Engine is an event-driven backend service designed to identify financial transactions which are potentially fraudulent, with the use of configurable, score based rules. 

The application consumes transactions events through Apache Kafka, and then evaluates them against active fraud detection rules. Transactions are flagged when they meet the criteria of a hard rule or when their accumulated fraud score is equal to or greater than a predefined threshold. 

The service supports dynamic rule configuration, nested logical conditions, concurrent rule evaluation and historical rule versioning without changes to the application source code needing to take place when fraud detection rules are amended. 

Transaction evaluation results are stored in PostgreSQL, allowing for traceability into the rules applied and the reasoning behind each fraud detection decision. 

The application is build in Java and Spring Boot, secured using OAuth 2.0 with Keycloak and containerised using Docker.


## Problem Statement
Financial institutions process large volumes of transactions that need to be assessed for potentially fraudulent activity. Fraud detection requirements may change over time as new fraud patterns arise and business requirements thus, evolve. 

A fraud detection service has to address several challenges:

- Rule flexibility: Fraud detection rules should be configurable without needing to make changes to the source code or application redeployment
- Completeness: Transactions shouldn't be lost or omitted from evaluation as a result of application failures or processing interruptions
- Timeliness: Transactions should be evaluated efficiently, especially when theres high transaction volumes
- Accuracy: Rules must be validated before activation to reduce the risk of incorrect or invalid rule configurations
- Duplicate processing: Repeated delivery of the same transaction should not cause duplicate evaluations
- Traceability: Historical evaluation results need to be explainable even when fraud detection rules are subsequently changed
- Resilience: Failed transaction evens should be identifiable and recoverable where appropriate
- Security: Access to rule management functionality and transaction evaluation results should be restricted to authorised users and systems. 

The Fraud Rule Engine addresses these challenges through configurable rule definitions, asynchronous event processing, persistent evaluation results, rule versioning, duplicate detection, failure handling and role-based access control. 


## Key Features

### Dynamic Rule Management
- Create, retrieve and update fraud detection rules through REST API endpoints
- Configure rules without changing the application's source code or redeploying the service
- Support nested conditions using AND and OR logical operators
- Validate rule definitions, including supported transaction fields, comparison operators and value types. 

### Score-Based Fraud Detection
- Support hard rules which immediately qualify a transaction for flagging
- Support weighted soft rules that contribbute towards an accumulated fraud score.
- Flag transactions when the accumulated score is equal to or greater than the configured evaluation threshold
- Evaluate multiple active rules concurrently

### Event-Driven Transaction Processing
- Consume transaction events asynchronously through Apache Kafka
- Validate incoming transaction data before evaluation
- Detect duplicate transactions and conflicting transaction submissions
- Support retry mechanisms, dead-letter topics and controlled replays for failed events which are eligible

### Data integrity and Traceability
- Persists transactions, evaluation results and individual rule outcomes in PostgreSQL
- Maintain historical versions of fraud detection rules. 
- Preserve rule configuration snapshots at the time of evaluation
- Use database constraints and transactional persistence to maintain data integrity
- Retrieve evaluation summaries and detailed individual rule results through REST API endpoints

### Authentication and Authorisation
- Secure protected API endpoints using OAuth 2.0 and JWT authentication.
- Support Authorisation Code Flow with PKCE for human users
- Support Client Credentials Flow for system-to-system communication.
- Restrict functionality through role-based access control 

### Deployment and Logging
- Containerise the application via the use of a multi-stage Docker build
- Orchestrate the application, PostgreSQL, Kafka and Keycloak using Docker Compose
- Initialise required Kafka topics automatically
- Externalise sensitive configuration through environmental variables.
- Support structured logging for transaction processing, rule management and failure handling. 







