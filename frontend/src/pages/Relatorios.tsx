import { keepPreviousData, useQuery, type UseQueryResult } from '@tanstack/react-query'
import { Download, Printer } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Carregando, ErroCarregar, Vazio } from '../components/estados.tsx'
import FiltroPeriodo, { mesAtual, type Periodo } from '../components/FiltroPeriodo.tsx'
import { Botao } from '../components/formulario.tsx'
import { Tabela } from '../components/Tabela.tsx'
import { Abas, Cabecalho, Cartao, Indicador, Selo } from '../components/visual.tsx'
import { useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { baixarCsv } from '../services/csv.ts'
import { data, hojeIso, nomeForma, numero, reais, telefone } from '../services/formato.ts'
import type { Inadimplencia, MaisVendido, Previsao, RelatorioEstoque, RelatorioVendas } from '../types/index.ts'

const ABAS = [['vendas', 'Vendas'], ['produtos', 'Mais vendidos'], ['estoque', 'Estoque'], ['inadimplencia', 'Inadimplência'], ['previsao', 'Previsão']] as const
type Aba = (typeof ABAS)[number][0]

export default function Relatorios() {
  useTitulo('Relatórios')
  const [params, setParams] = useSearchParams()
  const aba = (ABAS.find(([a]) => a === params.get('aba'))?.[0] ?? 'vendas') as Aba
  const [periodo, setPeriodo] = useState<Periodo>(mesAtual)
  const comPeriodo = aba === 'vendas' || aba === 'produtos'
  return (
    <>
      <Cabecalho titulo="Relatórios" descricao={<span className="hidden print:inline">{ABAS.find(([a]) => a === aba)![1]}{comPeriodo && ` — ${data(periodo.de)} a ${data(periodo.ate)}`}</span>} acoes={<Botao variante="contorno" onClick={() => window.print()}><Printer className="size-4" aria-hidden />Imprimir</Botao>} />
      <Abas rotulo="Relatórios" abas={ABAS} atual={aba} aoMudar={(a) => setParams({ aba: a })} />
      {comPeriodo && <div className="mb-4"><FiltroPeriodo periodo={periodo} aoMudar={setPeriodo} /></div>}
      {aba === 'vendas' && <Vendas periodo={periodo} />}
      {aba === 'produtos' && <MaisVendidos periodo={periodo} />}
      {aba === 'estoque' && <EstoqueRelatorio />}
      {aba === 'inadimplencia' && <InadimplenciaRelatorio />}
      {aba === 'previsao' && <PrevisaoRelatorio />}
    </>
  )
}

function Estado<T>({ q, children }: { q: UseQueryResult<T>; children: (d: T) => ReactNode }) {
  if (q.isPending) return <Cartao><Carregando linhas={6} /></Cartao>
  if (q.isError) return <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>
  return <div className={`space-y-5 ${q.isPlaceholderData ? 'opacity-60' : ''}`}>{children(q.data)}</div>
}

function Exportar({ aoClicar }: { aoClicar: () => void }) {
  return <Botao variante="sutil" tamanho="pequeno" className="nao-imprimir" onClick={aoClicar}><Download className="size-4" aria-hidden />Baixar planilha</Botao>
}

function Vendas({ periodo }: { periodo: Periodo }) {
  const q = useQuery({ queryKey: ['relatorio', 'vendas', periodo], queryFn: () => api.get<RelatorioVendas>('/relatorios/vendas', { ...periodo }), placeholderData: keepPreviousData })
  return (
    <Estado q={q}>{(r) => (
      <>
        <section aria-label="Resumo" className="cartao grid gap-5 p-5 sm:grid-cols-2 xl:grid-cols-4">
          <Indicador rotulo="Total vendido" valor={reais(r.total)} detalhe={`${numero(r.quantidade)} vendas · ${numero(r.pecas)} peças`} />
          <Indicador rotulo="Ticket médio" valor={reais(r.ticketMedio)} detalhe={`${reais(r.descontos)} em descontos`} />
          <Indicador rotulo="Resultado bruto" valor={reais(r.resultadoBruto)} detalhe={`Vendas menos custo das peças (${reais(r.custo)})`} />
          <Indicador rotulo="Canceladas" valor={numero(r.canceladas.quantidade)} detalhe={`${reais(r.canceladas.total)} fora dos totais`} />
        </section>
        {r.quantidade === 0 ? <Cartao><Vazio titulo="Nenhuma venda confirmada no período" /></Cartao> : (
          <div className="grid items-start gap-5 lg:grid-cols-[1.6fr_1fr]">
            <Cartao titulo="Por dia" acao={<Exportar aoClicar={() => baixarCsv(`vendas-${periodo.de}-a-${periodo.ate}`, ['Dia', 'Vendas', 'Total', 'Custo', 'Resultado bruto'], r.porDia.map((d) => [data(d.data), d.quantidade, d.total, d.custo, Number((d.total - d.custo).toFixed(2))]))} />}>
              <Tabela legenda="Vendas por dia" itens={r.porDia} chave={(d) => d.data} colunas={[{ titulo: 'Dia', principal: true, celula: (d) => data(d.data) }, { titulo: 'Vendas', direita: true, celula: (d) => d.quantidade }, { titulo: 'Custo', direita: true, celula: (d) => reais(d.custo) }, { titulo: 'Total', direita: true, celula: (d) => <strong>{reais(d.total)}</strong> }]} />
            </Cartao>
            <Cartao titulo="Como os clientes pagaram">
              <Tabela legenda="Vendas por forma de pagamento" itens={r.porForma} chave={(f) => f.forma} colunas={[{ titulo: 'Forma', principal: true, celula: (f) => nomeForma[f.forma] }, { titulo: 'Valor', direita: true, celula: (f) => <strong>{reais(f.valor)}</strong> }, { titulo: 'Parte', direita: true, celula: (f) => (r.total > 0 ? `${((f.valor / r.total) * 100).toLocaleString('pt-BR', { maximumFractionDigits: 1 })}%` : '—') }]} />
            </Cartao>
          </div>
        )}
      </>
    )}</Estado>
  )
}

function MaisVendidos({ periodo }: { periodo: Periodo }) {
  const q = useQuery({ queryKey: ['relatorio', 'produtos', periodo], queryFn: () => api.get<MaisVendido[]>('/relatorios/produtos-mais-vendidos', { ...periodo }), placeholderData: keepPreviousData })
  return (
    <Estado q={q}>{(r) => r.length === 0 ? <Cartao><Vazio titulo="Nenhuma peça vendida no período" /></Cartao> : (
      <Cartao titulo="Produtos mais vendidos" acao={<Exportar aoClicar={() => baixarCsv(`mais-vendidos-${periodo.de}-a-${periodo.ate}`, ['Produto', 'Categoria', 'Peças', 'Total', 'Custo'], r.map((p) => [p.nome, p.categoria, p.quantidade, p.total, p.custo]))} />}>
        <Tabela legenda="Produtos mais vendidos" itens={r} chave={(p) => p.produtoId} colunas={[
          { titulo: 'Produto', principal: true, celula: (p) => <><Link to={`/produtos/${p.produtoId}`} className="font-semibold text-denim-700 hover:underline">{p.nome}</Link>{p.categoria && <span className="block text-sm text-suave">{p.categoria}</span>}</> },
          { titulo: 'Peças', direita: true, celula: (p) => <strong>{numero(p.quantidade)}</strong> }, { titulo: 'Vendido', direita: true, celula: (p) => reais(p.total) }, { titulo: 'Custo', direita: true, celula: (p) => reais(p.custo) }, { titulo: 'Resultado bruto', direita: true, celula: (p) => reais(p.total - p.custo) },
        ]} />
        <p className="border-t border-borda px-5 py-3 text-sm text-suave">Descontos dados no total da venda são divididos proporcionalmente entre as peças. Vendas canceladas não entram.</p>
      </Cartao>
    )}</Estado>
  )
}

function EstoqueRelatorio() {
  const q = useQuery({ queryKey: ['relatorio', 'estoque'], queryFn: () => api.get<RelatorioEstoque>('/relatorios/estoque') })
  return (
    <Estado q={q}>{(r) => (
      <>
        <section aria-label="Resumo" className="cartao grid gap-5 p-5 sm:grid-cols-2 xl:grid-cols-4"><Indicador rotulo="Peças em estoque" valor={numero(r.unidades)} /><Indicador rotulo="Valor a custo" valor={reais(r.valorCusto)} /><Indicador rotulo="Valor a preço de venda" valor={reais(r.valorVenda)} /><Indicador rotulo="Itens no mínimo ou abaixo" valor={numero(r.itensBaixos)} /></section>
        <Cartao titulo="Posição de estoque" acao={r.itens.length > 0 && <Exportar aoClicar={() => baixarCsv(`estoque-${hojeIso()}`, ['Produto', 'Variação', 'SKU', 'Categoria', 'Saldo', 'Mínimo', 'Custo', 'Preço', 'Valor a custo', 'Valor a preço'], r.itens.map((i) => [i.produtoNome, i.descricao, i.sku, i.categoria, i.estoqueAtual, i.estoqueMinimo, i.custo, i.precoVenda, i.valorCusto, i.valorVenda]))} />}>
          {r.itens.length === 0 ? <Vazio titulo="Nenhum produto cadastrado" /> : <Tabela legenda="Posição de estoque" itens={r.itens} chave={(i) => i.variacaoId} colunas={[
            { titulo: 'Produto', principal: true, celula: (i) => <><span className="font-semibold">{i.produtoNome}</span><span className="block text-sm text-suave">{[i.descricao, i.sku].filter(Boolean).join(' · ')}</span></> },
            { titulo: 'Saldo', direita: true, celula: (i) => <span className="inline-flex items-center gap-2">{!i.ativo && <Selo>Inativo</Selo>}{i.ativo && i.estoqueAtual <= i.estoqueMinimo && <Selo tom={i.estoqueAtual === 0 ? 'perigo' : 'aviso'}>{i.estoqueAtual === 0 ? 'Zerado' : 'Baixo'}</Selo>}<strong>{numero(i.estoqueAtual)}</strong></span> },
            { titulo: 'Custo', direita: true, celula: (i) => reais(i.custo) }, { titulo: 'Preço', direita: true, celula: (i) => reais(i.precoVenda) }, { titulo: 'Valor a custo', direita: true, celula: (i) => reais(i.valorCusto) },
          ]} />}
        </Cartao>
      </>
    )}</Estado>
  )
}

function InadimplenciaRelatorio() {
  const q = useQuery({ queryKey: ['relatorio', 'inadimplencia'], queryFn: () => api.get<Inadimplencia>('/relatorios/inadimplencia') })
  return (
    <Estado q={q}>{(r) => (
      <>
        <section aria-label="Resumo" className="cartao grid gap-5 p-5 sm:grid-cols-3"><Indicador rotulo="Vencido" valor={reais(r.totalVencido)} tom={r.totalVencido > 0 ? 'perigo' : undefined} /><Indicador rotulo="A vencer" valor={reais(r.totalAVencer)} /><Indicador rotulo="Sem vencimento combinado" valor={reais(r.totalSemVencimento)} detalhe="Não é considerado atraso" /></section>
        <Cartao titulo="Dívidas vencidas" acao={r.contas.length > 0 && <Exportar aoClicar={() => baixarCsv(`inadimplencia-${hojeIso()}`, ['Cliente', 'Telefone', 'Venda', 'Vencimento', 'Dias de atraso', 'Valor', 'Em aberto'], r.contas.map((c) => [c.cliente, c.telefone, c.tipo === 'CREDIARIO' ? `${c.vendaId} (parcela ${c.parcela}/${c.totalParcelas})` : c.vendaId, data(c.vencimento), c.diasAtraso, c.valorOriginal, c.saldo]))} />}>
          {r.contas.length === 0 ? <Vazio titulo="Nenhuma dívida vencida" texto="Só aparecem dívidas com vencimento combinado com o cliente." /> : <Tabela legenda="Dívidas vencidas" itens={r.contas} chave={(c) => c.contaId} colunas={[
            { titulo: 'Cliente', principal: true, celula: (c) => <><Link to={`/caderneta/${c.clienteId}`} className="font-semibold text-denim-700 hover:underline">{c.cliente}</Link><span className="block text-sm text-suave">{telefone(c.telefone)}</span></> },
            { titulo: 'Venda', celula: (c) => <><Link to={`/vendas/${c.vendaId}`} className="text-denim-700 hover:underline">Nº {c.vendaId}</Link>{c.tipo === 'CREDIARIO' && <span className="block text-sm text-suave">parcela {c.parcela}/{c.totalParcelas}</span>}</> },
            { titulo: 'Vencimento', celula: (c) => data(c.vencimento) }, { titulo: 'Atraso', direita: true, celula: (c) => `${c.diasAtraso} ${c.diasAtraso === 1 ? 'dia' : 'dias'}` }, { titulo: 'Em aberto', direita: true, celula: (c) => <strong>{reais(c.saldo)}</strong> },
          ]} />}
        </Cartao>
      </>
    )}</Estado>
  )
}

function PrevisaoRelatorio() {
  const q = useQuery({ queryKey: ['relatorio', 'previsao'], queryFn: () => api.get<Previsao>('/relatorios/previsao') })
  return (
    <Estado q={q}>{(r) => (
      <>
        <Cartao titulo="Próximos 30, 60 e 90 dias">
          <Tabela legenda="Previsão simples" itens={r.janelas} chave={(j) => j.dias} colunas={[
            { titulo: 'Janela', principal: true, celula: (j) => <><strong>{j.dias} dias</strong><span className="block text-sm text-suave">{j.diasComHistorico === 0 ? 'Sem histórico de vendas' : `Base: ${j.diasComHistorico} ${j.diasComHistorico === 1 ? 'dia' : 'dias'} de histórico`}</span></> },
            { titulo: 'Vendido na base', direita: true, celula: (j) => reais(j.vendidoNaJanela) }, { titulo: 'Média por dia', direita: true, celula: (j) => reais(j.mediaDiaria) },
            { titulo: 'Vendas estimadas', direita: true, celula: (j) => <strong>{reais(j.projecaoVendas)}</strong> }, { titulo: 'A receber', direita: true, celula: (j) => reais(j.contasAReceber) }, { titulo: 'A pagar', direita: true, celula: (j) => reais(j.contasAPagar) },
          ]} />
        </Cartao>
        <p className="text-sm text-suave"><strong>Critério:</strong> {r.criterio} Há ainda {reais(r.semVencimento)} na caderneta sem vencimento combinado, fora desta previsão.</p>
        {r.janelas[0]!.diasComHistorico < 30 && <p className="rounded-lg bg-aviso-fundo px-4 py-3 text-aviso">Com menos de 30 dias de vendas registradas, a estimativa ainda varia muito.</p>}
      </>
    )}</Estado>
  )
}
