# DineDash — Frontend, Integration and Analytics

**Report sections for Member 2 (Raphael Roger A)**
Demand-Aware Canteen Ordering and Real-Time Token Dispatch System

> Draft for the project report. Figures come from the repository as of this commit. Analytics results are from **simulated** data (see 4.1) and must be replaced with real canteen data before the final submission.

---

## 1. Responsibilities

The work plan assigns Member 2 the user interfaces, their integration with the backend, and the analysis of order data:

| Work-plan item | Delivered |
|---|---|
| React frontend, layout and navigation | React 19 + Vite app with role-based routing |
| Student dashboard, menu, cart and checkout | Student screen with pickup-slot selection and live order tracking |
| Billing / POS interface | Billing screen for online payments and walk-in orders |
| Food counter dashboard | Counter ticket board with token and QR hand-over |
| Admin dashboard and analytics dashboard | Admin screen: live analytics, order history, CSV export, menu, slots and staff |
| Integration with the REST API | All screens use the backend API through one fetch wrapper |
| Real-time order status | Timed refresh (4–10 s) with sound and browser alerts; WebSocket push pending backend events |
| Token display and QR scanning | QR code per token; camera scanner at the counter |
| Order and waiting-time analysis, charts | Python analysis producing seven charts and a findings report |
| Demand forecasting | Same-weekday 15-minute forecast, tested on a held-out week |
| Frontend and integration tests | 39 automated tests (Vitest + Testing Library) |

---

## 2. Frontend design

### 2.1 Technology

| Concern | Choice | Reason |
|---|---|---|
| UI library | React 19 | Component model suits four role-specific screens sharing parts |
| Build tool | Vite 8 | Fast dev server; its proxy forwards `/api` to the backend, so no CORS setup is needed |
| Routing | React Router 7 | Route guards per role |
| QR codes | `qrcode.react` (display), `html5-qrcode` (camera scan) | Small, widely used; the scanner is loaded only when opened |
| Tests | Vitest, jsdom, Testing Library | Runs in Node, tests the UI the way a user uses it |
| Styling | One plain CSS file with colour variables | No framework needed for four screens; consistent brand theme |

### 2.2 Structure

```
src/
  main.jsx           entry: router + auth provider
  App.jsx            top bar, routes, role guards
  api.js             fetch wrapper: JSON, bearer token, error messages, session expiry
  auth.jsx           login state, restores the session from the stored token
  components/        cart, status badges, QR token, scanner, password field, alerts, CSV
  pages/             Login, Register, Student, Billing, Counter, Admin
```

Every request goes through `api.js`, which adds the JWT, turns server errors into readable messages, and logs the user out if the backend rejects the token. Screens never call `fetch` directly.

### 2.3 Roles and access

After login, each role lands on its own screen. A route guard sends users away from screens their role may not open; admins may open every screen. The backend enforces the same rules, so hiding a screen is a convenience, not the security boundary.

| Role | Screen | Purpose |
|---|---|---|
| Student | `/student` | Order ahead, choose a pickup time, track and collect |
| Billing staff | `/billing` | Take payment for online orders; bill walk-in orders |
| Counter staff | `/counter` | Prepare their counter's part of each order; hand it over |
| Admin | `/admin` | Analytics, order history, menu, pickup slots, staff accounts |

---

## 3. Screens

Screenshots are in `docs/screenshots/`.

### 3.1 Login and registration (`01-login.jpg`)

Students register themselves; staff accounts are created by an admin. Password fields have a show/hide toggle. A wrong password shows the server's message, while an expired session returns the user to this page.

### 3.2 Student (`02-student-orders.jpg`, `03-student-menu-cart.jpg`, `08`, `09`)

- **Menu** grouped by food counter, with a cart that totals the order.
- **Pickup time.** The backend reserves one place at *every* counter in the order, so the screen only offers times that have a free place at all of those counters. It works this out by intersecting each counter's open slots.
- **Order cards** show the state of each order. Before payment the card tells the student to pay at billing; after payment it shows the 6-character token and its QR code, plus each counter's progress by name.
- **Ready alert.** When an order becomes ready the student hears a tone, gets a browser notification with the token, and the tab title changes. Orders already ready when the page opens do not alert again.
- **Phone layout.** On phones the cart sticks to the bottom of the screen once it has items, so placing the order is always one tap away.

### 3.3 Billing (`04-billing.jpg`)

Online orders waiting for payment are listed with a search by order number or item. Staff choose Cash, UPI or Card and mark the order paid; the token and QR code are then shown to hand to the student. Walk-in students are billed with the same cart component, and their order is paid in the same step.

### 3.4 Counter (`05-counter-board.jpg`)

A three-column board (Queued, Preparing, Ready) shows only this counter's part of each order, oldest first. One button moves a ticket to the next stage. To hand food over, staff type the token or scan the student's QR code with the camera. The board beeps when a new ticket arrives.

### 3.5 Admin (`06-admin-overview.jpg`, `07-admin-orders.jpg`)

- **Overview:** order count, revenue, orders in the kitchen, average time from order to payment, and bar charts for peak hours, food popularity, counter utilisation, order status and channel.
- **Orders:** history filtered by date and status and searchable by order number or token; a row expands to show items, prices, counters, payment and pickup times. The filtered list exports to CSV.
- **Menu, Slots, Users:** add counters and items, mark items sold out, generate pickup slots, create staff accounts.

---

## 4. Analytics

### 4.1 Data

The system had no real orders yet, so `analytics/generate_sample_data.py` simulates 20 days of canteen orders in the same shape as the database: a lunch rush from 12:00 to 14:00, slower kitchens during the rush, a mix of online and walk-in orders, and occasional cancellations. This produced 8,843 orders over 18 trading days (Sundays closed).

`analytics/export_orders.sql` exports real orders, order lines and counter tickets (with ready and collection times from the event log) into the same columns, so the analysis runs unchanged on real data.

**All figures below are from simulated data.** They show what the analysis does, not how the canteen behaves.

### 4.2 Method

`analytics/analyze.py` reads the three CSV files and produces seven charts and a findings report (`analytics/results/`). It uses matplotlib and numpy; pandas was planned, but Windows Application Control on the development laptop blocks its compiled libraries, so the analysis uses Python's built-in CSV reader instead.

| Analysis | Measure |
|---|---|
| Peak hours | Average orders per 15-minute window across trading days |
| Day of week | Average orders per weekday |
| Food popularity | Portions sold and revenue per item, paid orders only |
| Counter utilisation | Tickets per hour at each counter |
| Preparation time | Median queued → ready time per counter, lunch rush vs off-peak |
| Waiting time | Order placed → food collected, online vs walk-in |
| Demand forecast | Same-weekday mean per 15-minute window; mean absolute error on the last held-out week |

### 4.3 Results (simulated)

- **Peak:** 12:30, averaging 38 orders per 15 minutes; 56% of orders arrive between 12:00 and 14:00.
- **Busiest counter:** Snacks & Juice (most tickets, because snacks and drinks are added to many orders).
- **Top items:** Veg Meals (2,915 portions), Masala Dosa (2,654), Chicken Biryani (2,319). Highest revenue: Chicken Biryani (₹2,78,280).
- **Preparation time** (median, off-peak → rush): Meals 4.1 → 7.2 min; Snacks & Juice 2.6 → 4.6 min; South Indian 6.6 → 11.6 min.
- **Order to collection** (mean / 90th percentile): online 21.2 / 29.5 min; walk-in 11.1 / 16.6 min. Online orders include the time before the student reaches billing to pay, so they are not directly comparable with walk-in orders.
- **Forecast:** mean absolute error of 3.1 orders per 15-minute window on the held-out week.

### 4.4 What the results suggest

- Staff billing and the busiest counters more heavily from 12:00 to 14:00.
- Preparation slows by roughly 75% in the rush, so pickup slots between 12:00 and 14:00 should have lower capacity than off-peak slots.
- A simple weekday profile already forecasts demand closely enough to plan how much of the top items to prepare before lunch.

These conclusions follow from the assumptions built into the simulation and need to be confirmed with real orders.

---

## 5. Testing

### 5.1 Automated tests

`npm test` runs 39 tests with Vitest, jsdom and Testing Library. The backend is replaced by a small fake (`src/test/mockApi.js`) that answers each request by method and path and records what each screen sent, so the tests check both what the user sees and what the screen sends to the API.

| Area | What is tested |
|---|---|
| Shared parts | Price formatting, status badges, QR token, cart add/remove/checkout, cart kept after a failed checkout, password toggle, CSV quoting, ready alert |
| Login and routing | Login, wrong password, logout, expired session mid-use, each role's landing screen, students kept out of staff screens, admins open all |
| Student | Ordering with a pickup time offered only when every counter has room, rejected orders, tokens, cancelling, counter names on order cards |
| Billing | Payment with the chosen method, walk-in billing, search |
| Counter | Ticket moves, hand-over by token, refused hand-over |
| Admin | Order history filters, search and expanded details |

### 5.2 Defects found by testing

- **Failed checkout threw an unhandled error.** When the backend rejected an order (for example a full pickup slot) the cart's error escaped. The cart now keeps its items so the order can be retried.
- **Reopening the site while logged in showed the login page.** The redirect ran before the saved session finished loading. Pages now wait for the session first.

### 5.3 End-to-end run

The app was run against a real PostgreSQL database with demo data (`database/seed/demo_data.py`) and walked through in a browser: a student ordered with a pickup slot, billing took a UPI payment, the order split across two counters, each counter moved its ticket to ready and handed it over by token, and the admin dashboard showed the result. Every screen was also checked at phone width. Layout problems found in this run were fixed.

The camera QR scanner has not yet been tested with a physical camera.

---

## 6. Limitations and future work

| Limitation | Plan |
|---|---|
| Screens refresh on a timer (4–10 s) instead of being pushed updates | Switch to WebSockets once the backend publishes order events |
| Analytics use simulated data | Collect real orders from a trial with students, rerun `analyze.py`, update section 4 |
| No online payment; payment is recorded at billing | Optional: a payment provider's test mode for online payment |
| Runs on one machine | Host the backend, database and frontend online for the final demo |
| Forecast is a simple weekday average | With enough real data, compare against a regression or time-series model |
