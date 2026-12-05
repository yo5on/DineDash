import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AuthProvider } from '../auth.jsx';
import { setToken } from '../api.js';

/** Render inside the router and auth context. Pass `user` to start logged in (GET /auth/me must be mocked). */
export function renderApp(ui, { route = '/', loggedIn = false } = {}) {
  if (loggedIn) setToken('test-token');
  return render(
    <MemoryRouter initialEntries={[route]}>
      <AuthProvider>{ui}</AuthProvider>
    </MemoryRouter>,
  );
}
