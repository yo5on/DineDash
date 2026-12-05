import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { askNotificationPermission, useReadyAlert } from '../components/readyAlert.js';
import { MenuCart, StatusBadge, TokenQR, money, time, usePolling } from '../components/ui.jsx';

/** Pickup times offered at every counter (an order reserves a place at each counter it uses). */
function useSlotTimes(menu) {
  const [times, setTimes] = useState([]);
  useEffect(() => {
    const ids = [...new Set((menu ?? []).map((m) => m.counterId))];
    if (!ids.length) return;
    Promise.all(ids.map((id) => api(`/counters/${id}/slots`).catch(() => [])))
      .then((lists) => {
        const open = lists.map((l) => new Set(l.filter((s) => s.remaining > 0).map((s) => s.startsAt)));
        setTimes([...open[0]].filter((t) => open.every((s) => s.has(t))).sort());
      });
  }, [menu]);
  return times;
}

export default function Student() {
  const menu = usePolling(() => api('/menu'));
  const orders = usePolling(() => api('/orders/mine'), [], 5000);
  const times = useSlotTimes(menu.data);
  const [pickupTime, setPickupTime] = useState('');
  const [msg, setMsg] = useState('');
  useReadyAlert(orders.data);

  async function place(items) {
    setMsg('');
    askNotificationPermission();
    try {
      const o = await api('/orders', { method: 'POST', body: { items, ...(pickupTime && { pickupTime }) } });
      setMsg(`Order #${o.id} placed — pay ${money(o.totalAmount)} at the billing counter to get your token.`);
      setPickupTime('');
      orders.reload();
    } catch (e) {
      setMsg(e.message);
    }
  }

  async function cancel(id) {
    try { await api(`/orders/${id}/cancel`, { method: 'POST' }); orders.reload(); } catch (e) { setMsg(e.message); }
  }

  const counterName = Object.fromEntries((menu.data ?? []).map((m) => [m.counterId, m.counterName]));
  const active = (orders.data ?? []).filter((o) => !['COLLECTED', 'CANCELLED'].includes(o.status));
  const past = (orders.data ?? []).filter((o) => ['COLLECTED', 'CANCELLED'].includes(o.status)).slice(0, 10);

  return (
    <>
      <h1>Order ahead</h1>
      {(menu.error || orders.error) && <p className="error">{menu.error || orders.error}</p>}
      {msg && <p className="notice">{msg}</p>}

      {active.length > 0 && (
        <section className="tokens">
          {active.map((o) => (
            <div key={o.id} className={`card token-card ${o.status === 'READY' ? 'ready' : ''}`}>
              <div className="row"><b>Order #{o.id}</b><StatusBadge status={o.status} /></div>
              {o.token ? <TokenQR token={o.token} /> : <p className="muted">Pay {money(o.totalAmount)} at billing to get your token.</p>}
              {o.status === 'READY' && <p><b>Your food is ready — show this token at each counter.</b></p>}
              {o.pickupTime && <p className="muted">Pickup at {time(o.pickupTime)}</p>}
              <ul className="muted">{o.items.map((l) => <li key={l.menuItemId}>{l.quantity} × {l.name}</li>)}</ul>
              {o.tickets.length > 0 && (
                <div className="ticket-status">
                  {o.tickets.map((t) => (
                    <div key={t.id} className="row"><span>{counterName[t.counterId] ?? `Counter ${t.counterId}`}</span><StatusBadge status={t.status} /></div>
                  ))}
                </div>
              )}
              {o.status === 'PENDING_PAYMENT' && <button className="ghost" onClick={() => cancel(o.id)}>Cancel</button>}
            </div>
          ))}
        </section>
      )}

      <MenuCart
        menu={menu.data}
        onCheckout={place}
        checkoutLabel="Place order"
        extra={
          <label>Pickup time
            <select value={pickupTime} onChange={(e) => setPickupTime(e.target.value)}>
              <option value="">As soon as ready</option>
              {times.map((t) => <option key={t} value={t}>{time(t)}</option>)}
            </select>
          </label>
        }
      />

      {past.length > 0 && (
        <section className="card">
          <h3>Past orders</h3>
          {past.map((o) => (
            <div key={o.id} className="row"><span>#{o.id} · {new Date(o.createdAt).toLocaleDateString()}</span><span>{money(o.totalAmount)}</span><StatusBadge status={o.status} /></div>
          ))}
        </section>
      )}
    </>
  );
}
