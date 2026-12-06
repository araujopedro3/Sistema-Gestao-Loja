import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import FiltroPeriodo, { mesAtual, type Periodo } from '../components/FiltroPeriodo.tsx'
import { Busca, LinkBotao, Selecao } from '../components/formulario.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Selo } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { dataHora, nomeForma, reais } from '../services/formato.ts'
import type { Pagina, VendaResumo } from '../types/index.ts'

export const formasTexto = (formas: string) => formas.split(',').filter(Boolean).map((f) => nomeForma[f] ?? f).join(' + ') || 'Sem cobrança'

export default function Vendas() {
  useTitulo('Vendas')
  const [periodo, setPeriodo] = useState<Periodo>(mesAtual)
  const [status, setStatus] = useState('')
  const [busca, setBusca] = useState('')
  const [pagina, setPagina] = useState(0)
  const termo = useAtrasado(busca)
  const q = useQuery({
    queryKey: ['vendas', periodo, status, termo, pagina],
    queryFn: () => api.get<Pagina<VendaResumo>>('/vendas', { ...periodo, status, busca: termo, pagina }),
    placeholderData: keepPreviousData,
  })
  const filtrar = <T,>(f: (v: T) => void) => (v: T) => { f(v); setPagina(0) }
  return (
    <>
      <Cabecalho titulo="Vendas" acoes={<LinkBotao to="/vendas/nova" variante="destaque" className="lg:hidden"><Plus className="size-5" aria-hidden />Nova venda</LinkBotao>} />
      <div className="mb-4 space-y-3">
        <FiltroPeriodo periodo={periodo} aoMudar={filtrar(setPeriodo)} />
        <div className="flex flex-wrap gap-2">
          <Busca rotulo="Cliente ou número da venda" valor={busca} aoMudar={filtrar(setBusca)} />
          <Selecao aria-label="Situação" className="w-auto!" value={status} onChange={(e) => filtrar(setStatus)(e.target.value)}><option value="">Todas</option><option value="CONFIRMADA">Confirmadas</option><option value="CANCELADA">Canceladas</option></Selecao>
        </div>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhuma venda encontrada', texto: 'Ajuste o período ou registre a primeira venda.', acao: <LinkBotao to="/vendas/nova" variante="contorno">Registrar venda</LinkBotao> }}>
          {(itens) => (
            <Tabela legenda="Vendas" itens={itens} chave={(v) => v.id} colunas={[
              { titulo: 'Venda', principal: true, celula: (v) => <Link to={`/vendas/${v.id}`} className="font-semibold text-denim-700 hover:underline">Nº {v.id}</Link> },
              { titulo: 'Data', celula: (v) => <span className="num">{dataHora(v.dataVenda)}</span> },
              { titulo: 'Cliente', celula: (v) => v.cliente ?? <span className="text-suave">Não informado</span> },
              { titulo: 'Peças', direita: true, celula: (v) => v.pecas },
              { titulo: 'Pagamento', celula: (v) => formasTexto(v.formas) },
              { titulo: 'Situação', celula: (v) => v.status === 'CANCELADA' ? <Selo tom="perigo">Cancelada</Selo> : <Selo tom="ok">Confirmada</Selo> },
              { titulo: 'Total', direita: true, celula: (v) => <strong className={v.status === 'CANCELADA' ? 'font-normal text-suave line-through' : ''}>{reais(v.total)}</strong> },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
    </>
  )
}
