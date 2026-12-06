import { expect, it } from 'vitest'
import type { CatalogoCaixa } from '../../types/index.ts'
import { buscarClientesLocal, buscarProdutosLocal } from './catalogo.ts'

const catalogo: CatalogoCaixa = {
  geradoEm: '2026-11-26T10:00:00',
  produtos: [
    { id: 1, produtoId: 1, produtoNome: 'Camiseta Básica', descricao: 'M / Azul', sku: 'CAM-M-AZ', precoVenda: 59.9, estoqueAtual: 3 },
    { id: 2, produtoId: 1, produtoNome: 'Camiseta Básica', descricao: 'G / Azul', sku: 'CAM-G-AZ', precoVenda: 59.9, estoqueAtual: 0 },
    { id: 3, produtoId: 2, produtoNome: 'Calça Jeans', descricao: '40', sku: 'CAL-40', precoVenda: 149.9, estoqueAtual: 5 },
  ],
  clientes: [{ id: 9, nome: 'Ana Souza', telefone: '(48) 99999-1234', saldoDevedor: 0, limiteFiado: null }],
}

it('busca por palavras, sem acento, e desconta as vendas pendentes do estoque', () => {
  const r = buscarProdutosLocal(catalogo, 'básica cam-m', new Map([[1, 2]]))
  expect(r.map((p) => p.id)).toEqual([1])
  expect(r[0]!.estoqueAtual).toBe(1)
  expect(buscarProdutosLocal(catalogo, 'azul', new Map()).map((p) => p.id)).toEqual([1, 2]) // com estoque primeiro
  expect(buscarProdutosLocal(catalogo, 'CAL-40', new Map())[0]!.id).toBe(3)
  expect(buscarProdutosLocal(null, 'x', new Map())).toEqual([])
})

it('busca clientes por nome ou telefone', () => {
  expect(buscarClientesLocal(catalogo, 'ana').map((c) => c.id)).toEqual([9])
  expect(buscarClientesLocal(catalogo, '1234').map((c) => c.id)).toEqual([9])
  expect(buscarClientesLocal(catalogo, 'bruno')).toEqual([])
})
