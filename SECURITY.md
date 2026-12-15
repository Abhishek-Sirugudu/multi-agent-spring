# Security Policy

## Security Model
- **Authentication**: OIDC via `spring-boot-starter-oauth2-client` (`401` JSON on unauthenticated `/api/**` calls). Non-production `app.security.anonymous-demo=true` is explicitly blocked on the `prod` profile.
- **Authorization**: Every session, message, stream, and delete operation is verified via `SessionAccessService.requireOwned` against the authenticated `CurrentUser` (`oid`/`sub` + `tid` claims).
- **Tool Identity**: Customer identity is passed via Spring AI `ToolContext` and never exposed as an LLM-callable `@Tool` parameter.
- **Two-Step Mutations**: Orders and refunds require `prepare*` (creating a 600s single-use `PendingAction` token) followed by `confirm*` after explicit user confirmation.
- **Transport & Browser**: CSRF (`CookieCsrfTokenRepository.withHttpOnlyFalse()`), strict `Content-Security-Policy`, `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff`, and DOMPurify-sanitised markdown rendering.

## Reporting a Vulnerability
Please open a private security advisory on GitHub rather than filing a public issue with exploit details.
