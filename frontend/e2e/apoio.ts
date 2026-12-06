import { expect, type Page } from '@playwright/test'

export const EMAIL = 'admin@e2e.local'
export const SENHA = 'SenhaE2E#2026'
export const NOME_LOJA = 'Loja E2E'

/** Sufixo único: os testes não apagam dados e podem ser repetidos no mesmo schema de E2E. */
export const unico = (nome: string) => `${nome} ${Date.now().toString(36)}${Math.floor(Math.random() * 1296).toString(36)}`

export async function entrar(page: Page) {
  await page.goto('/')
  await page.getByLabel('E-mail').fill(EMAIL)
  await page.getByLabel('Senha').fill(SENHA)
  await page.getByRole('button', { name: 'Entrar' }).click()
  await expect(page.getByRole('heading', { name: 'Como está a loja' })).toBeVisible()
}

/** Digita em um campo de moeda (os dígitos entram da direita para a esquerda). */
export async function moeda(page: Page, rotulo: string, centavos: string) {
  await page.getByLabel(rotulo, { exact: true }).fill(centavos)
}

export async function criarProdutoSimples(page: Page, nome: string, custo: string, preco: string, estoque: string) {
  await page.goto('/produtos/novo')
  await page.getByLabel('Nome do produto').fill(nome)
  await page.getByRole('radio', { name: /Produto simples/ }).check()
  await moeda(page, 'Custo', custo)
  await moeda(page, 'Preço de venda', preco)
  await page.getByLabel('Estoque', { exact: true }).fill(estoque)
  await page.getByRole('button', { name: 'Salvar produto' }).click()
  await expect(page.getByRole('heading', { name: nome })).toBeVisible()
}

export async function adicionarAoCarrinho(page: Page, nome: string, variacao = '') {
  await page.getByRole('combobox', { name: 'Buscar produto' }).fill(`${nome} ${variacao.split(' / ')[0]}`.trim())
  await page.getByRole('option').filter({ hasText: nome }).filter({ hasText: variacao }).first().getByRole('button').click()
}

export async function confirmarVenda(page: Page): Promise<string> {
  await page.getByRole('button', { name: 'Confirmar venda' }).click()
  await page.waitForURL(/\/vendas\/\d+$/)
  return page.url().split('/').pop()!
}

/** Saldo exibido na linha da tabela de variações. */
export function linhaDa(page: Page, texto: string) {
  return page.getByRole('row').filter({ hasText: texto })
}
