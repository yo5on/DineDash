import { describe, expect, it, vi } from 'vitest';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Student from './Student.jsx';
import Billing from './Billing.jsx';
import App from '../App.jsx';
import { mockApi, sent } from '../test/mockApi.js';
import { renderApp } from '../test/render.jsx';

const MENU = [
  { id: 1, name: 'Masala Dosa', price: 50, counterId: 1, counterName: 'South Indian' },
  { id: 2, name: 'Veg Meals', price: 70, counterId: 2, counterName: 'Meals' },
];
const order = (o) => ({
  id: 7, channel: 'ONLINE', status: 'PENDING_PAYMENT', totalAmount: 50, token: null, pickupTime: null,
  createdAt: '2026-12-05T12:05:00Z', paidAt: null, items: [{ menuItemId: 1, name: 'Masala Dosa', counterId: 1, quantity: 1, unitPrice: 50 }],
  tickets: [], ...o,
});
const me = (role, extra = {}) => ({ 'GET /auth/me': { id: 1, fullName: 'T', role, ...extra } });

describe('Student screen', () => {
  it('places an order with a pickup time open at every counter in it', async () => {
    const slot = (counterId, startsAt, remaining = 5) => ({ id: counterId, counterId, startsAt, remaining });
    const spy = mockApi({
      ...me('STUDENT'),
      'GET /menu': MENU,
      'GET /orders/mine': [],
      'GET /counters/1/slots': [slot(1, '2026-12-05T12:00:00Z'), slot(1, '2026-12-05T12:15:00Z')],
      // 12:15 is full at counter 2, so only 12:00 is offered.
      'GET /counters/2/slots': [slot(2, '2026-12-05T12:00:00Z'), slot(2, '2026-12-05T12:15:00Z', 0)],
      'POST /orders': order({ totalAmount: 120 }),
    });
    const u = userEvent.setup();
    renderApp(<Student />, { loggedIn: true });

    const picker = await screen.findByLabelText(/pickup time/i);
    await waitFor(() => expect(within(picker).getAllByRole('option')).toHaveLength(2));
    const plus = await screen.findAllByRole('button', { name: /^Add one/ });
    await u.click(plus[0]);
    await u.click(plus[1]);
    await u.selectOptions(picker, '2026-12-05T12:00:00Z');
    await u.click(screen.getByRole('button', { name: 'Place order' }));

    expect(await screen.findByText(/Order #7 placed/)).toBeInTheDocument();
    expect(sent(spy, 'POST', '/orders')).toEqual([{
      items: [{ menuItemId: 1, quantity: 1 }, { menuItemId: 2, quantity: 1 }],
      pickupTime: '2026-12-05T12:00:00Z',
    }]);
  });

  it('shows the error when the order is rejected', async () => {
    mockApi({
      ...me('STUDENT'), 'GET /menu': MENU, 'GET /orders/mine': [], 'GET /counters/1/slots': [], 'GET /counters/2/slots': [],
      'POST /orders': () => { throw { status: 409, detail: 'Pickup slot is full' }; },
    });
    const u = userEvent.setup();
    renderApp(<Student />, { loggedIn: true });
    await u.click((await screen.findAllByRole('button', { name: /^Add one/ }))[0]);
    await u.click(screen.getByRole('button', { name: 'Place order' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Pickup slot is full');
  });

  it('shows the pickup token once paid and highlights ready orders', async () => {
    mockApi({
      ...me('STUDENT'), 'GET /menu': [],
      'GET /orders/mine': [order({ id: 3, status: 'READY', token: 'QX7P2M', tickets: [{ id: 1, counterId: 1, status: 'READY' }] })],
    });
    renderApp(<Student />, { loggedIn: true });
    expect((await screen.findAllByText('QX7P2M')).length).toBeGreaterThan(0);
    expect(screen.getByText(/your food is ready/i)).toBeInTheDocument();
  });

  it('cancels an unpaid order', async () => {
    const spy = mockApi({
      ...me('STUDENT'), 'GET /menu': [], 'GET /orders/mine': [order()],
      'POST /orders/7/cancel': order({ status: 'CANCELLED' }),
    });
    const u = userEvent.setup();
    const ask = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    renderApp(<Student />, { loggedIn: true });
    const cancelled = () => spy.mock.calls.some(([url]) => url === '/api/orders/7/cancel');
    await u.click(await screen.findByRole('button', { name: 'Cancel' }));
    expect(cancelled()).toBe(false); // declined the confirm
    await u.click(screen.getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(cancelled()).toBe(true));
    ask.mockRestore();
  });
});

describe('Billing screen', () => {
  it('takes payment for a waiting online order with the chosen method', async () => {
    const spy = mockApi({
      ...me('BILLING_STAFF'), 'GET /menu': MENU,
      'GET /orders?status=PENDING_PAYMENT': [order()],
      'POST /orders/7/payment': order({ status: 'PAID', token: 'PAID77', tickets: [{ id: 1, counterId: 1, status: 'QUEUED' }] }),
    });
    const u = userEvent.setup();
    renderApp(<Billing />, { loggedIn: true });
    await u.click(screen.getByRole('button', { name: 'UPI' }));
    await u.click(await screen.findByRole('button', { name: /^Mark paid/ }));

    expect(await screen.findByText('PAID77')).toBeInTheDocument();
    expect(screen.getByText(/sent to 1 counter\b/i)).toBeInTheDocument();
    expect(sent(spy, 'POST', '/orders/7/payment')).toEqual([{ method: 'UPI' }]);
  });

  it('bills a walk-in order and pays it straight away', async () => {
    const spy = mockApi({
      ...me('BILLING_STAFF'), 'GET /menu': MENU, 'GET /orders?status=PENDING_PAYMENT': [],
      'POST /orders': order({ id: 9, channel: 'WALK_IN' }),
      'POST /orders/9/payment': order({ id: 9, status: 'PAID', token: 'WALK09', tickets: [] }),
    });
    const u = userEvent.setup();
    renderApp(<Billing />, { loggedIn: true });
    await u.click((await screen.findAllByRole('button', { name: /^Add one/ }))[1]);
    await u.type(screen.getByLabelText('Cash given'), '100');
    expect(screen.getByText('Change').nextSibling).toHaveTextContent('₹30.00');
    await u.click(screen.getByRole('button', { name: /bill & take cash/i }));

    expect(await screen.findByText('WALK09')).toBeInTheDocument();
    expect(sent(spy, 'POST', '/orders')).toEqual([{ items: [{ menuItemId: 2, quantity: 1 }] }]);
    expect(sent(spy, 'POST', '/orders/9/payment')).toEqual([{ method: 'CASH' }]);
  });
});

describe('Counter screen', () => {
  const ticket = (id, status) => ({
    id, orderId: id, token: `TOK00${id}`, channel: 'ONLINE', counterId: 1, status,
    createdAt: '2026-12-05T12:00:00Z', items: [{ name: 'Masala Dosa', quantity: 2 }],
  });

  it('shows tickets in their status columns and moves them on', async () => {
    const spy = mockApi({
      ...me('COUNTER_STAFF', { counterId: 1 }),
      'GET /counters': [{ id: 1, name: 'South Indian', active: true }],
      'GET /counters/1/tickets': [ticket(1, 'QUEUED'), ticket(2, 'PREPARING'), ticket(3, 'READY')],
      'POST /tickets/1/status': ticket(1, 'PREPARING'),
      'POST /tickets/2/status': ticket(2, 'READY'),
    });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/counter', loggedIn: true });
    expect(await screen.findByRole('heading', { name: 'South Indian counter' })).toBeInTheDocument();
    await screen.findByText('TOK001');

    await u.click(screen.getByRole('button', { name: /Start preparing/ }));
    await u.click(screen.getByRole('button', { name: /Mark ready/ }));
    expect(sent(spy, 'POST', '/tickets/1/status')).toEqual([{ status: 'PREPARING' }]);
    expect(sent(spy, 'POST', '/tickets/2/status')).toEqual([{ status: 'READY' }]);
  });

  it('hands over food for a typed token', async () => {
    const spy = mockApi({
      ...me('COUNTER_STAFF', { counterId: 1 }), 'GET /counters': [], 'GET /counters/1/tickets': [],
      'POST /counters/1/pickup': { ...ticket(3, 'COLLECTED'), token: 'AB12CD' },
    });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/counter', loggedIn: true });
    await u.type(await screen.findByLabelText(/pickup token/i), 'ab12cd');
    await u.click(screen.getByRole('button', { name: 'Hand over' }));

    expect(await screen.findByText(/Handed over AB12CD/)).toBeInTheDocument();
    expect(sent(spy, 'POST', '/counters/1/pickup')).toEqual([{ token: 'AB12CD' }]);
  });

  it('shows why a pickup was refused', async () => {
    mockApi({
      ...me('COUNTER_STAFF', { counterId: 1 }), 'GET /counters': [], 'GET /counters/1/tickets': [],
      'POST /counters/1/pickup': () => { throw { status: 409, detail: 'Order is not ready yet' }; },
    });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/counter', loggedIn: true });
    await u.type(await screen.findByLabelText(/pickup token/i), 'ZZ');
    await u.click(screen.getByRole('button', { name: 'Hand over' }));
    expect(await screen.findByText('Order is not ready yet')).toBeInTheDocument();
  });
});

describe('Student order card', () => {
  it('names each counter and shows its ticket status', async () => {
    mockApi({
      'GET /auth/me': { id: 1, fullName: 'T', role: 'STUDENT' }, 'GET /menu': MENU,
      'GET /counters/1/slots': [], 'GET /counters/2/slots': [],
      'GET /orders/mine': [order({ status: 'PREPARING', token: 'AMX98N', tickets: [{ id: 1, counterId: 1, status: 'PREPARING' }, { id: 2, counterId: 2, status: 'QUEUED' }] })],
    });
    const { container } = renderApp(<Student />, { loggedIn: true });
    await screen.findAllByText('AMX98N');
    await waitFor(() => expect(container.querySelector('.ticket-status')).toHaveTextContent('South Indian'));
    const card = within(container.querySelector('.ticket-status'));
    expect(card.getByText('Meals')).toBeInTheDocument();
    expect(card.getByText('PREPARING')).toBeInTheDocument();
    expect(card.queryByText(/Counter 1/)).not.toBeInTheDocument();
  });
});

describe('Billing search', () => {
  it('filters waiting orders by order number or item name', async () => {
    mockApi({
      'GET /auth/me': { id: 1, fullName: 'T', role: 'BILLING_STAFF' }, 'GET /menu': MENU,
      'GET /orders?status=PENDING_PAYMENT': [
        order({ id: 7 }),
        order({ id: 8, items: [{ menuItemId: 2, name: 'Veg Meals', counterId: 2, quantity: 1, unitPrice: 70 }] }),
      ],
    });
    const u = userEvent.setup();
    renderApp(<Billing />, { loggedIn: true });
    expect(await screen.findAllByRole('button', { name: /^Mark paid/ })).toHaveLength(2);

    await u.type(screen.getByLabelText('Search waiting orders'), 'veg');
    expect(screen.getAllByRole('button', { name: /^Mark paid/ })).toHaveLength(1);
    expect(screen.getByText(/#8/)).toBeInTheDocument();

    await u.clear(screen.getByLabelText('Search waiting orders'));
    await u.type(screen.getByLabelText('Search waiting orders'), '#99');
    expect(screen.getByText('No waiting order matches.')).toBeInTheDocument();
  });
});

describe('Student status card', () => {
  const base = { 'GET /auth/me': { id: 1, fullName: 'Asha Rao', role: 'STUDENT' }, 'GET /counters/1/slots': [], 'GET /counters/2/slots': [] };

  it('greets the student and shows the canteen as open when there are no active orders', async () => {
    mockApi({ ...base, 'GET /menu': MENU, 'GET /orders/mine': [] });
    renderApp(<Student />, { loggedIn: true });
    expect(await screen.findByText('2 dishes')).toBeInTheDocument();
    expect(screen.getByText('OPEN')).toBeInTheDocument();
  });

  it('shows the pickup pass with counter progress for an active order', async () => {
    mockApi({
      ...base, 'GET /menu': MENU,
      'GET /orders/mine': [order({ status: 'PREPARING', token: 'PASS42', tickets: [{ id: 1, counterId: 1, status: 'READY' }, { id: 2, counterId: 2, status: 'PREPARING' }] })],
    });
    renderApp(<Student />, { loggedIn: true });
    expect(await screen.findByText('1 of 2 counters ready')).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Order progress' })).toHaveTextContent(/Your food is being made/);
  });
});

describe('Register screen', () => {
  it('shows progress while the server is slow, then lands on login with a notice', async () => {
    let finish;
    mockApi({ 'POST /auth/register': () => new Promise((r) => { finish = r; }) });
    const u = userEvent.setup();
    renderApp(<App />, { route: '/register' });

    await u.type(screen.getByLabelText(/full name/i), 'Asha K');
    await u.type(screen.getByLabelText(/email/i), 'asha@example.com');
    await u.type(screen.getByLabelText(/^password/i), 'longenough1');
    await u.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByRole('button', { name: /Creating account/ })).toBeDisabled();
    finish({ id: 2 });
    expect(await screen.findByText(/Account created/)).toBeInTheDocument();
    expect(screen.getByLabelText(/email or username/i)).toHaveValue('asha@example.com');
  });
});
