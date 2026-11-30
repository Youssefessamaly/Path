# Admin portal end-to-end tests (Playwright)

Real-browser coverage, run against a real local backend — never against production.

## Prerequisites

1. The backend running locally on port 8080, with Postgres up (see `backend/README.md` /
   `infrastructure/`), and `app.ai`/storage config satisfied however your local setup normally
   does (storage isn't exercised by these specs at all).
2. An ADMIN account provisioned via `PATHORA_ADMIN_EMAIL` / `PATHORA_ADMIN_PASSWORD` on that
   backend (see `AdminAccountBootstrapper`).
3. Set the same two values as `E2E_ADMIN_EMAIL` / `E2E_ADMIN_PASSWORD` for this test run:

```
export E2E_ADMIN_EMAIL=... 
export E2E_ADMIN_PASSWORD=...
npx playwright install chromium   # once
npm run test:e2e
```

The Vite dev server is started automatically by `playwright.config.ts`; it proxies `/api` to
`http://localhost:8080`, same as local development.

## Scope

Login/logout, protected-route redirect, every main sidebar destination rendering without an
error banner, and one full moderation-flag raise→resolve round trip (self-contained — it flags
the logged-in admin's own account id, needing no other fixture data). This is deliberately not
exhaustive coverage of every page's every interaction — see the backend's much larger
`@SpringBootTest` suite for that.
