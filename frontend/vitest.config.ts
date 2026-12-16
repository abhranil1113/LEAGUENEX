import { defineConfig } from 'vitest/config';
import path from 'node:path';

export default defineConfig({
  resolve: {
    alias: {
      '@leaguenex/shared': path.resolve(__dirname, 'packages/shared/src'),
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    include: ['packages/shared/src/__tests__/**/*.test.tsx'],
  },
});
