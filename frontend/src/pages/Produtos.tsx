import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Busca, LinkBotao, Selecao } from '../components/formulario.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Foto, Indicador, Selo } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { numero, reais } from '../services/formato.ts'
import type { Classificacao, Pagina, ProdutoResumo, RelatorioEstoque } from '../types/index.ts'

export const useCategorias = () => useQuery({ queryKey: ['categorias'], queryFn: () => api.get<Classificacao[]>('/categorias') })
export const useMarcas = () => useQuery({ queryKey: ['marcas'], queryFn: () => api.get<Classificacao[]>('/marcas') })

export default function Produtos() {
  useTitulo('Produtos')
  const [busca, setBusca] = useState('')
  const [categoriaId, setCategoria] = useState('')
  const [marcaId, setMarca] = useState('')
  const [ativo, setAtivo] = useState('true')
  const [pagina, setPagina] = useState(0)
  const termo = useAtrasado(busca)
  const categorias = useCategorias()
  const marcas = useMarcas()
  const q = useQuery({
    queryKey: ['produtos', termo, categoriaId, marcaId, ativo, pagina],
    queryFn: () => api.get<Pagina<ProdutoResumo>>('/produtos', { busca: termo, categoriaId, marcaId, ativo, pagina }),
    placeholderData: keepPreviousData,
  })
  const totais = useQuery({ queryKey: ['relatorio', 'estoque'], queryFn: () => api.get<RelatorioEstoque>('/relatorios/estoque') })
  const filtrar = (f: (v: string) => void) => (v: string) => { f(v); setPagina(0) }
  return (
    <>
      <Cabecalho titulo="Produtos" acoes={<LinkBotao to="/produtos/novo"><Plus className="size-5" aria-hidden />Novo produto</LinkBotao>} />
      {totais.data && (
        <section aria-label="Totais do estoque" className="cartao mb-4 grid gap-5 p-5 sm:grid-cols-3">
          <Indicador rotulo="Valor em mercadoria" valor={reais(totais.data.valorCusto)} detalhe={`${numero(totais.data.unidades)} peças pelo preço de custo`} />
          <Indicador rotulo="Valor de venda" valor={reais(totais.data.valorVenda)} detalhe="Todas as peças pelo preço atual" />
          <Indicador rotulo="Lucro ao vender tudo" valor={reais(totais.data.valorVenda - totais.data.valorCusto)} detalhe="Venda menos custo, sem descontos nem despesas" tom={totais.data.valorVenda < totais.data.valorCusto ? 'perigo' : 'ok'} />
        </section>
      )}
      <div className="mb-4 flex flex-wrap gap-2">
        <Busca rotulo="Nome ou SKU" valor={busca} aoMudar={filtrar(setBusca)} />
        <Selecao aria-label="Categoria" className="w-auto!" value={categoriaId} onChange={(e) => filtrar(setCategoria)(e.target.value)}><option value="">Todas as categorias</option>{categorias.data?.map((c) => <option key={c.id} value={c.id}>{c.nome}</option>)}</Selecao>
        <Selecao aria-label="Marca" className="w-auto!" value={marcaId} onChange={(e) => filtrar(setMarca)(e.target.value)}><option value="">Todas as marcas</option>{marcas.data?.map((c) => <option key={c.id} value={c.id}>{c.nome}</option>)}</Selecao>
        <Selecao aria-label="Situação" className="w-auto!" value={ativo} onChange={(e) => filtrar(setAtivo)(e.target.value)}><option value="true">Ativos</option><option value="false">Inativos</option><option value="">Todos</option></Selecao>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhum produto encontrado', texto: 'Cadastre peças simples ou com tamanhos e cores.', acao: <LinkBotao to="/produtos/novo" variante="contorno">Cadastrar produto</LinkBotao> }}>
          {(itens) => (
            <Tabela legenda="Produtos" itens={itens} chave={(p) => p.id} colunas={[
              { titulo: 'Produto', principal: true, celula: (p) => <Link to={`/produtos/${p.id}`} className="group flex items-center gap-3"><Foto url={p.imagem} nome="" /><span><span className="block font-semibold text-denim-700 group-hover:underline">{p.nome}</span><span className="block text-sm text-suave">{[p.categoria, p.marca].filter(Boolean).join(' · ') || 'Sem categoria'}</span></span></Link> },
              { titulo: 'Variações', direita: true, celula: (p) => (p.possuiVariacoes ? numero(p.variacoes) : <span className="text-suave">Simples</span>) },
              { titulo: 'Preço', direita: true, celula: (p) => (p.precoMinimo === p.precoMaximo ? reais(p.precoMinimo) : `${reais(p.precoMinimo)} a ${reais(p.precoMaximo)}`) },
              { titulo: 'Estoque', direita: true, celula: (p) => <span className="inline-flex items-center gap-2">{p.ativo && p.variacoesBaixas > 0 && <Selo tom={p.estoqueTotal === 0 ? 'perigo' : 'aviso'}>{p.estoqueTotal === 0 ? 'Zerado' : 'Baixo'}</Selo>}{numero(p.estoqueTotal)}</span> },
              { titulo: 'Em mercadoria', direita: true, celula: (p) => reais(p.valorEstoque) },
              { titulo: 'Lucro ao vender tudo', direita: true, celula: (p) => <strong className={p.lucroPotencial < 0 ? 'text-perigo' : 'text-ok'}>{reais(p.lucroPotencial)}</strong> },
              { titulo: 'Situação', celula: (p) => (p.ativo ? <Selo tom="ok">Ativo</Selo> : <Selo>Inativo</Selo>) },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
    </>
  )
}
