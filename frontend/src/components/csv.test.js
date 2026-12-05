import { describe, expect, it } from 'vitest';
import { ordersToCsv, toCsv } from './csv.js';

describe('CSV export', () => {
  it('quotes commas, quotes and new lines', () => {
    expect(toCsv(['a', 'b'], [['x,y', 'say "hi"'], [null, 'two\nlines']]))
      .toBe('a,b\n"x,y","say ""hi"""\n,"two\nlines"\n');
  });

  it('writes orders and their items in the analytics columns', () => {
    const { orderCsv, itemCsv } = ordersToCsv([{
      id: 7, channel: 'ONLINE', status: 'COLLECTED', totalAmount: 140, token: 'AB12CD',
      createdAt: '2026-12-05T07:00:00Z', paidAt: '2026-12-05T07:05:00Z', pickupTime: null,
      items: [{ menuItemId: 4, name: 'Veg Meals', counterId: 2, quantity: 2, unitPrice: 70 }],
    }], () => 'Meals');
    expect(orderCsv.split('\n')[1]).toBe('7,ONLINE,COLLECTED,140,AB12CD,2026-12-05T07:00:00Z,2026-12-05T07:05:00Z,');
    expect(itemCsv.split('\n')[1]).toBe('7,4,Veg Meals,2,Meals,2,70');
  });
});
