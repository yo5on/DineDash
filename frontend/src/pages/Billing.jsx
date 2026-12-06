import { useState } from 'react';
import { api } from '../api.js';
import { MenuCart, TokenQR, money, time, usePolling } from '../components/ui.jsx';

const METHODS = ['CASH', 'UPI', 'CARD'];

export default function Billing() {
  const menu = usePolling(() => api('/menu'));
  const pending = usePolling(() => api('/orders?status=PENDING_PAYMENT'), [], 5000);
  const [method, setMethod] = useState('CASH');
  const [paid, setPaid] = useState(null);
  const [msg, setMsg] = useState('');
  const [q, setQ] = useState('');
  const [given, setGiven] = useState('');
  const term = q.trim().toLowerCase().replace(/^#/, '');
  const waiting = (pending.data ?? []).filter((o) => !term || String(o.id) === term
    || o.items.some((l) => l.name.toLowerCase().includes(term)));

  async function pay(id) {
    setMsg('');
    try {
      setPaid(await api(`/orders/${id}/payment`, { method: 'POST', body: { method } }));
      pending.reload();
    } catch (e) { setMsg(e.message); }
  }

  async function walkIn(items) {
    const o = await api('/orders', { method: 'POST', body: { items } }).catch((e) => { setMsg(e.message); throw e; });
    await pay(o.id);
    setGiven('');
  }

  async function cancel(id) {
    if (!window.confirm(`Cancel order #${id}?`)) return;
    try { await api(`/orders/${id}/cancel`, { method: 'POST' }); pending.reload(); } catch (e) { setMsg(e.message); }
  }

  return (
    <>
      <h1>Billing counter</h1>
      {(menu.error || pending.error || msg) && <p className="error" role="alert">{msg || menu.error || pending.error}</p>}

      <div className="row methods">
        <span>Payment method:</span>
        {METHODS.map((m) => (
          <button key={m} className={m === method ? undefined : 'ghost'} aria-pressed={m === method} onClick={() => setMethod(m)}>{m}</button>
        ))}
      </div>

      {paid && (
        <div className="card token-card ready">
          <div className="row"><b>Order #{paid.id} paid: {money(paid.totalAmount)}</b><button className="ghost" onClick={() => setPaid(null)}>Close</button></div>
          <TokenQR token={paid.token} />
          <p className="muted">Sent to {paid.tickets.length} counter{paid.tickets.length === 1 ? '' : 's'}. Give this token to the student.</p>
        </div>
      )}

      <section className="card">
        <div className="row">
          <h3>Online orders waiting for payment ({pending.data?.length ?? '…'})</h3>
          <input className="search" placeholder="Order # or item" aria-label="Search waiting orders" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        {waiting.length ? waiting.map((o) => (
          <div key={o.id} className="row">
            <span>#{o.id} · {o.items.map((l) => `${l.quantity}× ${l.name}`).join(', ')}{o.pickupTime && ` · pickup ${time(o.pickupTime)}`}</span>
            <b>{money(o.totalAmount)}</b>
            <span className="actions">
              <button onClick={() => pay(o.id)}>Mark paid · {method}</button>
              <button className="ghost" onClick={() => cancel(o.id)}>Cancel</button>
            </span>
          </div>
        )) : <p className="muted">{!pending.data ? 'Loading…' : term ? 'No waiting order matches.' : 'No unpaid orders.'}</p>}
      </section>

      <h2>Walk-in order</h2>
      <MenuCart
        menu={menu.data}
        onCheckout={walkIn}
        checkoutLabel={`Bill & take ${method}`}
        extra={(total) => method === 'CASH' && total > 0 && (
          <>
            <label>Cash given <input type="number" min="0" step="1" inputMode="decimal" value={given} onChange={(e) => setGiven(e.target.value)} /></label>
            {given !== '' && <div className="row" aria-live="polite"><span>{Number(given) < total ? 'Still due' : 'Change'}</span><b>{money(Math.abs(Number(given) - total))}</b></div>}
          </>
        )}
      />
    </>
  );
}
