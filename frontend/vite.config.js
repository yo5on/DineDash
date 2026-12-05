import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The backend has no CORS config, so the dev server proxies /api to it.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: { '/api': process.env.API_URL ?? 'http://localhost:8080' },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.js',
  },
});
