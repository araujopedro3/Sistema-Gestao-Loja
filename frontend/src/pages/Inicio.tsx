import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { ArrowRight, CircleCheck, TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Carregando, ErroCarregar } from '../components/estados.tsx'
import FiltroPeriodo, { mesAtual } from '../components/FiltroPeriodo.tsx'
import Grafico from '../components/Grafico.tsx'
import { Cabecalho, Cartao, Indicador, Par } from '../components/visual.tsx'
import { useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { data, numero, reais } from '../services/formato.ts'
import type { Dashboard } from '../types/index.ts'

export default function Inicio() {
  useTitulo('Início')
  const [periodo, setPeriodo] = useState(mesAtual)
  const q = useQuery({ queryKey: ['dashboard', periodo], queryFn: () => api.get<Dashboard>('/dashboard', { ...periodo }), placeholderData: keepPreviousData })
  const d = q.data
  return (
    <>
      <Cabecalho titulo="Como está a loja" descricao={`${data(periodo.de)} a ${data(periodo.ate)}`} />
      <div className="mb-5"><FiltroPeriodo periodo={periodo} aoMudar={setPeriodo} /></div>
      {q.isPending && <Cartao><Carregando linhas={6} /></Cartao>}
      {q.isError && !d && <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>}
      {d && (
        <div className={`space-y-5 ${q.isPlaceholderData ? 'opacity-60' : ''}`}>
          <section aria-label="Resumo" className="cartao grid gap-x-6 gap-y-6 p-5 sm:grid-cols-2 xl:grid-cols-4 xl:divide-x-2 xl:divide-dashed xl:divide-denim-100 [&>*+*]:xl:pl-6">
            <Indicador rotulo="Vendido no período" valor={reais(d.vendas.total)} detalhe={`${numero(d.vendas.quantidade)} ${d.vendas.quantidade === 1 ? 'venda' : 'vendas'} · ticket médio ${reais(d.vendas.ticketMedio)}`} />
            <Indicador rotulo="Recebido no período" valor={reais(d.recebido.total)} detalhe={`${reais(d.recebido.naVenda)} nas vendas · ${reais(d.recebido.caderneta)} da caderneta`} />
            <Indicador rotulo="A receber hoje" valor={reais(d.aReceber.total)} detalhe={<Link to="/caderneta" className="underline decoration-denim-200 underline-offset-2 hover:text-denim-900">{numero(d.aReceber.clientes)} {d.aReceber.clientes === 1 ? 'cliente' : 'clientes'}{d.aReceber.vencido > 0 ? ` · ${reais(d.aReceber.vencido)} vencido` : ' · nada vencido'}</Link>} />
            <Indicador rotulo="Resultado bruto estimado" valor={reais(d.resultadoBruto.resultado)} detalhe={`margem de ${d.resultadoBruto.margemPercentual.toLocaleString('pt-BR')}% · custo ${reais(d.resultadoBruto.custo)}`} tom={d.resultadoBruto.resultado < 0 ? 'perigo' : undefined} />
          </section>

          <div className="grid gap-5 xl:grid-cols-3">
            <Cartao titulo="Vendido e recebido" className="xl:col-span-2"><Grafico pontos={d.serie} agrupamento={d.agrupamento} /></Cartao>
            <Cartao titulo="Contas e despesas" acao={<Link to="/financeiro/contas" className="text-sm font-semibold text-denim-700 hover:underline">Ver contas</Link>}>
              <dl className="px-5 pb-4">
                <Par rotulo="Despesas lançadas no período">{reais(d.contas.despesasDoPeriodo)}</Par>
                <Par rotulo="Contas pagas no período">{reais(d.contas.pagasNoPeriodo)}</Par>
                <div className="costura-clara my-3" aria-hidden />
                <Par rotulo="Em aberto hoje">{reais(d.contas.emAberto)}</Par>
                <Par rotulo="Vencidas hoje"><span className={d.contas.vencidas > 0 ? 'font-bold text-perigo' : ''}>{reais(d.contas.vencidas)}</span></Par>
              </dl>
            </Cartao>
          </div>

          <Cartao titulo="Quem mais deve" acao={<Link to="/caderneta" className="text-sm font-semibold text-denim-700 hover:underline">Ver caderneta</Link>}>
            {d.maioresDevedores.length === 0 ? (
              <p className="flex items-center gap-2 px-5 pb-5 text-suave"><CircleCheck className="size-5 text-ok" aria-hidden />Ninguém deve no fiado ou no parcelado.</p>
            ) : (
              <ol className="px-5 pb-4">
                {d.maioresDevedores.map((c) => (
                  <li key={c.clienteId} className="flex items-center gap-3 border-b border-borda py-2.5 last:border-0">
                    <Link to={`/caderneta/${c.clienteId}`} className="min-w-0 flex-1 truncate font-semibold hover:underline">{c.nome}</Link>
                    {c.vencido > 0 && <span className="text-sm font-semibold text-perigo">{reais(c.vencido)} atrasado</span>}
                    <span className="num font-semibold">{reais(c.saldo)}</span>
                  </li>
                ))}
              </ol>
            )}
          </Cartao>

          <Cartao titulo="Estoque baixo" acao={d.estoqueBaixo.quantidade > 0 && <Link to="/estoque?situacao=BAIXO" className="inline-flex items-center gap-1 text-sm font-semibold text-denim-700 hover:underline">Ver {numero(d.estoqueBaixo.quantidade)} <ArrowRight className="size-4" aria-hidden /></Link>}>
            {d.estoqueBaixo.quantidade === 0 ? (
              <p className="flex items-center gap-2 px-5 pb-5 text-suave"><CircleCheck className="size-5 text-ok" aria-hidden />Nenhum produto no limite do estoque mínimo.</p>
            ) : (
              <ul className="grid gap-x-8 px-5 pb-4 sm:grid-cols-2">
                {d.estoqueBaixo.itens.map((i) => (
                  <li key={i.variacaoId} className="flex items-center gap-3 border-b border-borda py-2.5">
                    <TriangleAlert className={`size-4 shrink-0 ${i.estoqueAtual === 0 ? 'text-perigo' : 'text-linha-600'}`} aria-hidden />
                    <Link to={`/produtos/${i.produtoId}`} className="min-w-0 flex-1 hover:underline"><span className="block truncate font-semibold">{i.produtoNome}</span><span className="block truncate text-sm text-suave">{[i.descricao, i.sku].filter(Boolean).join(' · ')}</span></Link>
                    <span className="num text-right text-sm"><strong className={i.estoqueAtual === 0 ? 'text-perigo' : ''}>{i.estoqueAtual === 0 ? 'Zerado' : i.estoqueAtual}</strong> <span className="text-suave">/ mín. {i.estoqueMinimo}</span></span>
                  </li>
                ))}
              </ul>
            )}
          </Cartao>
          <p className="text-sm text-suave"><strong>Como o resultado bruto é calculado:</strong> {d.resultadoBruto.criterio} “A receber”, “em aberto” e “vencidas” mostram a posição de hoje, independentemente do período.</p>
        </div>
      )}
    </>
  )
}
