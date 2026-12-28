# eam Architecture

eam is a multi-tenant utility asset and field operations platform. This document covers the development-environment baseline only; domain design is owned by ARCHITECT per story.

## Stack
Java 21, Spring Boot 3.5, Maven wrapper, PostgreSQL 16 with PostGIS (extension enabled in schema `public` by the US-002 migration; the connection `search_path` is `eam` only, so qualify PostGIS names as `public.ST_X`, `public.geography`), Flyway, React 18 + TypeScript + Vite.

## Multi-tenancy
- Tenant identity lives in `TenantContextHolder` (ThreadLocal) and must be cleared in a `finally` block.
- `TenantAwareDataSource` wraps the Hikari pool and issues `SET LOCAL app.current_tenant = '<uuid>'` as its own statement on every connection when a tenant is bound, and again after every `commit()`/`rollback()`.
- Postgres RLS policies on every tenant-owned table filter on that setting; unset means zero rows (fail closed).
- `spring.jpa.open-in-view=false`: with OSIV on, one connection serves several transactions per request and SET LOCAL is lost after the first.
- All writes made while a tenant is bound must run inside a `@Transactional` boundary. `TenantAwareDataSource` turns autocommit off when a tenant is bound, so a bare `JdbcTemplate` write outside a transaction is rolled back when the connection is returned to the pool.

## Database roles
| Role | Purpose | Privileges |
|---|---|---|
| bootstrap admin | Flyway only | superuser (bypasses RLS) |
| `eam_runtime` | all app traffic | SELECT/INSERT/UPDATE on tenant tables, subject to RLS; no DELETE |
| `eam_login_lookup` | pre-auth user lookup | column-level SELECT on `users(id, tenant_id, email, deleted_at)` |

## Ports
| Service | Dev | Test |
|---|---|---|
| Postgres | 5433 | 5434 |
| Backend | 8180 | 9191 |
| Vite | 5273 | n/a |

## Running
- Backend tests: `cd backend && ./mvnw verify` (Docker must be running; Testcontainers).
- Frontend: `cd frontend && npm run lint && npm run test && npm run build`.
- Full stack: copy `.env.example` to `.env`, then `docker compose -f docker-compose.dev.yml up --build`.
- Test stack: `docker compose -f docker-compose.test.yml up --build -d`, health at `http://localhost:9191/actuator/health`.
- Per the maintainer's global rules, run Docker operations through the Docker MCP tool, not raw docker CLI.

## Auth (US-001)
- Stateless JWT (HS256, `EAM_JWT_SECRET` min 32 bytes, TTL `eam.auth.token-ttl`, default PT1H). Claims: `sub` user id, `tid` tenant id, `role` (absent = no role).
- `POST /api/v1/auth/login` is the only public API route. `JwtAuthenticationFilter` authenticates Bearer tokens, binds tenant and user in `TenantContextHolder`, and clears them in `finally`. Role gating uses `@PreAuthorize` (method security is on).
- Login finds the tenant from the email through `eam_login_lookup` (own pool, `LoginLookupDataSourceConfig`), then reads the user, password hash, role and enabled flag as `eam_runtime` under RLS. Lookup grants are unchanged.
- Do not expose a `JdbcTemplate` bean for the lookup pool: Spring Boot would back off its own, and every `@Autowired JdbcTemplate` would silently run as the cross-tenant lookup role.
- Open change requests: a disabled user keeps a valid token until it expires (CHG-003); no login rate limiting or lockout (CHG-004).

## Ingestion (US-004)
- `POST /api/v1/ingest/events` takes one event per request and authenticates with `X-Source-Key`, not a user token. 64 KB limit. The body is retained byte for byte.
- The tenant comes from the key, found through `eam_login_lookup` (column grant on `integration_sources`).
- `raw_events` and `raw_event_conflicts` are immutable (no UPDATE grant, plus a trigger) and kept indefinitely.
- The source is provisioned at startup from `EAM_SCADA_SOURCE_ID`, `EAM_SCADA_TENANT_ID`, `EAM_SCADA_KEY`. Changing the key rotates it. Only the configured key works: unsetting it, or changing the source or tenant, disables the old one at startup. A revoked source is never revived.
- No rate limit in the pilot (owner decision 2026-12-28). One is required before any real utility feed.
- Replay the mock feed: `EAM_SCADA_KEY=... node scripts/fixtures/send-scada-mock.mjs`.

## Not yet wired
The `EntityManagerHolder` branch of `TenantContextHolder` (re-applying the tenant to an already-open JPA transaction) is covered by `RlsCanaryIT.settingTenantInsideAnOpenTransactionTakesEffect`; re-verify once the first JPA write path exists.
