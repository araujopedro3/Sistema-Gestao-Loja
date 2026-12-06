import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Barcode, Minus, PackagePlus, Pencil, Plus, Split, Trash2, Undo2 } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import CadastroRapidoProduto, { ModalPreco } from '../components/CadastroRapidoProduto.tsx'
import { Alerta, Vazio } from '../components/estados.tsx'
import FormularioCliente from '../components/FormularioCliente.tsx'
import { Area, Botao, Campo, Entrada, EntradaInteiro, EntradaMoeda } from '../components/formulario.tsx'
import { SeletorCliente, SeletorProduto } from '../components/Seletor.tsx'
import { Abas, Cabecalho, Foto } from '../components/visual.tsx'
import { novaChave, useTitulo } from '../hooks/util.ts'
import { api, ApiErro, camposDe } from '../services/api.ts'
import { atualizarItens, somarItens, type ItemCarrinho, type LinhaPagamento } from '../services/carrinho.ts'
import { data, dataHoraParaApi, deCentavos, hojeIso, momentoLocal, nomeForma, paraCentavos, reaisDeCentavos } from '../services/formato.ts'
import { calcularTroco, FORMAS_AVISTA, formaDoCredito, MAX_PARCELAS, montarPagamentos, preverParcelas, somarMeses, type TipoVenda } from '../services/pdv.ts'
import { atualizarCatalogo, catalogoLocal, executar, fila, MENSAGEM_GUARDADA, useConexao } from '../services/offline/index.ts'
import { guardarRascunho, lerRascunho, limparRascunho } from '../services/rascunho.ts'
import type { VariacaoVendavel, Venda } from '../types/index.ts'

const PAGAMENTO_INICIAL: LinhaPagamento[] = [{ forma: 'DINHEIRO', centavos: 0 }]
const TIPOS = [['AVISTA', 'À vista'], ['FIADO', 'Fiado'], ['PARCELADO', 'Parcelado']] as const
const daquiA30Dias = () => somarMeses(hojeIso(), 1)

export default function NovaVenda() {
  useTitulo('Nova venda')
  const navegar = useNavigate()
  const qc = useQueryClient()
  const avisar = useAvisar()
  // O rascunho (com a chave de idempotência) sobrevive a navegação, recarga e sessão expirada.
  const [inicial] = useState(lerRascunho)
  const [chave, setChave] = useState(() => inicial?.chave ?? novaChave())
  const [recuperado, setRecuperado] = useState(!!inicial)
  const busca = useRef<HTMLInputElement>(null)
  const [itens, setItens] = useState<ItemCarrinho[]>(inicial?.itens ?? [])
  const [cliente, setCliente] = useState<{ id: number; nome: string } | null>(inicial?.cliente ?? null)
  const [desconto, setDesconto] = useState(inicial?.desconto ?? 0)
  const [tipo, setTipo] = useState<TipoVenda>(inicial?.tipo ?? 'AVISTA')
  const [pagamentos, setPagamentos] = useState<LinhaPagamento[]>(inicial?.pagamentos ?? PAGAMENTO_INICIAL)
  const [entradas, setEntradas] = useState<LinhaPagamento[]>(inicial?.entradas ?? [])
  const [parcelas, setParcelas] = useState<number | null>(inicial?.parcelas ?? 2)
  const [primeiroVencimento, setPrimeiroVencimento] = useState(inicial?.primeiroVencimento ?? daquiA30Dias())
  const [entregue, setEntregue] = useState(inicial?.entregue ?? 0)
  const [vencimento, setVencimento] = useState(inicial?.vencimento ?? '')
  const [dia, setDia] = useState<string | null>(inicial?.dia ?? null)
  const [observacao, setObservacao] = useState(inicial?.observacao ?? '')
  const [detalhes, setDetalhes] = useState(false)
  const [cadastrando, setCadastrando] = useState<'cliente' | 'produto' | null>(null)
  const [editandoPreco, setEditandoPreco] = useState<ItemCarrinho | null>(null)

  const subtotal = somarItens(itens)
  const total = subtotal - desconto
  const linhas = useMemo(() => montarPagamentos(tipo, pagamentos, entradas, total), [tipo, pagamentos, entradas, total])
  const credito = formaDoCredito(tipo)
  const aPrazo = credito ? (linhas.at(-1)?.centavos ?? 0) : 0
  const emDinheiro = linhas.filter((l) => l.forma === 'DINHEIRO').reduce((s, l) => s + l.centavos, 0)
  const { troco, falta } = calcularTroco(entregue, emDinheiro)
  const previsao = tipo === 'PARCELADO' ? preverParcelas(aPrazo, parcelas ?? 0, primeiroVencimento) : []
  const pecas = itens.reduce((n, i) => n + (i.quantidade ?? 0), 0)
  const { online } = useConexao()
  // Sem conexão o servidor não confere o limite na hora: confere aqui com a cópia local + vendas a prazo ainda na fila.
  const limiteLocal = !online && credito && cliente ? catalogoLocal()?.clientes.find((c) => c.id === cliente.id) : undefined
  const disponivelLocal = limiteLocal && limiteLocal.limiteFiado !== null
    ? paraCentavos(limiteLocal.limiteFiado) - paraCentavos(limiteLocal.saldoDevedor) - fila.creditoPendente(limiteLocal.id) : null
  const hojeOuVenda = dia ?? hojeIso()

  const pendencia =
    itens.length === 0 ? 'Adicione ao menos um produto.'
    : itens.some((i) => !i.quantidade || i.quantidade < 1) ? 'Informe a quantidade de todos os itens.'
    : itens.some((i) => i.quantidade! > i.estoque) ? 'Há itens acima do estoque disponível.'
    : itens.some((i) => i.desconto > i.preco * i.quantidade!) || total < 0 ? 'O desconto é maior que o valor.'
    : tipo === 'AVISTA' && total > 0 && linhas.some((l) => l.centavos <= 0) ? 'Confira os valores dos pagamentos.'
    : credito && entradas.some((e) => e.centavos <= 0) ? 'Informe o valor da entrada ou remova-a.'
    : credito && aPrazo <= 0 ? 'A entrada cobre o total: use “À vista”.'
    : credito && !cliente ? `Selecione o cliente para vender ${tipo === 'FIADO' ? 'fiado' : 'parcelado'}.`
    : tipo === 'PARCELADO' && previsao.length === 0 ? `Informe de 1 a ${MAX_PARCELAS} parcelas e o primeiro vencimento.`
    : tipo === 'PARCELADO' && primeiroVencimento < hojeOuVenda ? 'O primeiro vencimento não pode ser anterior à data da venda.'
    : falta > 0 ? `O valor entregue não cobre o dinheiro: faltam ${reaisDeCentavos(falta)}.`
    : disponivelLocal !== null && aPrazo > disponivelLocal ? `Passa do limite de fiado do cliente (disponível: ${reaisDeCentavos(Math.max(0, disponivelLocal))}).`
    : null

  const confirmar = useMutation({
    mutationFn: () => executar<Venda>({ id: chave, tipo: 'VENDA', caminho: '/vendas', resumo: `Venda de ${reaisDeCentavos(total)} · ${pecas} ${pecas === 1 ? 'peça' : 'peças'}${cliente ? ` · ${cliente.nome}` : ''}`, corpo: {
      clienteId: cliente?.id ?? null,
      dataVenda: dataHoraParaApi(dia),
      itens: itens.map((i) => ({
        variacaoId: i.id, quantidade: i.quantidade, desconto: deCentavos(i.desconto),
        precoUnitario: !i.bonificacao && i.precoTabela !== undefined && i.precoTabela !== i.preco ? deCentavos(i.preco) : null,
        bonificacao: i.bonificacao ? true : null,
        precoVisto: deCentavos(i.precoTabela ?? i.preco),
      })),
      desconto: deCentavos(desconto),
      pagamentos: total === 0 ? [] : linhas.map((l) => ({ forma: l.forma, valor: deCentavos(l.centavos) })),
      vencimentoFiado: tipo === 'FIADO' && vencimento ? vencimento : null,
      parcelamento: tipo === 'PARCELADO' ? { quantidade: parcelas, primeiroVencimento } : null,
      valorEntregue: emDinheiro > 0 && entregue > 0 ? deCentavos(entregue) : null,
      registradoNoCaixaEm: momentoLocal(),
      observacao: observacao || null,
    } }),
    onSuccess: (r) => {
      limparRascunho()
      void qc.invalidateQueries()
      if (r.estado === 'pendente') {
        // Sem conexão: a venda está gravada na fila deste computador; o caixa já pode atender o próximo.
        avisar('ok', `Venda de ${reaisDeCentavos(total)} guardada. ${MENSAGEM_GUARDADA}`)
        descartar()
        return
      }
      avisar('ok', `Venda nº ${r.resposta.id} confirmada.`)
      navegar(`/vendas/${r.resposta.id}`, { replace: true, state: { recemConfirmada: true } })
    },
    onError: (e) => {
      if (e instanceof ApiErro && e.status === 401) qc.setQueryData(['eu'], null)
      else if (e instanceof ApiErro && e.status === 422) void conferirItens()
    },
  })
  const ocupado = confirmar.isPending

  /** Após uma recusa, busca preço e estoque atuais: o cadastro pode ter mudado com a tela aberta. */
  async function conferirItens() {
    try {
      const listas = await Promise.all(itens.map((i) => api.get<VariacaoVendavel[]>('/variacoes', { busca: i.sku })))
      const atuais = listas.flat()
      if (itens.some((i) => { const v = atuais.find((a) => a.id === i.id); return v && paraCentavos(v.precoVenda) !== (i.precoTabela ?? i.preco) })) avisar('erro', 'O preço de um ou mais produtos mudou. Confira o novo total.')
      setItens((l) => atualizarItens(l, atuais))
    } catch {
      // a recusa original já está visível; a conferência é só um auxílio
    }
  }

  function descartar() {
    limparRascunho()
    setChave(novaChave())
    setItens([]); setCliente(null); setDesconto(0); setTipo('AVISTA'); setPagamentos(PAGAMENTO_INICIAL); setEntradas([]); setParcelas(2)
    setPrimeiroVencimento(daquiA30Dias()); setEntregue(0); setVencimento(''); setDia(null); setObservacao('')
    setRecuperado(false)
    confirmar.reset()
    busca.current?.focus()
  }

  const enviar = () => { if (!pendencia && !ocupado) confirmar.mutate() }

  // Cópia local de produtos e clientes para vender se o sistema parar de responder.
  useEffect(() => { void atualizarCatalogo() }, [])
  // Rascunho recuperado cuja venda já foi registrada/guardada (ex.: a página recarregou durante o envio): não reaproveitar.
  useEffect(() => {
    if (!inicial) return
    void fila.evento(inicial.chave).then((e) => {
      if (!e || e.status === 'descartado') return
      avisar('ok', e.status === 'enviado' ? 'A venda em andamento já tinha sido confirmada. Confira em Vendas.' : 'A venda em andamento já está guardada na fila de envio. Confira em Sincronização.')
      descartar()
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // Atalhos: F3 (ou F2) busca, Enter adiciona (na busca), F9 (ou Ctrl+Enter) finaliza.
  const enviarRef = useRef(enviar)
  enviarRef.current = enviar
  useEffect(() => {
    const ouvir = (e: KeyboardEvent) => {
      if (document.querySelector('dialog[open]')) return
      if (e.key === 'F3' || e.key === 'F2') { e.preventDefault(); busca.current?.focus() }
      if (e.key === 'F9' || (e.key === 'Enter' && e.ctrlKey)) { e.preventDefault(); enviarRef.current() }
    }
    window.addEventListener('keydown', ouvir)
    return () => window.removeEventListener('keydown', ouvir)
  }, [])
  useEffect(() => {
    if (confirmar.isSuccess) return
    if (itens.length === 0 && !cliente) limparRascunho()
    else guardarRascunho({ chave, itens, cliente, desconto, pagamentos, vencimento, dia, observacao, tipo, entradas, parcelas: parcelas ?? 2, primeiroVencimento, entregue })
  }, [chave, itens, cliente, desconto, pagamentos, vencimento, dia, observacao, tipo, entradas, parcelas, primeiroVencimento, entregue, confirmar.isSuccess])

  function adicionar(v: VariacaoVendavel) {
    const noCarrinho = itens.find((i) => i.id === v.id)?.quantidade ?? 0
    if (v.estoqueAtual <= noCarrinho) {
      avisar('erro', v.estoqueAtual === 0 ? `${v.produtoNome} está sem estoque.` : `Só há ${v.estoqueAtual} de ${v.produtoNome} em estoque.`)
      busca.current?.focus()
      return
    }
    setItens((l) => l.some((i) => i.id === v.id)
      ? l.map((i) => (i.id === v.id ? { ...i, quantidade: (i.quantidade ?? 0) + 1, estoque: v.estoqueAtual, ...(i.precoTabela === undefined ? { preco: paraCentavos(v.precoVenda) } : { precoTabela: paraCentavos(v.precoVenda) }) } : i))
      : [...l, { id: v.id, nome: v.produtoNome, descricao: v.descricao, sku: v.sku, imagem: v.imagem, preco: paraCentavos(v.precoVenda), estoque: v.estoqueAtual, quantidade: 1, desconto: 0 }])
    busca.current?.focus()
  }
  const alterar = (id: number, m: Partial<ItemCarrinho>) => setItens((l) => l.map((i) => (i.id === id ? { ...i, ...m } : i)))
  function mudarPreco(i: ItemCarrinho, centavos: number) {
    const tabela = i.precoTabela ?? i.preco
    alterar(i.id, centavos === tabela ? { preco: tabela, precoTabela: undefined, bonificacao: undefined } : { preco: centavos, precoTabela: tabela, bonificacao: undefined })
    setEditandoPreco(null)
  }
  function bonificar(i: ItemCarrinho) {
    alterar(i.id, { preco: 0, precoTabela: i.precoTabela ?? i.preco, desconto: 0, bonificacao: true })
    setEditandoPreco(null)
  }
  const mudarPagamento = (n: number, m: Partial<LinhaPagamento>) => setPagamentos((l) => l.map((p, i) => (i === n ? { ...p, ...m } : p)))
  function dividir() {
    const livre = FORMAS_AVISTA.find((f) => !pagamentos.some((p) => p.forma === f)) ?? 'PIX'
    setPagamentos((l) => [...l.slice(0, -1), { ...l.at(-1)!, centavos: Math.floor((linhas.at(-1)?.centavos ?? 0) / 2) }, { forma: livre, centavos: 0 }])
  }
  function mudarTipo(t: TipoVenda) {
    setTipo(t)
    if (t === 'AVISTA') setEntradas([])
    else setPagamentos(PAGAMENTO_INICIAL)
  }

  const botaoForma = (ativa: boolean) => `min-h-10 rounded-lg border text-[0.8rem] font-semibold disabled:opacity-40 ${ativa ? 'border-denim-900 bg-denim-900 text-white' : 'border-[#b9c2d3] text-denim-900 hover:bg-denim-50'}`

  return (
    <>
      <Cabecalho titulo="Nova venda" descricao={<span className="hidden sm:inline">F3 busca · Enter adiciona · F9 finaliza</span>}
        acoes={itens.length > 0 && <Botao variante="sutil" onClick={() => { if (window.confirm('Descartar os itens desta venda?')) descartar() }}><Undo2 className="size-4" aria-hidden />Começar de novo</Botao>} />
      {recuperado && itens.length > 0 && <p role="status" className="mb-4 rounded-lg bg-denim-100 px-4 py-2.5 text-denim-800">Recuperamos a venda que estava em andamento.</p>}
      <div className="grid items-start gap-5 lg:grid-cols-[1fr_23rem]">
        <div className="space-y-4">
          <div className="flex items-start gap-2">
            <div className="min-w-0 flex-1"><SeletorProduto aoEscolher={adicionar} refEntrada={busca} autoFocus icone={<Barcode className="size-5" aria-hidden />} /></div>
            <Botao variante="contorno" className="min-h-11" onClick={() => setCadastrando('produto')} title="Cadastrar produto sem sair da venda"><PackagePlus className="size-5" aria-hidden /><span className="hidden sm:inline">Novo produto</span><span className="sr-only sm:hidden">Novo produto</span></Botao>
          </div>
          <section className="cartao" aria-label="Itens da venda">
            {itens.length === 0 ? <Vazio titulo="Nenhum item ainda" texto="Busque pelo nome, cor, tamanho ou SKU. Com leitor de código de barras, basta bipar a etiqueta." /> : (
              <ul>
                {itens.map((i) => {
                  const excede = (i.quantidade ?? 0) > i.estoque
                  const alterado = i.precoTabela !== undefined && i.precoTabela !== i.preco
                  return (
                    <li key={i.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-borda px-4 py-3 last:border-0">
                      <Foto url={i.imagem} nome="" />
                      <div className="min-w-40 flex-1">
                        <p className="font-semibold">{i.nome}</p>
                        <p className="text-sm text-suave">{[i.descricao, i.sku].filter(Boolean).join(' · ')}</p>
                        <button type="button" onClick={() => setEditandoPreco(i)} aria-label={`Alterar preço de ${i.nome}`}
                          className="mt-0.5 inline-flex items-center gap-1 rounded px-1 -mx-1 text-sm font-semibold text-denim-700 hover:bg-denim-50">
                          {reaisDeCentavos(i.preco)} cada<Pencil className="size-3.5" aria-hidden />
                        </button>
                        {i.bonificacao ? <span className="ml-2 rounded-full bg-linha-100 px-2 text-sm font-semibold text-linha-700">Bonificação (tabela {reaisDeCentavos(i.precoTabela!)})</span>
                          : alterado && <span className="ml-2 text-sm text-linha-700">preço alterado (tabela {reaisDeCentavos(i.precoTabela!)})</span>}
                        {excede && <p className="text-sm font-semibold text-perigo">Só há {i.estoque} em estoque</p>}
                      </div>
                      <div className="flex items-center gap-1" role="group" aria-label={`Quantidade de ${i.nome}`}>
                        <Botao variante="contorno" tamanho="pequeno" className="px-2!" aria-label="Diminuir" disabled={(i.quantidade ?? 0) <= 1} onClick={() => alterar(i.id, { quantidade: (i.quantidade ?? 1) - 1 })}><Minus className="size-4" /></Botao>
                        <EntradaInteiro aria-label="Quantidade" className="min-h-9! w-14! px-1! py-1! text-center!" valor={i.quantidade} aoMudar={(q) => alterar(i.id, { quantidade: q })} aria-invalid={excede} />
                        <Botao variante="contorno" tamanho="pequeno" className="px-2!" aria-label="Aumentar" disabled={(i.quantidade ?? 0) >= i.estoque} onClick={() => alterar(i.id, { quantidade: (i.quantidade ?? 0) + 1 })}><Plus className="size-4" /></Botao>
                      </div>
                      {!i.bonificacao && <label className="flex items-center gap-2 text-sm text-suave">Desconto<span className="block w-28"><EntradaMoeda className="min-h-9! py-1!" aria-label={`Desconto em ${i.nome}`} centavos={i.desconto} aoMudar={(d) => alterar(i.id, { desconto: d })} /></span></label>}
                      <p className="num ml-auto w-24 text-right font-semibold">{reaisDeCentavos(i.preco * (i.quantidade ?? 0) - i.desconto)}</p>
                      <button type="button" aria-label={`Remover ${i.nome}`} onClick={() => setItens((l) => l.filter((x) => x.id !== i.id))} className="rounded-lg p-2 text-suave hover:bg-perigo-fundo hover:text-perigo"><Trash2 className="size-4.5" /></button>
                    </li>
                  )
                })}
              </ul>
            )}
          </section>
        </div>

        <section aria-label="Pagamento" className="cartao space-y-4 p-5 lg:sticky lg:top-6">
          <Abas rotulo="Tipo de venda" abas={TIPOS} atual={tipo} aoMudar={mudarTipo} />
          <Campo rotulo={credito ? 'Cliente' : 'Cliente (opcional)'} erro={credito && !cliente ? `Obrigatório para venda ${tipo === 'FIADO' ? 'fiado' : 'parcelada'}.` : undefined}>
            <SeletorCliente cliente={cliente} aoMudar={setCliente} aoCadastrar={() => setCadastrando('cliente')} />
          </Campo>

          <div className="costura-clara" aria-hidden />
          <dl className="num space-y-1.5">
            <div className="flex justify-between"><dt className="text-suave">{pecas} {pecas === 1 ? 'peça' : 'peças'}</dt><dd>{reaisDeCentavos(subtotal)}</dd></div>
            <div className="flex items-center justify-between gap-4"><dt><label htmlFor="desconto-venda" className="text-suave">Desconto na venda</label></dt><dd className="w-32"><EntradaMoeda id="desconto-venda" className="min-h-9! py-1!" centavos={desconto} aoMudar={setDesconto} /></dd></div>
            <div className="flex items-baseline justify-between pt-1"><dt className="text-lg font-semibold">Total</dt><dd className="font-titulo text-3xl font-bold" data-testid="total">{reaisDeCentavos(total)}</dd></div>
          </dl>
          <div className="costura" aria-hidden />

          {tipo === 'AVISTA' ? (
            <fieldset className="space-y-3">
              <legend className="mb-1 text-sm font-semibold text-denim-900">Forma de pagamento</legend>
              {linhas.map((l, n) => {
                const ultima = n === linhas.length - 1
                return (
                  <div key={n} className="space-y-2">
                    <div className="grid grid-cols-4 gap-1" role="group" aria-label={linhas.length > 1 ? `Pagamento ${n + 1}` : 'Forma'}>
                      {FORMAS_AVISTA.map((f) => (
                        <button key={f} type="button" aria-pressed={l.forma === f} disabled={l.forma !== f && linhas.some((x) => x.forma === f)} onClick={() => mudarPagamento(n, { forma: f })} className={botaoForma(l.forma === f)}>{nomeForma[f]}</button>
                      ))}
                    </div>
                    {linhas.length > 1 && (
                      <div className="flex items-center gap-2">
                        <span className="flex-1"><EntradaMoeda aria-label={`Valor em ${nomeForma[l.forma]}`} centavos={Math.max(0, l.centavos)} disabled={ultima} aria-invalid={l.centavos <= 0} aoMudar={(c) => mudarPagamento(n, { centavos: c })} /></span>
                        <button type="button" aria-label={`Remover pagamento em ${nomeForma[l.forma]}`} onClick={() => setPagamentos((p) => p.filter((_, i) => i !== n))} className="rounded-lg p-2 text-suave hover:bg-perigo-fundo hover:text-perigo"><Trash2 className="size-4.5" /></button>
                      </div>
                    )}
                  </div>
                )
              })}
              {linhas.length < 4 && total > 0 && <Botao variante="sutil" tamanho="pequeno" onClick={dividir}><Split className="size-4" aria-hidden />Dividir em mais uma forma</Botao>}
            </fieldset>
          ) : (
            <fieldset className="space-y-3">
              <legend className="mb-1 text-sm font-semibold text-denim-900">Entrada (opcional)</legend>
              {entradas.map((l, n) => (
                <div key={n} className="space-y-2">
                  <div className="grid grid-cols-4 gap-1" role="group" aria-label={`Entrada ${n + 1}`}>
                    {FORMAS_AVISTA.map((f) => (
                      <button key={f} type="button" aria-pressed={l.forma === f} disabled={l.forma !== f && entradas.some((x) => x.forma === f)} onClick={() => setEntradas((e) => e.map((x, i) => (i === n ? { ...x, forma: f } : x)))} className={botaoForma(l.forma === f)}>{nomeForma[f]}</button>
                    ))}
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="flex-1"><EntradaMoeda aria-label={`Entrada em ${nomeForma[l.forma]}`} centavos={l.centavos} aria-invalid={l.centavos <= 0} aoMudar={(c) => setEntradas((e) => e.map((x, i) => (i === n ? { ...x, centavos: c } : x)))} /></span>
                    <button type="button" aria-label={`Remover entrada em ${nomeForma[l.forma]}`} onClick={() => setEntradas((e) => e.filter((_, i) => i !== n))} className="rounded-lg p-2 text-suave hover:bg-perigo-fundo hover:text-perigo"><Trash2 className="size-4.5" /></button>
                  </div>
                </div>
              ))}
              {entradas.length < 3 && total > 0 && <Botao variante="sutil" tamanho="pequeno" onClick={() => setEntradas((e) => [...e, { forma: FORMAS_AVISTA.find((f) => !e.some((x) => x.forma === f)) ?? 'PIX', centavos: 0 }])}><Plus className="size-4" aria-hidden />Adicionar entrada</Botao>}
              <p className="num flex justify-between rounded-lg bg-denim-50 px-3 py-2 font-semibold"><span>{tipo === 'FIADO' ? 'Fica no fiado' : 'Parcelado'}</span><span data-testid="a-prazo">{reaisDeCentavos(Math.max(0, aPrazo))}</span></p>
            </fieldset>
          )}

          {emDinheiro > 0 && (
            <div className="rounded-lg bg-tela p-3">
              <Campo rotulo="Valor entregue em dinheiro (opcional)"><EntradaMoeda centavos={entregue} aoMudar={setEntregue} /></Campo>
              {entregue > 0 && <p className="num mt-2 flex justify-between font-semibold" data-testid="troco">{falta === 0 ? <><span>Troco</span><span>{reaisDeCentavos(troco)}</span></> : <><span className="text-perigo">Falta</span><span className="text-perigo">{reaisDeCentavos(falta)}</span></>}</p>}
            </div>
          )}
          {tipo === 'FIADO' && <Campo rotulo="Vencimento combinado (opcional)" ajuda="Sem data, a dívida nunca aparece como atrasada."><Entrada type="date" min={hojeOuVenda} value={vencimento} onChange={(e) => setVencimento(e.target.value)} /></Campo>}
          {tipo === 'PARCELADO' && (
            <div className="space-y-3 rounded-lg bg-tela p-3">
              <div className="grid grid-cols-2 gap-3">
                <Campo rotulo="Parcelas" ajuda="Sem juros"><EntradaInteiro valor={parcelas} aoMudar={setParcelas} aria-invalid={!parcelas || parcelas < 1 || parcelas > MAX_PARCELAS} /></Campo>
                <Campo rotulo="1º vencimento"><Entrada type="date" min={hojeOuVenda} value={primeiroVencimento} onChange={(e) => setPrimeiroVencimento(e.target.value)} /></Campo>
              </div>
              {previsao.length > 0 && (
                <ol className="num max-h-40 space-y-0.5 overflow-auto text-sm" aria-label="Parcelas previstas">
                  {previsao.map((p) => <li key={p.numero} className="flex justify-between"><span className="text-suave">{p.numero}ª · {data(p.vencimento)}</span><span>{reaisDeCentavos(p.centavos)}</span></li>)}
                </ol>
              )}
            </div>
          )}

          <details open={detalhes} onToggle={(e) => setDetalhes(e.currentTarget.open)}>
            <summary className="text-sm font-semibold text-denim-700">Data e observação</summary>
            <div className="mt-3 space-y-3">
              <Campo rotulo="Data da venda"><Entrada type="date" max={hojeIso()} value={dia ?? hojeIso()} onChange={(e) => setDia(e.target.value || null)} /></Campo>
              <Campo rotulo="Observação" erro={camposDe(confirmar.error).observacao}><Area rows={2} maxLength={500} value={observacao} onChange={(e) => setObservacao(e.target.value)} /></Campo>
            </div>
          </details>

          <Alerta erro={confirmar.error} />
          <Botao variante="destaque" tamanho="grande" className="w-full" ocupado={ocupado} disabled={pendencia !== null} onClick={enviar}>Confirmar venda <span className="text-sm font-normal opacity-80">(F9)</span></Botao>
          {pendencia && itens.length > 0 && <p className="text-center text-sm text-suave" role="status">{pendencia}</p>}
        </section>
      </div>
      {cadastrando === 'cliente' && <FormularioCliente aoFechar={() => setCadastrando(null)} aoSalvar={(c) => { setCliente({ id: c.id, nome: c.nome }); setCadastrando(null) }} />}
      {cadastrando === 'produto' && <CadastroRapidoProduto aoFechar={() => setCadastrando(null)} aoCriar={(v) => { setCadastrando(null); adicionar(v) }} />}
      {editandoPreco && <ModalPreco nome={editandoPreco.nome} tabela={editandoPreco.precoTabela ?? editandoPreco.preco} atual={editandoPreco.preco} bonificado={editandoPreco.bonificacao} aoFechar={() => setEditandoPreco(null)} aoConfirmar={(c) => mudarPreco(editandoPreco, c)} aoBonificar={() => bonificar(editandoPreco)} />}
    </>
  )
}
