import { useEffect, useState } from 'react';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { askNotificationPermission, useReadyAlert } from '../components/readyAlert.js';
import { MenuCart, StatusBadge, TokenQR, money, time, usePolling } from '../components/ui.jsx';


const STEPS = [['PENDING_PAYMENT', 'Placed', 'Pay at the billing counter'], ['PAID', 'Paid', 'Sent to the counters'],
  ['PREPARING', 'Preparing', 'Your food is being made'], ['READY', 'Ready', 'Show your token to collect'], ['COLLECTED', 'Collected', 'Picked up']];
const stepIndex = (status) => STEPS.findIndex(([s]) => s === status);

function Progress({ status }) {
  const at = stepIndex(status);
  return (
    <ol className="steps" aria-label="Order progress">
      {STEPS.map(([s, title, hint], i) => (
        <li key={s} className={i < at ? 'done' : i === at ? 'now' : undefined}>
          <span>{title}{i === at && <><br /><span className="muted">{hint}</span></>}</span>
        </li>
      ))}
    </ol>
  );
}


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
  const { user } = useAuth();
  const menu = usePolling(() => api('/menu'));
  const orders = usePolling(() => api('/orders/mine'), [], 5000);
  const times = useSlotTimes(menu.data);
  const [pickupTime, setPickupTime] = useState('');
  const [msg, setMsg] = useState(null);
  const [fill, setFill] = useState(null);
  useReadyAlert(orders.data);
  useEffect(() => { if (!msg || msg.error) return undefined; const id = setTimeout(() => setMsg(''), 6000); return () => clearTimeout(id); }, [msg]);

  async function place(items) {
    setMsg(null);
    askNotificationPermission();
    try {
      const o = await api('/orders', { method: 'POST', body: { items, ...(pickupTime && { pickupTime }) } });
      setMsg({ text: `Order #${o.id} placed. Pay ${money(o.totalAmount)} at the billing counter to get your token.` });
      setPickupTime('');
      orders.reload();
    } catch (e) {
      setMsg({ error: true, text: e.message });
    }
  }

  async function demoPay(id) {
    try {
      await api(`/orders/${id}/demo-pay`, { method: 'POST' });
      setMsg({ text: `Order #${id} paid. Demo only: no money was taken. Your token is ready.` });
      orders.reload();
    } catch (e) { setMsg({ error: true, text: e.message }); }
  }

  async function cancel(id) {
    if (!window.confirm(`Cancel order #${id}?`)) return;
    try { await api(`/orders/${id}/cancel`, { method: 'POST' }); orders.reload(); } catch (e) { setMsg({ error: true, text: e.message }); }
  }

  function reorder(o) {
    const onMenu = new Set((menu.data ?? []).map((m) => m.id));
    const lines = o.items.filter((l) => onMenu.has(l.menuItemId));
    setFill(Object.fromEntries(lines.map((l) => [l.menuItemId, l.quantity])));
    setMsg({ text: lines.length < o.items.length ? "Added to your cart. Some items are not on today's menu." : 'Added to your cart.' });
    document.getElementById('menu')?.scrollIntoView?.({ behavior: 'smooth' });
  }

  const counterName = Object.fromEntries((menu.data ?? []).map((m) => [m.counterId, m.counterName]));
  const active = (orders.data ?? []).filter((o) => !['COLLECTED', 'CANCELLED'].includes(o.status));
  const past = (orders.data ?? []).filter((o) => ['COLLECTED', 'CANCELLED'].includes(o.status)).slice(0, 10);

  return (
    <>
      <div className="greeting">
        <h1>Hey, {(user?.fullName ?? 'there').split(' ')[0]}</h1>
      </div>

      {(() => {
        const focus = active.find((o) => o.status === 'READY') ?? active[0];
        if (!focus) {
          if (!menu.data) return <div className="hero-card"><h3>Canteen status</h3><span className="big">…</span></div>;
          const items = menu.data.length;
          return (
            <div className="hero-card">
              <div className="row"><h3>Canteen status</h3><span className="pill">{items ? 'OPEN' : 'CLOSED'}</span></div>
              <span className="big">{items} dishes</span>
              <p>Order ahead, pick a pickup time, and skip the queue.</p>
            </div>
          );
        }
        const ready = focus.tickets.filter((t) => ['READY', 'COLLECTED'].includes(t.status)).length;
        const share = focus.tickets.length ? ready / focus.tickets.length : 0;
        return (
          <div className="hero-card">
            <div className="row"><h3>Your pickup pass</h3><span className="pill">{focus.status.replace('_', ' ')}</span></div>
            <span className="big">{focus.token ?? money(focus.totalAmount)}</span>
            <div className="meter"><i style={{ width: `${Math.max(share * 100, focus.token ? 8 : 0)}%` }} /></div>
            <p>{focus.token
              ? `${ready} of ${focus.tickets.length} counter${focus.tickets.length === 1 ? '' : 's'} ready${focus.pickupTime ? ` · pickup ${time(focus.pickupTime)}` : ''}`
              : 'Pay at the billing counter to get your token'}</p>
          </div>
        );
      })()}
      {(menu.error || orders.error) && <p className="error" role="alert">{menu.error || orders.error}</p>}
      {msg && <p className={msg.error ? 'error' : 'notice'} role={msg.error ? 'alert' : 'status'}>{msg.text}</p>}

      {active.length > 0 && <div className="section-head"><h2>Your orders</h2><span>{active.length} active</span></div>}
      {active.length > 0 && (
        <section className="tokens">
          {active.map((o) => (
            <div key={o.id} className={`card token-card ${o.status === 'READY' ? 'ready' : ''}`}>
              <div className="row"><b>Order #{o.id}</b><StatusBadge status={o.status} /></div>
              {o.token ? <TokenQR token={o.token} /> : <p className="muted">Pay {money(o.totalAmount)} at billing, or pay now (demo) to get your token.</p>}
              {o.status === 'READY' && <p><b>Your food is ready. Show this token at each counter.</b></p>}
              {o.pickupTime && <p className="muted">Pickup at {time(o.pickupTime)}</p>}
              <Progress status={o.status} />
              <ul className="muted">{o.items.map((l) => <li key={l.menuItemId}>{l.quantity} × {l.name}</li>)}</ul>
              {o.tickets.length > 0 && (
                <div className="ticket-status">
                  {o.tickets.map((t) => (
                    <div key={t.id} className="row"><span>{counterName[t.counterId] ?? `Counter ${t.counterId}`}</span><StatusBadge status={t.status} /></div>
                  ))}
                </div>
              )}
              {o.status === 'PENDING_PAYMENT' && <button onClick={() => demoPay(o.id)}>Pay now (demo)</button>}
              {o.status === 'PENDING_PAYMENT' && <button className="ghost" onClick={() => cancel(o.id)}>Cancel</button>}
            </div>
          ))}
        </section>
      )}

      <div className="section-head" id="menu"><h2>Today's menu</h2></div>
      <MenuCart
        menu={menu.data}
        fill={fill}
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
            <div key={o.id} className="row past-order">
              <span>#{o.id} · {new Date(o.createdAt).toLocaleDateString()}<br />
                <span className="muted">{o.items.map((l) => `${l.quantity}× ${l.name}`).join(', ')}</span></span>
              <span>{money(o.totalAmount)}</span>
              <StatusBadge status={o.status} />
              <button className="ghost" aria-label={`Reorder order #${o.id}`} onClick={() => reorder(o)}>Reorder</button>
            </div>
          ))}
        </section>
      )}
    </>
  );
}
