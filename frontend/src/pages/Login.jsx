import { useState } from 'react';
import AuthLayout from './AuthLayout.jsx';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { HOME } from '../App.jsx';
import PasswordInput from '../components/PasswordInput.jsx';

export default function Login() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const registered = useLocation().state?.registered;
  const [email, setEmail] = useState(registered ?? '');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const user = await login(email, password);
      navigate(HOME[user.role], { replace: true });
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <AuthLayout>
    <form onSubmit={submit}>
      <h1>Welcome back</h1>
      <p className="lede">Log in to order ahead and skip the queue.</p>
      {registered && <p className="notice" role="status">Account created. Log in to continue.</p>}
      <label>Email or username <input type="text" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} required /></label>
      <label>Password <PasswordInput value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
      {error && <p className="error" role="alert">{error}</p>}
      <button type="submit" disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</button>
      <p className="alt">New student? <Link to="/register">Create an account</Link></p>
    </form>
    </AuthLayout>
  );
}
