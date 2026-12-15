# Operations Guide (AWS)

## 1. Provisioning Infrastructure
All DynamoDB tables (`ChatSession`, `ChatMemory`, `Product`, `User`, `PurchaseHistory`), the Amazon OpenSearch Service domain, ECR repository, CloudWatch log group, ECS Fargate cluster/task definition, and IAM roles are defined in [`infra/template.yaml`](../infra/template.yaml).

```bash
aws cloudformation deploy \
  --template-file infra/template.yaml \
  --stack-name multiagent-spring-ai-dev \
  --capabilities CAPABILITY_NAMED_IAM \
  --parameter-overrides EnvironmentName=dev
```

## 2. Models & Vector Dimensions
- **Chat model**: `amazon.nova-lite-v1:0` (Bedrock Converse API; supports tool calling and structured output).
- **Embedding model**: `amazon.titan-embed-text-v2:0` (1024 dimensions by default).
- **Dimension guard**: `MultiAgentConfig.checkEmbeddingDimensions` verifies at startup that `EmbeddingModel.dimensions()` matches `app.vector.dimensions` (`1024`).
- Review AWS Bedrock model lifecycle/deprecation schedules periodically in the AWS Console and update `BedrockChatModel` / `BedrockEmbeddingModel` CloudFormation parameters as needed.

## 3. Authentication & Secrets
- **No API keys on disk**: The ECS task uses `MultiAgentAppRole` (IAM Task Role) with least-privilege permissions for Bedrock, the five DynamoDB tables, and the OpenSearch domain.
- **Local development**: Copy `.env.example` to `.env` (gitignored) or `src/main/resources/application-local.properties` (gitignored) and authenticate via the standard AWS credential chain (`aws sso login` / `~/.aws/credentials`).

## 4. Cost & Network Posture
- All DynamoDB tables use `PAY_PER_REQUEST` billing (zero idle cost).
- `ChatSession` enables DynamoDB TTL on the `ttl` attribute.
- For production, deploy OpenSearch and ECS inside private subnets with VPC PrivateLink endpoints and set `PublicNetworkAccess=Disabled`.
