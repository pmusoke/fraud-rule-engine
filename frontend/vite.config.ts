import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// The dev server proxies the rules and fraud configuration APIs to the locally running backend so that the browser only ever talks to a
// single origin (no CORS configuration is required on the backend). In Docker, nginx performs the same role.
export default defineConfig({
  plugins: [react()],
  server: {
    host: 'localhost',
    port: 5173,
    strictPort: true,
    proxy: {
      '/api/v1/rules': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: false,
      },
      '/api/v1/fraud-configuration': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: false,
      },
    },
  },
  build: {
    sourcemap: false,
  },
  test: {
    environment: 'node',
    include: ['src/**/*.test.{ts,tsx}'],
  },
});
