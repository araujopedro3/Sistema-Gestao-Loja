import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Undo2 } from 'lucide-react'
import { useState } from 'react'
import { useAvisar } from '../components/avisos.tsx'
import { Alerta, Carregando, ErroCarregar } from '../components/estados.tsx'
import { Area, Botao, Busca, Campo, Entrada, EntradaMoeda, Marcador, Selecao, useFormulario } from '../components/formulario.tsx'
import Modal from '../components/Modal.tsx'
import ModalMotivo from '../components/ModalMotivo.tsx'
import { SeletorFornecedor } from '../components/Seletor.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Indicador, Par, Selo } from '../components/visual.tsx'
import { useAtrasado, useChave, useTitulo } from '../hooks/util.ts'
import { api, camposDe } from '../services/api.ts'
import { data, dataHora, dataHoraParaApi, deCentavos, hojeIso, nomeCategoria, nomeForma, paraCentavos, reais } from '../services/formato.ts'
import type { ContaPagar, ContaPagarResumo, Pagina, PagamentoConta, TotaisPagar } from '../types/index.ts'

const FORMAS = ['DINHEIRO', 'PIX', 'DEBITO', 'CREDITO', 'BOLETO', 'TRANSFERENCIA']
const opcoesForma = FORMAS.map((f) => <option key={f} value={f}>{nomeForma[f]}</option>)
const opcoesCategoria = Object.entries(nomeCategoria).map(([k, n]) => <option key={k} value={k}>{n}</option>)

function SituacaoConta({ c }: { c: Pick<ContaPagarResumo, 'status' | 'vencida' | 'saldo' | 'valorOriginal'> }) {
  if (c.status === 'QUITADA') return <Selo tom="ok">Paga</Selo>
  if (c.status === 'CANCELADA') return <Selo>Cancelada</Selo>
  if (c.vencida) return <Selo tom="perigo">Vencida</Selo>
  return c.saldo < c.valorOriginal ? <Selo tom="info">Paga em parte</Selo> : <Selo tom="cobre">Em aberto</Selo>
}

export default function ContasPagar() {
  useTitulo('Contas a pagar')
  const qc = useQueryClient()
  const [busca, setBusca] = useState('')
  const [situacao, setSituacao] = useState('ABERTA')
  const [categoria, setCategoria] = useState('')
  const [de, setDe] = useState('')
  const [ate, setAte] = useState('')
  const [pagina, setPagina] = useState(0)
  const [nova, setNova] = useState(false)
  const [aberta, setAberta] = useState<number | null>(null)
  const termo = useAtrasado(busca)
  const totais = useQuery({ queryKey: ['contas', 'totais'], queryFn: () => api.get<TotaisPagar>('/contas-pagar/totais') })
  const q = useQuery({ queryKey: ['contas', termo, situacao, categoria, de, ate, pagina], queryFn: () => api.get<Pagina<ContaPagarResumo>>('/contas-pagar', { busca: termo, situacao, categoria, de, ate, pagina }), placeholderData: keepPreviousData })
  const filtrar = (f: (v: string) => void) => (v: string) => { f(v); setPagina(0) }
  return (
    <>
      <Cabecalho titulo="Contas a pagar e despesas" acoes={<Botao onClick={() => setNova(true)}><Plus className="size-5" aria-hidden />Lançar conta ou despesa</Botao>} />
      {totais.data && (
        <section aria-label="Totais" className="cartao mb-4 grid gap-5 p-5 sm:grid-cols-3">
          <Indicador rotulo="Em aberto" valor={reais(totais.data.emAberto)} />
          <Indicador rotulo="Vence em até 7 dias" valor={reais(totais.data.venceEm7Dias)} />
          <Indicador rotulo="Vencido" valor={reais(totais.data.vencido)} tom={totais.data.vencido > 0 ? 'perigo' : undefined} />
        </section>
      )}
      <div className="mb-4 flex flex-wrap gap-2">
        <Busca rotulo="Descrição ou fornecedor" valor={busca} aoMudar={filtrar(setBusca)} />
        <Selecao aria-label="Situação" className="w-auto!" value={situacao} onChange={(e) => filtrar(setSituacao)(e.target.value)}><option value="ABERTA">Em aberto</option><option value="VENCIDA">Vencidas</option><option value="QUITADA">Pagas</option><option value="CANCELADA">Canceladas</option><option value="">Todas</option></Selecao>
        <Selecao aria-label="Categoria" className="w-auto!" value={categoria} onChange={(e) => filtrar(setCategoria)(e.target.value)}><option value="">Todas as categorias</option>{opcoesCategoria}</Selecao>
        <span className="flex items-center gap-1.5"><Entrada type="date" aria-label="Vence de" className="w-auto!" value={de} onChange={(e) => filtrar(setDe)(e.target.value)} /><span className="text-suave">a</span><Entrada type="date" aria-label="Vence até" className="w-auto!" value={ate} onChange={(e) => filtrar(setAte)(e.target.value)} /></span>
      </div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhuma conta encontrada', texto: 'Lance boletos, aluguel, fornecedores e despesas do dia a dia.' }}>
          {(itens) => (
            <Tabela legenda="Contas a pagar" itens={itens} chave={(c) => c.id} colunas={[
              { titulo: 'Conta', principal: true, celula: (c) => <><button type="button" onClick={() => setAberta(c.id)} className="text-left font-semibold text-denim-700 hover:underline">{c.descricao}</button><span className="block text-sm text-suave">{[nomeCategoria[c.categoria], c.fornecedor].filter(Boolean).join(' · ')}</span></> },
              { titulo: 'Vencimento', celula: (c) => <span className="num">{data(c.vencimento)}</span> },
              { titulo: 'Situação', celula: (c) => <SituacaoConta c={c} /> },
              { titulo: 'Valor', direita: true, celula: (c) => reais(c.valorOriginal) },
              { titulo: 'Falta pagar', direita: true, celula: (c) => <strong>{reais(c.saldo)}</strong> },
              { titulo: 'Ações', direita: true, celula: (c) => <Botao variante="sutil" tamanho="pequeno" onClick={() => setAberta(c.id)}>{c.status === 'ABERTA' ? 'Pagar' : 'Ver'}</Botao> },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
      {nova && <FormularioConta aoFechar={() => setNova(false)} aoSalvar={() => { void qc.invalidateQueries(); setNova(false) }} />}
      {aberta !== null && <DetalheConta id={aberta} aoFechar={() => setAberta(null)} />}
    </>
  )
}

function FormularioConta({ conta, aoFechar, aoSalvar }: { conta?: ContaPagar; aoFechar: () => void; aoSalvar: () => void }) {
  const avisar = useAvisar()
  const [chave] = useChave()
  const f = useFormulario({ descricao: conta?.descricao ?? '', categoria: conta?.categoria ?? 'MERCADORIAS', vencimento: conta?.vencimento ?? hojeIso(), competencia: hojeIso(), observacao: conta?.observacao ?? '' })
  const [valor, setValor] = useState(0)
  const [fornecedor, setFornecedor] = useState(conta?.fornecedor ?? null)
  const [paga, setPaga] = useState(false)
  const [forma, setForma] = useState('PIX')
  const salvar = useMutation({
    mutationFn: () => {
      const { competencia, ...dados } = { ...f.dados, fornecedorId: fornecedor?.id ?? null }
      if (conta) return api.put(`/contas-pagar/${conta.id}`, dados)
      return api.post('/contas-pagar', { ...dados, competencia, valor: deCentavos(valor), pagamentoAVista: paga ? { forma, dataHora: dataHoraParaApi(f.dados.vencimento) } : null }, chave)
    },
    onSuccess: () => { avisar('ok', conta ? 'Conta atualizada.' : paga ? 'Despesa paga registrada.' : 'Conta lançada.'); aoSalvar() },
  })
  const erros = camposDe(salvar.error)
  return (
    <Modal titulo={conta ? 'Editar conta' : 'Lançar conta ou despesa'} aoFechar={aoFechar}>
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <Campo rotulo="Descrição" erro={erros.descricao} className="sm:col-span-2"><Entrada required autoFocus maxLength={160} {...f.texto('descricao')} /></Campo>
        {!conta && <Campo rotulo="Valor" erro={erros.valor}><EntradaMoeda centavos={valor} aoMudar={setValor} /></Campo>}
        <Campo rotulo="Categoria" erro={erros.categoria}><Selecao {...f.texto('categoria')}>{opcoesCategoria}</Selecao></Campo>
        <Campo rotulo="Fornecedor" className="sm:col-span-2"><SeletorFornecedor fornecedor={fornecedor} aoMudar={setFornecedor} /></Campo>
        {!conta && <Marcador className="sm:col-span-2" rotulo="Já foi paga (despesa à vista)" checked={paga} onChange={(e) => setPaga(e.target.checked)} />}
        <Campo rotulo={paga ? 'Data do pagamento' : 'Vencimento'} erro={erros.vencimento}><Entrada type="date" required max={paga ? hojeIso() : undefined} {...f.texto('vencimento')} /></Campo>
        {paga && <Campo rotulo="Forma de pagamento"><Selecao value={forma} onChange={(e) => setForma(e.target.value)}>{opcoesForma}</Selecao></Campo>}
        {!conta && <Campo rotulo="Data da despesa" ajuda="Define em que período a despesa é contada." erro={erros.competencia}><Entrada type="date" required {...f.texto('competencia')} /></Campo>}
        <Campo rotulo="Observação (opcional)" erro={erros.observacao} className="sm:col-span-2"><Area rows={2} maxLength={500} {...f.texto('observacao')} /></Campo>
        <div className="space-y-4 sm:col-span-2">
          {conta && <p className="text-sm text-suave">O valor não pode ser editado. Se estiver errado, cancele a conta e lance outra.</p>}
          <Alerta erro={salvar.error} />
          <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending} disabled={!conta && valor <= 0}>Salvar</Botao></div>
        </div>
      </form>
    </Modal>
  )
}

function DetalheConta({ id, aoFechar }: { id: number; aoFechar: () => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [editando, setEditando] = useState(false)
  const [cancelando, setCancelando] = useState(false)
  const [estornando, setEstornando] = useState<PagamentoConta | null>(null)
  const q = useQuery({ queryKey: ['conta', id], queryFn: () => api.get<ContaPagar>(`/contas-pagar/${id}`) })
  const pronto = (texto: string) => { void qc.invalidateQueries(); setCancelando(false); setEstornando(null); setEditando(false); avisar('ok', texto) }
  const cancelar = useMutation({ mutationFn: (motivo: string) => api.post(`/contas-pagar/${id}/cancelamento`, { motivo }), onSuccess: () => pronto('Conta cancelada.') })
  const estornar = useMutation({ mutationFn: (motivo: string) => api.post(`/contas-pagar/pagamentos/${estornando!.id}/estorno`, { motivo }), onSuccess: () => pronto('Pagamento estornado.') })
  const c = q.data
  if (editando && c) return <FormularioConta conta={c} aoFechar={() => setEditando(false)} aoSalvar={() => { void qc.invalidateQueries(); setEditando(false) }} />
  if (cancelando) return <ModalMotivo titulo="Cancelar conta" acao="Cancelar conta" explicacao="A conta sai dos totais, mas continua no histórico." ocupado={cancelar.isPending} erro={cancelar.error} aoFechar={() => setCancelando(false)} aoConfirmar={(m) => cancelar.mutate(m)} />
  if (estornando) return <ModalMotivo titulo="Estornar pagamento" acao="Estornar" explicacao={<>O valor de {reais(estornando.valor)} volta para o saldo da conta e entra no caixa hoje.</>} ocupado={estornar.isPending} erro={estornar.error} aoFechar={() => setEstornando(null)} aoConfirmar={(m) => estornar.mutate(m)} />
  return (
    <Modal titulo={c?.descricao ?? 'Conta'} aoFechar={aoFechar} largo>
      {q.isPending && <Carregando />}
      {q.isError && <ErroCarregar erro={q.error} tentar={() => void q.refetch()} />}
      {c && (
        <div className="space-y-5">
          <dl className="grid gap-x-8 sm:grid-cols-2">
            <Par rotulo="Situação"><SituacaoConta c={c} /></Par><Par rotulo="Categoria">{nomeCategoria[c.categoria]}</Par>
            <Par rotulo="Vencimento">{data(c.vencimento)}</Par><Par rotulo="Data da despesa">{data(c.competencia)}</Par>
            <Par rotulo="Valor">{reais(c.valorOriginal)}</Par><Par rotulo="Falta pagar"><strong>{reais(c.saldo)}</strong></Par>
            {c.fornecedor && <Par rotulo="Fornecedor">{c.fornecedor.nome}</Par>}
          </dl>
          {c.observacao && <p className="text-suave">{c.observacao}</p>}
          {c.motivoCancelamento && <p className="text-perigo">Cancelada: {c.motivoCancelamento}</p>}
          {c.status === 'ABERTA' && <Pagar key={c.saldo} conta={c} aoPagar={() => pronto('Pagamento registrado.')} />}
          {c.pagamentos.length > 0 && (
            <div>
              <h3 className="mb-1 font-semibold">Pagamentos</h3>
              <Tabela legenda="Pagamentos da conta" itens={c.pagamentos} chave={(p) => p.id} colunas={[
                { titulo: 'Data', principal: true, celula: (p) => <>{dataHora(p.dataHora)} {p.natureza === 'ESTORNO' ? <Selo tom="aviso">Estorno</Selo> : p.estornado && <Selo tom="aviso">Estornado</Selo>}</> },
                { titulo: 'Forma', celula: (p) => nomeForma[p.forma] },
                { titulo: 'Observação', celula: (p) => p.observacao },
                { titulo: 'Valor', direita: true, celula: (p) => (p.natureza === 'ESTORNO' ? `− ${reais(p.valor)}` : reais(p.valor)) },
                { titulo: 'Ações', direita: true, celula: (p) => p.natureza === 'PAGAMENTO' && !p.estornado && <Botao variante="sutil" tamanho="pequeno" onClick={() => { estornar.reset(); setEstornando(p) }}><Undo2 className="size-4" aria-hidden />Estornar</Botao> },
              ]} />
            </div>
          )}
          <div className="flex flex-wrap justify-end gap-2">
            {c.status === 'ABERTA' && c.saldo === c.valorOriginal && <Botao variante="perigo" onClick={() => { cancelar.reset(); setCancelando(true) }}>Cancelar conta</Botao>}
            {c.status !== 'CANCELADA' && <Botao variante="contorno" onClick={() => setEditando(true)}>Editar</Botao>}
            <Botao variante="contorno" onClick={aoFechar}>Fechar</Botao>
          </div>
        </div>
      )}
    </Modal>
  )
}

function Pagar({ conta, aoPagar }: { conta: ContaPagar; aoPagar: () => void }) {
  const [chave] = useChave()
  const saldo = paraCentavos(conta.saldo)
  const [valor, setValor] = useState(saldo)
  const [forma, setForma] = useState('PIX')
  const [dia, setDia] = useState<string | null>(null)
  const pagar = useMutation({ mutationFn: () => api.post(`/contas-pagar/${conta.id}/pagamentos`, { valor: deCentavos(valor), forma, dataHora: dataHoraParaApi(dia) }, chave), onSuccess: aoPagar })
  return (
    <form className="rounded-xl bg-tela p-4" onSubmit={(e) => { e.preventDefault(); pagar.mutate() }}>
      <div className="grid items-end gap-3 sm:grid-cols-4">
        <Campo rotulo="Valor a pagar" erro={camposDe(pagar.error).valor}><EntradaMoeda centavos={valor} aoMudar={setValor} aria-invalid={valor > saldo} /></Campo>
        <Campo rotulo="Forma"><Selecao value={forma} onChange={(e) => setForma(e.target.value)}>{opcoesForma}</Selecao></Campo>
        <Campo rotulo="Data"><Entrada type="date" max={hojeIso()} value={dia ?? hojeIso()} onChange={(e) => setDia(e.target.value || null)} /></Campo>
        <Botao type="submit" ocupado={pagar.isPending} disabled={valor <= 0 || valor > saldo}>Pagar</Botao>
      </div>
      <div className="mt-2"><Alerta erro={pagar.error} /></div>
    </form>
  )
}
