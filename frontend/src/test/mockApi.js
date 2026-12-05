import { vi } from 'vitest';

/**
 * Replace fetch with a fake backend. `routes` maps "METHOD /path" (path after /api,
 * without query unless given) to a response body or a function (body, url) => body.
 * Throw { status, detail } from a function to send an error. Returns the spy.
 */
export function mockApi(routes) {
  const spy = vi.fn(async (url, { method = 'GET', body } = {}) => {
    const path = url.replace(/^\/api/, '');
    const key = routes[`${method} ${path}`] !== undefined ? `${method} ${path}` : `${method} ${path.split('?')[0]}`;
    const handler = routes[key];
    if (handler === undefined) return json(404, { detail: `No mock for ${method} ${path}` });
    try {
      const data = typeof handler === 'function' ? await handler(body && JSON.parse(body), url) : handler;
      return json(200, data);
    } catch (e) {
      return json(e.status ?? 500, { detail: e.detail ?? String(e) });
    }
  });
  vi.stubGlobal('fetch', spy);
  return spy;
}

const json = (status, data) => ({ ok: status < 400, status, json: async () => data });

/** Bodies sent for a given "METHOD /path" so tests can assert on them. */
export const sent = (spy, method, path) =>
  spy.mock.calls
    .filter(([url, o = {}]) => (o.method ?? 'GET') === method && url === `/api${path}`)
    .map(([, o]) => JSON.parse(o.body));
