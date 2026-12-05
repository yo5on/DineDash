# DineDash frontend

React + Vite app for the student, billing, counter and admin screens.

```powershell
npm install
npm run dev
```

The dev server runs on http://localhost:5173 and proxies `/api` to the backend at `http://localhost:8080`.
Set `API_URL` to point it somewhere else.

After login, each role lands on its own screen (`/student`, `/billing`, `/counter`, `/admin`); admins can open all of them.
