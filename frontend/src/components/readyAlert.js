import { useEffect, useRef } from 'react';

/** Ask once, from a click, whether we may show "food is ready" notifications. */
export function askNotificationPermission() {
  try {
    if ('Notification' in window && Notification.permission === 'default') Notification.requestPermission();
  } catch { /* not supported */ }
}

export function beep() {
  try {
    const ctx = new (window.AudioContext || window.webkitAudioContext)();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.frequency.value = 880;
    gain.gain.setValueAtTime(0.2, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.6);
    osc.connect(gain).connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.6);
  } catch { /* audio blocked */ }
}

/**
 * Alert when one of `orders` becomes READY: a beep, a browser notification if allowed,
 * and the tab title while any order is ready. Orders already ready on first load don't alert.
 */
export function useReadyAlert(orders) {
  const seen = useRef(null);
  useEffect(() => {
    if (!orders) return;
    const ready = orders.filter((o) => o.status === 'READY');
    if (seen.current) {
      for (const o of ready.filter((r) => !seen.current.has(r.id))) {
        beep();
        try {
          if ('Notification' in window && Notification.permission === 'granted') {
            new Notification('Your food is ready', { body: `Order #${o.id} — show token ${o.token} at the counter.` });
          }
        } catch { /* not supported */ }
      }
    }
    seen.current = new Set(ready.map((o) => o.id));
    const base = 'DineDash';
    document.title = ready.length ? `🔔 Food ready — ${base}` : base;
    return () => { document.title = base; };
  }, [orders]);
}
