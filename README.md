# Multi-Agent Shopping Assistant

A Swarm-style multi-agent shopping chatbot built with **Spring Boot 4.1**, **Spring AI 2.0.1**, **Amazon Bedrock**, **Amazon DynamoDB**, **Amazon OpenSearch**, and a **Vue 3 + TypeScript** streaming SPA. Designed for Java/Spring engineers building authenticated, tool-calling AI assistants with bounded agent handoffs, atomic inventory/order state, and real-time SSE responses.

![Demo](media/demo.gif)

---

## Key Features

- **LLM Routing & Bounded Handoffs**: Classifies initial user intent across `Product`, `Sales`, and `Refunds` agents (`AgentRouting`) and caps mid-conversation transfers (`app.agents.max-handoffs`) to prevent infinite loops.
- **Real-Time SSE Streaming**: `POST /api/chat/sessions/{id}/stream` streams `agent`, `token`, `pending-action`, `done`, and `error` events over Server-Sent Events, persisting transcripts on completion or cancellation and generating session titles asynchronously.
- **Semantic & Filtered Product Search**: Searches 1,000 catalogue items in Amazon OpenSearch using Amazon Bedrock Titan embeddings (`1024` dimensions) with optional exact `category` filtering and similarity thresholds.
- **Two-Step Confirmed Commerce & Refund Policy**:
  - `prepareOrder` / `confirmOrder` creates a 600s single-use `PendingAction` token, atomically decrements stock in DynamoDB (`available >= :qty`), and optionally creates an idempotent Stripe Checkout session.
  - `prepareRefund` / `confirmRefund` enforces `RefundPolicy` (30-day window, allowed reasons, ownership, no double refunds, optional restock) and `OrderStateMachine` transitions.
- **Transactional Notification Outbox**: `NotifyCustomer` enqueues email/SMS jobs into `NotificationOutbox` (never returning raw PII to the LLM); `NotificationOutboxWorker` delivers via AWS SES/SNS with exponential-backoff retries.
- **Zero-Trust Security & Sanitised UI**: OIDC login (`401` JSON on `/api/**`), per-user session ownership (`404` on cross-user access), `ToolContext`-bound identity, Bucket4j per-user rate limiting (`429` + `Retry-After`), CSRF + CSP headers, and DOMPurify-sanitised Markdown in a responsive, accessible Vue 3 SPA.

---

## System Architecture & End-to-End Flow

### High-Level Architecture

```mermaid
flowchart LR
    UI["Vue 3 + TypeScript SPA<br/>(DOMPurify · SSE · XSRF)"] -->|OIDC + HTTPS| Sec["Spring Security<br/>(OIDC · CSRF · CSP · Bucket4j)"]
    Sec --> API["Spring Boot 4.1 Controllers"]
    API --> Orch["AgentOrchestrator<br/>(Bounded Handoffs · MDC)"]
    Orch --> Bedrock["Amazon Bedrock<br/>(Converse & Titan Embeddings)"]
    Orch --> Tools["ProductSearch · OrderItem<br/>RefundItem · NotifyCustomer"]
    Tools --> OS["Amazon OpenSearch<br/>(VectorStore)"]
    Tools --> DDB["Amazon DynamoDB<br/>(9 Tables · Conditional Writes)"]
    API --> Stripe["Stripe Checkout & Webhook<br/>(Optional)"]
    Outbox["NotificationOutboxWorker"] --> SES["AWS SES / SNS<br/>(Optional)"]
```

### Request & Streaming Flow

```mermaid
sequenceDiagram
    participant U as Browser (Vue 3)
    participant C as MultiAgentController
    participant O as AgentOrchestrator
    participant B as Amazon Bedrock
    participant D as DynamoDB / OpenSearch

    U->>C: POST /api/chat/sessions/{id}/stream?input=...
    C->>C: Check Bucket4j rate limit & session ownership
    C->>O: streamUserInput(input, sessionId, userId, tenantId)
    O->>B: Route first turn & generate title async
    O-->>U: SSE event: agent
    O->>B: ChatClient.stream() with ToolContext(userId, tenantId)
    B->>D: Execute @Tool (ProductSearch / prepareOrder / prepareRefund)
    B-->>O: Token deltas
    O-->>U: SSE event: token (delta)
    O->>D: Persist ChatTranscript & update session preview
    O-->>U: SSE event: pending-action (if confirmation token issued)
    O-->>U: SSE event: done (ChatReply)
```

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 17, Spring Boot 4.1.0, Spring AI 2.0.1, Spring Security, Spring OAuth2 Client, Spring Boot Actuator, Bucket4j 8.23.0 |
| **AI / ML** | Amazon Bedrock Converse (`amazon.nova-lite-v1:0`), Amazon Bedrock Titan Embeddings (`amazon.titan-embed-text-v2:0`), Amazon OpenSearch Vector Store |
| **Data & Cloud** | AWS SDK v2 (`dynamodb`, `dynamodb-enhanced`, `ses`, `sns`), Stripe Java SDK 34.2.0, AWS CloudFormation |
| **Frontend** | Vue 3.5, TypeScript 5.7, Vite 6.1, `marked` 15.0, `dompurify` 3.2, Vitest 3.0 |
| **DevOps & CI** | `frontend-maven-plugin` 1.15.1, Multi-stage non-root Docker, GitHub Actions (CI, Deploy via AWS OIDC, CodeQL), Dependabot |

---

## Project Structure

```text
.
├── .github/workflows/          # CI, CodeQL, and AWS OIDC deploy workflows
├── docs/                       # Architecture, operations, and migration docs
├── frontend/                   # Vite + Vue 3 + TypeScript SPA and Vitest tests
│   └── src/
│       ├── api/client.ts       # OIDC 401 redirect, XSRF, and SSE stream parser
│       ├── components/         # DOMPurify-sanitised SafeMarkdown component
│       └── utils/markdown.ts   # Marked + DOMPurify allow-list configuration
├── infra/
│   └── template.yaml           # CloudFormation stack (DynamoDB, OpenSearch, ECS, IAM)
├── src/main/java/com/cosmos/multiagent/
│   ├── agent/                  # AgentRegistry, orchestrator, routing, DynamoDB memory/transcript
│   ├── api/                    # REST controllers, Order/Refund/Customer/Session services, @Tools
│   ├── config/AppProperties.java # Validated @ConfigurationProperties("app")
│   ├── notifications/          # Outbox entity, @Scheduled worker, AWS SES/SNS & NoOp services
│   ├── payments/               # PaymentGateway, Stripe implementation, webhook controller
│   ├── repository/             # DynamoDB beans & repositories (Product, Inventory, Order, Customer)
│   ├── security/               # SecurityConfig, OIDC/demo auth, ownership, Bucket4j, PendingAction
│   └── seed/SeedDataRunner.java # Idempotent @Profile("seed") product & stock loader
├── src/main/resources/
│   ├── prompts/                # Externalised product.txt, sales.txt, refunds.txt prompts
│   └── application*.properties* # Config templates and dev/seed profiles
├── Dockerfile                  # Multi-stage Maven + non-root Temurin 17 JRE image
└── pom.xml                     # Maven build, Spring AI 2.0.1 BOM, frontend-maven-plugin
```

---

## Getting Started (Local Setup)

### Prerequisites
- **Java 17** (Temurin 17+)
- **Node.js 24+** and **npm 11+** (also downloaded automatically by `frontend-maven-plugin` during `mvn verify`)
- **AWS credentials** (`aws sso login` or `~/.aws/credentials`) with Bedrock model access, DynamoDB, and OpenSearch

### Steps
1. **Clone and create local configuration files**:
   ```bash
   git clone https://github.com/Abhishek-Sirugudu/multi-agent-spring.git
   cd multi-agent-spring
   cp .env.example .env
   cp src/main/resources/application.properties.example src/main/resources/application-local.properties
   ```
2. **Deploy AWS infrastructure** (or point `DYNAMODB_ENDPOINT` / `OPENSEARCH_HOST` at local services):
   ```bash
   aws cloudformation deploy \
     --template-file infra/template.yaml \
     --stack-name multiagent-spring-ai-dev \
     --capabilities CAPABILITY_NAMED_IAM \
     --parameter-overrides EnvironmentName=dev
   ```
3. **Seed product catalogue and initial inventory** (idempotent):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=seed,local
   ```
4. **Run the application** (use `dev` profile to enable Swagger UI locally):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=dev,local
   ```
5. **Run all tests and build the production JAR** (compiles frontend + runs Vitest/JUnit):
   ```bash
   cd frontend && npm ci && npm test
   cd .. && mvn -B -ntp clean verify
   ```

### Environment Variables

| Variable | Description | Required? | Example |
| --- | --- | --- | --- |
| `AWS_REGION` | AWS region for Bedrock, DynamoDB, OpenSearch, SES/SNS | Yes | `us-east-1` |
| `BEDROCK_CHAT_MODEL` | Bedrock Converse chat model ID | No (default `amazon.nova-lite-v1:0`) | `amazon.nova-lite-v1:0` |
| `BEDROCK_EMBEDDING_MODEL` | Bedrock Titan embedding model ID | No (default `amazon.titan-embed-text-v2:0`) | `amazon.titan-embed-text-v2:0` |
| `OPENSEARCH_HOST` | OpenSearch endpoint host | Yes (for RAG) | `search-domain.us-east-1.es.amazonaws.com` |
| `OPENSEARCH_SERVICE_NAME` | AWS OpenSearch service name (`es` or `aoss`) | No (default `es`) | `es` |
| `DYNAMODB_ENDPOINT` | Local DynamoDB endpoint override | No | `http://localhost:8000` |
| `APP_VECTOR_DIMENSIONS` | Embedding vector size (validated at startup) | No (default `1024`) | `1024` |
| `OIDC_ISSUER_URI` | OIDC issuer URL (e.g., Cognito or Entra ID) | Yes (unless demo mode) | `https://cognito-idp.us-east-1.amazonaws.com/pool` |
| `OIDC_CLIENT_ID` | OIDC client ID | Yes (unless demo mode) | `your-client-id` |
| `OIDC_CLIENT_SECRET` | OIDC client secret | Yes (unless demo mode) | `your-client-secret` |
| `SESSION_COOKIE_SECURE` | Mark session cookie `Secure` (`false` for HTTP localhost) | No (default `true`) | `false` |
| `APP_SECURITY_ANONYMOUS_DEMO` | Cookie-based local demo auth (blocked on `prod` profile) | No (default `false`) | `true` |
| `PAYMENTS_PROVIDER` | Payment backend (`none` or `stripe`) | No (default `none`) | `none` |
| `STRIPE_SECRET_KEY` | Stripe API secret key (required if `PAYMENTS_PROVIDER=stripe`) | Conditional | `sk_test_...` |
| `STRIPE_WEBHOOK_SECRET` | Stripe webhook signing secret | Conditional | `whsec_...` |
| `STRIPE_SUCCESS_URL` / `STRIPE_CANCEL_URL` | Stripe Checkout redirect URLs | No | `http://localhost:8080/payment/success` |
| `NOTIFICATIONS_PROVIDER` | Notification backend (`none` or `aws`) | No (default `none`) | `none` |
| `SES_FROM_ADDRESS` | Verified SES sender email (required if `NOTIFICATIONS_PROVIDER=aws`) | Conditional | `no-reply@example.com` |

---

## API Endpoints

| Method | Route | Purpose |
| --- | --- | --- |
| `POST` | `/api/chat/sessions` | Create a new chat session for the authenticated user |
| `GET` | `/api/chat/sessions` | List the authenticated user's sessions with preview and timestamp |
| `GET` | `/api/chat/sessions/{id}/messages?lastN=50` | Fetch ordered transcript messages for an owned session |
| `POST` | `/api/chat/sessions/{id}/completion?input=...` | Synchronous agent turn returning `ChatReply` (rate-limited) |
| `POST` | `/api/chat/sessions/{id}/stream?input=...` | Streaming SSE turn (`agent`, `token`, `pending-action`, `done`, `error`) |
| `DELETE` | `/api/chat/sessions/{id}` | Delete transcript, LLM memory, and session document |
| `GET` / `PUT` | `/api/profile` | Read or update E.164 phone number and notification preference |
| `POST` | `/api/payments/stripe/webhook` | Signature-verified, idempotent Stripe Checkout webhook |
| `GET` | `/actuator/health/**`, `/actuator/info` | Public liveness/readiness probes and app metadata |
