import { describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import App from './App.jsx';
import { getToken } from './api.js';
import { mockApi, sent } from './test/mockApi.js';
import { renderApp } from './test/render.jsx';

const user = (role, extra = {}) => ({ id: 1, fullName: 'Test Person', email: 't@x.in', role, ...extra });

// Every screen loads some data on mount; give them empty answers so routing can be tested alone.
const EMPTY = {
  'GET /menu': [], 'GET /orders/mine': [], 'GET /orders': [], 'GET /counters': [],
  'GET /counters/1/tickets': [],
};

describe('login and role routing', () => {
  it('sends a logged-out visitor to the login page', async () => {
    mockApi(EMPTY);
    renderApp(<App />, { route: '/admin' });
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();
  });

  it('logs a student in, stores the token and opens the student screen', async () => {
    const spy = mockApi({ ...EMPTY, 'POST /auth/login': { accessToken: 'jwt-123', user: user('STUDENT') } });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/login' });
    await u.type(screen.getByLabelText(/email or username/i), 'student@college.edu');
    await u.type(screen.getByLabelText(/^password/i, { selector: 'input' }), 'secret123');
    await u.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByRole('heading', { level: 1, name: /^Hey,/ })).toBeInTheDocument();
    expect(getToken()).toBe('jwt-123');
    expect(sent(spy, 'POST', '/auth/login')).toEqual([{ email: 'student@college.edu', password: 'secret123' }]);
  });

  it('shows the server error on a bad login', async () => {
    mockApi({ 'POST /auth/login': () => { throw { status: 401, detail: 'Invalid email or password' }; } });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/login' });
    await u.type(screen.getByLabelText(/email or username/i), 'x');
    await u.type(screen.getByLabelText(/^password/i, { selector: 'input' }), 'y');
    await u.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
  });

  it.each([
    ['STUDENT', '/student', /^Hey,/],
    ['BILLING_STAFF', '/billing', 'Billing counter'],
    ['COUNTER_STAFF', '/counter', 'Counter dashboard'],
    ['ADMIN', '/admin', 'Admin'],
  ])('lands %s on %s', async (role, _path, heading) => {
    mockApi({ ...EMPTY, 'GET /auth/me': user(role, role === 'COUNTER_STAFF' ? { counterId: 1 } : {}) });
    renderApp(<App />, { route: '/', loggedIn: true });
    expect(await screen.findByRole('heading', { level: 1, name: heading })).toBeInTheDocument();
  });

  it('keeps a student out of staff screens', async () => {
    mockApi({ ...EMPTY, 'GET /auth/me': user('STUDENT') });
    renderApp(<App />, { route: '/billing', loggedIn: true });
    expect(await screen.findByRole('heading', { level: 1, name: /^Hey,/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Billing' })).not.toBeInTheDocument();
  });

  it('lets an admin open every screen', async () => {
    mockApi({ ...EMPTY, 'GET /auth/me': user('ADMIN') });
    renderApp(<App />, { route: '/billing', loggedIn: true });
    expect(await screen.findByRole('heading', { name: 'Billing counter' })).toBeInTheDocument();
    for (const name of ['Menu & orders', 'Billing', 'Counter', 'Admin']) {
      expect(screen.getByRole('link', { name })).toBeInTheDocument();
    }
  });

  it('logs out and clears the token', async () => {
    mockApi({ ...EMPTY, 'GET /auth/me': user('STUDENT') });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/student', loggedIn: true });
    await u.click(await screen.findByRole('button', { name: 'Log out' }));
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();
    expect(getToken()).toBeNull();
  });

  it('drops a token the backend rejects', async () => {
    mockApi({ 'GET /auth/me': () => { throw { status: 401, detail: 'expired' }; } });
    renderApp(<App />, { route: '/student', loggedIn: true });
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();
    expect(getToken()).toBeNull();
  });

  it('keeps the token when the server fails for another reason', async () => {
    mockApi({ 'GET /auth/me': () => { throw { status: 503, detail: 'waking up' }; } });
    renderApp(<App />, { route: '/student', loggedIn: true });
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument();
    expect(getToken()).not.toBeNull();
  });

  it('says plainly when the server cannot be reached', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    const u = userEvent.setup();
    renderApp(<App />, { route: '/login' });
    await u.type(screen.getByLabelText(/email or username/i), 'x');
    await u.type(screen.getByLabelText(/^password/i, { selector: 'input' }), 'y');
    await u.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent("Can't reach the server");
  });
});

describe('expired session', () => {
  it('returns to the login page when the backend rejects the token mid-session', async () => {
    let expired = false;
    mockApi({
      'GET /auth/me': { id: 1, fullName: 'T', role: 'STUDENT' },
      'GET /menu': [], 'GET /orders/mine': () => { if (expired) throw { status: 401, detail: 'expired' }; return []; },
    });
    renderApp(<App />, { route: '/student', loggedIn: true });
    await screen.findByRole('heading', { level: 1, name: /^Hey,/ });
    expired = true;
    expect(await screen.findByRole('heading', { name: 'Welcome back' }, { timeout: 7000 })).toBeInTheDocument();
    expect(getToken()).toBeNull();
  }, 10000);

  it('does not treat a wrong password as an expired session', async () => {
    mockApi({ 'POST /auth/login': () => { throw { status: 401, detail: 'Invalid email or password' }; } });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/login' });
    await u.type(screen.getByLabelText(/email or username/i), 'x');
    await u.type(screen.getByLabelText(/^password/i, { selector: 'input' }), 'y');
    await u.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
  });
});
