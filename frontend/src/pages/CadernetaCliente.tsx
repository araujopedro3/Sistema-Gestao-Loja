import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarClock, Check, HandCoins, Undo2 } from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import { Alerta, Carregando, ErroCarregar, Vazio } from '../components/estados.tsx'
import { Botao, Campo, Entrada, EntradaMoeda, LinkBotao } from '../components/formulario.tsx'
import Modal from '../components/Modal.tsx'
import ModalMotivo from '../components/ModalMotivo.tsx'
import { Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Indicador, Selo } from '../components/visual.tsx'
import { useChave, useTitulo } from '../hooks/util.ts'
import { api, camposDe } from '../services/api.ts'
import { executar, MENSAGEM_GUARDADA } from '../services/offline/index.ts'
import { data, dataHora, dataHoraParaApi, deCentavos, hojeIso, momentoLocal, nomeForma, paraCentavos, reais, telefone } from '../services/formato.ts'
import type { ContaCaderneta, Extrato, LancamentoCaderneta } from '../types/index.ts'

const FORMAS = ['DINHEIRO', 'PIX', 'DEBITO', 'CREDITO']

export default function CadernetaCliente() {
  const { id } = useParams()
  const qc = useQueryClient()
  const avisar = useAvisar()
  const q = useQuery({ queryKey: ['extrato', id], queryFn: () => api.get<Extrato>(`/caderneta/clientes/${id}`) })
  useTitulo(q.data ? `Caderneta de ${q.data.nome}` : 'Caderneta')
  const [recebendo, setRecebendo] = useState<ContaCaderneta | 'todas' | null>(null)
  const [desfazendo, setDesfazendo] = useState<ContaCaderneta | null>(null)
  const [vencendo, setVencendo] = useState<ContaCaderneta | null>(null)
  const [estornando, setEstornando] = useState<LancamentoCaderneta | null>(null)
  const estornar = useMutation({
    mutationFn: (motivo: string) => api.post(`/caderneta/recebimentos/${estornando!.recebimentoId}/estorno`, { motivo }),
    onSuccess: () => { void qc.invalidateQueries(); setEstornando(null); avisar('ok', 'Pagamento estornado. A dívida voltou para o saldo.') },
  })
  const naoRecebi = useMutation({
    mutationFn: () => api.post(`/caderneta/contas/${desfazendo!.id}/nao-recebido`),
    onSuccess: () => { void qc.invalidateQueries(); setDesfazendo(null); avisar('ok', 'Compra marcada como não recebida.') },
  })
  if (q.isPending) return <Cartao><Carregando /></Cartao>
  if (q.isError) return <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>
  const e = q.data
  const abertas = e.contas.filter((c) => c.status === 'ABERTA')
  return (
    <>
      <Cabecalho titulo={e.nome} descricao={<>Caderneta · {telefone(e.telefone)}</>}
        acoes={<><LinkBotao to={`/clientes/${e.clienteId}`} variante="contorno">Ver cadastro</LinkBotao><Botao variante="destaque" disabled={e.saldo <= 0} onClick={() => setRecebendo('todas')}><HandCoins className="size-5" aria-hidden />Receber pagamento</Botao></>} />
      <div className="space-y-5">
        <section aria-label="Resumo" className="cartao grid gap-5 p-5 sm:grid-cols-3">
          <Indicador rotulo="Saldo devedor" valor={<span data-testid="saldo">{reais(e.saldo)}</span>} />
          <Indicador rotulo="Vencido" valor={reais(e.vencido)} tom={e.vencido > 0 ? 'perigo' : undefined} detalhe="Somente dívidas com vencimento combinado" />
          <Indicador rotulo="Fiados e parcelas em aberto" valor={abertas.length} />
        </section>
        <Cartao titulo="Fiados e parcelas">
          {e.contas.length === 0 ? <Vazio titulo="Nenhuma compra a prazo" /> : (
            <Tabela legenda="Fiados e parcelas" itens={e.contas} chave={(c) => c.id} colunas={[
              { titulo: 'Venda', principal: true, celula: (c) => <span><Link to={`/vendas/${c.vendaId}`} className="font-semibold text-denim-700 hover:underline">Nº {c.vendaId}</Link><span className="block text-sm text-suave">{c.tipo === 'CREDIARIO' ? `Parcela ${c.parcela}/${c.totalParcelas}` : 'Fiado'}</span></span> },
              { titulo: 'Data', celula: (c) => data(c.dataVenda) },
              { titulo: 'Vencimento', celula: (c) => (c.vencida ? <Selo tom="perigo">Venceu em {data(c.vencimento)}</Selo> : c.vencimento ? data(c.vencimento) : <span className="text-suave">Não combinado</span>) },
              { titulo: 'Situação', celula: (c) => (c.status === 'ABERTA' ? c.vencida ? <Selo tom="perigo">Atrasada{c.saldo < c.valorOriginal ? ' (paga em parte)' : ''}</Selo> : <Selo tom={c.saldo < c.valorOriginal ? 'info' : 'cobre'}>{c.saldo < c.valorOriginal ? 'Paga em parte' : 'Em aberto'}</Selo> : c.status === 'QUITADA' ? <Selo tom="ok">Quitada</Selo> : <Selo>Cancelada</Selo>) },
              { titulo: 'Valor', direita: true, celula: (c) => reais(c.valorOriginal) },
              { titulo: 'Falta', direita: true, celula: (c) => <strong>{reais(c.saldo)}</strong> },
              { titulo: 'Ações', direita: true, celula: (c) => c.status !== 'CANCELADA' && (
                <span className="inline-flex flex-wrap justify-end gap-1">
                  {c.status === 'ABERTA' && <Botao variante="contorno" tamanho="pequeno" onClick={() => setRecebendo(c)}><Check className="size-4" aria-hidden />Recebi</Botao>}
                  {c.saldo < c.valorOriginal && <Botao variante="sutil" tamanho="pequeno" onClick={() => { naoRecebi.reset(); setDesfazendo(c) }}><Undo2 className="size-4" aria-hidden />Não recebi</Botao>}
                  {c.status === 'ABERTA' && <Botao variante="sutil" tamanho="pequeno" aria-label={`Vencimento da venda ${c.vendaId}${c.tipo === 'CREDIARIO' ? `, parcela ${c.parcela}` : ''}`} title="Vencimento" onClick={() => setVencendo(c)}><CalendarClock className="size-4" aria-hidden /></Botao>}
                </span>
              ) },
            ]} />
          )}
        </Cartao>
        <Cartao titulo="Histórico da caderneta">
          {e.lancamentos.length === 0 ? <Vazio titulo="Nenhum lançamento" /> : (
            <Tabela legenda="Lançamentos da caderneta" itens={e.lancamentos} chave={(l) => l.id} colunas={[
              { titulo: 'Lançamento', principal: true, celula: (l) => <span>{l.vendaId ? <Link to={`/vendas/${l.vendaId}`} className="font-semibold text-denim-700 hover:underline">{l.descricao}</Link> : <span className="font-semibold">{l.descricao}</span>}{l.forma && <span className="text-suave"> · {nomeForma[l.forma]}</span>}{l.estornado ? <> <Selo tom="aviso">Estornado</Selo></> : l.valorEstornado > 0 && <> <Selo tom="aviso">{reais(l.valorEstornado)} estornado</Selo></>}{l.abatimentos.length > 0 && <span className="block text-sm text-suave">{l.tipo === 'PAGAMENTO' ? 'Abateu' : 'Devolveu'} {l.abatimentos.map((a) => `venda nº ${a.vendaId} (${reais(a.valor)})`).join(', ')}</span>}</span> },
              { titulo: 'Data', celula: (l) => <span className="num">{dataHora(l.dataHora)}{l.registradoEm.slice(0, 10) !== l.dataHora.slice(0, 10) && <span className="block text-sm text-suave">lançado em {data(l.registradoEm)}</span>}</span> },
              { titulo: 'Valor', direita: true, celula: (l) => <span className={l.valor < 0 ? 'text-ok' : 'text-linha-700'}>{l.valor < 0 ? `− ${reais(-l.valor)}` : `+ ${reais(l.valor)}`}</span> },
              { titulo: 'Saldo', direita: true, celula: (l) => <strong>{reais(l.saldoApos)}</strong> },
              { titulo: 'Ações', direita: true, celula: (l) => l.tipo === 'PAGAMENTO' && !l.estornado && <Botao variante="sutil" tamanho="pequeno" onClick={() => { estornar.reset(); setEstornando(l) }}><Undo2 className="size-4" aria-hidden />Estornar</Botao> },
            ]} />
          )}
        </Cartao>
      </div>
      {recebendo && <ModalReceber extrato={e} compra={recebendo === 'todas' ? null : recebendo} aoFechar={() => setRecebendo(null)} />}
      {desfazendo && (
        <Modal titulo="Não recebi este pagamento" aoFechar={() => setDesfazendo(null)}>
          <div className="space-y-4">
            <p className="text-suave">A venda nº {desfazendo.vendaId} volta a dever <strong className="text-tinta">{reais(desfazendo.valorOriginal)}</strong>. Os {reais(desfazendo.valorOriginal - desfazendo.saldo)} lançados como recebidos são estornados hoje e continuam no histórico.</p>
            <Alerta erro={naoRecebi.error} />
            <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={() => setDesfazendo(null)}>Voltar</Botao><Botao variante="perigo" ocupado={naoRecebi.isPending} onClick={() => naoRecebi.mutate()}>Marcar como não recebido</Botao></div>
          </div>
        </Modal>
      )}
      {vencendo && <ModalVencimento conta={vencendo} aoFechar={() => setVencendo(null)} />}
      {estornando && <ModalMotivo titulo="Estornar pagamento" acao="Estornar" ocupado={estornar.isPending} erro={estornar.error} aoFechar={() => setEstornando(null)} aoConfirmar={(m) => estornar.mutate(m)}
        explicacao={<p>O pagamento de <strong>{reais(-estornando.valor - estornando.valorEstornado)}</strong> será devolvido ao saldo devedor e registrado como saída de caixa hoje. O lançamento original continua no histórico.</p>} />}
    </>
  )
}

function ModalReceber({ extrato, compra, aoFechar }: { extrato: Extrato; compra: ContaCaderneta | null; aoFechar: () => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [chave] = useChave()
  const abertas = extrato.contas.filter((c) => c.status === 'ABERTA')
  const [valor, setValor] = useState(compra ? paraCentavos(compra.saldo) : 0)
  const [forma, setForma] = useState('DINHEIRO')
  const [dia, setDia] = useState<string | null>(null)
  // "Recebi" numa compra abate só dela; o pagamento geral abate do total devido (o que vence antes primeiro).
  const conta = compra ? String(compra.id) : ''
  const [observacao, setObservacao] = useState('')
  const limite = paraCentavos(conta ? abertas.find((c) => String(c.id) === conta)!.saldo : extrato.saldo)
  const receber = useMutation({
    mutationFn: () => executar<{ saldoDevedor: number }>({
      id: chave, tipo: 'RECEBIMENTO', caminho: `/caderneta/clientes/${extrato.clienteId}/recebimentos`, resumo: `Recebimento de ${reais(deCentavos(valor))} · ${extrato.nome}`,
      corpo: { valor: deCentavos(valor), forma, dataHora: dataHoraParaApi(dia), contaReceberId: conta ? Number(conta) : null, observacao: observacao || null, registradoNoCaixaEm: momentoLocal() },
    }),
    onSuccess: (r) => {
      void qc.invalidateQueries()
      if (r.estado === 'pendente') avisar('ok', MENSAGEM_GUARDADA)
      else if (!r.completa) avisar('ok', 'Pagamento registrado.')
      else avisar('ok', r.resposta.saldoDevedor > 0 ? `Pagamento registrado. Saldo: ${reais(r.resposta.saldoDevedor)}.` : 'Pagamento registrado. Dívida quitada!')
      aoFechar()
    },
  })
  const erros = camposDe(receber.error)
  return (
    <Modal titulo={compra ? `Recebi a venda nº ${compra.vendaId}${compra.tipo === 'CREDIARIO' ? ` — parcela ${compra.parcela}/${compra.totalParcelas}` : ''}` : 'Receber pagamento'} aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); receber.mutate() }}>
        <p className="text-suave">{extrato.nome} deve <strong className="text-tinta">{reais(extrato.saldo)}</strong>.</p>
        <Campo rotulo="Valor recebido" erro={valor > limite ? `O máximo é ${reais(deCentavos(limite))}.` : erros.valor}><EntradaMoeda autoFocus={!compra} centavos={valor} aoMudar={setValor} /></Campo>
        <Botao variante="sutil" tamanho="pequeno" onClick={() => setValor(limite)}>Usar valor total ({reais(deCentavos(limite))})</Botao>
        <div className="grid grid-cols-2 gap-1 sm:grid-cols-4" role="group" aria-label="Forma de pagamento">
          {FORMAS.map((f) => <button key={f} type="button" aria-pressed={forma === f} onClick={() => setForma(f)} className={`min-h-10 rounded-lg border text-sm font-semibold ${forma === f ? 'border-denim-900 bg-denim-900 text-white' : 'border-[#b9c2d3] text-denim-900 hover:bg-denim-50'}`}>{nomeForma[f]}</button>)}
        </div>
        {!compra && <p className="text-sm text-suave">O valor abate do total devido, quitando primeiro o que vence antes (o que está atrasado sai primeiro).</p>}
        <div className="grid gap-4 sm:grid-cols-2">
          <Campo rotulo="Data do pagamento"><Entrada type="date" max={hojeIso()} value={dia ?? hojeIso()} onChange={(e) => setDia(e.target.value || null)} /></Campo>
          <Campo rotulo="Observação (opcional)" erro={erros.observacao}><Entrada maxLength={200} value={observacao} onChange={(e) => setObservacao(e.target.value)} /></Campo>
        </div>
        <Alerta erro={receber.error} />
        <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" variante="destaque" ocupado={receber.isPending} disabled={valor <= 0 || valor > limite}>Registrar pagamento</Botao></div>
      </form>
    </Modal>
  )
}

function ModalVencimento({ conta, aoFechar }: { conta: ContaCaderneta; aoFechar: () => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [dia, setDia] = useState(conta.vencimento ?? '')
  const salvar = useMutation({
    mutationFn: () => api.put(`/caderneta/contas/${conta.id}/vencimento`, { vencimento: dia || null }),
    onSuccess: () => { void qc.invalidateQueries(); avisar('ok', dia ? 'Vencimento combinado.' : 'Vencimento removido.'); aoFechar() },
  })
  return (
    <Modal titulo={`Vencimento da venda nº ${conta.vendaId}`} aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <Campo rotulo="Data combinada com o cliente" ajuda={conta.tipo === 'CREDIARIO' ? 'Parcelas do crediário sempre têm vencimento.' : 'Deixe em branco se não houver data. Sem vencimento, a dívida não conta como atraso.'}><Entrada type="date" required={conta.tipo === 'CREDIARIO'} value={dia} onChange={(e) => setDia(e.target.value)} /></Campo>
        <Alerta erro={salvar.error} />
        <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div>
      </form>
    </Modal>
  )
}
