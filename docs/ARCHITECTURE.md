# Architecture

## Component Overview

```mermaid
flowchart TB
    SPA["Vue 3 + Vite SPA (DOMPurify + SSE)"] --> Security["SecurityConfig (OIDC, CSRF, CSP, Bucket4j)"]
    Security --> Controller["MultiAgentController / ProfileController / StripeWebhookController"]
    Controller --> Orchestrator["AgentOrchestrator"]
    Orchestrator --> Router["AgentRouting (Bedrock Converse)"]
    Orchestrator --> Registry["AgentRegistry (Product, Sales, Refunds)"]
    Registry --> Tools["ProductSearch | OrderItem | RefundItem | NotifyCustomer"]
    Tools --> OpenSearch["OpenSearch VectorStore"]
    Tools --> DynamoDB["DynamoDB Tables"]
    Orchestrator --> Transcript["DynamoDbChatTranscript"]
    Orchestrator --> Memory["DynamoDbChatMemoryRepository"]
```

## Data Model (DynamoDB)

| Table | Partition Key | Sort Key | Notes |
| --- | --- | --- | --- |
| `ChatSession` | `pk` (`tenantId#userId`) | `sessionId` | Stores `activeAgent`, `name`, `lastMessagePreview`, `updatedAt`, TTL |
| `ChatMemory` | `conversationId` | — | Windowed LLM context (`app.memory.max-messages`) |
| `ChatTranscript` | `pk` (`tenantId#userId#sessionId`) | `seq` (Number) | Ordered UI transcript |
| `PendingAction` | `userId` | `token` | Single-use confirmation tokens (`expiresAtEpoch` TTL = 600s) |
| `Product` | `id` | — | Product metadata (`BigDecimal` price string, ISO currency) |
| `Inventory` | `id` | — | Conditional stock decrement (`available >= :qty`) |
| `Customer` | `userId` | — | Authenticated customer profile & notification preferences |
| `Order` | `userId` | `orderId` | Order lines, totals, `OrderStatus`, `PaymentStatus`, webhook idempotency |
| `NotificationOutbox` | `userId` | `outboxId` | `PENDING`/`SENT`/`FAILED` with exponential backoff, TTL = 7d |

## Order State Machine

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> PAID
    PLACED --> FULFILLED
    PLACED --> CANCELLED
    PLACED --> REFUND_REQUESTED
    PLACED --> REFUNDED
    PAID --> FULFILLED
    PAID --> CANCELLED
    PAID --> REFUND_REQUESTED
    PAID --> REFUNDED
    FULFILLED --> REFUND_REQUESTED
    FULFILLED --> REFUNDED
    REFUND_REQUESTED --> REFUNDED
```
