# Multi-Agent Shopping Assistant

> **Production-hardened Swarm-style multi-agent AI commerce platform** built with **Spring Boot 4.1**, **Spring AI 2.0.1**, **Amazon Bedrock** (Converse + Titan Embeddings), **Amazon DynamoDB**, **Amazon OpenSearch**, and a **Vue 3 + TypeScript** streaming SPA.

[![CI](https://github.com/Abhishek-Sirugudu/multi-agent-spring/actions/workflows/ci.yml/badge.svg)](https://github.com/Abhishek-Sirugudu/multi-agent-spring/actions/workflows/ci.yml)
[![CodeQL](https://github.com/Abhishek-Sirugudu/multi-agent-spring/actions/workflows/codeql.yml/badge.svg)](https://github.com/Abhishek-Sirugudu/multi-agent-spring/actions/workflows/codeql.yml)
![Java 17](https://img.shields.io/badge/Java-17-orange)
![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen)
![Spring AI 2.0.1](https://img.shields.io/badge/Spring%20AI-2.0.1-blue)

---

## Why This Project Matters (Engineering Impact)

Most LLM agent demos stop at a single prompt loop with mocked data and unauthenticated endpoints. This project demonstrates how to take a multi-agent Swarm architecture and harden it end-to-end for real-world cloud deployment:

| Area | What Was Hardened | Concrete Impact |
| --- | --- | --- |
| **Multi-Agent Orchestration** | Validated LLM router, bounded handoffs (`maxHandoffs`), async title generation, separated `ChatTranscript` vs. windowed `ChatMemory` | Eliminates infinite handoff loops, NPEs on unknown routes, and blocking first-turn latency |
| **Zero-Trust Security** | OIDC login (`401` JSON on `/api/**`), per-user session ownership (`404` on cross-user access), `ToolContext`-bound identity, two-step `PendingAction` tokens (600s TTL), Bucket4j rate limiting, CSP + CSRF | Prevents prompt-injected identity spoofing, unauthorized orders/refunds, XSS, and runaway token spend |
| **Atomic Commerce Domain** | DynamoDB conditional stock decrement (`available >= :qty`), `OrderStateMachine`, `RefundPolicy` (window, reason, double-refund guard, restock), Stripe Checkout & signature-verified idempotent webhooks | Prevents concurrent overselling, illegal state transitions, and duplicate payment/refund processing |
| **Reliable Notifications** | Transactional `NotificationOutbox` with `@Scheduled` exponential-backoff retries (`PENDING` -> `SENT` / `FAILED`) via AWS SES & SNS, zero PII returned to the LLM | Decouples delivery failures from user turns and prevents leaking customer emails/phones into chat |
| **Streaming & Accessible UI** | Vue 3 + Vite + TypeScript SPA with SSE token streaming (`agent`, `token`, `pending-action`, `done`), DOMPurify-sanitised Markdown, mobile drawer, `aria-live`, light/dark theme | Real-time UX with strict CSP (`script-src 'self'`), zero CDN dependencies, and AA keyboard accessibility |
| **Cloud-Native AWS & CI/CD** | Full CloudFormation stack (`infra/template.yaml`), non-root multi-stage `Dockerfile`, Actuator liveness/readiness probes, structured JSON logs, GitHub Actions CI + CodeQL + Dependabot | Reproducible `PAY_PER_REQUEST` deployment with least-privilege IAM roles and zero API keys on disk |

---

## Architecture

```mermaid
flowchart LR
    Browser["Vue 3 + TypeScript SPA<br/>(DOMPurify · SSE · XSRF)"] -->|OIDC + HTTPS| API["Spring Boot 4.1 API<br/>(Virtual Threads · Bucket4j · CSP)"]

    subgraph Orchestration ["Multi-Agent Orchestration"]
        Controller["MultiAgentController"] --> Orchestrator["AgentOrchestrator<br/>(Bounded Handoffs · MDC)"]
        Orchestrator --> Router["AgentRouting<br/>(Bedrock Converse)"]
        Orchestrator --> Agents["Product · Sales · Refunds Agents"]
    end

    API --> Controller
    Agents -->|ToolContext Identity| Tools["ProductSearch · OrderItem · RefundItem · NotifyCustomer"]

    subgraph AWS ["AWS Cloud & External Services"]
        Bedrock["Amazon Bedrock<br/>(Converse & Titan Embeddings v2)"]
        OpenSearch["Amazon OpenSearch<br/>(VectorStore · Category Filter)"]
        DynamoDB["Amazon DynamoDB<br/>(9 Tables · Conditional Writes · TTL)"]
        Stripe["Stripe Checkout & Webhooks<br/>(Optional)"]
        SES["AWS SES / SNS Outbox<br/>(Optional)"]
    end

    Orchestrator --> Bedrock
    Tools --> OpenSearch
    Tools --> DynamoDB
    Tools --> Stripe
    Tools --> SES
```

Deep-dive diagrams (component layout, DynamoDB keys, and `OrderStateMachine`) are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Key Capabilities

- **3 Specialist Agents + LLM Router**:
  - **Product Agent**: Semantic + category-filtered vector search over 1,000 products (`amazon.titan-embed-text-v2:0`, 1024-dim).
  - **Sales Agent**: Two-step `prepareOrder` -> explicit user confirmation -> `confirmOrder` with atomic stock reservation and optional Stripe Checkout.
  - **Refunds Agent**: Two-step `prepareRefund` -> `confirmRefund` enforcing `RefundPolicy` (30-day window, allowed reasons, ownership, no double refunds, automatic restock).
- **Real-Time SSE Streaming**: `POST /api/chat/sessions/{id}/stream` emits typed `agent`, `token`, `pending-action`, `done`, and `error` events, persisting transcripts on completion or cancellation.
- **Honest `none` Providers**: Payments (`app.payments.provider=none`) and notifications (`app.notifications.provider=none`) work locally out of the box without credentials and report their status truthfully.

---

## Quick Start (Local Development)

### Prerequisites
- **Java 17+** (`Temurin 17` verified)
- **Node.js 24+** & **npm 11+** (also managed automatically by `frontend-maven-plugin` during Maven builds)
- **AWS account** (or local DynamoDB/OpenSearch) with Amazon Bedrock access (`amazon.nova-lite-v1:0` and `amazon.titan-embed-text-v2:0`)

### Setup & Run
1. **Configure environment**:
   ```bash
   cp .env.example .env
   cp src/main/resources/application.properties.example src/main/resources/application-local.properties
   ```
   Configure your OIDC provider (`OIDC_ISSUER_URI`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET`), or for **local non-production testing only** set `APP_SECURITY_ANONYMOUS_DEMO=true` (automatically blocked on the `prod` profile).

2. **Seed the catalogue & initial inventory** (idempotent by `productId`):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=seed,local
   ```

3. **Start the application**:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=dev,local
   ```
   Open `http://localhost:8080`. Swagger UI is enabled only under the `dev` profile (`/swagger-ui/index.html`).

---

## AWS CloudFormation Deployment

All 9 DynamoDB tables (`PAY_PER_REQUEST`), the Amazon OpenSearch Service domain, ECR repository, CloudWatch log group, ECS Fargate cluster/task definition, and least-privilege IAM role (`MultiAgentAppRole`) are defined in [`infra/template.yaml`](infra/template.yaml):

```bash
aws cloudformation deploy \
  --template-file infra/template.yaml \
  --stack-name multiagent-spring-ai-dev \
  --capabilities CAPABILITY_NAMED_IAM \
  --parameter-overrides EnvironmentName=dev
```

See [docs/OPERATIONS.md](docs/OPERATIONS.md) for Bedrock model lifecycle notes, cost optimization, and GitHub Actions OIDC deployment.

---

## API Reference

| Method & Path | Purpose | Access |
| --- | --- | --- |
| `POST /api/chat/sessions` | Create a new chat session | Authenticated |
| `GET /api/chat/sessions` | List current user's sessions (with preview & timestamp) | Authenticated |
| `GET /api/chat/sessions/{id}/messages?lastN=50` | Fetch ordered transcript messages | Owner |
| `POST /api/chat/sessions/{id}/completion?input=...` | Synchronous completion (`ChatReply`) | Owner, Rate-limited |
| `POST /api/chat/sessions/{id}/stream?input=...` | SSE streaming (`agent`, `token`, `pending-action`, `done`, `error`) | Owner, Rate-limited |
| `DELETE /api/chat/sessions/{id}` | Delete transcript, LLM memory, and session | Owner |
| `GET /api/profile` · `PUT /api/profile` | Read/update E.164 phone & notification preference | Authenticated |
| `POST /api/payments/stripe/webhook` | Signature-verified, idempotent Stripe webhook | Public (`Stripe-Signature`) |
| `GET /actuator/health/**` · `GET /actuator/info` | Liveness/readiness probes & build info | Public |

---

## Configuration Reference (`app.*`)

<details>
<summary>Expand full configuration table</summary>

| Property | Default | Description |
| --- | --- | --- |
| `app.aws.region` | `us-east-1` | AWS region for Bedrock, DynamoDB, SES/SNS |
| `app.aws.dynamo-db-endpoint` | `""` | Optional local DynamoDB endpoint override |
| `app.dynamodb.tables.*` | `ChatSession`, `ChatMemory`, `ChatTranscript`, `PendingAction`, `Product`, `Customer`, `Inventory`, `Order`, `NotificationOutbox` | DynamoDB table names |
| `app.vector.dimensions` | `1024` | Embedding dimensions (validated at startup against `EmbeddingModel`) |
| `app.vector.index-name` | `products` | OpenSearch vector index name |
| `app.memory.max-messages` | `20` | Windowed LLM conversation memory size |
| `app.search.top-k` | `3` | Vector similarity search result count |
| `app.search.similarity-threshold` | `0.0` | Minimum similarity score filter (`0.0` = disabled) |
| `app.agents.max-handoffs` | `2` | Maximum agent-to-agent handoffs per turn |
| `app.seed.batch-size` / `batch-delay-ms` / `initial-stock` | `50` / `5000` / `25` | Seeding batch size, delay, and starting inventory |
| `app.security.default-tenant` | `default` | Fallback tenant when OIDC `tid` claim is absent |
| `app.security.anonymous-demo` | `false` | Cookie-based demo user (forbidden on `prod` profile) |
| `app.rate-limit.requests-per-minute` | `20` | Per-user Bucket4j completion rate limit (`429` + `Retry-After`) |
| `app.chat.max-input-chars` / `max-tokens` | `2000` / `1024` | Request length cap and model output token cap |
| `app.catalog.currency` | `USD` | ISO currency code for catalogue & orders |
| `app.refund.window-days` / `restock-on-refund` | `30` / `true` | Refund eligibility window and inventory restock policy |
| `app.payments.provider` | `none` | `none` or `stripe` |
| `app.notifications.provider` / `max-attempts` | `none` / `3` | `none` or `aws` (SES/SNS) and outbox retry limit |

</details>

---

## Testing & Quality Verification

```bash
# Full build: compiles frontend (Vite + Vue 3), runs 30 Java tests, packages executable JAR
mvn -B -ntp clean verify

# Frontend unit & XSS sanitisation tests (Vitest)
cd frontend && npm test
```

- **30 Backend Tests** (JUnit 5, Mockito, Spring MockMvc): OIDC `401` enforcement, cross-user `404` isolation, Bucket4j `429` rate limiting, reflection check verifying zero `@Tool` `userId`/`tenantId` exposure, concurrent oversell race, `OrderStateMachine`, `RefundPolicy`, Stripe webhook signature & idempotency, `NotificationOutbox` backoff, SSE contract, and end-to-end order-to-refund flow.
- **5 Frontend Tests** (Vitest + Vue Test Utils): DOMPurify XSS neutralisation (`<img onerror>`, `<script>`), `rel="noopener noreferrer"`, error retry toast, and `pending-action` Confirm/Cancel flow.
- **Automated CI**: [ci.yml](.github/workflows/ci.yml), [codeql.yml](.github/workflows/codeql.yml), [deploy.yml](.github/workflows/deploy.yml), and [dependabot.yml](.github/dependabot.yml).

---

## Documentation & Attribution

- [Architecture & Diagrams](docs/ARCHITECTURE.md)
- [Operations & Cost Guide](docs/OPERATIONS.md)
- [Migration & Hardening Report](docs/MIGRATION_REPORT.md)
- [Security Policy](SECURITY.md) & [Contributing](CONTRIBUTING.md)

Originally inspired by the Azure Cosmos DB / Spring AI multi-agent reference sample (MIT License; `AgentRouting.java` derived from Spring AI's routing pattern under Apache-2.0), re-architected for AWS (Amazon Bedrock, DynamoDB, OpenSearch, SES/SNS) and hardened across security, commerce domain logic, streaming UI, and observability.
