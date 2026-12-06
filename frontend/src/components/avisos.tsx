import { CircleAlert, CircleCheck, X } from 'lucide-react'
import { createContext, useCallback, useContext, useRef, useState, type ReactNode } from 'react'

type Tipo = 'ok' | 'erro'
interface Aviso { id: number; tipo: Tipo; texto: string }

const Contexto = createContext<(tipo: Tipo, texto: string) => void>(() => {})

export function ProvedorAvisos({ children }: { children: ReactNode }) {
  const [avisos, setAvisos] = useState<Aviso[]>([])
  const proximo = useRef(1)
  const fechar = useCallback((id: number) => setAvisos((a) => a.filter((x) => x.id !== id)), [])
  const avisar = useCallback((tipo: Tipo, texto: string) => {
    const id = proximo.current++
    setAvisos((a) => [...a.slice(-2), { id, tipo, texto }])
    setTimeout(() => fechar(id), tipo === 'ok' ? 4000 : 8000)
  }, [fechar])
  return (
    <Contexto.Provider value={avisar}>
      {children}
      <div className="nao-imprimir pointer-events-none fixed inset-x-4 bottom-20 z-50 flex flex-col items-center gap-2 sm:bottom-6" aria-live="polite" role="status">
        {avisos.map((a) => (
          <div key={a.id} className={`pointer-events-auto flex w-full max-w-md items-start gap-3 rounded-lg px-4 py-3 text-white shadow-lg ${a.tipo === 'ok' ? 'bg-denim-900' : 'bg-perigo'}`}>
            {a.tipo === 'ok' ? <CircleCheck className="mt-0.5 size-5 shrink-0 text-linha-500" aria-hidden /> : <CircleAlert className="mt-0.5 size-5 shrink-0" aria-hidden />}
            <span className="flex-1">{a.texto}</span>
            <button type="button" onClick={() => fechar(a.id)} aria-label="Fechar aviso" className="rounded p-0.5 hover:bg-white/15"><X className="size-4" /></button>
          </div>
        ))}
      </div>
    </Contexto.Provider>
  )
}

export const useAvisar = () => useContext(Contexto)
