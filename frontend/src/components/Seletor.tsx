import { useQuery } from '@tanstack/react-query'
import { Check, UserPlus, X } from 'lucide-react'
import { useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { useAtrasado } from '../hooks/util.ts'
import { api, semConexao } from '../services/api.ts'
import { buscarClientesLocal, buscarProdutosLocal } from '../services/offline/catalogo.ts'
import { catalogoLocal, fila } from '../services/offline/index.ts'
import { reais, telefone } from '../services/formato.ts'
import type { ClienteResumo, Fornecedor, Pagina, VariacaoVendavel } from '../types/index.ts'
import { Foto } from './visual.tsx'

interface Props<T> {
  id?: string
  'aria-invalid'?: boolean
  'aria-describedby'?: string
  rotulo?: string
  placeholder: string
  consultaChave: string
  buscar: (texto: string) => Promise<T[]>
  chave: (i: T) => number
  linha: (i: T) => ReactNode
  aoEscolher: (i: T) => void
  /** Correspondência exata (ex.: SKU lido pelo leitor de código de barras). */
  exato?: (i: T, texto: string) => boolean
  vazio: string
  rodape?: ReactNode
  limparAoEscolher?: boolean
  autoFocus?: boolean
  refEntrada?: React.RefObject<HTMLInputElement | null>
  icone?: ReactNode
}

/** Combobox com busca no servidor (ARIA combobox/listbox, navegação por setas e Enter). */
export function Seletor<T>({ rotulo, placeholder, consultaChave, buscar, chave, linha, aoEscolher, exato, vazio, rodape, limparAoEscolher, autoFocus, refEntrada, icone, ...aria }: Props<T>) {
  const [texto, setTexto] = useState('')
  const [aberto, setAberto] = useState(false)
  const [marcado, setMarcado] = useState(0)
  const [aguardandoEnter, setAguardandoEnter] = useState(false)
  const termo = useAtrasado(texto.trim(), 200)
  const idLista = useId()
  const caixa = useRef<HTMLDivElement>(null)
  const proprio = useRef<HTMLInputElement>(null)
  const campo = refEntrada ?? proprio
  const q = useQuery({ queryKey: [consultaChave, termo], queryFn: () => buscar(termo), enabled: aberto, staleTime: 2000 })
  const atualizado = termo === texto.trim() && !q.isFetching
  const itens = q.data ?? []

  function escolher(i: T) {
    aoEscolher(i)
    setAguardandoEnter(false)
    if (limparAoEscolher) setTexto('')
    setAberto(false)
    setMarcado(0)
  }

  /** Enter: prefere o código exato; senão, o item marcado (ou o único, quando a lista ainda não tinha sido vista). */
  function confirmar(listaVista: boolean) {
    const igual = exato && itens.find((i) => exato(i, texto.trim()))
    const escolha = igual ?? (itens.length === 1 || listaVista ? itens[marcado] : undefined)
    if (escolha) escolher(escolha)
    else campo.current?.select() // a próxima leitura substitui o texto que não foi encontrado
  }

  // Leitor de código de barras envia Enter antes da resposta da busca: escolhe quando chegar.
  const confirmarRef = useRef(confirmar)
  confirmarRef.current = confirmar
  useEffect(() => {
    if (!aguardandoEnter || !atualizado) return
    setAguardandoEnter(false)
    confirmarRef.current(false)
  }, [aguardandoEnter, atualizado, q.data])

  function tecla(e: KeyboardEvent) {
    if (e.key === 'ArrowDown') { e.preventDefault(); setAberto(true); setMarcado((m) => Math.min(m + 1, itens.length - 1)) }
    else if (e.key === 'ArrowUp') { e.preventDefault(); setMarcado((m) => Math.max(m - 1, 0)) }
    else if (e.key === 'Escape' && aberto) { e.preventDefault(); e.stopPropagation(); setAberto(false) }
    else if (e.key === 'Enter') {
      e.preventDefault()
      if (!aberto || !texto.trim() && limparAoEscolher) return
      if (atualizado) confirmar(true)
      else setAguardandoEnter(true)
    }
  }

  return (
    <div ref={caixa} className="relative" onBlur={(e) => { if (!caixa.current?.contains(e.relatedTarget as Node)) setAberto(false) }}>
      {icone && <span className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-suave">{icone}</span>}
      <input ref={campo} type="text" role="combobox" aria-label={rotulo} aria-expanded={aberto} aria-controls={idLista} aria-autocomplete="list"
        aria-activedescendant={aberto && itens[marcado] ? `${idLista}-${marcado}` : undefined} autoComplete="off" autoFocus={autoFocus}
        className={`campo ${icone ? 'pl-10!' : ''}`} placeholder={placeholder} value={texto} {...aria}
        onFocus={() => { if (!autoFocus) setAberto(true) }} onClick={() => setAberto(true)} onKeyDown={tecla}
        onChange={(e) => { setTexto(e.target.value); setAberto(true); setMarcado(0); setAguardandoEnter(false) }} />
      {aberto && (
        <div className="absolute inset-x-0 top-full z-30 mt-1 max-h-80 overflow-auto rounded-lg border border-borda bg-white shadow-xl">
          <ul id={idLista} role="listbox" aria-label={rotulo ?? placeholder} aria-busy={!atualizado} className={atualizado ? '' : 'opacity-50'}>
            {itens.map((i, n) => (
              <li key={chave(i)} id={`${idLista}-${n}`} role="option" aria-selected={n === marcado}>
                <button type="button" tabIndex={-1} onMouseEnter={() => setMarcado(n)} onClick={() => escolher(i)}
                  className={`flex w-full items-center gap-3 px-3 py-2 text-left ${n === marcado ? 'bg-denim-100' : ''}`}>{linha(i)}</button>
              </li>
            ))}
          </ul>
          {itens.length === 0 && <p className="px-3 py-3 text-suave" role="status">{q.isError ? 'Não foi possível buscar.' : q.isFetching || !atualizado ? 'Buscando…' : vazio}</p>}
          {rodape && <div className="border-t border-borda p-1.5">{rodape}</div>}
        </div>
      )}
    </div>
  )
}

export function SeletorProduto({ aoEscolher, refEntrada, autoFocus, icone, ...p }: { aoEscolher: (v: VariacaoVendavel) => void; refEntrada?: React.RefObject<HTMLInputElement | null>; autoFocus?: boolean; icone?: ReactNode; id?: string }) {
  return (
    <Seletor<VariacaoVendavel> {...p} rotulo="Buscar produto" placeholder="Nome, SKU, cor, tamanho…" consultaChave="variacoes" limparAoEscolher autoFocus={autoFocus} refEntrada={refEntrada} icone={icone}
      buscar={(t) => comCopiaLocal(api.get<VariacaoVendavel[]>('/variacoes', { busca: t }), () => buscarProdutosLocal(catalogoLocal(), t, fila.reservado()))} chave={(v) => v.id} aoEscolher={aoEscolher} exato={(v, t) => v.sku.toLowerCase() === t.toLowerCase()} vazio="Nenhum produto encontrado."
      linha={(v) => (
        <>
          <Foto url={v.imagem} nome="" className="size-10" />
          <span className="min-w-0 flex-1"><span className="block truncate font-semibold">{v.produtoNome}</span><span className="block truncate text-sm text-suave">{[v.descricao, v.sku].filter(Boolean).join(' · ')}</span></span>
          <span className="text-right"><span className="num block font-semibold">{reais(v.precoVenda)}</span><span className={`block text-sm ${v.estoqueAtual === 0 ? 'text-perigo' : 'text-suave'}`}>{v.estoqueAtual === 0 ? 'sem estoque' : `${v.estoqueAtual} em estoque`}</span></span>
        </>
      )} />
  )
}

interface Escolha { id: number; nome: string }

/** Sem conexão com o sistema, a busca usa a cópia local guardada pelo caixa. */
async function comCopiaLocal<T>(remoto: Promise<T[]>, local: () => T[]): Promise<T[]> {
  try {
    return await remoto
  } catch (e) {
    if (semConexao(e)) return local()
    throw e
  }
}

function Escolhido({ nome, aoLimpar, id }: { nome: string; aoLimpar: () => void; id?: string }) {
  return (
    <div id={id} className="campo flex items-center justify-between gap-2 bg-denim-50!">
      <span className="flex min-w-0 items-center gap-2 font-semibold"><Check className="size-4 shrink-0 text-ok" aria-hidden /><span className="truncate">{nome}</span></span>
      <button type="button" onClick={aoLimpar} aria-label={`Remover ${nome}`} className="rounded p-1 text-suave hover:bg-denim-100"><X className="size-4" /></button>
    </div>
  )
}

export function SeletorCliente({ cliente, aoMudar, aoCadastrar, ...p }: { cliente: Escolha | null; aoMudar: (c: Escolha | null) => void; aoCadastrar?: () => void; id?: string; 'aria-invalid'?: boolean }) {
  if (cliente) return <Escolhido id={p.id} nome={cliente.nome} aoLimpar={() => aoMudar(null)} />
  return (
    <Seletor<ClienteResumo> {...p} placeholder="Nome, telefone ou CPF" consultaChave="clientes-seletor" vazio="Nenhum cliente encontrado."
      buscar={(t) => comCopiaLocal(api.get<Pagina<ClienteResumo>>('/clientes', { busca: t, ativo: true, tamanho: 12 }).then((p) => p.itens), () => buscarClientesLocal(catalogoLocal(), t))}
      chave={(c) => c.id} aoEscolher={(c) => aoMudar({ id: c.id, nome: c.nome })}
      linha={(c) => (
        <>
          <span className="min-w-0 flex-1"><span className="block truncate font-semibold">{c.nome}</span><span className="block text-sm text-suave">{telefone(c.telefone)}</span></span>
          <span className="text-right text-sm">{c.saldoDevedor > 0 && <span className="block text-linha-700">deve {reais(c.saldoDevedor)}</span>}{c.limiteFiado !== null && <span className="block text-suave">limite {reais(c.limiteFiado)}</span>}</span>
        </>
      )}
      rodape={aoCadastrar && <button type="button" onClick={aoCadastrar} className="flex w-full items-center gap-2 rounded-md px-2 py-2 font-semibold text-denim-700 hover:bg-denim-100"><UserPlus className="size-4" aria-hidden />Cadastrar novo cliente</button>} />
  )
}

export function SeletorFornecedor({ fornecedor, aoMudar, ...p }: { fornecedor: Escolha | null; aoMudar: (f: Escolha | null) => void; id?: string; 'aria-invalid'?: boolean }) {
  if (fornecedor) return <Escolhido id={p.id} nome={fornecedor.nome} aoLimpar={() => aoMudar(null)} />
  return (
    <Seletor<Fornecedor> {...p} placeholder="Buscar fornecedor (opcional)" consultaChave="fornecedores-seletor" vazio="Nenhum fornecedor encontrado."
      buscar={async (t) => (await api.get<Pagina<Fornecedor>>('/fornecedores', { busca: t, ativo: true, tamanho: 12 })).itens}
      chave={(f) => f.id} aoEscolher={(f) => aoMudar({ id: f.id, nome: f.nome })}
      linha={(f) => <span className="truncate font-semibold">{f.nome}</span>} />
  )
}
