import { CircleAlert, RotateCw } from 'lucide-react'
import type { ReactNode } from 'react'
import { mensagemDe } from '../services/api.ts'
import { Botao } from './formulario.tsx'

export function CarregandoTela() {
  return (
    <div className="grid min-h-dvh place-items-center" role="status">
      <div className="w-40"><div className="costura animate-pulse" /><p className="mt-3 text-center text-suave">Carregando…</p></div>
    </div>
  )
}

export function Carregando({ linhas = 4 }: { linhas?: number }) {
  return (
    <div role="status" aria-label="Carregando" className="space-y-3 p-5">
      {Array.from({ length: linhas }, (_, i) => <div key={i} className="h-5 animate-pulse rounded bg-denim-100" style={{ width: `${90 - i * 11}%` }} />)}
    </div>
  )
}

export function ErroCarregar({ erro, tentar }: { erro: unknown; tentar?: () => void }) {
  return (
    <div role="alert" className="flex flex-col items-center gap-3 px-5 py-10 text-center">
      <CircleAlert className="size-8 text-perigo" aria-hidden />
      <p>{mensagemDe(erro)}</p>
      {tentar && <Botao variante="contorno" onClick={tentar}><RotateCw className="size-4" aria-hidden />Tentar novamente</Botao>}
    </div>
  )
}

export function Vazio({ titulo, texto, acao }: { titulo: string; texto?: string; acao?: ReactNode }) {
  return (
    <div className="flex flex-col items-center px-5 py-12 text-center">
      <div className="costura-clara mb-5 w-20" aria-hidden />
      <p className="font-titulo text-lg font-semibold">{titulo}</p>
      {texto && <p className="mt-1 max-w-md text-suave">{texto}</p>}
      {acao && <div className="mt-5">{acao}</div>}
    </div>
  )
}

/** Alerta dentro de formulários e modais. */
export function Alerta({ erro }: { erro: unknown }) {
  if (!erro) return null
  return (
    <div role="alert" className="flex items-start gap-2 rounded-lg bg-perigo-fundo px-3 py-2.5 text-perigo">
      <CircleAlert className="mt-0.5 size-4 shrink-0" aria-hidden /><span>{mensagemDe(erro)}</span>
    </div>
  )
}
