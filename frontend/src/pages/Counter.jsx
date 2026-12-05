import { useCallback, useEffect, useRef, useState } from 'react';
import { beep } from '../components/readyAlert.js';
import QrScanner from '../components/QrScanner.jsx';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { StatusBadge, time, usePolling } from '../components/ui.jsx';

const NEXT = { QUEUED: 'PREPARING', PREPARING: 'READY' };
const COLUMNS = ['QUEUED', 'PREPARING', 'READY'];
// Cook in pickup order: a booked pickup time wins, otherwise when it was paid.
const due = (t) => new Date(t.pickupTime ?? t.createdAt).getTime();
const ageMin = (t) => Math.max(0, Math.floor((Date.now() - new Date(t.createdAt)) / 60000));
const ageClass = (m) => (m >= 20 ? 'age late' : m >= 10 ? 'age warn' : 'age');

export default function Counter() {
  const { user } = useAuth();
  const counters = usePolling(() => api('/counters'));
  const [picked, setPicked] = useState('');
  const counterId = user.counterId ?? picked ?? '';
  const tickets = usePolling(() => (counterId ? api(`/counters/${counterId}/tickets`) : Promise.resolve([])), [counterId], 4000);
  const [token, setToken] = useState('');

  // Beep when a new ticket arrives in the queue (not for tickets already there when the page opened).
  const known = useRef(null);
  useEffect(() => { known.current = null; }, [counterId]);
  useEffect(() => {
    if (!tickets.data) return;
    const ids = new Set(tickets.data.map((t) => t.id));
    if (known.current && [...ids].some((id) => !known.current.has(id))) beep();
    known.current = ids;
  }, [tickets.data]);
  const [msg, setMsg] = useState(null);
  // Success notes fade after a few seconds; errors stay until the next action.
  useEffect(() => { if (!msg || msg.error) return undefined; const id = setTimeout(() => setMsg(null), 6000); return () => clearTimeout(id); }, [msg]);

  async function advance(t) {
    try { await api(`/tickets/${t.id}/status`, { method: 'POST', body: { status: NEXT[t.status] } }); tickets.reload(); }
    catch (e) { setMsg({ error: true, text: e.message }); }
  }

  const [scanning, setScanning] = useState(false);

  const handOver = useCallback(async (value) => {
    setScanning(false);
    try {
      const t = await api(`/counters/${counterId}/pickup`, { method: 'POST', body: { token: value } });
      setMsg({ text: `Handed over ${t.token}: ${t.items.map((i) => `${i.quantity}× ${i.name}`).join(', ')}` });
      setToken('');
      tickets.reload();
    } catch (err) { setMsg({ error: true, text: err.message }); }
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [counterId]);

  function pickup(e) {
    e.preventDefault();
    handOver(token.trim());
  }

  const name = counters.data?.find((c) => String(c.id) === String(counterId))?.name;

  return (
    <>
      <h1>{name ? `${name} counter` : 'Counter dashboard'}</h1>
      {!user.counterId && (
        <label>Counter
          <select value={picked} onChange={(e) => setPicked(e.target.value)}>
            <option value="">Choose a counter…</option>
            {counters.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </label>
      )}
      {tickets.error && <p className="error" role="alert">{tickets.error}</p>}

      {counterId && (
        <>
          <form className="card row pickup-form" onSubmit={pickup}>
            <label>Pickup token <input value={token} onChange={(e) => setToken(e.target.value.toUpperCase())} maxLength={12} placeholder="e.g. 7KQ2XM" required /></label>
            <button type="submit">Hand over</button>
            <button type="button" className="ghost" onClick={() => setScanning((v) => !v)}>{scanning ? 'Stop scanning' : 'Scan QR'}</button>
          </form>
          {scanning && <QrScanner onScan={handOver} onClose={() => setScanning(false)} />}
          {msg && <p className={msg.error ? 'error' : 'notice'} role={msg.error ? 'alert' : 'status'}>{msg.text}</p>}

          {!tickets.data && !tickets.error && <p className="muted">Loading tickets…</p>}
          <div className="board">
            {COLUMNS.map((col) => (
              <section key={col} className={`column column-${col.toLowerCase()}`}>
                <h3>{col} <span className="muted">({(tickets.data ?? []).filter((t) => t.status === col).length})</span></h3>
                {(tickets.data ?? []).filter((t) => t.status === col).sort((a, b) => due(a) - due(b)).map((t) => (
                  <div key={t.id} className="card ticket">
                    <div className="row">
                      <b className="token small">{t.token}</b>
                      {col !== 'READY' && <span className={ageClass(ageMin(t))} title="Minutes since paid">{ageMin(t)} min</span>}
                      <StatusBadge status={t.channel} />
                    </div>
                    <ul>{t.items.map((i) => <li key={i.menuItemId ?? i.name}>{i.quantity} × {i.name}</li>)}</ul>
                    <p className="muted">Paid {time(t.createdAt)}{t.pickupTime && ` · pickup ${time(t.pickupTime)}`}</p>
                    {NEXT[t.status] && <button className={t.status === 'QUEUED' ? 'btn-start' : 'btn-ready'} onClick={() => advance(t)}>{t.status === 'QUEUED' ? '▶ Start preparing' : '✓ Mark ready'}</button>}
                  </div>
                ))}
              </section>
            ))}
          </div>
        </>
      )}
    </>
  );
}
