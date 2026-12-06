import { useCallback, useEffect, useState } from 'react'
import { useNomeLoja } from '../services/identidade.ts'

/** Chave de idempotência estável durante o preenchimento; renovada só após sucesso. */
export function useChave() {
  const [chave, setChave] = useState(novaChave)
  return [chave, useCallback(() => setChave(novaChave()), [])] as const
}

export function novaChave(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  // randomUUID exige contexto seguro; alternativa para acesso por IP na rede local.
  const b = crypto.getRandomValues(new Uint8Array(16))
  b[6] = (b[6]! & 0x0f) | 0x40
  b[8] = (b[8]! & 0x3f) | 0x80
  const h = [...b].map((x) => x.toString(16).padStart(2, '0')).join('')
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`
}

export function useAtrasado<T>(valor: T, ms = 300): T {
  const [v, setV] = useState(valor)
  useEffect(() => {
    const t = setTimeout(() => setV(valor), ms)
    return () => clearTimeout(t)
  }, [valor, ms])
  return v
}

export function useTitulo(titulo: string) {
  const nome = useNomeLoja()
  useEffect(() => {
    document.title = `${titulo} · ${nome}`
  }, [titulo, nome])
}
