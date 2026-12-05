import { describe, expect, it, vi } from 'vitest';
import { renderHook } from '@testing-library/react';
import { useReadyAlert } from './readyAlert.js';

function fakeNotification() {
  const shown = [];
  const N = vi.fn(function (title, opts) { shown.push({ title, ...opts }); });
  N.permission = 'granted';
  vi.stubGlobal('Notification', N);
  return shown;
}

const o = (id, status) => ({ id, status, token: `TOK${id}` });

describe('useReadyAlert', () => {
  it('notifies when an order becomes ready, not for orders already ready on load', () => {
    const shown = fakeNotification();
    const { rerender } = renderHook(({ orders }) => useReadyAlert(orders), { initialProps: { orders: [o(1, 'READY'), o(2, 'PREPARING')] } });
    expect(shown).toHaveLength(0);
    expect(document.title).toMatch(/Food ready/);

    rerender({ orders: [o(1, 'READY'), o(2, 'READY')] });
    expect(shown).toEqual([{ title: 'Your food is ready', body: 'Order #2 — show token TOK2 at the counter.' }]);

    rerender({ orders: [o(1, 'COLLECTED'), o(2, 'COLLECTED')] });
    expect(shown).toHaveLength(1);
    expect(document.title).toBe('DineDash');
  });

  it('does nothing before orders load', () => {
    const shown = fakeNotification();
    renderHook(() => useReadyAlert(null));
    expect(shown).toHaveLength(0);
  });
});
