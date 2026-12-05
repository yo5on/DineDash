import { Navigate, NavLink, Route, Routes } from 'react-router-dom';
import { useAuth } from './auth.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Student from './pages/Student.jsx';
import Billing from './pages/Billing.jsx';
import Counter from './pages/Counter.jsx';
import Admin from './pages/Admin.jsx';
import { Logo } from './pages/AuthLayout.jsx';

// Which screen each backend Role lands on. Admins may open every screen.
export const HOME = { STUDENT: '/student', BILLING_STAFF: '/billing', COUNTER_STAFF: '/counter', ADMIN: '/admin' };

const SCREENS = [
  { path: '/student', label: 'Menu & orders', role: 'STUDENT', element: <Student /> },
  { path: '/billing', label: 'Billing', role: 'BILLING_STAFF', element: <Billing /> },
  { path: '/counter', label: 'Counter', role: 'COUNTER_STAFF', element: <Counter /> },
  { path: '/admin', label: 'Admin', role: 'ADMIN', element: <Admin /> },
];

const initials = (name = '') => name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('');

const canOpen =(user, role) => user.role === role || user.role === 'ADMIN';

function RequireRole({ role, children }) {
  const { user, loading } = useAuth();
  if (loading) return <p>Loading…</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!canOpen(user, role)) return <Navigate to={HOME[user.role]} replace />;
  return children;
}

// Logged-out pages and the catch-all wait for the stored session, then send logged-in users home.
function Public({ children }) {
  const { user, loading } = useAuth();
  if (loading) return <p>Loading…</p>;
  return user ? <Navigate to={HOME[user.role]} replace /> : children;
}

export default function App() {
  const { user, logout } = useAuth();

  return (
    <>
      {user && (
        <header className="topbar">
          <Logo />
          <nav>
            {SCREENS.filter((s) => canOpen(user, s.role)).map((s) => (
              <NavLink key={s.path} to={s.path}>{s.label}</NavLink>
            ))}
            <div className="session">
              <span className="avatar" aria-hidden="true">{initials(user.fullName)}</span>
              <span className="who">{user.fullName}</span>
              <button className="ghost" onClick={logout}>Log out</button>
            </div>
          </nav>
        </header>
      )}
      {/* Logged-out pages (login/register) render their own full-screen layout. */}
      <main className={user ? undefined : 'bare'}>
        <Routes>
          <Route path="/login" element={<Public><Login /></Public>} />
          <Route path="/register" element={<Public><Register /></Public>} />
          {SCREENS.map((s) => (
            <Route key={s.path} path={s.path} element={<RequireRole role={s.role}>{s.element}</RequireRole>} />
          ))}
          <Route path="*" element={<Public><Navigate to="/login" replace /></Public>} />
        </Routes>
      </main>
    </>
  );
}
