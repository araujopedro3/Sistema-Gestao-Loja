import { BookOpen, Boxes, ChartNoAxesColumn, House, LogOut, Menu, Package, Plus, ReceiptText, Settings, ShoppingBag, Truck, Users, Wallet, HandCoins, X, type LucideIcon } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom'
import AvisoBackup from '../components/AvisoBackup.tsx'
import IndicadorConexao from '../components/IndicadorConexao.tsx'
import { useLoja, useSair } from '../hooks/sessao.ts'
import type { Usuario } from '../types/index.ts'

interface Item { para: string; nome: string; icone: LucideIcon }
const grupos: { titulo: string | null; itens: Item[] }[] = [
  { titulo: null, itens: [{ para: '/', nome: 'Início', icone: House }, { para: '/vendas', nome: 'Vendas', icone: ShoppingBag }, { para: '/caderneta', nome: 'Caderneta', icone: BookOpen }, { para: '/clientes', nome: 'Clientes', icone: Users }] },
  { titulo: 'Mercadoria', itens: [{ para: '/produtos', nome: 'Produtos', icone: Package }, { para: '/estoque', nome: 'Estoque', icone: Boxes }, { para: '/fornecedores', nome: 'Fornecedores', icone: Truck }] },
  { titulo: 'Financeiro', itens: [{ para: '/financeiro/contas', nome: 'Contas a pagar', icone: ReceiptText }, { para: '/financeiro/recebimentos', nome: 'Recebimentos', icone: HandCoins }, { para: '/financeiro/caixa', nome: 'Fluxo de caixa', icone: Wallet }, { para: '/relatorios', nome: 'Relatórios', icone: ChartNoAxesColumn }] },
]

function Navegacao({ aoNavegar }: { aoNavegar?: () => void }) {
  return (
    <nav aria-label="Principal" className="flex-1 overflow-y-auto px-3 py-3">
      {grupos.map((g, n) => (
        <div key={n} className={n ? 'mt-3.5' : ''}>
          {g.titulo && <p className="px-3 pb-1 text-sm font-semibold text-denim-300">{g.titulo}</p>}
          <ul className="space-y-0.5">
            {g.itens.map(({ para, nome, icone: Icone }) => (
              <li key={para}>
                <NavLink to={para} end={para === '/'} onClick={aoNavegar}
                  className={({ isActive }) => `flex min-h-9.5 items-center gap-3 rounded-lg border-l-2 border-dashed px-3 font-medium ${isActive ? 'border-linha-500 bg-denim-800 text-white' : 'border-transparent text-denim-200 hover:bg-denim-800/60 hover:text-white'}`}>
                  <Icone className="size-5 shrink-0" aria-hidden />{nome}
                </NavLink>
              </li>
            ))}
          </ul>
        </div>
      ))}
    </nav>
  )
}

function Rodape({ usuario, aoNavegar }: { usuario: Usuario; aoNavegar?: () => void }) {
  const sair = useSair()
  return (
    <div className="px-3 pb-3">
      <div className="mx-3 mb-2 border-t-2 border-dashed border-denim-700" aria-hidden />
      <NavLink to="/configuracoes" onClick={aoNavegar} className={({ isActive }) => `flex min-h-9.5 items-center gap-3 rounded-lg px-3 font-medium ${isActive ? 'bg-denim-800 text-white' : 'text-denim-200 hover:bg-denim-800/60 hover:text-white'}`}><Settings className="size-5" aria-hidden />Configurações</NavLink>
      <button type="button" onClick={() => sair.mutate()} className="flex min-h-10 w-full items-center gap-3 rounded-lg px-3 font-medium text-denim-200 hover:bg-denim-800/60 hover:text-white"><LogOut className="size-5" aria-hidden />Sair<span className="sr-only"> da conta de {usuario.nome}</span></button>
    </div>
  )
}

function Marca({ nome }: { nome: string }) {
  return (
    <div className="flex items-center gap-1 pt-5 pr-3 pb-4 pl-6">
      <Link to="/" className="flex min-w-0 flex-1 items-center gap-3 text-white">
        <img src="/icone.svg" alt="" className="size-9 rounded-lg ring-1 ring-white/20" />
        <span className="font-titulo min-w-0 truncate text-xl font-bold">{nome}</span>
      </Link>
      <IndicadorConexao />
    </div>
  )
}

const atalhos: Item[] = [{ para: '/', nome: 'Início', icone: House }, { para: '/vendas', nome: 'Vendas', icone: ShoppingBag }, { para: '/vendas/nova', nome: 'Vender', icone: Plus }, { para: '/caderneta', nome: 'Caderneta', icone: BookOpen }]

export default function Layout({ usuario }: { usuario: Usuario }) {
  const loja = useLoja()
  const nome = loja.data?.nome ?? 'Minha loja'
  const [menu, setMenu] = useState(false)
  const gaveta = useRef<HTMLDialogElement>(null)
  const local = useLocation()
  useEffect(() => { window.scrollTo(0, 0) }, [local.pathname])
  useEffect(() => {
    if (menu) gaveta.current?.showModal()
    else gaveta.current?.close()
  }, [menu])

  return (
    <div className="min-h-dvh lg:pl-60">
      <a href="#conteudo" className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">Ir para o conteúdo</a>
      <aside className="nao-imprimir fixed inset-y-0 left-0 z-20 hidden w-60 flex-col bg-denim-900 lg:flex">
        <Marca nome={nome} />
        <div className="px-6"><div className="costura" aria-hidden /></div>
        <div className="px-4 pt-4">
          <Link to="/vendas/nova" className="flex min-h-11 items-center justify-center gap-2 rounded-lg bg-linha-600 font-semibold text-white hover:bg-linha-700"><Plus className="size-5" aria-hidden />Nova venda</Link>
        </div>
        <Navegacao />
        <Rodape usuario={usuario} />
      </aside>

      <header className="nao-imprimir sticky top-0 z-20 flex items-center justify-between bg-denim-900 px-4 py-2.5 text-white lg:hidden">
        <div className="flex min-w-0 items-center gap-1">
          <Link to="/" className="font-titulo min-w-0 truncate text-lg font-bold">{nome}</Link>
          <IndicadorConexao />
        </div>
        <button type="button" onClick={() => setMenu(true)} aria-label="Abrir menu" className="rounded-lg p-2 hover:bg-denim-800"><Menu className="size-6" /></button>
      </header>
      <dialog ref={gaveta} aria-label="Menu" onClose={() => setMenu(false)} onClick={(e) => e.target === e.currentTarget && setMenu(false)} className="m-0 ml-auto h-dvh max-h-none w-72 max-w-[85vw] bg-denim-900 p-0 text-white backdrop:bg-denim-950/60">
        {menu && (
          <div className="flex h-full flex-col">
            <button type="button" onClick={() => setMenu(false)} aria-label="Fechar menu" className="m-3 self-end rounded-lg p-2 hover:bg-denim-800"><X className="size-6" /></button>
            <Navegacao aoNavegar={() => setMenu(false)} /><Rodape usuario={usuario} aoNavegar={() => setMenu(false)} />
          </div>
        )}
      </dialog>

      <main id="conteudo" className="mx-auto max-w-7xl px-4 pt-5 pb-28 sm:px-6 lg:px-8 lg:pt-8 lg:pb-12">
        {usuario.semConexao && <p role="status" className="nao-imprimir mb-4 rounded-lg bg-aviso-fundo px-4 py-2.5 text-aviso"><strong>Sem conexão com o sistema.</strong> O caixa continua funcionando com a cópia local de produtos e clientes; as vendas ficam guardadas e são enviadas sozinhas quando a conexão voltar. Telas de consulta só abrem com conexão.</p>}
        <AvisoBackup /><Outlet />
      </main>

      <nav aria-label="Atalhos" className="nao-imprimir fixed inset-x-0 bottom-0 z-20 grid grid-cols-5 border-t border-borda bg-white pb-[env(safe-area-inset-bottom)] lg:hidden">
        {atalhos.map(({ para, nome: n, icone: Icone }) => (
          <NavLink key={para} to={para} end className={({ isActive }) => `flex min-h-14 flex-col items-center justify-center gap-0.5 text-xs font-semibold ${para === '/vendas/nova' ? 'text-linha-700' : isActive ? 'text-denim-900' : 'text-suave'}`}>
            <span className={para === '/vendas/nova' ? 'grid size-8 place-items-center rounded-full bg-linha-600 text-white' : ''}><Icone className="size-5" aria-hidden /></span>{n}
          </NavLink>
        ))}
        <button type="button" onClick={() => setMenu(true)} className="flex min-h-14 flex-col items-center justify-center gap-0.5 text-xs font-semibold text-suave"><Menu className="size-5" aria-hidden />Menu</button>
      </nav>
    </div>
  )
}
