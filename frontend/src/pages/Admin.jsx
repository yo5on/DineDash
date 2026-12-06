import { useState } from 'react';
import { api } from '../api.js';
import { StatusBadge, money, usePolling } from '../components/ui.jsx';
import PasswordInput from '../components/PasswordInput.jsx';
import { download, ordersToCsv } from '../components/csv.js';

const STATUSES = ['PENDING_PAYMENT', 'PAID', 'PREPARING', 'READY', 'COLLECTED', 'CANCELLED'];
const ROLES = ['STUDENT', 'BILLING_STAFF', 'COUNTER_STAFF', 'ADMIN'];

const loadOrders = () => Promise.all(STATUSES.map((s) => api(`/orders?status=${s}`))).then((l) => l.flat());

function Bars({ data }) {
  const max = Math.max(1, ...data.map(([, v]) => v));
  return data.length ? (
    <div className="bars">
      {data.map(([k, v]) => (
        <div key={k} className="bar-row"><span title={k}>{k}</span><div className="bar"><i style={{ width: `${(v / max) * 100}%` }} /></div><b>{v}</b></div>
      ))}
    </div>
  ) : <p className="muted">No data yet.</p>;
}

function Overview({ orders: all, counters }) {
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  // Date strings (YYYY-MM-DD) compare correctly as text.
  const orders = all.filter((o) => { const d = localDate(o.createdAt); return (!from || d >= from) && (!to || d <= to); });
  const paid = orders.filter((o) => o.paidAt);
  const revenue = paid.reduce((s, o) => s + Number(o.totalAmount), 0);
  const count = (key) => Object.entries(orders.reduce((a, o) => { const k = key(o); a[k] = (a[k] ?? 0) + 1; return a; }, {}));
  const popular = {};
  for (const o of paid) for (const l of o.items) popular[l.name] = (popular[l.name] ?? 0) + l.quantity;
  const load = {};
  for (const o of paid) for (const t of o.tickets) { const n = counters.find((c) => c.id === t.counterId)?.name ?? t.counterId; load[n] = (load[n] ?? 0) + 1; }
  const waits = paid.filter((o) => o.paidAt && o.createdAt).map((o) => (new Date(o.paidAt) - new Date(o.createdAt)) / 60000);
  const avgWait = waits.length ? waits.reduce((a, b) => a + b, 0) / waits.length : 0;

  return (
    <>
      <div className="filters">
        <label>From<input type="date" value={from} max={to || undefined} onChange={(e) => setFrom(e.target.value)} /></label>
        <label>To<input type="date" value={to} min={from || undefined} onChange={(e) => setTo(e.target.value)} /></label>
        <button type="button" className="ghost" onClick={() => { const d = localDate(new Date().toISOString()); setFrom(d); setTo(d); }}>Today</button>
        <button type="button" className="ghost" onClick={() => { setFrom(''); setTo(''); }}>All time</button>
      </div>
      <div className="stat-grid">
        <div className="card"><span className="muted">Orders</span><b>{orders.length}</b></div>
        <div className="card"><span className="muted">Revenue</span><b>{money(revenue)}</b></div>
        <div className="card"><span className="muted">In kitchen</span><b>{orders.filter((o) => ['PAID', 'PREPARING'].includes(o.status)).length}</b></div>
        <div className="card"><span className="muted">Avg order → payment</span><b>{avgWait.toFixed(1)} min</b></div>
      </div>
      <div className="split even">
        <section className="card"><h3>Peak hours</h3><Bars data={count((o) => `${String(new Date(o.createdAt).getHours()).padStart(2, '0')}:00`).sort()} /></section>
        <section className="card"><h3>Food popularity</h3><Bars data={Object.entries(popular).sort((a, b) => b[1] - a[1]).slice(0, 8)} /></section>
        <section className="card"><h3>Counter utilisation (tickets)</h3><Bars data={Object.entries(load)} /></section>
        <section className="card"><h3>Orders by status</h3><Bars data={count((o) => o.status.replace('_', ' ').toLowerCase())} /></section>
        <section className="card"><h3>Channel</h3><Bars data={count((o) => (o.channel === 'WALK_IN' ? 'walk-in' : 'online'))} /></section>
      </div>
    </>
  );
}

function MenuAdmin({ counters, reloadCounters }) {
  const items = usePolling(() => api('/admin/menu-items'));
  const [counterName, setCounterName] = useState('');
  const [item, setItem] = useState({ counterId: '', name: '', price: '', imageUrl: '' });
  const [msg, setMsg] = useState('');
  const run = (p) => p.then(() => { setMsg(''); items.reload(); reloadCounters(); }).catch((e) => setMsg(e.message));

  return (
    <>
      {msg && <p className="error" role="alert">{msg}</p>}
      <div className="split even">
        <section className="card">
          <h3>Counters</h3>
          {counters.map((c) => (
            <div key={c.id} className="row"><span>{c.name}</span>
              <button className="ghost" onClick={() => run(api(`/admin/counters/${c.id}`, { method: 'PUT', body: { name: c.name, active: !c.active } }))}>{c.active ? 'Active' : 'Inactive'}</button>
            </div>
          ))}
          <form className="row" onSubmit={(e) => { e.preventDefault(); run(api('/admin/counters', { method: 'POST', body: { name: counterName, active: true } })); setCounterName(''); }}>
            <input placeholder="New counter" value={counterName} onChange={(e) => setCounterName(e.target.value)} required />
            <button>Add</button>
          </form>
        </section>
        <section className="card">
          <h3>Menu items</h3>
          {items.data?.map((m) => (
            <div key={m.id} className="row"><span>{m.name}</span><span className="muted">{counters.find((c) => c.id === m.counterId)?.name}</span><span>{money(m.price)}</span>
              <button className="ghost" onClick={() => run(api(`/admin/menu-items/${m.id}`, { method: 'PUT', body: { ...m, available: !m.available } }))}>{m.available ? 'Available' : 'Sold out'}</button>
            </div>
          ))}
          <form className="row" onSubmit={(e) => { e.preventDefault(); run(api('/admin/menu-items', { method: 'POST', body: { ...item, imageUrl: item.imageUrl || null, available: true } })); setItem({ ...item, name: '', price: '', imageUrl: '' }); }}>
            <select value={item.counterId} onChange={(e) => setItem({ ...item, counterId: e.target.value })} required>
              <option value="">Counter…</option>{counters.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
            <input placeholder="Name" value={item.name} onChange={(e) => setItem({ ...item, name: e.target.value })} required />
            <input placeholder="Price" type="number" min="0" step="0.5" value={item.price} onChange={(e) => setItem({ ...item, price: e.target.value })} required />
            <input placeholder="Photo URL (optional)" type="url" pattern="https?://.*" value={item.imageUrl} onChange={(e) => setItem({ ...item, imageUrl: e.target.value })} />
            <button>Add</button>
          </form>
        </section>
      </div>
    </>
  );
}

function SlotsAdmin({ counters }) {
  const today = localDate(new Date().toISOString());
  const [f, setF] = useState({ counterId: '', date: today, from: '12:00', to: '14:00', slotMinutes: 15, capacity: 30 });
  const [msg, setMsg] = useState(null);
  const slots = usePolling(() => (f.counterId ? api(`/counters/${f.counterId}/slots`) : Promise.resolve([])), [f.counterId]);

  async function submit(e) {
    e.preventDefault();
    try {
      const made = await api(`/admin/counters/${f.counterId}/slots`, { method: 'POST', body: {
        startsAt: new Date(`${f.date}T${f.from}`).toISOString(), endsAt: new Date(`${f.date}T${f.to}`).toISOString(),
        slotMinutes: Number(f.slotMinutes), capacity: Number(f.capacity) } });
      setMsg({ text: `Created ${made.length} slots.` });
      slots.reload();
    } catch (err) { setMsg({ error: true, text: err.message }); }
  }
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  return (
    <div className="split even">
      <form className="card" onSubmit={submit}>
        <h3>Generate pickup slots</h3>
        <label>Counter<select value={f.counterId} onChange={set('counterId')} required><option value="">Choose…</option>{counters.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
        <label>Date<input type="date" value={f.date} onChange={set('date')} /></label>
        <div className="row"><label>From<input type="time" value={f.from} onChange={set('from')} /></label><label>To<input type="time" value={f.to} onChange={set('to')} /></label></div>
        <div className="row"><label>Minutes each<input type="number" min="5" max="120" value={f.slotMinutes} onChange={set('slotMinutes')} /></label><label>Capacity<input type="number" min="1" max="500" value={f.capacity} onChange={set('capacity')} /></label></div>
        {msg && <p className={msg.error ? 'error' : 'notice'} role={msg.error ? 'alert' : 'status'}>{msg.text}</p>}
        <button>Create slots</button>
      </form>
      <section className="card">
        <h3>Upcoming slots</h3>
        {slots.data?.length ? <Bars data={slots.data.map((s) => [new Date(s.startsAt).toLocaleString([], { weekday: 'short', hour: '2-digit', minute: '2-digit' }), s.booked])} /> : <p className="muted">Pick a counter with slots.</p>}
        {slots.data?.length > 0 && <p className="muted">Bars show places booked (capacity {slots.data[0].capacity}).</p>}
      </section>
    </div>
  );
}

function UsersAdmin({ counters }) {
  const users = usePolling(() => api('/admin/users'));
  const [f, setF] = useState({ fullName: '', email: '', password: '', role: 'BILLING_STAFF', counterId: '' });
  const [msg, setMsg] = useState(null);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  async function submit(e) {
    e.preventDefault();
    try {
      await api('/admin/users', { method: 'POST', body: { ...f, counterId: f.role === 'COUNTER_STAFF' ? Number(f.counterId) : null } });
      setMsg({ text: `Created ${f.email}.` });
      setF({ ...f, fullName: '', email: '', password: '' });
      users.reload();
    } catch (err) { setMsg({ error: true, text: err.message }); }
  }

  return (
    <div className="split even">
      <form className="card" onSubmit={submit}>
        <h3>Add staff</h3>
        <label>Full name<input value={f.fullName} onChange={set('fullName')} required /></label>
        <label>Email<input type="email" value={f.email} onChange={set('email')} required /></label>
        <label>Password<PasswordInput minLength={8} value={f.password} onChange={set('password')} required /></label>
        <label>Role<select value={f.role} onChange={set('role')}>{ROLES.map((r) => <option key={r}>{r}</option>)}</select></label>
        {f.role === 'COUNTER_STAFF' && <label>Counter<select value={f.counterId} onChange={set('counterId')} required><option value="">Choose…</option>{counters.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>}
        {msg && <p className={msg.error ? 'error' : 'notice'} role={msg.error ? 'alert' : 'status'}>{msg.text}</p>}
        <button>Create user</button>
      </form>
      <section className="card">
        <h3>Users</h3>
        {users.data?.map((u) => <div key={u.id} className="row"><span>{u.fullName}</span><span className="muted">{u.email}</span><span>{u.role}</span></div>)}
      </section>
    </div>
  );
}


const localDate = (iso) => { const d = new Date(iso); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };

function OrdersAdmin({ orders, counters }) {
  const [date, setDate] = useState(localDate(new Date().toISOString()));
  const [status, setStatus] = useState('');
  const [q, setQ] = useState('');
  const [open, setOpen] = useState(null);
  const name = (id) => counters.find((c) => c.id === id)?.name ?? `Counter ${id}`;
  const term = q.trim().toUpperCase().replace(/^#/, '');
  const shown = orders
    .filter((o) => !date || localDate(o.createdAt) === date)
    .filter((o) => !status || o.status === status)
    .filter((o) => !term || String(o.id) === term || (o.token ?? '').includes(term))
    .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
  function exportCsv() {
    const { orderCsv, itemCsv } = ordersToCsv(shown, name);
    const tag = date || 'all';
    download(`dinedash-orders-${tag}.csv`, orderCsv);
    download(`dinedash-order-items-${tag}.csv`, itemCsv);
  }
  const total = shown.filter((o) => o.paidAt).reduce((s, o) => s + Number(o.totalAmount), 0);

  return (
    <section className="card">
      <div className="filters">
        <label>Date<input type="date" value={date} onChange={(e) => setDate(e.target.value)} /></label>
        <label>Status<select value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="">All</option>{STATUSES.map((s) => <option key={s} value={s}>{s.replace('_', ' ')}</option>)}
        </select></label>
        <label>Search<input placeholder="Order # or token" value={q} onChange={(e) => setQ(e.target.value)} /></label>
        <button type="button" className="ghost" onClick={() => setDate('')}>All dates</button>
        <button type="button" onClick={exportCsv} disabled={!shown.length}>Export CSV</button>
      </div>
      <p className="muted">{shown.length} order{shown.length === 1 ? '' : 's'} · {money(total)} paid</p>
      <div className="table-wrap">
        <table className="orders">
          <thead><tr><th>#</th><th>Time</th><th>Channel</th><th>Items</th><th>Total</th><th>Token</th><th>Status</th></tr></thead>
          <tbody>
            {shown.map((o) => [
              <tr key={o.id} onClick={() => setOpen(open === o.id ? null : o.id)} className={open === o.id ? 'open' : undefined}
                tabIndex={0} aria-expanded={open === o.id} onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); setOpen(open === o.id ? null : o.id); } }}>
                <td>{o.id}</td>
                <td>{new Date(o.createdAt).toLocaleString([], { dateStyle: 'short', timeStyle: 'short' })}</td>
                <td>{o.channel === 'WALK_IN' ? 'Walk-in' : 'Online'}</td>
                <td>{o.items.reduce((n, l) => n + l.quantity, 0)}</td>
                <td>{money(o.totalAmount)}</td>
                <td className="mono">{o.token ?? '—'}</td>
                <td><StatusBadge status={o.status} /></td>
              </tr>,
              open === o.id && (
                <tr key={`${o.id}-detail`} className="detail"><td colSpan={7}>
                  <ul>{o.items.map((l) => <li key={l.menuItemId}>{l.quantity} × {l.name} · {money(l.unitPrice)} · {name(l.counterId)}</li>)}</ul>
                  <p className="muted">
                    {o.paidAt ? `Paid ${new Date(o.paidAt).toLocaleTimeString([], { timeStyle: 'short' })}` : 'Not paid'}
                    {o.pickupTime && ` · pickup ${new Date(o.pickupTime).toLocaleTimeString([], { timeStyle: 'short' })}`}
                    {o.tickets.length > 0 && ` · ${o.tickets.map((t) => `${name(t.counterId)}: ${t.status}`).join(', ')}`}
                  </p>
                </td></tr>
              ),
            ])}
          </tbody>
        </table>
        {!shown.length && <p className="muted">No orders match.</p>}
      </div>
    </section>
  );
}

const TABS = ['Overview', 'Orders', 'Menu', 'Slots', 'Users'];

export default function Admin() {
  const [tab, setTab] = useState('Overview');
  const orders = usePolling(loadOrders, [], 10000);
  const counters = usePolling(() => api('/counters'));
  const c = counters.data ?? [];

  return (
    <>
      <h1>Admin</h1>
      <div className="tabs">{TABS.map((t) => <button key={t} className={t === tab ? undefined : 'ghost'} aria-pressed={t === tab} onClick={() => setTab(t)}>{t}</button>)}</div>
      {(orders.error || counters.error) && <p className="error" role="alert">{orders.error || counters.error}</p>}
      {tab === 'Overview' && <Overview orders={orders.data ?? []} counters={c} />}
      {tab === 'Orders' && <OrdersAdmin orders={orders.data ?? []} counters={c} />}
      {tab === 'Menu' && <MenuAdmin counters={c} reloadCounters={counters.reload} />}
      {tab === 'Slots' && <SlotsAdmin counters={c} />}
      {tab === 'Users' && <UsersAdmin counters={c} />}
    </>
  );
}
