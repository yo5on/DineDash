import { useCallback, useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';

export const money = (n) => `₹${Number(n ?? 0).toFixed(2)}`;
export const time = (iso) => (iso ? new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '—');

export function StatusBadge({ status }) {
  return <span className={`badge badge-${String(status).toLowerCase()}`}>{String(status).replace('_', ' ')}</span>;
}

/** Load data from `fn`, re-run on `deps`, and optionally poll every `intervalMs` (live status updates). */
export function usePolling(fn, deps = [], intervalMs = 0) {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const load = useCallback(() => fn().then((d) => { setData(d); setError(''); }).catch((e) => setError(e.message)), deps);
  useEffect(() => {
    load();
    if (!intervalMs) return undefined;
    const id = setInterval(load, intervalMs);
    return () => clearInterval(id);
  }, [load, intervalMs]);
  return { data, error, reload: load, setError };
}

// Tile colours for each counter's dishes (no food photos in the menu data).
const ART = ['#c6f135', '#f5a524', '#ff8a65', '#7cc4ff', '#35c98a', '#c39bff'];
const initials = (name) => name.split(/\s+/).slice(0, 2).map((w) => w[0]).join('').toUpperCase();

/** Item picker + cart used by both the student menu and the billing POS. */
export function MenuCart({ menu, onCheckout, checkoutLabel, extra, fill }) {
  const [cart, setCart] = useState({});
  const [busy, setBusy] = useState(false);
  const [show, setShow] = useState('All');
  const [q, setQ] = useState('');
  // `fill` ({ menuItemId: quantity }) replaces the cart, e.g. for "Reorder"; a new object each time.
  useEffect(() => { if (fill) setCart(fill); }, [fill]);
  const byCounter = {};
  for (const m of menu ?? []) (byCounter[m.counterName] ??= []).push(m);
  const counters = Object.keys(byCounter);
  const term = q.trim().toLowerCase();
  const groups = Object.entries(byCounter)
    .filter(([c]) => show === 'All' || c === show)
    .map(([c, items]) => [c, items.filter((m) => !term || m.name.toLowerCase().includes(term))])
    .filter(([, items]) => items.length);
  const lines = (menu ?? []).filter((m) => cart[m.id]);
  const total = lines.reduce((s, m) => s + Number(m.price) * cart[m.id], 0);
  const change = (id, d) => setCart((c) => {
    const q = Math.max(0, Math.min(20, (c[id] ?? 0) + d));
    const next = { ...c, [id]: q };
    if (!q) delete next[id];
    return next;
  });

  async function checkout() {
    setBusy(true);
    try {
      await onCheckout(lines.map((m) => ({ menuItemId: m.id, quantity: cart[m.id] })));
      setCart({});
    } catch {
      // The screen shows the error; keep the cart so the order can be retried.
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="split">
      <section>
        {menu?.length > 0 && <input className="search menu-search" type="search" placeholder="Search dishes" aria-label="Search dishes" value={q} onChange={(e) => setQ(e.target.value)} />}
        {counters.length > 1 && (
          <div className="counter-tabs" role="group" aria-label="Filter by counter">
            {['All', ...counters].map((c) => (
              <button key={c} type="button" className={c === show ? 'on' : undefined} aria-pressed={c === show} onClick={() => setShow(c)}>{c}</button>
            ))}
          </div>
        )}
        {groups.map(([counter, items]) => (
          <div key={counter} className="menu-group">
            <div className="section-head"><h3>{counter}</h3><span>{items.length} item{items.length === 1 ? '' : 's'}</span></div>
            <div className="menu-grid">
              {items.map((m) => (
                <article key={m.id} className="dish">
                  <div className="dish-art" style={{ '--art': ART[counters.indexOf(counter) % ART.length] }} aria-hidden="true">
                    {m.imageUrl ? <img src={m.imageUrl} alt="" loading="lazy" /> : initials(m.name)}
                  </div>
                  <h3>{m.name}</h3>
                  <div className="row">
                    <span className="price">{money(m.price).replace('.00', '')}</span>
                    <span className="qty">
                      <button className="ghost" aria-label={`Remove one ${m.name}`} onClick={() => change(m.id, -1)} disabled={!cart[m.id]}>−</button>
                      <b aria-live="polite">{cart[m.id] ?? 0}</b>
                      <button aria-label={`Add one ${m.name}`} onClick={() => change(m.id, 1)}>+</button>
                    </span>
                  </div>
                </article>
              ))}
            </div>
          </div>
        ))}
        {menu && !menu.length && <p className="muted">No items on the menu right now.</p>}
        {menu?.length > 0 && !groups.length && <p className="muted">No dishes match "{q}".</p>}
      </section>
      <aside className={`card cart${lines.length ? " has-items" : ""}`}>
        <h3>Your cart</h3>
        {lines.length ? lines.map((m) => (
          <div key={m.id} className="row"><span>{cart[m.id]} × {m.name}</span><span>{money(Number(m.price) * cart[m.id])}</span></div>
        )) : <p className="muted">Nothing added yet.</p>}
        <div className="row total"><span>Total</span><b>{money(total)}</b></div>
        {typeof extra === 'function' ? extra(total) : extra}
        <button onClick={checkout} disabled={!lines.length || busy}>{busy ? 'Placing…' : checkoutLabel}</button>
      </aside>
    </div>
  );
}

/** Pickup token as large text plus a QR code that counter staff can scan. */
export function TokenQR({ token }) {
  return (
    <div className="token-qr">
      <QRCodeSVG value={token} size={132} marginSize={1} />
      <div className="token">{token}</div>
    </div>
  );
}
