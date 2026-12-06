import { Shirt } from 'lucide-react'
import type { ReactNode } from 'react'

export function Cabecalho({ titulo, descricao, acoes }: { titulo: ReactNode; descricao?: ReactNode; acoes?: ReactNode }) {
  return (
    <header className="mb-5 flex flex-wrap items-end justify-between gap-x-6 gap-y-3">
      <div className="min-w-0">
        <h1 className="text-2xl font-bold sm:text-[1.75rem]">{titulo}</h1>
        {descricao && <div className="mt-0.5 text-suave">{descricao}</div>}
      </div>
      {acoes && <div className="nao-imprimir flex flex-wrap gap-2">{acoes}</div>}
    </header>
  )
}

const tons = {
  ok: 'bg-ok-fundo text-ok', perigo: 'bg-perigo-fundo text-perigo', aviso: 'bg-aviso-fundo text-aviso',
  neutro: 'bg-[#eaedf2] text-[#465066]', info: 'bg-denim-100 text-denim-700', cobre: 'bg-linha-100 text-linha-700',
}
export type Tom = keyof typeof tons

export function Selo({ tom = 'neutro', children }: { tom?: Tom; children: ReactNode }) {
  return <span className={`inline-flex items-center rounded-md px-2 py-0.5 text-sm font-semibold whitespace-nowrap no-underline ${tons[tom]}`}>{children}</span>
}

export function Cartao({ titulo, acao, children, className = '' }: { titulo?: ReactNode; acao?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={`cartao ${className}`}>
      {titulo && (
        <div className="flex flex-wrap items-center justify-between gap-2 px-5 pt-4 pb-2">
          <h2 className="text-lg font-semibold">{titulo}</h2>{acao}
        </div>
      )}
      {children}
    </section>
  )
}

/** Número de destaque. "detalhe" explica o que entra na conta. */
export function Indicador({ rotulo, valor, detalhe, tom }: { rotulo: string; valor: ReactNode; detalhe?: ReactNode; tom?: 'perigo' | 'ok' }) {
  return (
    <div className="min-w-0">
      <p className="text-sm font-semibold text-suave">{rotulo}</p>
      <p className={`font-titulo mt-1 text-[1.6rem] leading-tight font-bold ${tom === 'perigo' ? 'text-perigo' : tom === 'ok' ? 'text-ok' : 'text-denim-900'}`}>{valor}</p>
      {detalhe && <p className="mt-1 text-sm text-suave">{detalhe}</p>}
    </div>
  )
}

export function Foto({ url, nome, className = 'size-11' }: { url: string | null | undefined; nome: string; className?: string }) {
  return url
    ? <img src={url} alt={nome} loading="lazy" className={`${className} shrink-0 rounded-lg border border-borda object-cover`} />
    : <span aria-hidden className={`${className} grid shrink-0 place-items-center rounded-lg bg-denim-100 text-denim-300`}><Shirt className="size-1/2" /></span>
}

export function Abas<T extends string>({ rotulo, abas, atual, aoMudar }: { rotulo: string; abas: readonly (readonly [T, string])[]; atual: T; aoMudar: (a: T) => void }) {
  return (
    <div role="group" aria-label={rotulo} className="nao-imprimir mb-4 flex gap-1 overflow-x-auto border-b border-borda">
      {abas.map(([id, nome]) => (
        <button key={id} type="button" aria-pressed={atual === id} onClick={() => aoMudar(id)}
          className={`-mb-px border-b-2 border-dashed px-4 py-2.5 font-semibold whitespace-nowrap ${atual === id ? 'border-linha-500 text-denim-900' : 'border-transparent text-suave hover:text-denim-900'}`}>{nome}</button>
      ))}
    </div>
  )
}

export function Par({ rotulo, children }: { rotulo: string; children: ReactNode }) {
  return <div className="flex items-baseline justify-between gap-4 py-1"><dt className="text-suave">{rotulo}</dt><dd className="num text-right font-medium">{children}</dd></div>
}
