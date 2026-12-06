import type { CatalogoCaixa, ClienteResumo, VariacaoVendavel } from '../../types/index.ts'

const normalizar = (t: string) => t.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase()

/** Mesma ideia da busca do servidor: todas as palavras precisam aparecer (nome, SKU, tamanho, cor...). */
function combina(texto: string, campos: (string | null | undefined)[]): boolean {
  const alvo = normalizar(campos.filter(Boolean).join(' '))
  return normalizar(texto).split(/\s+/).filter(Boolean).every((p) => alvo.includes(p))
}

/** Busca na cópia local; o estoque mostrado desconta as vendas que ainda estão na fila. */
export function buscarProdutosLocal(c: CatalogoCaixa | null, texto: string, reservado: Map<number, number>): VariacaoVendavel[] {
  if (!c) return []
  const t = texto.trim()
  return c.produtos
    .filter((p) => !t || combina(t, [p.produtoNome, p.sku, p.descricao]))
    .map((p) => ({ ...p, custo: 0, imagem: null, estoqueAtual: Math.max(0, p.estoqueAtual - (reservado.get(p.id) ?? 0)) }))
    .sort((a, b) => Number(b.sku.toLowerCase() === t.toLowerCase()) - Number(a.sku.toLowerCase() === t.toLowerCase()) || Number(b.estoqueAtual > 0) - Number(a.estoqueAtual > 0))
    .slice(0, 40)
}

export function buscarClientesLocal(c: CatalogoCaixa | null, texto: string): ClienteResumo[] {
  if (!c) return []
  const t = texto.trim()
  const digitos = t.replace(/\D/g, '')
  return c.clientes
    .filter((x) => !t || combina(t, [x.nome]) || (digitos.length >= 3 && (x.telefone ?? '').replace(/\D/g, '').includes(digitos)))
    .slice(0, 12)
    .map((x) => ({ ...x, ativo: true, ultimaCompra: null }))
}
