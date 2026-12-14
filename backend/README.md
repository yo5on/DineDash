# DineDash Backend

Spring Boot 4 · Java 21 · PostgreSQL · Flyway (migrations in `../database/migrations`).

## Run

Needs JDK 21+ and a PostgreSQL database.

| Variable | Required | Default |
|----------|----------|---------|
| `JWT_SECRET` | yes, 32+ characters | — |
| `DB_URL` | no | `jdbc:postgresql://localhost:5432/dinedash` |
| `DB_USERNAME` / `DB_PASSWORD` | no | `dinedash` / `dinedash` |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | no | creates the first admin on startup if set |
| `JWT_TTL` | no | `8h` |
| `PORT` | no | `8080` |
| `CORS_ORIGINS` | no | comma-separated frontend origins allowed to call the API, e.g. `https://yo5on.github.io` |

```
./mvnw spring-boot:run      # mvnw.cmd on Windows
./mvnw test                 # tests use in-memory H2, no PostgreSQL needed
```

## Deploy

The hosted setup is the API on Render (free Docker web service, [render.yaml](../render.yaml)), the database on Supabase, and the frontend on GitHub Pages.

1. **Database:** Supabase project `dinedash` (Singapore). In its dashboard, open **Connect → Session pooler** and note the host, port and user (`postgres.<project-ref>`); reset the database password under **Database → Settings** if you don't have it. Flyway creates the tables on the API's first start.
2. **API:** in Render choose **New → Blueprint**, pick this repo, and fill in the prompted values:
   - `DB_URL` = `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require`
   - `DB_USERNAME` = `postgres.<project-ref>`, `DB_PASSWORD` = the database password
   - `ADMIN_EMAIL` / `ADMIN_PASSWORD` = the first admin login
   `JWT_SECRET` is generated and `CORS_ORIGINS` is preset to `https://yo5on.github.io`. Pushes to `main` that touch `backend/` or `database/migrations/` redeploy it.
3. **Frontend:** in GitHub, **Settings → Secrets and variables → Actions → Variables**, add `API_URL` = the Render URL (e.g. `https://dinedash-api-m64y.onrender.com`, no trailing slash), then re-run the **Deploy frontend to GitHub Pages** workflow.

The free Render instance sleeps after 15 minutes idle, so the first request after a pause takes about a minute.
To prevent that, the **Keep API awake** workflow ([keep-api-awake.yml](../.github/workflows/keep-api-awake.yml)) pings `/actuator/health` every 10 minutes using the same `API_URL` variable. One always-on free instance stays within Render's free monthly hours. GitHub disables scheduled workflows after 60 days without repository activity; re-enable it under **Actions** if that happens.

## Auth API

Send the token as `Authorization: Bearer <accessToken>`.

| Method | Path | Who | Body |
|--------|------|-----|------|
| POST | `/api/auth/register` | anyone (creates a STUDENT) | `fullName`, `email`, `password` (8–72) |
| POST | `/api/auth/login` | anyone | `email`, `password` → `accessToken`, `expiresIn`, `user` |
| GET | `/api/auth/me` | logged in | — |
| POST | `/api/admin/users` | ADMIN | `fullName`, `email`, `password`, `role`, `counterId` (required for COUNTER_STAFF) |
| GET | `/api/admin/users` | ADMIN | — |
| GET | `/actuator/health` | anyone | — |

Roles: `STUDENT`, `BILLING_STAFF`, `COUNTER_STAFF`, `ADMIN`. The JWT carries `role` and, for counter staff, `counterId`.
Errors: 400 invalid input, 401 bad credentials or token, 403 wrong role, 409 duplicate email or unknown counter.

## Menu API

| Method | Path | Who | Body |
|--------|------|-----|------|
| GET | `/api/counters` | logged in | — |
| GET | `/api/menu` | logged in | — (only available items at active counters) |
| POST / PUT | `/api/admin/counters`, `/api/admin/counters/{id}` | ADMIN | `name`, `active` |
| GET | `/api/admin/menu-items` | ADMIN | — (includes unavailable items) |
| POST / PUT | `/api/admin/menu-items`, `/api/admin/menu-items/{id}` | ADMIN | `counterId`, `name`, `price`, `available` |

## Order API

| Method | Path | Who | Body |
|--------|------|-----|------|
| POST | `/api/orders` | STUDENT (ONLINE) or BILLING_STAFF (WALK_IN) | `items: [{menuItemId, quantity}]` (1–20 each, max 30 lines) |
| GET | `/api/orders/mine` | STUDENT | — |
| GET | `/api/orders?status=PENDING_PAYMENT` | BILLING_STAFF, COUNTER_STAFF, ADMIN | — |
| GET | `/api/orders/{id}` | owner student or staff | — |
| POST | `/api/orders/{id}/payment` | BILLING_STAFF, ADMIN | `method`: `CASH` / `UPI` / `CARD` |
| POST | `/api/orders/{id}/cancel` | owner student, BILLING_STAFF, ADMIN | — (unpaid orders only) |

Order status: `PENDING_PAYMENT → PAID → PREPARING → READY → COLLECTED`, or `CANCELLED` before payment.
The total is computed on the server from current menu prices, and each line keeps its `unitPrice`.
Payment marks the order `PAID` and issues a 6-character pickup `token`. The order row is locked during payment, so it can only be paid once.
Every create, pay and cancel is written to `order_event` for analytics.

## Counter dispatch API

Payment splits an order into one `QUEUED` ticket per food counter (`tickets` in every order response).

| Method | Path | Who | Body |
|--------|------|-----|------|
| GET | `/api/counters/{counterId}/tickets` | COUNTER_STAFF of that counter, ADMIN | — (QUEUED, PREPARING and READY tickets, oldest first, with token and that counter's items) |
| POST | `/api/tickets/{id}/status` | COUNTER_STAFF of that counter, ADMIN | `status`: `PREPARING` (from QUEUED) or `READY` (from PREPARING) |

Ticket status: `QUEUED → PREPARING → READY → COLLECTED`.
The order becomes `PREPARING` when any counter starts, and `READY` only when every counter's ticket is ready.
Ticket updates lock the order row, so counters finishing at the same moment can't leave the order stuck in `PREPARING`.

## Pickup verification

| Method | Path | Who | Body |
|--------|------|-----|------|
| POST | `/api/counters/{counterId}/pickup` | COUNTER_STAFF of that counter, ADMIN | `token` (case-insensitive) → the collected ticket with its items |

The student collects at each counter that has part of the order. That counter's ticket must be `READY` and becomes `COLLECTED`.
The order is `COLLECTED` once every counter has handed over, and stays `READY` while the other parts are ready.
Errors: 404 unknown token or nothing from this counter, 409 not ready or already collected, 403 another counter's staff.

## Pickup slots and capacity

| Method | Path | Who | Body |
|--------|------|-----|------|
| POST | `/api/admin/counters/{counterId}/slots` | ADMIN | `startsAt`, `endsAt`, `slotMinutes` (5–120), `capacity` (1–500): creates back-to-back slots, at most 96 per request |
| GET | `/api/counters/{counterId}/slots` | logged in | — (upcoming slots with `capacity`, `booked`, `remaining`) |

Students can add an optional `pickupTime` to `POST /api/orders`. It must equal a slot's `startsAt`.
This reserves one place in that slot at every counter in the order, all or nothing: 409 if a slot is full, 400 if a counter has no slot at that time.
Cancelling an unpaid order gives the places back. Walk-in orders can't have a pickup time.
Each reservation is a single `UPDATE ... SET booked = booked + 1 WHERE ... AND booked < capacity`, so the database row lock decides who gets the last place; `CHECK (booked <= capacity)` is the backstop.
