import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const backend = process.env.BACKEND_URL ?? 'http://127.0.0.1:8080'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  // assetsInlineLimit 0: a CSP não permite data: em fontes e scripts. Pacote único de ~500 kB é aceitável:
  // o sistema roda no próprio PC e fica guardado pelo PWA (sem custo de download a cada abertura).
  build: { assetsInlineLimit: 0, chunkSizeWarningLimit: 650 },
  server: { port: 5173, strictPort: true, proxy: { '/api': backend, '/manifest.webmanifest': backend } },
  preview: { port: 4173, strictPort: true, proxy: { '/api': backend, '/manifest.webmanifest': backend } },
  test: { include: ['src/**/*.test.ts'] },
})
