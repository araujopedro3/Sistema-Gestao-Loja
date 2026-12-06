import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Busca, LinkBotao, Selecao } from '../components/formulario.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Selo } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { data, reais, telefone } from '../services/formato.ts'
import type { Devedor, Pagina } from '../types/index.ts'

export default function Caderneta() {
  useTitulo('Caderneta')
  const [busca, setBusca] = useState('')
  const [filtro, setFiltro] = useState('devedores')
  const [pagina, setPagina] = useState(0)
  const termo = useAtrasado(busca)
  const q = useQuery({
    queryKey: ['caderneta', termo, filtro, pagina],
    queryFn: () => api.get<Pagina<Devedor>>('/caderneta', { busca: termo, todos: filtro === 'todos', somenteVencidos: filtro === 'vencidos', pagina }),
    placeholderData: keepPreviousData,
  })
  return (
    <>
      <Cabecalho titulo="Caderneta" descricao="Quem deve, quanto deve e o que já pagou." />
      <div className="mb-4 flex flex-wrap gap-2">
        <Busca rotulo="Nome ou telefone" valor={busca} aoMudar={(v) => { setBusca(v); setPagina(0) }} />
        <Selecao aria-label="Mostrar" className="w-auto!" value={filtro} onChange={(e) => { setFiltro(e.target.value); setPagina(0) }}><option value="devedores">Com saldo em aberto</option><option value="vencidos">Com valor vencido</option><option value="todos">Todos os clientes</option></Selecao>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: filtro === 'vencidos' ? 'Nenhum valor vencido' : 'Nenhum débito em aberto', texto: 'Vendas com pagamento “Fiado” aparecem aqui automaticamente.' }}>
          {(itens) => (
            <Tabela legenda="Saldos da caderneta" itens={itens} chave={(d) => d.clienteId} colunas={[
              { titulo: 'Cliente', principal: true, celula: (d) => <><Link to={`/caderneta/${d.clienteId}`} className="font-semibold text-denim-700 hover:underline">{d.nome}</Link><span className="block text-sm text-suave">{telefone(d.telefone)}</span></> },
              { titulo: 'Último pagamento', celula: (d) => data(d.ultimoPagamento) },
              { titulo: 'Vencimento', celula: (d) => (d.vencido > 0 ? <Selo tom="perigo">{reais(d.vencido)} vencido</Selo> : d.proximoVencimento ? data(d.proximoVencimento) : d.saldo > 0 ? <span className="text-suave">Não combinado</span> : null) },
              { titulo: 'Saldo devedor', direita: true, celula: (d) => <strong>{reais(d.saldo)}</strong> },
              { titulo: 'Ações', direita: true, celula: (d) => <LinkBotao to={`/caderneta/${d.clienteId}`} variante="sutil" tamanho="pequeno">Abrir</LinkBotao> },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
    </>
  )
}
