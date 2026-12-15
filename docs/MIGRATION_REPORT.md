# Migration & Hardening Report

## Summary of Changes
1. **AWS Platform Migration & Build Hygiene**: Replaced Azure/Cosmos/OpenAI dependencies with Spring AI 2.0.1 (`spring-ai-starter-model-bedrock-converse`, `spring-ai-starter-model-bedrock`, `spring-ai-starter-vector-store-opensearch`), AWS SDK v2 (`dynamodb`, `dynamodb-enhanced`, `ses`, `sns`), and `springdoc-openapi-starter-webmvc-ui` `3.0.2`. Centralised configuration in `AppProperties`.
2. **Infrastructure & Hosting (`infra/template.yaml`, `Dockerfile`)**: Provisioned all 9 DynamoDB tables, OpenSearch domain, ECR, CloudWatch Logs, ECS Fargate cluster/task definition, and least-privilege IAM roles (`MultiAgentAppRole`). Added a multi-stage non-root `Dockerfile` with `/actuator/health/readiness` healthcheck.
3. **Agent Loop & Transcript Separation**: Added `ChatReply`, `Agent.description`, parameterized `AgentRouting`, validated `AgentTransfer`, bounded handoffs (`maxHandoffs`), `DynamoDbChatTranscript` (separating UI history from LLM `ChatMemory`), `GlobalExceptionHandler`, and idempotent `SeedDataRunner` (`seed` profile).
4. **Security Hardening**: Added OIDC `SecurityConfig`, `CurrentUser` resolver, `SessionAccessService`, Bucket4j rate limiting, input length caps, `ToolContext` identity, two-step `PendingActionStore`, PII-free notifications, and `PromptShield`.
5. **Domain Implementation**: Implemented `CustomerService` + `/api/profile`, conditional `InventoryRepository` stock decrement, `Order` + `OrderStateMachine` + `OrderService`, `RefundPolicy` + `RefundService`, `StripePaymentGateway` + webhook, and `NotificationOutboxWorker` (SES/SNS).
6. **Frontend & Streaming**: Replaced Vue 2 CDN page with Vue 3 + TypeScript + Vite SPA bundled via `frontend-maven-plugin`, DOMPurify-sanitised markdown, `POST /api/chat/sessions/{id}/stream` SSE endpoint, responsive drawer layout, `aria-live`, and CSP headers.
7. **Observability, CI/CD & Tests**: Added Spring Boot Actuator probes, structured JSON logging, MDC (`sessionId`, `correlationId`), Micrometer counters, GitHub Actions CI/CD + CodeQL + Dependabot, and 28 Java + 5 Vitest automated tests.

## Residual Risks / Operator Actions Required
- Configure real `OIDC_ISSUER_URI`, `OIDC_CLIENT_ID`, and `OIDC_CLIENT_SECRET` before deploying to production.
- Verify Amazon Bedrock model access (`amazon.nova-lite-v1:0`, `amazon.titan-embed-text-v2:0`) in your target AWS region.
- If enabling `app.payments.provider=stripe` or `app.notifications.provider=aws`, supply Stripe keys / verified SES sender address via environment/Secrets Manager.
