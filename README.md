# ReturnLoop

## Live Demo
_To be added after first Render deployment._

## Project Description
_To be added._

## Team & Responsibilities
_To be added._

## Tech Stack
_To be added._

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
_To be added by Siyam._

## API Endpoints
_To be added by Siyam._

## Running Locally
_To be added by Rupam._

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
_To be added by Rupam._

## CI/CD Pipeline
_To be added by Rupam._

## Deployment
_To be added by Rupam._

## Git Workflow
_To be added by Rupam._

## Demo Accounts
_To be added by Rupam._

## Monitoring (Bonus)
_To be added by Sami._

## Secondary Deployment (Bonus)
_To be added by Rupam._
