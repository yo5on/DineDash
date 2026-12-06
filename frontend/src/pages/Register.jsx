import { useState } from 'react';
import AuthLayout from './AuthLayout.jsx';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api.js';
import PasswordInput from '../components/PasswordInput.jsx';

// Self-registration creates STUDENT accounts only; staff accounts come from an admin.
export default function Register() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ fullName: '', email: '', password: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  async function submit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await api('/auth/register', { method: 'POST', body: form });
      navigate('/login', { state: { registered: form.email } });
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <AuthLayout>
    <form onSubmit={submit}>
      <h1>Create your account</h1>
      <p className="lede">For students. Staff accounts are set up by an admin.</p>
      <label>Full name <input value={form.fullName} onChange={set('fullName')} required maxLength={120} /></label>
      <label>Email <input type="email" value={form.email} onChange={set('email')} required maxLength={160} /></label>
      <label>Password <PasswordInput value={form.password} onChange={set('password')} required minLength={8} maxLength={72} /></label>
      {error && <p className="error" role="alert">{error}</p>}
      <button type="submit" disabled={busy}>{busy ? 'Creating account…' : 'Create account'}</button>
      <p className="alt">Have an account? <Link to="/login">Log in</Link></p>
    </form>
    </AuthLayout>
  );
}
