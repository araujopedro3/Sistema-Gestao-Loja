import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Download } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Carregando, ErroCarregar, Vazio } from '../components/estados.tsx'
import FiltroPeriodo, { mesAtual } from '../components/FiltroPeriodo.tsx'
import { Botao } from '../components/formulario.tsx'
import { Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Indicador, Selo } from '../components/visual.tsx'
import { useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { baixarCsv } from '../services/csv.ts'
import { data, dataHora, nomeForma, reais } from '../services/formato.ts'
import type { FluxoCaixa as Fluxo } from '../types/index.ts'

export default function FluxoCaixa() {
  useTitulo('Fluxo de caixa')
  const [periodo, setPeriodo] = useState(mesAtual)
  const q = useQuery({ queryKey: ['caixa', periodo], queryFn: () => api.get<Fluxo>('/fluxo-caixa', { ...periodo }), placeholderData: keepPreviousData })
  const f = q.data
  return (
    <>
      <Cabecalho titulo="Fluxo de caixa" descricao="Só o dinheiro que entrou e saiu. Vendas fiado entram aqui quando são pagas."
        acoes={f && f.dias.length > 0 && <Botao variante="contorno" onClick={() => baixarCsv(`fluxo-caixa-${periodo.de}-a-${periodo.ate}`, ['Dia', 'Entradas', 'Saídas', 'Resultado'], f.dias.map((d) => [data(d.data), d.entradas, d.saidas, d.resultado]))}><Download className="size-4" aria-hidden />Baixar planilha</Botao>} />
      <div className="mb-4"><FiltroPeriodo periodo={periodo} aoMudar={setPeriodo} /></div>
      {q.isPending && <Cartao><Carregando /></Cartao>}
      {q.isError && !f && <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>}
      {f && (
        <div className={`space-y-5 ${q.isPlaceholderData ? 'opacity-60' : ''}`}>
          <section aria-label="Resumo do caixa" className="cartao grid gap-5 p-5 sm:grid-cols-2 xl:grid-cols-4">
            <Indicador rotulo="Entradas" valor={reais(f.entradas)} detalhe="Recebimentos menos devoluções" />
            <Indicador rotulo="Saídas" valor={reais(f.saidas)} detalhe="Pagamentos menos estornos" />
            <Indicador rotulo="Resultado do período" valor={reais(f.resultado)} tom={f.resultado < 0 ? 'perigo' : 'ok'} />
            <Indicador rotulo="Acumulado até o fim" valor={reais(f.acumuladoFinal)} detalhe={`${reais(f.acumuladoAnterior)} antes do período. Soma dos lançamentos do sistema, não é saldo bancário.`} />
          </section>
          {f.lancamentos.length === 0 ? <Cartao><Vazio titulo="Nenhum movimento no período" /></Cartao> : (
            <>
              <div className="grid items-start gap-5 lg:grid-cols-2">
                <Cartao titulo="Por dia"><Tabela legenda="Caixa por dia" itens={f.dias} chave={(d) => d.data} colunas={[
                  { titulo: 'Dia', principal: true, celula: (d) => data(d.data) }, { titulo: 'Entradas', direita: true, celula: (d) => reais(d.entradas) }, { titulo: 'Saídas', direita: true, celula: (d) => reais(d.saidas) },
                  { titulo: 'Resultado', direita: true, celula: (d) => <strong className={d.resultado < 0 ? 'text-perigo' : ''}>{reais(d.resultado)}</strong> }]} /></Cartao>
                <Cartao titulo="Por forma de pagamento"><Tabela legenda="Caixa por forma" itens={f.formas} chave={(d) => d.forma} colunas={[
                  { titulo: 'Forma', principal: true, celula: (d) => nomeForma[d.forma] }, { titulo: 'Entradas', direita: true, celula: (d) => reais(d.entradas) }, { titulo: 'Saídas', direita: true, celula: (d) => reais(d.saidas) }]} /></Cartao>
              </div>
              <Cartao titulo="Lançamentos">
                <Tabela legenda="Lançamentos do caixa" itens={f.lancamentos} chave={(l) => `${l.tipo}-${l.id}`} colunas={[
                  { titulo: 'Lançamento', principal: true, celula: (l) => <span className="flex flex-wrap items-center gap-2">{l.vendaId ? <Link to={`/vendas/${l.vendaId}`} className="font-semibold text-denim-700 hover:underline">{l.descricao}</Link> : l.clienteId ? <Link to={`/caderneta/${l.clienteId}`} className="font-semibold text-denim-700 hover:underline">{l.descricao}</Link> : <span className="font-semibold">{l.descricao}</span>}{l.natureza === 'ESTORNO' && <Selo tom="aviso">Estorno</Selo>}</span> },
                  { titulo: 'Data', celula: (l) => <span className="num">{dataHora(l.dataHora)}</span> },
                  { titulo: 'Forma', celula: (l) => nomeForma[l.forma] },
                  { titulo: 'Valor', direita: true, celula: (l) => <strong className={l.valor < 0 ? 'text-perigo' : 'text-ok'}>{l.valor < 0 ? `− ${reais(-l.valor)}` : `+ ${reais(l.valor)}`}</strong> },
                ]} />
                {f.lancamentosLimitados && <p className="border-t border-borda px-5 py-3 text-sm text-suave">Mostrando os 500 lançamentos mais recentes. Os totais consideram todos; reduza o período para ver os demais.</p>}
              </Cartao>
            </>
          )}
        </div>
      )}
    </>
  )
}
