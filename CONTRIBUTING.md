# Contributing

1. Fork and create a feature branch from `main`.
2. Ensure backend and frontend tests pass:
   ```bash
   cd frontend && npm ci && npm run build && npm test
   cd .. && mvn -B -ntp clean verify
   ```
3. Never commit `.env`, `application-local.properties`, or any API keys/credentials.
4. Open a pull request using the repository PR template.
