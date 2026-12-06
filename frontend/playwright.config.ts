import { defineConfig, devices } from '@playwright/test'
import { join } from 'node:path'

// Executa contra o artefato real (jar com o frontend embutido) e um schema exclusivo de E2E.
const porta = 8099
const java = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java'

export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 45_000,
  expect: { timeout: 8_000 },
  reporter: [['list']],
  // Service worker bloqueado por padrão (cache entre testes); o teste de PWA o libera explicitamente.
  use: { baseURL: `http://127.0.0.1:${porta}`, locale: 'pt-BR', timezoneId: 'America/Sao_Paulo', trace: 'retain-on-failure', screenshot: 'only-on-failure', serviceWorkers: 'block' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: `"${java}" -jar ../backend/target/loja-roupas.jar`,
    url: `http://127.0.0.1:${porta}/api/saude`,
    timeout: 90_000,
    reuseExistingServer: false,
    env: {
      PORT: String(porta),
      DB_URL: process.env.E2E_DB_URL ?? 'jdbc:mysql://127.0.0.1:3307/loja_roupas_e2e?useSSL=false&allowPublicKeyRetrieval=true',
      DB_USERNAME: process.env.E2E_DB_USERNAME ?? 'loja_app',
      DB_PASSWORD: process.env.E2E_DB_PASSWORD ?? 'dev_loja_password',
      UPLOADS_DIR: '../.local/uploads-e2e',
      ADMIN_EMAIL: 'admin@e2e.local',
      ADMIN_SENHA: 'SenhaE2E#2026',
      LOJA_NOME: 'Loja E2E',
      LOGGING_LEVEL_ROOT: 'WARN',
    },
  },
})
