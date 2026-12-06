import { createContext, useContext, useEffect, useState } from 'react';
import { SESSION_EXPIRED, api, getToken, setToken } from './api.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(Boolean(getToken()));

  // Restore the session from a stored token; drop it if the backend rejects it.
  useEffect(() => {
    if (!getToken()) return;
    api('/auth/me')
      .then(setUser)
      // api() already drops the token on 401; other failures (server asleep, offline) keep it for the next try.
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  // Any request rejected with 401 logs the user out; the route guards then show the login page.
  useEffect(() => {
    const expire = () => setUser(null);
    window.addEventListener(SESSION_EXPIRED, expire);
    return () => window.removeEventListener(SESSION_EXPIRED, expire);
  }, []);

  async function login(email, password) {
    const res = await api('/auth/login', { method: 'POST', body: { email, password } });
    setToken(res.accessToken);
    setUser(res.user);
    return res.user;
  }

  function logout() {
    setToken(null);
    setUser(null);
  }

  return <AuthContext.Provider value={{ user, loading, login, logout }}>{children}</AuthContext.Provider>;
}

export const useAuth = () => useContext(AuthContext);
