import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeftRight } from 'lucide-react'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Botao, Busca, Entrada, Selecao } from '../components/formulario.tsx'
import ModalMovimentacao from '../components/ModalMovimentacao.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Abas, Cabecalho, Cartao, Selo, type Tom } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { dataHora, nomeMovimentacao, numero, reais } from '../services/formato.ts'
import type { Movimentacao, Pagina, Saldo, TipoMovimentacao } from '../types/index.ts'
import { useCategorias } from './Produtos.tsx'

export default function Estoque() {
  useTitulo('Estoque')
  const [params, setParams] = useSearchParams()
  const aba = params.get('aba') === 'historico' ? 'historico' : 'saldos'
  return (
    <>
      <Cabecalho titulo="Estoque" descricao="Cada tamanho, cor e modelo tem saldo próprio." />
      <Abas rotulo="Visões do estoque" abas={[['saldos', 'Saldos'], ['historico', 'Movimentações']] as const} atual={aba} aoMudar={(a) => setParams(a === 'saldos' ? {} : { aba: a })} />
      {aba === 'saldos' ? <Saldos inicial={params.get('situacao') ?? ''} /> : <Historico />}
    </>
  )
}

function Saldos({ inicial }: { inicial: string }) {
  const qc = useQueryClient()
  const categorias = useCategorias()
  const [busca, setBusca] = useState('')
  const [situacao, setSituacao] = useState(inicial)
  const [categoriaId, setCategoria] = useState('')
  const [pagina, setPagina] = useState(0)
  const [alvo, setAlvo] = useState<Saldo | null>(null)
  const termo = useAtrasado(busca)
  const q = useQuery({ queryKey: ['estoque', termo, situacao, categoriaId, pagina], queryFn: () => api.get<Pagina<Saldo>>('/estoque', { busca: termo, situacao, categoriaId, pagina }), placeholderData: keepPreviousData })
  const filtrar = (f: (v: string) => void) => (v: string) => { f(v); setPagina(0) }
  return (
    <>
      <div className="mb-4 flex flex-wrap gap-2">
        <Busca rotulo="Produto, SKU ou cor" valor={busca} aoMudar={filtrar(setBusca)} />
        <Selecao aria-label="Situação do estoque" className="w-auto!" value={situacao} onChange={(e) => filtrar(setSituacao)(e.target.value)}><option value="">Todos os saldos</option><option value="BAIXO">Estoque baixo</option><option value="ZERADO">Zerados</option><option value="DISPONIVEL">Com estoque</option></Selecao>
        <Selecao aria-label="Categoria" className="w-auto!" value={categoriaId} onChange={(e) => filtrar(setCategoria)(e.target.value)}><option value="">Todas as categorias</option>{categorias.data?.map((c) => <option key={c.id} value={c.id}>{c.nome}</option>)}</Selecao>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nada por aqui', texto: 'Nenhum item corresponde aos filtros.' }}>
          {(itens) => (
            <Tabela legenda="Saldos de estoque" itens={itens} chave={(s) => s.variacaoId} colunas={[
              { titulo: 'Produto', principal: true, celula: (s) => <><Link to={`/produtos/${s.produtoId}`} className="font-semibold text-denim-700 hover:underline">{s.produtoNome}</Link><span className="block text-sm text-suave">{[s.descricao, s.sku].filter(Boolean).join(' · ')}</span></> },
              { titulo: 'Categoria', celula: (s) => s.categoria },
              { titulo: 'Preço', direita: true, celula: (s) => reais(s.precoVenda) },
              { titulo: 'Mínimo', direita: true, celula: (s) => s.estoqueMinimo },
              { titulo: 'Saldo', direita: true, celula: (s) => <span className="inline-flex items-center gap-2">{s.estoqueAtual <= s.estoqueMinimo && <Selo tom={s.estoqueAtual === 0 ? 'perigo' : 'aviso'}>{s.estoqueAtual === 0 ? 'Zerado' : 'Baixo'}</Selo>}<strong>{numero(s.estoqueAtual)}</strong></span> },
              { titulo: 'Ações', direita: true, celula: (s) => <Botao variante="sutil" tamanho="pequeno" onClick={() => setAlvo(s)}><ArrowLeftRight className="size-4" aria-hidden />Movimentar</Botao> },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
      {alvo && <ModalMovimentacao alvo={{ id: alvo.variacaoId, nome: [alvo.produtoNome, alvo.descricao].filter(Boolean).join(' — '), estoque: alvo.estoqueAtual, custo: alvo.custo }} aoFechar={() => { setAlvo(null); void qc.invalidateQueries({ queryKey: ['estoque'] }) }} aoSalvar={() => { setAlvo(null); void qc.invalidateQueries() }} />}
    </>
  )
}

const tomTipo: Record<TipoMovimentacao, Tom> = { ENTRADA: 'ok', SAIDA: 'perigo', AJUSTE: 'aviso', VENDA: 'info', CANCELAMENTO_VENDA: 'cobre' }

function Historico() {
  const [busca, setBusca] = useState('')
  const [tipo, setTipo] = useState('')
  const [de, setDe] = useState('')
  const [ate, setAte] = useState('')
  const [pagina, setPagina] = useState(0)
  const termo = useAtrasado(busca)
  const q = useQuery({ queryKey: ['movimentacoes', termo, tipo, de, ate, pagina], queryFn: () => api.get<Pagina<Movimentacao>>('/estoque/movimentacoes', { busca: termo, tipo, de, ate, pagina }), placeholderData: keepPreviousData })
  const filtrar = (f: (v: string) => void) => (v: string) => { f(v); setPagina(0) }
  return (
    <>
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <Busca rotulo="Produto ou SKU" valor={busca} aoMudar={filtrar(setBusca)} />
        <Selecao aria-label="Tipo" className="w-auto!" value={tipo} onChange={(e) => filtrar(setTipo)(e.target.value)}><option value="">Todos os tipos</option>{Object.entries(nomeMovimentacao).map(([k, n]) => <option key={k} value={k}>{n}</option>)}</Selecao>
        <Entrada type="date" aria-label="De" className="w-auto!" value={de} onChange={(e) => filtrar(setDe)(e.target.value)} /><span className="text-suave">a</span>
        <Entrada type="date" aria-label="Até" className="w-auto!" value={ate} onChange={(e) => filtrar(setAte)(e.target.value)} />
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhuma movimentação encontrada' }}>
          {(itens) => (
            <Tabela legenda="Movimentações de estoque" itens={itens} chave={(m) => m.id} colunas={[
              { titulo: 'Produto', principal: true, celula: (m) => <><Link to={`/produtos/${m.produtoId}`} className="font-semibold text-denim-700 hover:underline">{m.produtoNome}</Link><span className="block text-sm text-suave">{[m.descricao, m.sku].filter(Boolean).join(' · ')}</span></> },
              { titulo: 'Data', celula: (m) => <span className="num">{dataHora(m.dataHora)}</span> },
              { titulo: 'Tipo', celula: (m) => <Selo tom={tomTipo[m.tipo]}>{nomeMovimentacao[m.tipo]}</Selo> },
              { titulo: 'Motivo', celula: (m) => <>{m.vendaId ? <Link to={`/vendas/${m.vendaId}`} className="text-denim-700 hover:underline">{m.motivo}</Link> : m.motivo}{m.fornecedor && <span className="block text-sm text-suave">{m.fornecedor}</span>}</> },
              { titulo: 'Quantidade', direita: true, celula: (m) => <strong className={m.quantidade > 0 ? 'text-ok' : 'text-perigo'}>{m.quantidade > 0 ? `+${m.quantidade}` : `−${-m.quantidade}`}</strong> },
              { titulo: 'Saldo', direita: true, celula: (m) => `${m.saldoAnterior} → ${m.saldoPosterior}` },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
    </>
  )
}
