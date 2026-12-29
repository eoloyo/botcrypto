/// <reference types="vitest/config" />
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath, URL } from 'node:url';
import vue from '@vitejs/plugin-vue';
import { defineConfig, type Plugin } from 'vite';

// stack.sh writes ui/dist/config.json (keycloakUrl, realm, clientId) before the npm
// build runs, and the UI fetches it at runtime before keycloak-js starts (D123, E4).
// The build empties dist (emptyOutDir), so this plugin carries an existing
// config.json over the build and writes the local default when there is none.
function runtimeConfigPlugin(): Plugin {
  let preserved: string | null = null;
  let outDir = '';
  return {
    name: 'vocabulary-manager-runtime-config',
    configResolved(config) {
      outDir = join(config.root, config.build.outDir);
      const file = join(outDir, 'config.json');
      if (existsSync(file)) {
        try {
          preserved = readFileSync(file, 'utf-8');
        } catch {
          preserved = null;
        }
      }
    },
    closeBundle() {
      mkdirSync(outDir, { recursive: true });
      const file = join(outDir, 'config.json');
      if (preserved !== null) {
        writeFileSync(file, preserved);
      } else if (!existsSync(file)) {
        writeFileSync(
          file,
          JSON.stringify(
            {
              keycloakUrl: 'http://localhost:8193',
              realm: 'simpl',
              clientId: 'vocabulary-manager-ui',
            },
            null,
            2,
          ) + '\n',
        );
      }
    },
  };
}

export default defineConfig({
  plugins: [vue(), runtimeConfigPlugin()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
  },
  server: {
    port: 5173,
  },
  preview: {
    port: 5173,
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./tests/setup.ts'],
    include: ['tests/**/*.spec.ts'],
    css: false,
  },
});
