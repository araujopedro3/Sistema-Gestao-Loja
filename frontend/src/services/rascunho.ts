import type { ItemCarrinho, LinhaPagamento } from './carrinho.ts'
import type { TipoVenda } from './pdv.ts'

export interface Rascunho {
  chave: string
  itens: ItemCarrinho[]
  cliente: { id: number; nome: string } | null
  desconto: number
  pagamentos: LinhaPagamento[]
  vencimento: string
  dia: string | null
  observacao: string
  // Campos do PDV (opcionais: rascunhos antigos continuam válidos).
  tipo?: TipoVenda
  entradas?: LinhaPagamento[]
  parcelas?: number
  primeiroVencimento?: string
  entregue?: number
}

const CHAVE = 'venda-em-andamento'

// sessionStorage: vale só para esta aba e some ao fechá-la; também é limpo ao sair da conta.
export function lerRascunho(): Rascunho | null {
  try {
    const r = JSON.parse(sessionStorage.getItem(CHAVE) ?? 'null') as Rascunho | null
    return r && Array.isArray(r.itens) && Array.isArray(r.pagamentos) && r.pagamentos.length > 0 && typeof r.chave === 'string' ? r : null
  } catch {
    return null
  }
}

export function guardarRascunho(r: Rascunho) {
  try {
    sessionStorage.setItem(CHAVE, JSON.stringify(r))
  } catch {
    // sem armazenamento disponível, a venda continua apenas em memória
  }
}

export function limparRascunho() {
  try {
    sessionStorage.removeItem(CHAVE)
  } catch {
    // nada a limpar
  }
}
