import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import FiltroPeriodo, { mesAtual } from '../components/FiltroPeriodo.tsx'
import { Busca, Selecao } from '../components/formulario.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Selo } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { dataHora, nomeForma, reais } from '../services/formato.ts'
import type { Pagina, Recebimento } from '../types/index.ts'

export default function Recebimentos() {
  useTitulo('Recebimentos')
  const [periodo, setPeriodo] = useState(mesAtual)
  const [busca, setBusca] = useState('')
  const [forma, setForma] = useState('')
  const [pagina, setPagina] = useState(0)
  const termo = useAtrasado(busca)
  const q = useQuery({ queryKey: ['recebimentos', periodo, termo, forma, pagina], queryFn: () => api.get<Pagina<Recebimento>>('/recebimentos', { ...periodo, busca: termo, forma, pagina }), placeholderData: keepPreviousData })
  return (
    <>
      <Cabecalho titulo="Recebimentos" descricao="Dinheiro que efetivamente entrou, com sua origem." />
      <div className="mb-4 space-y-3">
        <FiltroPeriodo periodo={periodo} aoMudar={(p) => { setPeriodo(p); setPagina(0) }} />
        <div className="flex flex-wrap gap-2">
          <Busca rotulo="Cliente" valor={busca} aoMudar={(v) => { setBusca(v); setPagina(0) }} />
          <Selecao aria-label="Forma" className="w-auto!" value={forma} onChange={(e) => { setForma(e.target.value); setPagina(0) }}><option value="">Todas as formas</option>{['DINHEIRO', 'PIX', 'DEBITO', 'CREDITO'].map((f) => <option key={f} value={f}>{nomeForma[f]}</option>)}</Selecao>
        </div>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhum recebimento no período' }}>
          {(itens) => (
            <Tabela legenda="Recebimentos" itens={itens} chave={(r) => r.id} colunas={[
              { titulo: 'Origem', principal: true, celula: (r) => <span className="flex flex-wrap items-center gap-2">{r.vendaId ? <Link to={`/vendas/${r.vendaId}`} className="font-semibold text-denim-700 hover:underline">Venda nº {r.vendaId}</Link> : <Link to={`/caderneta/${r.clienteId}`} className="font-semibold text-denim-700 hover:underline">Caderneta</Link>}{r.natureza === 'ESTORNO' ? <Selo tom="perigo">Estorno</Selo> : r.estornado && <Selo tom="aviso">Estornado</Selo>}</span> },
              { titulo: 'Data', celula: (r) => <span className="num">{dataHora(r.dataHora)}</span> },
              { titulo: 'Cliente', celula: (r) => r.cliente ?? <span className="text-suave">Não informado</span> },
              { titulo: 'Forma', celula: (r) => nomeForma[r.forma] },
              { titulo: 'Dívidas abatidas', celula: (r) => r.vendasAbatidas && <span className="flex flex-wrap gap-x-2">{r.vendasAbatidas.split(',').map((v) => <Link key={v} to={`/vendas/${v}`} className="text-denim-700 hover:underline">Venda nº {v}</Link>)}</span> },
              { titulo: 'Observação', celula: (r) => r.observacao },
              { titulo: 'Valor', direita: true, celula: (r) => <strong className={r.natureza === 'ESTORNO' ? 'text-perigo' : ''}>{r.natureza === 'ESTORNO' ? `− ${reais(r.valor)}` : reais(r.valor)}</strong> },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
    </>
  )
}
