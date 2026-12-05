import { describe, expect, it } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import App from '../App.jsx';
import { mockApi } from '../test/mockApi.js';
import { renderApp } from '../test/render.jsx';

const today = new Date();
const at = (daysAgo, h) => { const d = new Date(today); d.setDate(d.getDate() - daysAgo); d.setHours(h, 0, 0, 0); return d.toISOString(); };
const order = (id, status, createdAt, extra = {}) => ({
  id, status, createdAt, channel: 'ONLINE', totalAmount: 100, token: status === 'PENDING_PAYMENT' ? null : `TK${id}AB`,
  paidAt: status === 'PENDING_PAYMENT' ? null : createdAt, pickupTime: null,
  items: [{ menuItemId: 1, name: 'Veg Meals', counterId: 2, quantity: 2, unitPrice: 50 }],
  tickets: [{ id, counterId: 2, status: 'QUEUED' }], ...extra,
});
const ORDERS = [order(1, 'COLLECTED', at(0, 12)), order(2, 'PENDING_PAYMENT', at(0, 13)), order(3, 'COLLECTED', at(1, 12))];

function setup() {
  const byStatus = Object.fromEntries(['PENDING_PAYMENT', 'PAID', 'PREPARING', 'READY', 'COLLECTED', 'CANCELLED']
    .map((s) => [`GET /orders?status=${s}`, ORDERS.filter((o) => o.status === s)]));
  mockApi({
    'GET /auth/me': { id: 1, fullName: 'A', role: 'ADMIN' },
    'GET /counters': [{ id: 2, name: 'Meals', active: true }],
    ...byStatus,
  });
  renderApp(<App />, { route: '/admin', loggedIn: true });
}
const rows = () => screen.getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell')[0].textContent);

describe('Admin orders tab', () => {
  it("shows today's orders newest first and filters by status, search and date", async () => {
    setup();
    const u = userEvent.setup();
    await u.click(await screen.findByRole('button', { name: 'Orders' }));
    await screen.findByText('TK1AB');
    expect(rows()).toEqual(['2', '1']);

    await u.selectOptions(screen.getByLabelText('Status'), 'COLLECTED');
    expect(rows()).toEqual(['1']);

    await u.selectOptions(screen.getByLabelText('Status'), '');
    await u.click(screen.getByRole('button', { name: 'All dates' }));
    expect(rows()).toEqual(['2', '1', '3']);

    await u.type(screen.getByLabelText('Search'), 'tk3');
    expect(rows()).toEqual(['3']);
  });

  it('expands an order to show its items and counters', async () => {
    setup();
    const u = userEvent.setup();
    await u.click(await screen.findByRole('button', { name: 'Orders' }));
    await u.click(await screen.findByText('TK1AB'));
    expect(screen.getByText(/2 × Veg Meals · ₹50.00 · Meals/)).toBeInTheDocument();
    expect(screen.getByText(/Meals: QUEUED/)).toBeInTheDocument();
  });
});
