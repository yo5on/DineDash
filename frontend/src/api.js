const TOKEN_KEY = 'dinedash.token';
export const SESSION_EXPIRED = 'dinedash:session-expired';

export const getToken = () => localStorage.getItem(TOKEN_KEY);
export const setToken = (t) => (t ? localStorage.setItem(TOKEN_KEY, t) : localStorage.removeItem(TOKEN_KEY));

/** fetch wrapper for the backend: JSON in/out, bearer token, throws with the server's error message. */
export async function api(path, { method = 'GET', body } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;

  // VITE_API_URL is the hosted backend's origin; unset in dev, where Vite proxies /api.
  const res = await fetch(`${import.meta.env.VITE_API_URL ?? ''}/api${path}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
    .catch(() => { throw new Error("Can't reach the server. Check your connection and try again."); });
  const data = res.status === 204 ? null : await res.json().catch(() => null);
  // A rejected token means the session expired: drop it and tell the app to log out.
  if (res.status === 401 && token) {
    setToken(null);
    window.dispatchEvent(new Event(SESSION_EXPIRED));
  }
  if (!res.ok) {
    const err = new Error(data?.detail ?? data?.message ?? `Request failed (${res.status})`);
    err.status = res.status;
    throw err;
  }
  return data;
}
