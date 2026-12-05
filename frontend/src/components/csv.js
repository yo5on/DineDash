/** Turn rows (arrays of values) into CSV text, quoting values that need it. */
export function toCsv(header, rows) {
  const cell = (v) => {
    const s = v == null ? '' : String(v);
    return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  return [header, ...rows].map((r) => r.map(cell).join(',')).join('\n') + '\n';
}

/** Order rows and item rows for spreadsheets. Full analytics (prep and wait times) still need analytics/export_orders.sql. */
export function ordersToCsv(orders, counterName) {
  const orderCsv = toCsv(
    ['order_id', 'channel', 'status', 'total_amount', 'token', 'created_at', 'paid_at', 'pickup_time'],
    orders.map((o) => [o.id, o.channel, o.status, o.totalAmount, o.token, o.createdAt, o.paidAt, o.pickupTime]),
  );
  const itemCsv = toCsv(
    ['order_id', 'menu_item_id', 'item_name', 'counter_id', 'counter_name', 'quantity', 'unit_price'],
    orders.flatMap((o) => o.items.map((l) => [o.id, l.menuItemId, l.name, l.counterId, counterName(l.counterId), l.quantity, l.unitPrice])),
  );
  return { orderCsv, itemCsv };
}

/** Save text as a file in the browser. */
export function download(filename, text) {
  const url = URL.createObjectURL(new Blob([text], { type: 'text/csv;charset=utf-8' }));
  const a = Object.assign(document.createElement('a'), { href: url, download: filename });
  document.body.append(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
