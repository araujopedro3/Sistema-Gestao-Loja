import { useSyncExternalStore } from 'react'

/** Nome com que o sistema se apresenta, definido na instalação. Guardado no aparelho para aparecer também sem conexão. */
const CHAVE = 'loja.nome'
export const NOME_PADRAO = 'Loja de Roupas'

function lerGuardado() {
  try { return localStorage.getItem(CHAVE) || NOME_PADRAO } catch { return NOME_PADRAO }
}

let nome = lerGuardado()
const ouvintes = new Set<() => void>()

function assinar(ouvinte: () => void) {
  ouvintes.add(ouvinte)
  return () => { ouvintes.delete(ouvinte) }
}

export function useNomeLoja() {
  return useSyncExternalStore(assinar, () => nome)
}

export async function carregarNomeLoja() {
  try {
    const r = await fetch('/api/identidade', { credentials: 'same-origin' })
    if (!r.ok) return
    const recebido: unknown = (await r.json())?.nome
    if (typeof recebido !== 'string' || !recebido.trim() || recebido.trim() === nome) return
    nome = recebido.trim()
    try { localStorage.setItem(CHAVE, nome) } catch { /* armazenamento indisponível: vale só nesta sessão */ }
    ouvintes.forEach((o) => o())
  } catch { /* sem conexão: mantém o nome guardado */ }
}
