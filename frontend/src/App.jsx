import { Navigate, NavLink, Route, Routes } from 'react-router-dom';
import { useAuth } from './auth.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Student from './pages/Student.jsx';
import Billing from './pages/Billing.jsx';
import Counter from './pages/Counter.jsx';
import Admin from './pages/Admin.jsx';

// Which screen each backend Role lands on. Admins may open every screen.
export const HOME = { STUDENT: '/student', BILLING_STAFF: '/billing', COUNTER_STAFF: '/counter', ADMIN: '/admin' };

const SCREENS = [
  { path: '/student', label: 'Menu & orders', role: 'STUDENT', element: <Student /> },
  { path: '/billing', label: 'Billing', role: 'BILLING_STAFF', element: <Billing /> },
  { path: '/counter', label: 'Counter', role: 'COUNTER_STAFF', element: <Counter /> },
  { path: '/admin', label: 'Admin', role: 'ADMIN', element: <Admin /> },
];

const canOpen = (user, role) => user.role === role || user.role === 'ADMIN';

function RequireRole({ role, children }) {
  const { user, loading } = useAuth();
  if (loading) return <p>Loading…</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!canOpen(user, role)) return <Navigate to={HOME[user.role]} replace />;
  return children;
}

export default function App() {
  const { user, logout } = useAuth();

  return (
    <>
      <header className="topbar">
        <strong>DineDash</strong>
        {user && (
          <nav>
            {SCREENS.filter((s) => canOpen(user, s.role)).map((s) => (
              <NavLink key={s.path} to={s.path}>{s.label}</NavLink>
            ))}
            <span className="who">{user.fullName}</span>
            <button onClick={logout}>Log out</button>
          </nav>
        )}
      </header>
      <main>
        <Routes>
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />
          {SCREENS.map((s) => (
            <Route key={s.path} path={s.path} element={<RequireRole role={s.role}>{s.element}</RequireRole>} />
          ))}
          <Route path="*" element={<Navigate to={user ? HOME[user.role] : '/login'} replace />} />
        </Routes>
      </main>
    </>
  );
}
