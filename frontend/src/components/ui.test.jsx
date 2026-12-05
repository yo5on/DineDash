import { describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MenuCart, StatusBadge, TokenQR, money } from './ui.jsx';

const MENU = [
  { id: 1, name: 'Masala Dosa', price: 50, counterId: 1, counterName: 'South Indian' },
  { id: 2, name: 'Veg Meals', price: 70, counterId: 2, counterName: 'Meals' },
];

describe('money', () => {
  it('formats rupees with two decimals', () => {
    expect(money(50)).toBe('₹50.00');
    expect(money('12.5')).toBe('₹12.50');
    expect(money(undefined)).toBe('₹0.00');
  });
});

describe('StatusBadge', () => {
  it('shows a readable status with a status class', () => {
    render(<StatusBadge status="PENDING_PAYMENT" />);
    const badge = screen.getByText('PENDING PAYMENT');
    expect(badge).toHaveClass('badge-pending_payment');
  });
});

describe('TokenQR', () => {
  it('shows the token text and a QR code', () => {
    const { container } = render(<TokenQR token="AB12CD" />);
    expect(screen.getByText('AB12CD')).toBeInTheDocument();
    expect(container.querySelector('svg')).not.toBeNull();
  });
});

describe('MenuCart', () => {
  it('groups items by counter', () => {
    render(<MenuCart menu={MENU} onCheckout={vi.fn()} checkoutLabel="Place order" />);
    expect(screen.getByRole('heading', { name: 'South Indian' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Meals' })).toBeInTheDocument();
  });

  it('adds items, totals them and sends the lines on checkout', async () => {
    const user = userEvent.setup();
    const onCheckout = vi.fn().mockResolvedValue();
    render(<MenuCart menu={MENU} onCheckout={onCheckout} checkoutLabel="Place order" />);
    const checkout = screen.getByRole('button', { name: 'Place order' });
    expect(checkout).toBeDisabled();

    const plus = screen.getAllByRole('button', { name: /^Add one/ });
    await user.click(plus[0]);
    await user.click(plus[0]);
    await user.click(plus[1]);
    expect(screen.getByText('₹170.00')).toBeInTheDocument();

    await user.click(checkout);
    expect(onCheckout).toHaveBeenCalledWith([{ menuItemId: 1, quantity: 2 }, { menuItemId: 2, quantity: 1 }]);
    expect(screen.getByText('Nothing added yet.')).toBeInTheDocument();
  });

  it('removes an item when its quantity drops to zero', async () => {
    const user = userEvent.setup();
    render(<MenuCart menu={MENU} onCheckout={vi.fn()} checkoutLabel="Place order" />);
    await user.click(screen.getAllByRole('button', { name: /^Add one/ })[0]);
    await user.click(screen.getAllByRole('button', { name: /^Remove one/ })[0]);
    expect(within(screen.getByRole('complementary')).getByText('Nothing added yet.')).toBeInTheDocument();
  });

  it('filters dishes by search text', async () => {
    const user = userEvent.setup();
    render(<MenuCart menu={MENU} onCheckout={vi.fn()} checkoutLabel="Place order" />);
    await user.type(screen.getByRole('searchbox', { name: 'Search dishes' }), 'dosa');
    expect(screen.getAllByRole('button', { name: /^Add one/ })).toHaveLength(1);
    await user.type(screen.getByRole('searchbox'), 'zzz');
    expect(screen.getByText(/No dishes match/)).toBeInTheDocument();
  });

  it('fills the cart from `fill` and passes the total to `extra`', () => {
    render(<MenuCart menu={MENU} fill={{ 1: 2 }} onCheckout={vi.fn()} checkoutLabel="Place order" extra={(t) => <span>extra {t}</span>} />);
    expect(screen.getByText('2 × Masala Dosa')).toBeInTheDocument();
    expect(screen.getByText('extra 100')).toBeInTheDocument();
  });

  it('keeps the cart if checkout fails', async () => {
    const user = userEvent.setup();
    const onCheckout = vi.fn().mockRejectedValue(new Error('Slot full'));
    render(<MenuCart menu={MENU} onCheckout={onCheckout} checkoutLabel="Place order" />);
    await user.click(screen.getAllByRole('button', { name: /^Add one/ })[0]);
    await user.click(screen.getByRole('button', { name: 'Place order' }));
    expect(screen.getByText('1 × Masala Dosa')).toBeInTheDocument();
  });
});
