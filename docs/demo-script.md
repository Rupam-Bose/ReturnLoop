# ReturnLoop — 15-Minute Demonstration Script

> **Pre-demo checklist (2 minutes before):**
> - Open `https://returnloop.onrender.com/actuator/health` to wake the free Render instance (`{"status":"UP"}`).
> - Keep local Docker stack running (`docker compose up -d`) as a backup.
> - Open Swagger UI (`https://returnloop.onrender.com/swagger-ui.html`), GitHub repository (`main` protection & Actions tab), and Render logs.

---

## Speaker 1: Siyam (0:00 – 5:00) — Architecture, Security, Auth & Database

1. **Problem & Solution (0:00 – 1:00):**
   - Single-use takeaway packaging waste vs. ReturnLoop's QR-tracked reusable container deposit loop across partner restaurants.
   - Show the live URL (`https://returnloop.onrender.com`) and architecture diagram in `README.md`.
2. **Authentication & RBAC (1:00 – 3:30):**
   - In `index.html` (or Swagger `POST /api/v1/auth/register`), register a new `BUYER` account.
   - Log in (`POST /api/v1/auth/login`) → show the stateless JWT returned.
   - Demonstrate **401 Unauthorized**: call `GET /api/v1/wallets/balance` with no token → RFC 7807 `ProblemDetail` 401 JSON.
   - Demonstrate **403 Forbidden**: call `POST /api/v1/container-types` with the `BUYER` token → `403 Forbidden` JSON.
3. **Database & Password Security (3:30 – 5:00):**
   - Show `BCryptPasswordEncoder(12)` in `SecurityConfig` and the 9-table ER diagram in `README.md` (highlighting `@ManyToMany` `partner_container_types` + `borrow_transactions`).

---

## Speaker 2: Sami (5:00 – 10:00) — Containers, QR, State Machine, Strategy & Inspection

1. **Catalogue, Container & QR Code (5:00 – 7:00):**
   - Log in as `ADMIN` → show `GET /api/v1/container-types` (Rice Bowl 750ml, Steel Tiffin Box, Glass Cup 350ml).
   - Create a container (`POST /api/v1/containers`) → fetch its QR PNG (`GET /api/v1/containers/{id}/qr`).
2. **Deposit Strategy Pattern (7:00 – 8:15):**
   - Contrast `PLASTIC` (`StandardDepositStrategy`: `50.00` BDT) vs `STEEL` (`TieredMaterialDepositStrategy`: `100.00 * 1.25 = 125.00` BDT).
3. **Container State Machine (8:15 – 10:00):**
   - Show the 6-state FSM (`AVAILABLE → BORROWED → RETURNED → CLEANING → AVAILABLE`, plus `DAMAGED` / `RETIRED`).
   - Trigger an illegal transition (e.g., `PATCH /api/v1/containers/{id}/condition` with `SANITIZE` while `AVAILABLE`) → `409 Conflict` (`InvalidStateTransitionException`).

---

## Speaker 3: Rupam (10:00 – 15:00) — Wallet, Cross-Location Borrow/Return, Observer/Factory & DevOps

1. **Wallet & Issue Flow (10:00 – 11:30):**
   - Log in as `buyer@returnloop.demo` in `buyer.html` (or Swagger) → show balance (`500.00` BDT) and top-up (`POST /api/v1/wallets/top-up`).
   - Log in as `seller.dhanmondi@returnloop.demo` in `seller.html` → issue an available Rice Bowl to `buyer@returnloop.demo` (`POST /api/v1/borrows/issue`) → show `ESCROW_LOCK` `-50.00` BDT in buyer's ledger.
2. **Cross-Location Overdue Return & Inspection Settlement (11:30 – 13:30):**
   - Log in as **Partner B** (`seller.campus@returnloop.demo`) → return the seeded **overdue** Dhanmondi container (`POST /api/v1/borrows/return`) → shows cross-location return & `30.00` BDT late penalty.
   - Inspect as `PASS` (`POST /api/v1/inspections`) → show `DepositRefundListener` settling `REFUND +50.00` and `PENALTY -30.00` in the insert-only `wallet_ledgers`.
   - Show **Render Logs** with the simulated **Observer + Factory** notification lines (`OverdueAlertListener` via `SMS`, `CustomerNotificationListener` via `EMAIL`/`SMS`).
3. **GitHub Workflow, CI/CD & Docker (13:30 – 15:00):**
   - Show GitHub `main` & `develop` branch protection rules, PR history, and GitHub Actions run (`build-and-test` passing all unit + integration tests, plus `deploy-render` job).
   - Confirm live Render deployment (`https://returnloop.onrender.com/actuator/health`) and `docker compose up --build`.

---

## Fallback Plan
- If any UI page misbehaves, execute the exact same endpoints in **Swagger UI** (`/swagger-ui.html`) or the **Postman collection** (`docs/ReturnLoop.postman_collection.json`).
- If Render is slow or unreachable, switch `baseUrl` to `http://localhost:8080` running via `docker compose up --build`.
