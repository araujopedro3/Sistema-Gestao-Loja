import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import FormularioCliente from '../components/FormularioCliente.tsx'
import { Botao, Busca, Selecao } from '../components/formulario.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Selo } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { data, reais, telefone } from '../services/formato.ts'
import type { ClienteResumo, Pagina } from '../types/index.ts'

export default function Clientes() {
  useTitulo('Clientes')
  const navegar = useNavigate()
  const [busca, setBusca] = useState('')
  const [ativo, setAtivo] = useState('true')
  const [pagina, setPagina] = useState(0)
  const [novo, setNovo] = useState(false)
  const termo = useAtrasado(busca)
  const q = useQuery({ queryKey: ['clientes', termo, ativo, pagina], queryFn: () => api.get<Pagina<ClienteResumo>>('/clientes', { busca: termo, ativo, pagina }), placeholderData: keepPreviousData })
  return (
    <>
      <Cabecalho titulo="Clientes" acoes={<Botao onClick={() => setNovo(true)}><Plus className="size-5" aria-hidden />Novo cliente</Botao>} />
      <div className="mb-4 flex flex-wrap gap-2">
        <Busca rotulo="Nome, telefone ou CPF" valor={busca} aoMudar={(v) => { setBusca(v); setPagina(0) }} />
        <Selecao aria-label="Situação" className="w-auto!" value={ativo} onChange={(e) => { setAtivo(e.target.value); setPagina(0) }}><option value="true">Ativos</option><option value="false">Inativos</option><option value="">Todos</option></Selecao>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhum cliente encontrado', texto: 'O cadastro é necessário apenas para vender fiado ou guardar o histórico de compras.' }}>
          {(itens) => (
            <Tabela legenda="Clientes" itens={itens} chave={(c) => c.id} colunas={[
              { titulo: 'Cliente', principal: true, celula: (c) => <span className="flex flex-wrap items-center gap-2"><Link to={`/clientes/${c.id}`} className="font-semibold text-denim-700 hover:underline">{c.nome}</Link>{!c.ativo && <Selo>Inativo</Selo>}</span> },
              { titulo: 'Telefone', celula: (c) => <span className="num">{telefone(c.telefone)}</span> },
              { titulo: 'Última compra', celula: (c) => data(c.ultimaCompra) },
              { titulo: 'Deve na caderneta', direita: true, celula: (c) => (c.saldoDevedor > 0 ? <Link to={`/caderneta/${c.id}`} className="font-semibold text-linha-700 hover:underline">{reais(c.saldoDevedor)}</Link> : <span className="text-suave">Nada</span>) },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
      {novo && <FormularioCliente aoFechar={() => setNovo(false)} aoSalvar={(c) => navegar(`/clientes/${c.id}`)} />}
    </>
  )
}
