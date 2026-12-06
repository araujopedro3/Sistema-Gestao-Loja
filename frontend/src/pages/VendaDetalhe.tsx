import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, FileDown, Plus, Printer } from 'lucide-react'
import { useState } from 'react'
import { Link, useLocation, useParams } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import { Carregando, ErroCarregar } from '../components/estados.tsx'
import { Botao, LinkBotao } from '../components/formulario.tsx'
import ModalMotivo from '../components/ModalMotivo.tsx'
import { Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Par, Selo } from '../components/visual.tsx'
import { useLoja } from '../hooks/sessao.ts'
import { useChave, useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { executar, MENSAGEM_GUARDADA } from '../services/offline/index.ts'
import { data, dataHora, nomeForma, reais, telefone } from '../services/formato.ts'
import type { Venda } from '../types/index.ts'

export default function VendaDetalhe() {
  const { id } = useParams()
  useTitulo(`Venda ${id}`)
  const qc = useQueryClient()
  const avisar = useAvisar()
  const loja = useLoja()
  const recem = (useLocation().state as { recemConfirmada?: boolean } | null)?.recemConfirmada
  const [cancelando, setCancelando] = useState(false)
  const [chaveCancelamento] = useChave()
  const q = useQuery({ queryKey: ['venda', id], queryFn: () => api.get<Venda>(`/vendas/${id}`) })
  const cancelar = useMutation({
    mutationFn: (motivo: string) => executar<Venda>({ id: chaveCancelamento, tipo: 'CANCELAMENTO_VENDA', caminho: `/vendas/${id}/cancelamento`, corpo: { motivo }, resumo: `Cancelamento da venda nº ${id}` }),
    onSuccess: (r) => {
      void qc.invalidateQueries()
      setCancelando(false)
      avisar('ok', r.estado === 'pendente' ? MENSAGEM_GUARDADA : 'Venda cancelada. Estoque e valores foram estornados.')
    },
  })
  if (q.isPending) return <Cartao><Carregando /></Cartao>
  if (q.isError) return <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>
  const v = q.data
  const cancelada = v.status === 'CANCELADA'
  const temDinheiro = v.pagamentos.some((p) => p.forma !== 'FIADO' && p.forma !== 'CREDIARIO')
  const contas = v.contas
  const pagoNaCaderneta = contas.reduce((s, c) => s + (c.status === 'CANCELADA' ? 0 : c.valorOriginal - c.saldo), 0)
  const parcelado = contas.some((c) => c.tipo === 'CREDIARIO')
  return (
    <>
      <div className="hidden text-center print:block">
        <p className="text-lg font-bold">{loja.data?.nome}</p>
        <p>{[loja.data?.documento, loja.data?.endereco, loja.data?.telefone && telefone(loja.data.telefone)].filter(Boolean).join(' · ')}</p>
        <p className="mt-1 font-semibold">CUPOM NÃO FISCAL · Venda nº {v.id}</p>
        <p className="mb-3">{dataHora(v.dataVenda)}{v.cliente && ` · Cliente: ${v.cliente.nome}`}</p>
      </div>
      <Cabecalho titulo={<span className="flex flex-wrap items-center gap-3">Venda nº {v.id} {cancelada ? <Selo tom="perigo">Cancelada</Selo> : <Selo tom="ok">Confirmada</Selo>}</span>}
        descricao={<>{dataHora(v.dataVenda)}{Math.abs(new Date(v.criadoEm).getTime() - new Date(v.dataVenda).getTime()) > 120_000 && <span className="nao-imprimir"> (lançada no sistema em {dataHora(v.criadoEm)})</span>}{v.cliente && <> · <Link to={`/clientes/${v.cliente.id}`} className="font-semibold text-denim-700 hover:underline">{v.cliente.nome}</Link></>}</>}
        acoes={<>
          <Botao variante="contorno" onClick={() => window.print()}><Printer className="size-4" aria-hidden />Imprimir cupom</Botao>
          <Botao variante="contorno" title="Na janela de impressão, escolha “Salvar como PDF”." onClick={() => window.print()}><FileDown className="size-4" aria-hidden />Salvar PDF</Botao>
          {!cancelada && <Botao variante="perigo" onClick={() => { cancelar.reset(); setCancelando(true) }}><Ban className="size-4" aria-hidden />Cancelar venda</Botao>}
          <LinkBotao to="/vendas/nova" variante={recem ? 'destaque' : 'primario'}><Plus className="size-5" aria-hidden />Nova venda</LinkBotao>
        </>} />
      {cancelada && <div className="mb-4 rounded-xl bg-perigo-fundo px-5 py-3 text-perigo"><strong>Cancelada em {dataHora(v.canceladaEm)}.</strong> Motivo: {v.motivoCancelamento}. O estoque e os valores foram estornados; o histórico foi preservado.</div>}
      <div className="grid items-start gap-5 lg:grid-cols-[1fr_21rem]">
        <Cartao titulo="Itens">
          <Tabela legenda="Itens da venda" itens={v.itens} chave={(i) => i.id} colunas={[
            { titulo: 'Produto', principal: true, celula: (i) => <><span className="font-semibold">{i.produtoNome}</span><span className="block text-sm text-suave">{[i.variacaoDescricao, i.sku].filter(Boolean).join(' · ')}</span></> },
            { titulo: 'Qtd.', direita: true, celula: (i) => i.quantidade },
            { titulo: 'Preço', direita: true, celula: (i) => i.bonificacao ? <><strong>Bonificação</strong><span className="block text-sm text-suave">tabela {reais(i.precoTabela ?? 0)}</span></> : <>{reais(i.precoUnitario)}{i.precoTabela !== null && <span className="block text-sm text-suave">tabela {reais(i.precoTabela)}</span>}</> },
            { titulo: 'Desconto', direita: true, celula: (i) => (i.desconto > 0 ? `− ${reais(i.desconto)}` : null) },
            { titulo: 'Total', direita: true, celula: (i) => <strong>{reais(i.total)}</strong> },
          ]} />
          {v.observacao && <p className="border-t border-borda px-5 py-3 text-suave"><strong>Observação:</strong> {v.observacao}</p>}
        </Cartao>
        <Cartao titulo="Valores">
          <div className="px-5 pb-5">
            <dl>
              <Par rotulo="Subtotal">{reais(v.subtotal)}</Par>
              {v.desconto > 0 && <Par rotulo="Desconto">− {reais(v.desconto)}</Par>}
              <div className="flex items-baseline justify-between py-1"><dt className="font-semibold">Total</dt><dd className="font-titulo num text-2xl font-bold">{reais(v.total)}</dd></div>
            </dl>
            <div className="costura my-3" aria-hidden />
            <dl>
              {v.pagamentos.map((p, n) => <Par key={n} rotulo={nomeForma[p.forma] ?? p.forma}>{reais(p.valor)}</Par>)}
              {v.pagamentos.length === 0 && <p className="text-suave">Sem cobrança</p>}
            </dl>
            {v.valorEntregue !== null && <dl className="mt-2 border-t border-borda pt-2"><Par rotulo="Dinheiro entregue">{reais(v.valorEntregue)}</Par><Par rotulo="Troco"><strong>{reais(v.troco ?? 0)}</strong></Par></dl>}
            {contas.length > 0 && v.cliente && (
              <div className="mt-3 rounded-lg bg-tela p-3">
                {parcelado ? (
                  <ol className="num space-y-0.5 text-sm" aria-label="Parcelas">
                    {contas.map((c) => (
                      <li key={c.id} className="flex justify-between gap-2">
                        <span>{c.parcela}/{c.totalParcelas} · {data(c.vencimento)}{c.vencida && <span className="font-semibold text-perigo"> · atrasada</span>}{c.status === 'QUITADA' && <span className="text-ok"> · paga</span>}</span>
                        <span>{reais(c.valorOriginal)}{c.status === 'ABERTA' && c.saldo < c.valorOriginal && <span className="text-suave"> (falta {reais(c.saldo)})</span>}</span>
                      </li>
                    ))}
                  </ol>
                ) : (
                  <p className="text-sm">{contas[0]!.status === 'ABERTA' ? <>Falta receber <strong>{reais(contas[0]!.saldo)}</strong>{contas[0]!.vencimento && ` até ${data(contas[0]!.vencimento)}`}.</> : contas[0]!.status === 'QUITADA' ? 'Fiado quitado.' : 'Débito cancelado.'}</p>
                )}
                <Link to={`/caderneta/${v.cliente.id}`} className="nao-imprimir mt-1 inline-block text-sm font-semibold text-denim-700 hover:underline">Abrir caderneta</Link>
              </div>
            )}
            <dl className="nao-imprimir mt-3 border-t border-borda pt-2 text-sm"><Par rotulo="Custo das peças">{reais(v.custoTotal)}</Par><Par rotulo="Resultado bruto">{reais(v.total - v.custoTotal)}</Par></dl>
          </div>
        </Cartao>
      </div>
      {cancelando && <ModalMotivo titulo={`Cancelar venda nº ${v.id}`} acao="Cancelar venda" ocupado={cancelar.isPending} erro={cancelar.error} aoFechar={() => setCancelando(false)} aoConfirmar={(m) => cancelar.mutate(m)}
        explicacao={<><p>As peças voltam para o estoque{temDinheiro && ' e os valores recebidos são registrados como devolvidos hoje'}{contas.length > 0 && '; o débito do cliente é zerado'}. Esta ação não pode ser desfeita.</p>{pagoNaCaderneta > 0 && <p className="mt-2 font-semibold text-tinta">O cliente já pagou {reais(pagoNaCaderneta)} desta venda na caderneta. Esse valor será registrado como devolvido a ele hoje.</p>}</>} />}
    </>
  )
}
