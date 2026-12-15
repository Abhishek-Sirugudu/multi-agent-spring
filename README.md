# Multi-Agent Shopping Assistant (Spring AI + AWS)

A Swarm-style multi-agent personal shopping assistant built with **Spring Boot 4.1**, **Spring AI 2.0.1**, **Amazon Bedrock** (Converse + Titan Embeddings), **Amazon DynamoDB**, **Amazon OpenSearch**, and a **Vue 3 + TypeScript + Vite** streaming SPA.

## Architecture

```mermaid
flowchart LR
    Browser["Vue 3 + Vite SPA"] -->|OIDC + CSRF + SSE| API["Spring Boot 4.1 API"]
    API --> Security["SecurityConfig + RateLimitService"]
    API --> Orchestrator["AgentOrchestrator (bounded handoffs)"]
    Orchestrator --> Router["AgentRouting"]
    Orchestrator --> Tools["ProductSearch · OrderItem · RefundItem · NotifyCustomer"]
    Orchestrator --> Bedrock["Amazon Bedrock (Converse + Titan Embeddings)"]
    Tools --> OpenSearch["Amazon OpenSearch (VectorStore)"]
    Tools --> DynamoDB["Amazon DynamoDB (Sessions, Transcript, Orders, Inventory, Customers, Outbox)"]
    API --> Stripe["Stripe Checkout & Webhook (optional)"]
    Outbox["NotificationOutboxWorker"] --> SES["AWS SES / SNS (optional)"]
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for detailed component, data-model, and `OrderStateMachine` diagrams.

## Prerequisites
- Java 17+ (`Temurin 17` verified)
- Node.js 24+ & npm 11+ (also managed automatically by `frontend-maven-plugin` during `mvn verify`)
- AWS account with Bedrock model access (`amazon.nova-lite-v1:0`, `amazon.titan-embed-text-v2:0`), DynamoDB, and OpenSearch

## Local Development

1. Copy `.env.example` to `.env` (gitignored) and `src/main/resources/application.properties.example` to `src/main/resources/application-local.properties` (gitignored).
2. Configure OIDC (`OIDC_ISSUER_URI`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET`), or for local non-production testing only set `APP_SECURITY_ANONYMOUS_DEMO=true` (refused on `prod` profile).
3. Seed products and initial inventory (idempotent):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=seed,local
   ```
4. Start the application:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=dev,local
   ```

## AWS Deployment

Deploy all DynamoDB tables, OpenSearch domain, ECR repository, CloudWatch log group, ECS Fargate cluster/task definition, and least-privilege IAM roles via [`infra/template.yaml`](infra/template.yaml):

```bash
aws cloudformation deploy \
  --template-file infra/template.yaml \
  --stack-name multiagent-spring-ai-dev \
  --capabilities CAPABILITY_NAMED_IAM \
  --parameter-overrides EnvironmentName=dev
```

See [docs/OPERATIONS.md](docs/OPERATIONS.md) for model lifecycle notes, cost posture, and OIDC CI/CD setup.

## API Reference

| Method & Path | Purpose | Auth |
| --- | --- | --- |
| `POST /api/chat/sessions` | Create a new chat session | Authenticated |
| `GET /api/chat/sessions` | List current user's sessions | Authenticated |
| `GET /api/chat/sessions/{id}/messages?lastN=50` | Fetch ordered transcript messages | Authenticated (owner) |
| `POST /api/chat/sessions/{id}/completion?input=...` | Non-streaming completion (`ChatReply`) | Authenticated (owner, rate-limited) |
| `POST /api/chat/sessions/{id}/stream?input=...` | SSE streaming (`agent`, `token`, `pending-action`, `done`, `error`) | Authenticated (owner, rate-limited) |
| `DELETE /api/chat/sessions/{id}` | Delete transcript, memory, and session | Authenticated (owner) |
| `GET /api/profile` / `PUT /api/profile` | Read/update E.164 phone & notification preference | Authenticated |
| `POST /api/payments/stripe/webhook` | Stripe Checkout webhook (signature-verified) | Public (Stripe-Signature) |
| `GET /actuator/health/**`, `GET /actuator/info` | Liveness/readiness & app info | Public |

## Configuration Reference (`app.*`)

| Property | Default | Purpose |
| --- | --- | --- |
| `app.aws.region` | `us-east-1` | AWS region for Bedrock, DynamoDB, SES/SNS |
| `app.aws.dynamo-db-endpoint` | `""` | Optional local DynamoDB endpoint override |
| `app.dynamodb.tables.*` | `ChatSession`, `ChatMemory`, `ChatTranscript`, `PendingAction`, `Product`, `Customer`, `Inventory`, `Order`, `NotificationOutbox` | DynamoDB table names |
| `app.vector.dimensions` | `1024` | Embedding dimensions (validated at startup) |
| `app.vector.index-name` | `products` | OpenSearch vector index name |
| `app.memory.max-messages` | `20` | LLM context window size |
| `app.search.top-k` | `3` | Vector search top-K |
| `app.search.similarity-threshold` | `0.0` | Optional minimum similarity score |
| `app.agents.max-handoffs` | `2` | Maximum agent transfers per turn |
| `app.seed.batch-size` / `batch-delay-ms` / `initial-stock` | `50` / `5000` / `25` | Seeding batching and initial inventory |
| `app.security.default-tenant` | `default` | Fallback tenant when OIDC `tid` claim absent |
| `app.security.anonymous-demo` | `false` | Non-prod cookie-based demo auth (blocked on `prod`) |
| `app.rate-limit.requests-per-minute` | `20` | Per-user Bucket4j completion rate limit |
| `app.chat.max-input-chars` / `max-tokens` | `2000` / `1024` | Input length cap and response token cap |
| `app.catalog.currency` | `USD` | ISO currency code for catalogue/orders |
| `app.refund.window-days` / `restock-on-refund` | `30` / `true` | Refund eligibility window and restock policy |
| `app.payments.provider` | `none` | `none` or `stripe` |
| `app.notifications.provider` / `max-attempts` | `none` / `3` | `none` or `aws` (SES/SNS) and outbox retries |

## Testing

```bash
# Backend + frontend build & all unit tests
mvn -B -ntp clean verify

# Frontend unit & XSS tests only
cd frontend && npm test
```

## Origin & Attribution
Originally adapted from the Azure Cosmos DB / Spring AI multi-agent sample (MIT License; `AgentRouting.java` derived from Spring AI's routing pattern under Apache-2.0), migrated to AWS (Amazon Bedrock, DynamoDB, OpenSearch, SES/SNS) and hardened for security, domain integrity, and streaming UX.
