# ReturnLoop

## Live Demo
- **Primary (Render):** https://returnloop.onrender.com
- **Secondary (Railway):** https://returnloop-production.up.railway.app
- **Swagger UI:** https://returnloop.onrender.com/swagger-ui.html
- **Health Check:** https://returnloop.onrender.com/actuator/health

## Project Description
**ReturnLoop** is a smart reusable food-container deposit management platform designed to eliminate single-use takeaway packaging waste.

- **Roles:**
  - `ADMIN` — manages the container-type catalogue, partner restaurants, and container inventory/QR codes.
  - `SELLER` — partner restaurant staff who issue containers to buyers, accept cross-location returns, and perform condition inspections.
  - `BUYER` — customers who top up a simulated wallet (`BDT`), borrow containers, and receive deposit refunds automatically after inspection.
- **5-Step Core Flow:**
  1. Buyer tops up their simulated wallet (`POST /api/v1/wallets/top-up`).
  2. Partner A (`SELLER`) issues an `AVAILABLE` container by QR UUID (`POST /api/v1/borrows/issue`), locking the deposit in escrow.
  3. Buyer returns the container to **any** accepting partner (`POST /api/v1/borrows/return`), computing any overdue late penalty.
  4. Partner B (`SELLER`) inspects the returned container (`POST /api/v1/inspections` as `PASS`, `DAMAGED`, or `SCRAP`).
  5. Spring events (`InspectionCompletedEvent`) trigger `DepositRefundListener` to refund the deposit and deduct any late/damage fees in the insert-only `wallet_ledgers`, while `NotificationServiceFactory` dispatches simulated notifications.

## Team & Responsibilities
| Member | Ownership |
| --- | --- |
| **Siyam** | Project skeleton & contracts (`docs/CONTRACT.md`), JPA entities & repositories, JWT Security & Auth (`BCrypt(12)`), `ContainerType` & `Partner` CRUD, `IntegrationTestBase`, Buyer & Seller UI pages |
| **Sami** | `Dockerfile` & `docker-compose.yml`, Container State Pattern (6 states), Deposit Strategy Pattern, `ContainerService` & ZXing QR generation, `InspectionService`, Admin UI console |
| **Rupam** | GitHub repo/branch protection & CI/CD (`.github/workflows/ci.yml`), Render PostgreSQL & Web Service deployment, `WalletLedger` (insert-only), `BorrowService` & `BorrowController`, Observer listeners & Notification `Factory`, `DemoDataSeeder`, Postman collection, Demo script, README assembly & Release Captain |

## Tech Stack
| Category | Technology |
| --- | --- |
| Language & Runtime | Java 21, Spring Boot 3.3.5, Maven Wrapper (`./mvnw`) |
| Database | PostgreSQL 16 (Production/Docker), H2 in PostgreSQL mode (`test` profile) |
| Persistence | Spring Data JPA / Hibernate (`ddl-auto=update`, `open-in-view=false`) |
| Security | Spring Security 6 (stateless), JJWT 0.12.6 (HS256), `BCryptPasswordEncoder(12)` |
| Validation & Errors | Jakarta Validation, RFC 7807 `ProblemDetail` (`GlobalExceptionHandler`) |
| QR & Docs | ZXing 3.5.3, springdoc-openapi 2.6.0 (Swagger UI), Spring Boot Actuator |
| Frontend | Plain HTML + Vanilla JS + CSS served from `src/main/resources/static/` |
| Testing | JUnit 5, Mockito, AssertJ, `@SpringBootTest` + `MockMvc` |
| DevOps | Docker (multi-stage), Docker Compose, GitHub Actions, Render |

## Architecture

ReturnLoop is a Spring Boot modular monolith. It serves the browser pages and the REST API from the same application.

| Layer | Responsibility |
| --- | --- |
| Browser | Login and role-specific pages call `/api/v1` through the shared JavaScript client. |
| Security and controllers | The JWT filter authenticates requests. Controllers enforce roles, validate DTOs, and delegate to services. |
| Services | Transactional services coordinate stock, borrowing, inspections, and wallet settlement. |
| Persistence | Spring Data JPA repositories manage entities in PostgreSQL 16. |

```mermaid
flowchart TD
  UI["Browser: login, buyer, seller, admin"] -->|"Bearer JWT"| F[JwtAuthenticationFilter]
  F --> C[REST controllers]
  C --> S[Transactional services]
  S --> ST[ContainerContext]
  S --> SG[DepositStrategySelector]
  S -->|publishEvent| EV[Spring application events]
  EV --> L1[DepositRefundListener]
  EV --> L2[OverdueAlertListener and CustomerNotificationListener]
  L1 --> W[WalletLedgerService]
  L2 --> FA[NotificationServiceFactory]
  S --> R[Spring Data JPA repositories]
  W --> R
  R --> DB[(PostgreSQL 16)]
```

## Database Design

The database has nine tables. A user belongs to a role and may have one seller partner profile. The `@ManyToMany` join table `partner_container_types` stores which types each location accepts. Each container has a type, a unique QR UUID, and an optional current partner.

`borrow_transactions` is the association entity between buyers and containers. It records the issuing partner, optional return partner, dates, and settlement amounts for each borrow. Wallet ledger entries belong to a user and may reference a borrow. Each borrow can have one inspection log, which records the container and inspector.

```mermaid
erDiagram
  ROLES ||--o{ USERS : has
  USERS ||--o| PARTNERS : "seller profile"
  PARTNERS ||--o{ PARTNER_CONTAINER_TYPES : accepts
  CONTAINER_TYPES ||--o{ PARTNER_CONTAINER_TYPES : "accepted at"
  CONTAINER_TYPES ||--o{ CONTAINERS : classifies
  PARTNERS o|--o{ CONTAINERS : "current location"
  USERS ||--o{ BORROW_TRANSACTIONS : borrows
  CONTAINERS ||--o{ BORROW_TRANSACTIONS : "borrowed in"
  PARTNERS ||--o{ BORROW_TRANSACTIONS : issues
  PARTNERS o|--o{ BORROW_TRANSACTIONS : receives
  USERS ||--o{ WALLET_LEDGERS : owns
  BORROW_TRANSACTIONS o|--o{ WALLET_LEDGERS : references
  BORROW_TRANSACTIONS ||--o| INSPECTION_LOGS : "has inspection"
  CONTAINERS ||--o{ INSPECTION_LOGS : "inspected"
  USERS ||--o{ INSPECTION_LOGS : "inspector"
```

## Design Patterns

| Pattern | Classes | Purpose |
| --- | --- | --- |
| State | `ContainerContext`, `ContainerStateRegistry`, and six state classes | Enforce legal container transitions and return a conflict for invalid actions. |
| Strategy | `DepositStrategySelector`, `StandardDepositStrategy`, `TieredMaterialDepositStrategy`, `LatePenaltyDeductionStrategy` | Choose the deposit formula by material and calculate late penalties capped at the deposit. |
| Observer | `ContainerReturnedEvent`, `InspectionCompletedEvent`, and their Spring listeners | Keep settlement and notifications separate from check-in and inspection. |
| Factory | `NotificationServiceFactory` | Select the email, SMS, or in-app notification implementation. |
| Repository | Spring Data JPA interfaces such as `ContainerRepository` and `WalletLedgerRepository` | Keep database queries behind feature-specific interfaces. |

| Current state | Action | Next state |
| --- | --- | --- |
| AVAILABLE | Borrow or retire | BORROWED or RETIRED |
| BORROWED | Return to a partner or report lost | RETURNED or RETIRED |
| RETURNED | Inspect as PASS, DAMAGED, or SCRAP | CLEANING, DAMAGED, or RETIRED |
| CLEANING | Complete sanitization | AVAILABLE |
| DAMAGED | Repair or retire | CLEANING or RETIRED |
| RETIRED | Terminal state | — |

## Security

ReturnLoop uses **stateless JWT authentication** with **Spring Security 6** and **Role-Based Access Control (RBAC)**.

### Authentication & Password Storage
- **Password Hashing:** `BCryptPasswordEncoder(12)` is used for all stored user passwords.
- **JWT Tokens (JJWT 0.12.6, HS256):** Signed with `JWT_SECRET` (Base64-encoded, minimum 32 decoded bytes — the application refuses to start if missing or too short). Tokens expire after `JWT_EXPIRATION_MS` (default `86400000` ms / 24 hours).
- **Token Claims:** `sub` = user email, `uid` = user ID (`Long`), `role` = `ADMIN` | `SELLER` | `BUYER`.
- **Stateless Filter Chain:** `JwtAuthenticationFilter` parses `Authorization: Bearer <token>`, validates the signature/expiration, and populates `SecurityContextHolder` with a `UserPrincipal(id, email, role)` and authority `ROLE_<role>`. Sessions, CSRF, form login, and HTTP Basic are disabled.

### Role-Based Access Control (RBAC)
Access is enforced in two layers:
1. **URL-level rules (`SecurityConfig`):** Only `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/container-types/**`, `/actuator/health/**`, `/actuator/info`, Swagger/OpenAPI docs, and static UI assets are public. Every other request requires a valid JWT.
2. **Method-level rules (`@EnableMethodSecurity`):** Controllers enforce fine-grained access via `@PreAuthorize("hasRole('ADMIN')")`, `@PreAuthorize("hasRole('SELLER')")`, `@PreAuthorize("hasRole('BUYER')")`, `@PreAuthorize("hasAnyRole(...)")`, or `@PreAuthorize("isAuthenticated()")`, plus ownership checks in services (e.g., sellers can only update their own partner profile or act on containers at their location).

### Error Responses (RFC 7807 `ProblemDetail`)
Unauthenticated (`401`) and unauthorized (`403`) requests return `application/problem+json` via `JsonAuthenticationEntryPoint`, `JsonAccessDeniedHandler`, and `GlobalExceptionHandler`:

```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Authentication required or token invalid",
  "instance": "/api/v1/wallets/balance",
  "timestamp": "2026-12-03T11:00:00Z"
}
```

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "You do not have permission for this resource",
  "instance": "/api/v1/container-types",
  "timestamp": "2026-12-03T11:00:00Z"
}
```

### Admin Seeding
On startup, `DataSeeder` (`@Order(1)`) seeds `ROLE_ADMIN`, `ROLE_SELLER`, and `ROLE_BUYER` if missing. When both `ADMIN_EMAIL` and `ADMIN_PASSWORD` environment variables are provided and the email does not yet exist, `DataSeeder` creates the initial `ADMIN` account (logging only the email, never the password).

## API Endpoints

Base path: `/api/v1` · Interactive Swagger UI: `/swagger-ui.html`

| # | Method | Path | Roles | Success |
|---|--------|------|-------|---------|
| 1 | `POST` | `/api/v1/auth/register` | Public | `201 Created` |
| 2 | `POST` | `/api/v1/auth/login` | Public | `200 OK` |
| 3 | `GET` | `/api/v1/auth/me` | Authenticated | `200 OK` |
| 4 | `POST` | `/api/v1/auth/logout` | Authenticated | `204 No Content` |
| 5 | `GET` | `/api/v1/container-types` | Public | `200 OK` |
| 6 | `GET` | `/api/v1/container-types/{id}` | Public | `200 OK` |
| 7 | `POST` | `/api/v1/container-types` | `ADMIN` | `201 Created` |
| 8 | `PUT` | `/api/v1/container-types/{id}` | `ADMIN` | `200 OK` |
| 9 | `DELETE` | `/api/v1/container-types/{id}` | `ADMIN` | `204 No Content` |
| 10 | `GET` | `/api/v1/partners` | Authenticated | `200 OK` |
| 11 | `GET` | `/api/v1/partners/{id}` | Authenticated | `200 OK` |
| 12 | `POST` | `/api/v1/partners` | `ADMIN` | `201 Created` |
| 13 | `PUT` | `/api/v1/partners/{id}` | `ADMIN`, `SELLER` (own) | `200 OK` |
| 14 | `DELETE` | `/api/v1/partners/{id}` | `ADMIN` | `204 No Content` |
| 15 | `GET` | `/api/v1/containers` | `ADMIN`, `SELLER` | `200 OK` |
| 16 | `GET` | `/api/v1/containers/{id}` | `ADMIN`, `SELLER` | `200 OK` |
| 17 | `GET` | `/api/v1/containers/qr/{uuid}` | Authenticated | `200 OK` |
| 18 | `GET` | `/api/v1/containers/{id}/qr-image` | `ADMIN`, `SELLER` | `200 OK` (`image/png`) |
| 19 | `POST` | `/api/v1/containers` | `ADMIN` | `201 Created` |
| 20 | `PUT` | `/api/v1/containers/{id}` | `ADMIN` | `200 OK` |
| 21 | `PUT` | `/api/v1/containers/{id}/condition` | `ADMIN`, `SELLER` | `200 OK` |
| 22 | `DELETE` | `/api/v1/containers/{id}` | `ADMIN` | `204 No Content` |
| 23 | `POST` | `/api/v1/borrows/issue` | `SELLER` | `201 Created` |
| 24 | `POST` | `/api/v1/borrows/return` | `SELLER` | `200 OK` |
| 25 | `GET` | `/api/v1/borrows/my-active` | `BUYER` | `200 OK` |
| 26 | `GET` | `/api/v1/borrows/history` | `ADMIN`, `SELLER` | `200 OK` |
| 27 | `GET` | `/api/v1/borrows/{id}` | `ADMIN`, `SELLER`, `BUYER` | `200 OK` |
| 28 | `GET` | `/api/v1/wallets/balance` | `BUYER` | `200 OK` |
| 29 | `POST` | `/api/v1/wallets/top-up` | `BUYER` | `201 Created` |
| 30 | `GET` | `/api/v1/wallets/transactions` | `BUYER` | `200 OK` |
| 31 | `POST` | `/api/v1/inspections` | `ADMIN`, `SELLER` | `201 Created` |
| 32 | `GET` | `/api/v1/inspections/borrow/{borrowId}` | `ADMIN`, `SELLER`, `BUYER` | `200 OK` |

## Running Locally
Prerequisites: **Java 21** and **Docker** (for local PostgreSQL 16).

1. Start PostgreSQL 16:
   ```sh
   cp .env.example .env
   docker compose up -d postgres_db
   ```
2. Export environment variables from `.env` and run the application:
   ```sh
   set -a; source .env; set +a
   ./mvnw spring-boot:run
   ```
3. Open http://localhost:8080 (UI) or http://localhost:8080/swagger-ui.html (Swagger UI).

## Running with Docker

Copy the environment template, then generate a JWT secret.

```sh
cp .env.example .env
openssl rand -base64 48
```

On Windows Command Prompt, use `copy .env.example .env`. Set `JWT_SECRET` to the generated value, and replace the placeholders for `DB_PASSWORD`, `ADMIN_PASSWORD`, and `DEMO_USER_PASSWORD` in `.env`.

```sh
docker compose up --build
```

- [Application](http://localhost:8080)
- [Swagger UI](http://localhost:8080/swagger-ui.html)
- [Health check](http://localhost:8080/actuator/health)

Use `docker compose up -d postgres_db` to run only PostgreSQL. Use `docker compose down` to stop the stack while retaining data. To reset the database, run `docker compose down -v`, which deletes the PostgreSQL volume and its data.

## Testing
The test suite uses the `test` profile (`src/test/resources/application-test.yml`) with an in-memory **H2 database in PostgreSQL mode**, so tests run fast with zero external database setup locally or in CI.

- **Run all unit and integration tests:**
  ```sh
  ./mvnw test
  ```
- **Run full CI verification:**
  ```sh
  ./mvnw -B verify
  ```
- **Test Breakdown (39 tests passing):**
  - **Unit Tests (`*Test.java` — Mockito):** `AuthServiceTest` (5), `JwtTokenProviderTest` (2), `ContainerTypeServiceTest` (1), `ContainerStateTest` (4), `DepositStrategyTest` (3), `InspectionServiceTest` (2), `WalletLedgerServiceTest` (4), `BorrowServiceTest` (3), `NotificationServiceFactoryTest` (1)
  - **Integration Tests (`*IT.java` — `@SpringBootTest` + `MockMvc`):** `ReturnLoopApplicationContextTest` (1), `AuthControllerIT` (3), `ContainerTypeControllerIT` (1), `ContainerControllerIT` (4), `WalletControllerIT` (2), `BorrowControllerIT` (3)
- CI uploads Surefire test reports (`target/surefire-reports/`) as workflow artifacts on every run.

## CI/CD Pipeline
GitHub Actions (`.github/workflows/ci.yml`) automates build, testing, Docker image verification, and production deployment:

1. **`build-and-test`:** Runs `./mvnw -B verify` on Java 21 (Temurin) on every push and pull request to `main` and `develop`, and uploads `target/surefire-reports/`. Required status check before merging.
2. **`docker-build`:** Runs `docker build -t returnloop:ci .` on pull requests targeting `main` to verify the production container builds cleanly.
3. **`deploy-render`:** Runs on pushes/merges to `main` after `build-and-test` succeeds. Triggers `RENDER_DEPLOY_HOOK_URL` and polls `$RENDER_APP_URL/actuator/health` until `UP`.

```mermaid
flowchart LR
  F["feature/* branch"] -->|"Pull Request"| D["develop"]
  D -->|"Release PR (v*)"| M["main"]
  M -->|"GitHub Actions"| BT["build-and-test (./mvnw -B verify)"]
  BT -->|"Pass"| DH["Trigger RENDER_DEPLOY_HOOK_URL"]
  DH -->|"Health Check /actuator/health"| R["Render Live Service"]
```

## Deployment
ReturnLoop is deployed on **Render** using the multi-stage `Dockerfile` and a managed **Render PostgreSQL 16** database (`returnloop-db`, Singapore region). Render Auto-Deploy is **Off** so deployments are strictly gated by GitHub Actions after CI passes on `main`.

- **Live URL:** https://returnloop.onrender.com
- **Environment Variables Configured on Render:**

| Variable | Purpose |
| --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Render PostgreSQL 16 connection |
| `JWT_SECRET`, `JWT_EXPIRATION_MS` | HS256 JWT signing key and TTL |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Initial admin account seeded by `DataSeeder` |
| `APP_SEED_DEMO_DATA`, `DEMO_USER_PASSWORD` | Demo data toggle and password for `DemoDataSeeder` |
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=75` JVM memory limit |

## Git Workflow
- **Branches:** `main` (production, protected), `develop` (integration, protected), `feature/*` and `docs/*` (short-lived work branches).
- **Protection Rules:** Direct pushes to `main` and `develop` are blocked. Merging requires a Pull Request, at least 1 approving review, up-to-date branches, and a passing `build-and-test` check.
- **Commit & Merge Strategy:** Conventional Commits (`feat(...)`, `test(...)`, `ci(...)`, `docs(...)`, `release: ...`) and merge commits (`--no-ff`) for `develop` → `main` releases (`v0.1.0`, `v1.0.0`).

## Demo Accounts
Seeded automatically by `DataSeeder` and `DemoDataSeeder` when `APP_SEED_DEMO_DATA=true` *(passwords are provided separately to the examiner and never committed)*:

| Role | Email | Notes |
| --- | --- | --- |
| `ADMIN` | Configured via `ADMIN_EMAIL` | Manages catalogue, partners, and containers |
| `SELLER` (Partner A) | `seller.dhanmondi@returnloop.demo` | Dhanmondi Kacchi House |
| `SELLER` (Partner B) | `seller.campus@returnloop.demo` | Campus Cafeteria Kiosk |
| `BUYER` | `buyer@returnloop.demo` | 500.00 BDT wallet balance (`EMAIL` channel) |
| `BUYER` (Overdue) | `late.buyer@returnloop.demo` | Has 1 seeded 3-day overdue borrow (`30.00` BDT late fee, `SMS` channel) |

## Monitoring

Set `GF_SECURITY_ADMIN_PASSWORD` in `.env`, then start the optional monitoring services.

```sh
docker compose --profile monitoring up --build
```

Open [Grafana](http://localhost:3000/d/returnloop) and sign in as `admin` with the password from `.env`. The provisioned ReturnLoop dashboard shows HTTP request rate, p95 latency, JVM heap usage, active borrows, and escrow liability in BDT.

[Prometheus targets](http://localhost:9090/targets) shows whether the `returnloop` scrape is up. Prometheus scrapes `app:8080/actuator/prometheus` every 15 seconds. The security configuration must allow Prometheus to reach that endpoint.

Use `docker compose --profile monitoring down` to stop the stack. The default Compose command starts only the application and PostgreSQL.

## Secondary Deployment
ReturnLoop is also deployed on **Railway** using the root `Dockerfile` and a managed **Railway PostgreSQL** database (`Postgres` service linked via `${{Postgres.PG*}}` reference variables).

- **Live URL:** https://returnloop-production.up.railway.app
- **Swagger UI:** https://returnloop-production.up.railway.app/swagger-ui.html
- **Health Check:** https://returnloop-production.up.railway.app/actuator/health
