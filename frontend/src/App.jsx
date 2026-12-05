import { useState } from 'react';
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

// Outline icons for the navigation (bottom bar on phones).
const icon = (d) => (
  <svg className="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{d}</svg>
);
const ICONS = {
  student: icon(<><path d="M4 11h16" /><path d="M5 11a7 7 0 0 0 14 0" /><path d="M9 4c0 2 2 2 2 4M13 4c0 2 2 2 2 4" /></>),
  billing: icon(<><rect x="3" y="6" width="18" height="12" rx="2" /><path d="M3 10h18M7 15h3" /></>),
  counter: icon(<><path d="M5 21V11a7 7 0 0 1 14 0v10" /><path d="M3 21h18M12 4V2" /></>),
  admin: icon(<><path d="M4 20V10M10 20V4M16 20v-7M22 20H2" /></>),
};

const SCREENS = [
  { path: '/student', label: 'Menu & orders', role: 'STUDENT', icon: ICONS.student, element: <Student /> },
  { path: '/billing', label: 'Billing', role: 'BILLING_STAFF', icon: ICONS.billing, element: <Billing /> },
  { path: '/counter', label: 'Counter', role: 'COUNTER_STAFF', icon: ICONS.counter, element: <Counter /> },
  { path: '/admin', label: 'Admin', role: 'ADMIN', icon: ICONS.admin, element: <Admin /> },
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

function ThemeToggle() {
  const [theme, setTheme] = useState(() => document.documentElement.dataset.theme || 'dark');
  function flip() {
    const next = theme === 'light' ? 'dark' : 'light';
    document.documentElement.dataset.theme = next;
    localStorage.setItem('theme', next);
    setTheme(next);
  }
  return (
    <button className="ghost theme-toggle" onClick={flip} aria-label={`Switch to ${theme === 'light' ? 'dark' : 'light'} theme`} title="Toggle theme">
      {theme === 'light' ? '☾' : '☀'}
    </button>
  );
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
              <NavLink key={s.path} to={s.path}>{s.icon}<span>{s.label}</span></NavLink>
            ))}
            <div className="session">
              <span className="avatar" aria-hidden="true">{initials(user.fullName)}</span>
              <span className="who">{user.fullName}</span>
              <ThemeToggle />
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
