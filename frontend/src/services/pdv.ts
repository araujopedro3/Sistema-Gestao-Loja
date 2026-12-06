import type { FormaPagamento } from '../types/index.ts'
import { distribuir, type LinhaPagamento } from './carrinho.ts'

/** À vista: dinheiro, Pix e cartões. Fiado: uma dívida. Parcelado: crediário da loja, sem juros. */
export type TipoVenda = 'AVISTA' | 'FIADO' | 'PARCELADO'
export const FORMAS_AVISTA: FormaPagamento[] = ['DINHEIRO', 'PIX', 'DEBITO', 'CREDITO']
export const MAX_PARCELAS = 24

export const formaDoCredito = (tipo: TipoVenda): FormaPagamento | null => (tipo === 'FIADO' ? 'FIADO' : tipo === 'PARCELADO' ? 'CREDIARIO' : null)

/**
 * Linhas de pagamento enviadas ao servidor (valores em centavos).
 * À vista: a última linha recebe o restante. Fiado/parcelado: entradas opcionais e o restante fica a prazo.
 */
export function montarPagamentos(tipo: TipoVenda, avista: LinhaPagamento[], entradas: LinhaPagamento[], total: number): LinhaPagamento[] {
  const credito = formaDoCredito(tipo)
  if (!credito) return distribuir(avista, total)
  const pago = entradas.reduce((s, e) => s + e.centavos, 0)
  return [...entradas, { forma: credito, centavos: total - pago }]
}

/** Troco do dinheiro entregue; "falta" quando o entregue não cobre a parte em dinheiro. */
export function calcularTroco(entregue: number, emDinheiro: number): { troco: number; falta: number } {
  if (entregue <= 0 || emDinheiro <= 0) return { troco: 0, falta: 0 }
  return entregue >= emDinheiro ? { troco: entregue - emDinheiro, falta: 0 } : { troco: 0, falta: emDinheiro - entregue }
}

export interface ParcelaPrevista { numero: number; vencimento: string; centavos: number }

/** Mesmo cálculo do servidor (Parcelas.java): partes iguais, centavos que sobram na 1ª, vencimentos mensais a partir da 1ª data. */
export function preverParcelas(centavos: number, quantidade: number, primeiroVencimento: string): ParcelaPrevista[] {
  if (!Number.isInteger(quantidade) || quantidade < 1 || quantidade > MAX_PARCELAS || centavos < quantidade || !/^\d{4}-\d{2}-\d{2}$/.test(primeiroVencimento)) return []
  const base = Math.floor(centavos / quantidade)
  const resto = centavos - base * quantidade
  return Array.from({ length: quantidade }, (_, i) => ({ numero: i + 1, vencimento: somarMeses(primeiroVencimento, i), centavos: i === 0 ? base + resto : base }))
}

/** Como LocalDate.plusMonths: 31/01 + 1 mês = 28/02 (ou 29/02). */
export function somarMeses(iso: string, meses: number): string {
  const [a, m, d] = iso.split('-').map(Number) as [number, number, number]
  const total = a * 12 + (m - 1) + meses
  const ano = Math.floor(total / 12)
  const mes = (total % 12) + 1
  const ultimo = new Date(Date.UTC(ano, mes, 0)).getUTCDate()
  return `${String(ano).padStart(4, '0')}-${String(mes).padStart(2, '0')}-${String(Math.min(d, ultimo)).padStart(2, '0')}`
}
