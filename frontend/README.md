# DineDash frontend

React 19 + Vite app with one screen per role: student ordering, billing POS, food counter and admin.

## Run

Needs Node.js 20+ and the backend running (see `../backend/README.md`).

```powershell
npm install
npm run dev        # http://localhost:5173
npm test           # unit and screen tests (Vitest)
npm run build      # production build in dist/
```

For a demo with data, start the backend, then load the dev admins and demo data from the repo root:

```powershell
psql "postgresql://dinedash:dinedash@localhost:5432/dinedash" -f database/seed/dev_users.sql
python database/seed/demo_data.py
```

This creates 5 counters, the canteen menu, today's pickup slots and logins for a student, billing and each counter
(listed at the top of `database/seed/demo_data.py`).

The dev server proxies `/api` to the backend at `http://localhost:8080`. Set `API_URL` to point it somewhere else.
The camera QR scanner only works on `localhost` or HTTPS.

## Screens

After login each role lands on its own screen. Admins can open all of them. Logged-out users are sent to `/login`.

| Path | Role | What it does |
|------|------|--------------|
| `/login`, `/register` | anyone | Log in with email or username; students register themselves |
| `/student` | STUDENT | Menu grouped by counter, cart, optional pickup slot, live order status per counter, pickup token and QR code, a sound and browser notification when food is ready, cancel unpaid orders, past orders |
| `/billing` | BILLING_STAFF | Search and pay waiting online orders (Cash / UPI / Card), bill walk-in orders, show the token and QR code to hand over |
| `/counter` | COUNTER_STAFF | Queued → Preparing → Ready ticket board for the staff member's counter; hand over food by typing the token or scanning the QR code; beeps when a new ticket arrives |
| `/admin` | ADMIN | Live analytics (orders, revenue, peak hours, food popularity, counter load), order history filtered by date, status or token with CSV export, menu and counter management, pickup slot generation, staff accounts |

If the session expires (after 8 hours by default), the next request logs the user out and returns to the login page.
Every screen is laid out for phone width; on phones the student's cart sticks to the bottom once it has items.

Pickup times on the student screen are only offered when every counter in the cart has a free place at that time,
because the backend reserves a place at each counter.

## Live updates

Screens refresh from the backend on a timer: student orders every 5 s, billing every 5 s, counter tickets every 4 s
and admin analytics every 10 s. This will be replaced by WebSocket push once the backend sends order events.

## Code layout

```
src/
  main.jsx              entry point: router + auth provider
  App.jsx               top bar, routes and role guards
  api.js                fetch wrapper: JSON, bearer token, server error messages
  auth.jsx              login state, restores the session from the stored token
  components/
    ui.jsx              MenuCart, StatusBadge, TokenQR, usePolling, money/time formatting
    QrScanner.jsx       camera scanner, loaded only when opened
  pages/                Login, Register, Student, Billing, Counter, Admin
  test/                 test setup, fake backend (mockApi) and render helper
  styles.css            theme colours and all screen styles
```

## Tests

`npm test` runs Vitest with jsdom and Testing Library. The backend is replaced by `src/test/mockApi.js`, which
answers requests by `"METHOD /path"` and records what each screen sent.

| File | Covers |
|------|--------|
| `components/ui.test.jsx` | price formatting, status badges, token QR, cart add/remove/checkout and keeping the cart on failure |
| `App.test.jsx` | login, bad login, logout, expired session, each role's landing screen, students kept out of staff screens |
| `pages/screens.test.jsx` | student ordering with pickup slots, rejected orders, tokens, cancelling; billing payment and walk-ins; counter ticket moves and pickup |

The tests check the screens against a fake backend. Run the app against the real backend to test them together.
