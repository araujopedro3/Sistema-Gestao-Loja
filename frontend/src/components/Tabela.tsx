import type { ReactNode } from 'react'
import type { UseQueryResult } from '@tanstack/react-query'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import type { Pagina } from '../types/index.ts'
import { numero } from '../services/formato.ts'
import { Carregando, ErroCarregar, Vazio } from './estados.tsx'
import { Botao } from './formulario.tsx'

export interface Coluna<T> {
  titulo: string
  celula: (item: T) => ReactNode
  direita?: boolean
  principal?: boolean
}

export function Tabela<T>({ legenda, colunas, itens, chave, realce }: { legenda: string; colunas: Coluna<T>[]; itens: T[]; chave: (i: T) => string | number; realce?: (i: T) => boolean }) {
  return (
    <div className="sm:overflow-x-auto">
      <table className="tabela w-full border-collapse text-left" role="table">
        <caption className="sr-only">{legenda}</caption>
        <thead role="rowgroup">
          <tr role="row" className="border-b border-borda text-sm text-suave">
            {colunas.map((c) => <th key={c.titulo} role="columnheader" scope="col" className={`px-4 py-3 font-semibold whitespace-nowrap ${c.direita ? 'text-right' : ''}`}>{c.titulo}</th>)}
          </tr>
        </thead>
        <tbody role="rowgroup">
          {itens.map((i) => (
            <tr key={chave(i)} role="row" className={`border-b border-borda last:border-0 hover:bg-denim-50 ${realce?.(i) ? 'text-suave line-through decoration-suave/50' : ''}`}>
              {colunas.map((c) => {
                const conteudo = c.celula(i)
                const vazio = conteudo === null || conteudo === undefined || conteudo === '' || conteudo === false
                return (
                  <td key={c.titulo} role="cell" data-rotulo={c.titulo} data-principal={c.principal} data-vazio={vazio} className={`px-4 py-2.5 align-middle ${c.direita ? 'num text-right whitespace-nowrap' : ''}`}>{conteudo}</td>
                )
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

export function ListaPaginada<T>({ consulta, aoMudarPagina, vazio, children }: {
  consulta: UseQueryResult<Pagina<T>>; aoMudarPagina: (p: number) => void; vazio: { titulo: string; texto?: string; acao?: ReactNode }; children: (itens: T[]) => ReactNode
}) {
  if (consulta.isPending) return <Carregando />
  if (consulta.isError) return <ErroCarregar erro={consulta.error} tentar={() => void consulta.refetch()} />
  const { itens, total, pagina, tamanho } = consulta.data
  if (total === 0) return <Vazio {...vazio} />
  const paginas = Math.ceil(total / tamanho)
  return (
    <div className={consulta.isPlaceholderData ? 'opacity-60' : ''}>
      {children(itens)}
      <div className="flex items-center justify-between gap-3 border-t border-borda px-4 py-2.5 text-sm text-suave">
        <span>{numero(total)} {total === 1 ? 'registro' : 'registros'}</span>
        {paginas > 1 && (
          <nav aria-label="Páginas" className="flex items-center gap-2">
            <Botao variante="sutil" tamanho="pequeno" disabled={pagina === 0} onClick={() => aoMudarPagina(pagina - 1)} aria-label="Página anterior"><ChevronLeft className="size-4" /></Botao>
            <span className="num">{pagina + 1} de {paginas}</span>
            <Botao variante="sutil" tamanho="pequeno" disabled={pagina + 1 >= paginas} onClick={() => aoMudarPagina(pagina + 1)} aria-label="Próxima página"><ChevronRight className="size-4" /></Botao>
          </nav>
        )}
      </div>
    </div>
  )
}
