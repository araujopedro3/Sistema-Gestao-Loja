import { expect, test } from '@playwright/test'
import { entrar } from './apoio.ts'

const ROTAS = ['/', '/vendas', '/vendas/nova', '/produtos', '/produtos/novo', '/estoque', '/estoque?aba=historico', '/clientes', '/caderneta', '/fornecedores',
  '/financeiro/contas', '/financeiro/recebimentos', '/financeiro/caixa', '/relatorios', '/relatorios?aba=produtos', '/relatorios?aba=estoque',
  '/relatorios?aba=inadimplencia', '/relatorios?aba=previsao', '/configuracoes', '/configuracoes?aba=classificacoes', '/configuracoes?aba=seguranca', '/configuracoes?aba=auditoria', '/configuracoes?aba=backup']

for (const [nome, viewport] of [['computador', { width: 1366, height: 800 }], ['celular', { width: 375, height: 740 }]] as const) {
  test(`todas as telas abrem sem erros no ${nome}`, async ({ page }) => {
    test.setTimeout(120_000)
    await page.setViewportSize(viewport)
    const erros: string[] = []
    page.on('console', (m) => { if (m.type() === 'error' && !m.text().includes('401')) erros.push(`${page.url()}: ${m.text()}`) })
    page.on('pageerror', (e) => erros.push(`${page.url()}: ${e.message}`))
    page.on('response', (r) => { if (r.status() >= 400 && !r.url().endsWith('/auth/me')) erros.push(`${r.status()} ${r.url()}`) })
    await entrar(page)
    for (const rota of ROTAS) {
      await page.goto(rota)
      await expect(page.locator('h1').first()).toBeVisible()
      await page.waitForLoadState('networkidle')
      await expect(page.getByRole('status', { name: 'Carregando' })).toHaveCount(0)
      const sobra = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(sobra, `rolagem horizontal em ${rota}`).toBeLessThanOrEqual(0)
      await page.screenshot({ path: `test-results/telas/${nome}${rota.replace(/[/?=]/g, '_')}.png`, fullPage: true })
    }
    expect(erros).toEqual([])
  })
}

test('menu do celular navega e fecha', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 740 })
  await entrar(page)
  await page.getByRole('button', { name: 'Abrir menu' }).click()
  await page.getByRole('dialog', { name: 'Menu' }).getByRole('link', { name: 'Relatórios' }).click()
  await expect(page.getByRole('heading', { name: 'Relatórios' })).toBeVisible()
  await expect(page.getByRole('dialog', { name: 'Menu' })).toBeHidden()
})

test('cabeçalhos de segurança e 404 da API', async ({ page }) => {
  const r = await page.request.get('/')
  expect(r.headers()['content-security-policy']).toContain("frame-ancestors 'none'")
  expect(r.headers()['x-content-type-options']).toBe('nosniff')
  await entrar(page)
  expect((await page.request.get('/api/inexistente')).status()).toBe(404)
  const cookies = await page.context().cookies()
  const sessao = cookies.find((c) => c.name === 'LOJA_SESSAO')!
  expect(sessao.httpOnly).toBe(true)
  expect(sessao.sameSite).toBe('Strict')
})
