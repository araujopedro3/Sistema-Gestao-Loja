import type { FormaPagamento, VariacaoVendavel } from '../types/index.ts'
import { paraCentavos } from './formato.ts'

export interface ItemCarrinho {
  id: number; nome: string; descricao: string; sku: string; imagem: string | null
  /** Valores em centavos. */
  preco: number; desconto: number
  estoque: number; quantidade: number | null
  /** Preço de tabela quando o caixa alterou o preço (com confirmação); ausente = preço de tabela. */
  precoTabela?: number
  /** Peça dada sem cobrar (preço 0, com o preço de tabela guardado). */
  bonificacao?: boolean
}
export interface LinhaPagamento { forma: FormaPagamento; centavos: number }

export function somarItens(itens: Pick<ItemCarrinho, 'preco' | 'quantidade' | 'desconto'>[]): number {
  return itens.reduce((s, i) => s + i.preco * (i.quantidade ?? 0) - i.desconto, 0)
}

/** Atualiza preço e estoque dos itens com o cadastro atual, preservando quantidade, desconto e preço alterado no caixa. */
export function atualizarItens(itens: ItemCarrinho[], atuais: Pick<VariacaoVendavel, 'id' | 'precoVenda' | 'estoqueAtual'>[]): ItemCarrinho[] {
  return itens.map((i) => {
    const v = atuais.find((a) => a.id === i.id)
    if (!v) return i
    // Preço alterado no caixa é mantido; só o de tabela é atualizado.
    return i.precoTabela !== undefined ? { ...i, precoTabela: paraCentavos(v.precoVenda), estoque: v.estoqueAtual } : { ...i, preco: paraCentavos(v.precoVenda), estoque: v.estoqueAtual }
  })
}

/** A última linha recebe sempre o restante, de modo que a soma seja igual ao total. */
export function distribuir(pagamentos: LinhaPagamento[], total: number): LinhaPagamento[] {
  const anteriores = pagamentos.slice(0, -1)
  const pago = anteriores.reduce((s, p) => s + p.centavos, 0)
  return [...anteriores, { ...pagamentos.at(-1)!, centavos: total - pago }]
}
