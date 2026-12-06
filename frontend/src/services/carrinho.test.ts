import { expect, it } from 'vitest'
import { atualizarItens, distribuir, somarItens, type ItemCarrinho } from './carrinho.ts'

it('soma itens com desconto em centavos', () => {
  expect(somarItens([{ preco: 5990, quantidade: 3, desconto: 970 }, { preco: 1010, quantidade: null, desconto: 0 }])).toBe(17000)
})

it('atualiza preço e estoque preservando quantidade e desconto', () => {
  const item: ItemCarrinho = { id: 1, nome: 'A', descricao: '', sku: 'A', imagem: null, preco: 5000, estoque: 9, quantidade: 2, desconto: 100 }
  expect(atualizarItens([item, { ...item, id: 2 }], [{ id: 1, precoVenda: 60, estoqueAtual: 1 }])).toEqual([{ ...item, preco: 6000, estoque: 1 }, { ...item, id: 2 }])
})

it('o último pagamento recebe o restante e a soma é sempre o total', () => {
  expect(distribuir([{ forma: 'PIX', centavos: 0 }], 19990)).toEqual([{ forma: 'PIX', centavos: 19990 }])
  const d = distribuir([{ forma: 'PIX', centavos: 9999 }, { forma: 'FIADO', centavos: 123 }], 19990)
  expect(d[1]).toEqual({ forma: 'FIADO', centavos: 9991 })
  expect(d.reduce((s, p) => s + p.centavos, 0)).toBe(19990)
  expect(distribuir([{ forma: 'PIX', centavos: 30000 }, { forma: 'FIADO', centavos: 0 }], 19990)[1]!.centavos).toBe(-10010)
})

it('mantém o preço alterado no caixa e atualiza só o preço de tabela', () => {
  const item: ItemCarrinho = { id: 1, nome: 'A', descricao: '', sku: 'A', imagem: null, preco: 4000, precoTabela: 5000, estoque: 9, quantidade: 2, desconto: 0 }
  expect(atualizarItens([item], [{ id: 1, precoVenda: 60, estoqueAtual: 3 }])).toEqual([{ ...item, precoTabela: 6000, estoque: 3 }])
})
