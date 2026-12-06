import { expect, test, type Page } from '@playwright/test'
import { adicionarAoCarrinho, confirmarVenda, criarProdutoSimples, entrar, moeda, NOME_LOJA, unico } from './apoio.ts'

async function novoCliente(page: Page, nome: string) {
  await page.getByLabel('Cliente', { exact: true }).click()
  await page.getByRole('button', { name: 'Cadastrar novo cliente' }).click()
  await page.getByLabel('Nome', { exact: true }).fill(nome)
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(page.getByRole('button', { name: `Remover ${nome}` })).toBeVisible()
}

test('parcelado: parcelas sem juros com vencimento e cliente obrigatório', async ({ page }) => {
  const peca = unico('Jaqueta')
  await entrar(page)
  await criarProdutoSimples(page, peca, '10000', '30000', '3')
  await page.goto('/vendas/nova')
  await adicionarAoCarrinho(page, peca)
  await page.getByRole('button', { name: 'Parcelado' }).click()
  await expect(page.getByText('Selecione o cliente para vender parcelado.')).toBeVisible()
  await novoCliente(page, unico('Carla'))
  await page.getByLabel('Parcelas', { exact: true }).fill('3')
  await expect(page.getByRole('list', { name: 'Parcelas previstas' }).getByRole('listitem')).toHaveCount(3)
  await confirmarVenda(page)
  await expect(page.getByRole('list', { name: 'Parcelas' }).getByRole('listitem')).toHaveCount(3)
  await expect(page.getByText('1/3')).toBeVisible()
  await page.getByRole('link', { name: 'Abrir caderneta' }).click()
  await expect(page.getByTestId('saldo')).toHaveText(/300,00/)
  await expect(page.getByText('Parcela 2/3')).toBeVisible()
})

test('preço alterado exige confirmação e o troco vai para o cupom', async ({ page }) => {
  const peca = unico('Saia')
  await entrar(page)
  await criarProdutoSimples(page, peca, '4000', '10000', '2')
  await page.goto('/vendas/nova')
  await page.keyboard.press('F3')
  await expect(page.getByRole('combobox', { name: 'Buscar produto' })).toBeFocused()
  await adicionarAoCarrinho(page, peca)
  await page.getByRole('button', { name: `Alterar preço de ${peca}` }).click()
  await moeda(page, 'Novo preço por unidade', '8000')
  await expect(page.getByRole('button', { name: 'Alterar preço', exact: true })).toBeDisabled()
  await page.getByRole('checkbox', { name: /Confirmo a alteração/ }).check()
  await page.getByRole('button', { name: 'Alterar preço', exact: true }).click()
  await expect(page.getByTestId('total')).toHaveText(/80,00/)
  await moeda(page, 'Valor entregue em dinheiro (opcional)', '10000')
  await expect(page.getByTestId('troco')).toContainText('20,00')
  await page.keyboard.press('F9')
  await page.waitForURL(/\/vendas\/\d+$/)
  await expect(page.getByText('CUPOM NÃO FISCAL', { exact: false })).toBeAttached()
  await expect(page.getByText('tabela R$ 100,00')).toBeVisible()
  await expect(page.getByText('Troco').locator('..')).toContainText('20,00')
})

test('sem conexão: vende, guarda na fila e sincroniza sem duplicar ao voltar', async ({ page, context }) => {
  const peca = unico('Bermuda')
  await entrar(page)
  await criarProdutoSimples(page, peca, '3000', '7990', '5')
  const produto = page.url()
  const catalogo = page.waitForResponse((r) => r.url().includes('/api/pdv/catalogo') && r.ok())
  await page.goto('/vendas/nova')
  await catalogo

  await context.setOffline(true)
  await adicionarAoCarrinho(page, peca)
  await page.getByRole('button', { name: 'Confirmar venda' }).click()
  await expect(page.getByText(/guardada/).first()).toBeVisible()
  await expect(page.getByTestId('conexao').first()).toHaveText(/Sem conexão/)
  await expect(page.getByTestId('pendentes').first()).toHaveText(/1 pendente/)
  // A busca local já desconta a peça vendida que está na fila.
  await page.getByRole('combobox', { name: 'Buscar produto' }).fill(peca)
  await expect(page.getByRole('option').filter({ hasText: peca })).toContainText('4 em estoque')
  await page.keyboard.press('Escape')

  await context.setOffline(false)
  await expect(page.getByTestId('pendentes')).toHaveCount(0, { timeout: 25_000 })
  await expect(page.getByTestId('conexao').first()).toHaveText('Conectado')

  await page.goto('/sincronizacao')
  await expect(page.getByRole('row').filter({ hasText: /Venda de R\$\s79,90/ }).first()).toContainText('Enviado')
  // Estoque baixou uma única vez (5 → 4), mesmo com as tentativas repetidas da fila.
  const variacoes = await (await page.request.get(`/api/variacoes?busca=${encodeURIComponent(peca)}`)).json() as { estoqueAtual: number }[]
  expect(variacoes[0]!.estoqueAtual).toBe(4)
  // Forçar novo envio não cria outra venda.
  await expect(page.getByRole('button', { name: 'Enviar agora' })).toBeDisabled()
  expect(((await (await page.request.get(`/api/variacoes?busca=${encodeURIComponent(peca)}`)).json()) as { estoqueAtual: number }[])[0]!.estoqueAtual).toBe(4)
  expect(produto).toContain('/produtos/')
})

test.describe('PWA', () => {
  test.use({ serviceWorkers: 'allow' })

  test('o caixa abre sem conexão depois da primeira visita', async ({ page, context }) => {
    await entrar(page)
    await page.evaluate(async () => { await navigator.serviceWorker.ready })
    await page.goto('/vendas/nova')
    await expect(page.getByRole('heading', { name: 'Nova venda' })).toBeVisible()
    await context.setOffline(true)
    await page.reload()
    await expect(page.getByRole('heading', { name: 'Nova venda' })).toBeVisible()
    await expect(page.getByText('Sem conexão com o sistema.').first()).toBeVisible()
    await context.setOffline(false)
  })

  test('tela de entrada e aba usam o nome da loja da instalação', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByRole('heading', { name: NOME_LOJA })).toBeVisible()
    await expect(page).toHaveTitle(`Entrar · ${NOME_LOJA}`)
  })

  test('manifesto e service worker são servidos', async ({ request }) => {
    const m = await request.get('/manifest.webmanifest')
    expect(m.ok()).toBeTruthy()
    expect(m.headers()['content-type']).toContain('application/manifest+json')
    expect((await m.json()).name).toBe(NOME_LOJA)
    const sw = await request.get('/sw.js')
    expect(sw.ok()).toBeTruthy()
    expect(sw.headers()['content-type']).toContain('javascript')
  })
})

test('preço zero só como bonificação, registrada no cupom', async ({ page }) => {
  const peca = unico('Meia')
  await entrar(page)
  await criarProdutoSimples(page, peca, '300', '1500', '3')
  await page.goto('/vendas/nova')
  await adicionarAoCarrinho(page, peca)
  await page.getByRole('button', { name: `Alterar preço de ${peca}` }).click()
  await moeda(page, 'Novo preço por unidade', '0')
  await expect(page.getByText('Preço R$ 0,00 só como bonificação')).toBeVisible()
  await page.getByRole('checkbox', { name: /Confirmo a alteração/ }).check()
  await expect(page.getByRole('button', { name: 'Alterar preço', exact: true })).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Dar como bonificação' })).toBeDisabled()
  await page.getByRole('checkbox', { name: /sai sem cobrar/ }).check()
  await page.getByRole('button', { name: 'Dar como bonificação' }).click()
  await expect(page.getByTestId('total')).toHaveText(/0,00/)
  await expect(page.getByText(/Bonificação \(tabela/)).toBeVisible()
  await confirmarVenda(page)
  await expect(page.getByRole('cell', { name: /Bonificação/ })).toBeVisible()
})

test('categoria e marca digitadas sem clicar no ✓ são salvas junto com o produto', async ({ page }) => {
  const peca = unico('Blazer')
  const categoria = unico('Alfaiataria')
  const marca = unico('Marca')
  await entrar(page)
  await page.goto('/produtos/novo')
  await page.getByLabel('Nome do produto').fill(peca)
  await page.getByRole('button', { name: 'Nova categoria' }).click()
  await page.getByPlaceholder('Nome da categoria').fill(categoria)
  await page.getByRole('button', { name: 'Nova marca' }).click()
  await page.getByPlaceholder('Nome da marca').fill(marca)
  await page.getByRole('radio', { name: /Produto simples/ }).check()
  await moeda(page, 'Custo', '5000')
  await moeda(page, 'Preço de venda', '12000')
  await page.getByLabel('Estoque', { exact: true }).fill('2')
  await page.getByRole('button', { name: 'Salvar produto' }).click()
  await expect(page.getByRole('heading', { name: peca })).toBeVisible()
  await expect(page.getByText(`${categoria} · ${marca}`)).toBeVisible()
})

test('editar produto oferece ajustar o estoque, com histórico', async ({ page }) => {
  const peca = unico('Colete')
  await entrar(page)
  await criarProdutoSimples(page, peca, '2000', '6000', '3')
  await page.getByRole('button', { name: 'Editar', exact: true }).click()
  await expect(page.getByText('Estoque atual:')).toBeVisible()
  await page.getByRole('button', { name: 'Ajustar estoque' }).click()
  await page.getByRole('button', { name: /Ajuste/ }).click()
  await page.getByLabel('Quantidade contada').fill('7')
  await page.getByLabel('Motivo').fill('Contagem de teste')
  await page.getByRole('button', { name: 'Registrar', exact: true }).click()
  await expect(page.getByText(/Estoque atualizado: 7/)).toBeVisible()
})

test('sem conexão: duas vendas seguidas sincronizam sozinhas, sem pedir conferência', async ({ page, context }) => {
  const peca = unico('Regata')
  await entrar(page)
  await criarProdutoSimples(page, peca, '1000', '3000', '5')
  const catalogo = page.waitForResponse((r) => r.url().includes('/api/pdv/catalogo') && r.ok())
  await page.goto('/vendas/nova')
  await catalogo
  await context.setOffline(true)
  for (let i = 0; i < 2; i++) {
    await adicionarAoCarrinho(page, peca)
    await page.getByRole('button', { name: 'Confirmar venda' }).click()
    await expect(page.getByTestId('pendentes').first()).toHaveText(new RegExp(`${i + 1} pendente`))
  }
  await context.setOffline(false)
  await expect(page.getByTestId('pendentes')).toHaveCount(0, { timeout: 25_000 })
  await expect(page.getByText('p/ conferir')).toHaveCount(0)
  const variacoes = await (await page.request.get(`/api/variacoes?busca=${encodeURIComponent(peca)}`)).json() as { estoqueAtual: number }[]
  expect(variacoes[0]!.estoqueAtual).toBe(3)
})
