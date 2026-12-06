const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
const inteiro = new Intl.NumberFormat('pt-BR')
const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

export const reais = (v: number) => moeda.format(v)
export const numero = (v: number) => inteiro.format(v)
export const resumido = (v: number) => compacto.format(v)

// Cálculos na tela usam centavos inteiros para não acumular erro de ponto flutuante.
export const paraCentavos = (v: number) => Math.round(v * 100)
export const deCentavos = (c: number) => c / 100
export const reaisDeCentavos = (c: number) => moeda.format(c / 100)

/** Texto digitado → centavos, considerando apenas os dígitos ("12,5" digitado como máscara vira 1,25). */
export function centavosDigitados(texto: string): number {
  const digitos = texto.replace(/\D/g, '').slice(0, 11)
  return digitos ? Number(digitos) : 0
}

export function mascaraMoeda(centavos: number): string {
  return (centavos / 100).toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

/** "2026-11-25" ou "2026-11-25T10:00:00" → "25/11/2026" (sem conversão de fuso). */
export function data(iso: string | null | undefined): string {
  if (!iso) return '—'
  const [a, m, d] = iso.slice(0, 10).split('-')
  return `${d}/${m}/${a}`
}

export function dataHora(iso: string | null | undefined): string {
  if (!iso) return '—'
  return `${data(iso)} às ${iso.slice(11, 16)}`
}

export function hojeIso(): string {
  return dataIso(new Date())
}

export function dataIso(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

export function diasAtras(n: number): string {
  const d = new Date()
  d.setDate(d.getDate() - n)
  return dataIso(d)
}

/** Data escolhida no formulário → dataHora para a API. Sem escolha ou hoje = null (o servidor usa a hora atual). */
export function dataHoraParaApi(dia: string | null): string | null {
  return !dia || dia === hojeIso() ? null : `${dia}T12:00:00`
}

export function telefone(t: string | null | undefined): string {
  if (!t) return '—'
  const d = t.replace(/\D/g, '')
  if (d.length === 11) return `(${d.slice(0, 2)}) ${d.slice(2, 7)}-${d.slice(7)}`
  if (d.length === 10) return `(${d.slice(0, 2)}) ${d.slice(2, 6)}-${d.slice(6)}`
  return t
}

export function cpf(c: string | null | undefined): string {
  return c ? c.replace(/(\d{3})(\d{3})(\d{3})(\d{2})/, '$1.$2.$3-$4') : '—'
}

export const nomeForma: Record<string, string> = {
  DINHEIRO: 'Dinheiro', PIX: 'Pix', DEBITO: 'Débito', CREDITO: 'Crédito', FIADO: 'Fiado', CREDIARIO: 'Parcelado', BOLETO: 'Boleto', TRANSFERENCIA: 'Transferência',
}
export const nomeCategoria: Record<string, string> = {
  MERCADORIAS: 'Mercadorias', ALUGUEL: 'Aluguel', UTILIDADES: 'Água, luz e internet', SALARIOS: 'Salários', IMPOSTOS: 'Impostos',
  TAXAS: 'Taxas e tarifas', MARKETING: 'Divulgação', MANUTENCAO: 'Manutenção', OUTROS: 'Outros',
}
export const nomeMovimentacao: Record<string, string> = {
  ENTRADA: 'Entrada', SAIDA: 'Saída', AJUSTE: 'Ajuste', VENDA: 'Venda', CANCELAMENTO_VENDA: 'Cancelamento de venda',
}

/** Instante do caixa (UTC, com fuso), para o servidor datar operações que chegarem atrasadas pela fila offline. */
export function momentoLocal(d = new Date()): string {
  return d.toISOString()
}
