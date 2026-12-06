export interface Combinacao { tamanho: string; cor: string; modelo: string }

/** "P, M ,,m" → ["P", "M"] (sem vazios nem repetidos, ignorando maiúsculas). */
export function separarLista(texto: string): string[] {
  const vistos = new Set<string>()
  return texto.split(/[,;\n]/).map((s) => s.trim()).filter((s) => {
    const k = s.toLowerCase()
    if (!s || vistos.has(k)) return false
    vistos.add(k)
    return true
  })
}

export function combinar(tamanhos: string[], cores: string[], modelos: string[]): Combinacao[] {
  if (tamanhos.length + cores.length + modelos.length === 0) return []
  const ou = (l: string[]) => (l.length ? l : [''])
  return ou(modelos).flatMap((modelo) => ou(cores).flatMap((cor) => ou(tamanhos).map((tamanho) => ({ tamanho, cor, modelo }))))
}
