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

```
./mvnw spring-boot:run      # mvnw.cmd on Windows
./mvnw test                 # tests use in-memory H2, no PostgreSQL needed
```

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
