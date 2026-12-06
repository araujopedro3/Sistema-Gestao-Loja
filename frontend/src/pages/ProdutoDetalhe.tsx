import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeftRight, ImagePlus, Pencil, Plus, Star, Trash2 } from 'lucide-react'
import { useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import { Alerta, Carregando, ErroCarregar } from '../components/estados.tsx'
import { Area, Botao, Campo, Entrada, EntradaInteiro, EntradaMoeda, Marcador, useFormulario } from '../components/formulario.tsx'
import Modal from '../components/Modal.tsx'
import ModalMovimentacao from '../components/ModalMovimentacao.tsx'
import SelecaoClassificacao, { valorFinal } from '../components/SelecaoClassificacao.tsx'
import { Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Selo } from '../components/visual.tsx'
import { useLoja } from '../hooks/sessao.ts'
import { useChave, useTitulo } from '../hooks/util.ts'
import { api, camposDe, mensagemDe } from '../services/api.ts'
import { deCentavos, paraCentavos, reais } from '../services/formato.ts'
import { prepararFoto } from '../services/imagem.ts'
import type { Imagem, Produto, Variacao } from '../types/index.ts'
import { useCategorias, useMarcas } from './Produtos.tsx'

export default function ProdutoDetalhe() {
  const { id } = useParams()
  const qc = useQueryClient()
  const categorias = useCategorias()
  const marcas = useMarcas()
  const q = useQuery({ queryKey: ['produto', id], queryFn: () => api.get<Produto>(`/produtos/${id}`) })
  useTitulo(q.data?.nome ?? 'Produto')
  const [editando, setEditando] = useState(false)
  const [variacao, setVariacao] = useState<Variacao | 'nova' | null>(null)
  const [movimentando, setMovimentando] = useState<Variacao | null>(null)
  if (q.isPending) return <Cartao><Carregando /></Cartao>
  if (q.isError) return <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>
  const p = q.data
  const nomeDe = (l: { id: number; nome: string }[] | undefined, x: number | null) => l?.find((c) => c.id === x)?.nome
  const atualizar = () => { void qc.invalidateQueries(); setEditando(false); setVariacao(null); setMovimentando(null) }
  return (
    <>
      <Cabecalho titulo={<span className="flex flex-wrap items-center gap-3">{p.nome}{!p.ativo && <Selo>Inativo</Selo>}</span>} descricao={[nomeDe(categorias.data, p.categoriaId), nomeDe(marcas.data, p.marcaId)].filter(Boolean).join(' · ') || undefined}
        acoes={<><Botao variante="contorno" onClick={() => setEditando(true)}><Pencil className="size-4" aria-hidden />Editar</Botao>{p.possuiVariacoes && <Botao onClick={() => setVariacao('nova')}><Plus className="size-5" aria-hidden />Nova variação</Botao>}</>} />
      <div className="space-y-5">
        {p.descricao && <p className="max-w-prose whitespace-pre-line text-suave">{p.descricao}</p>}
        <Cartao titulo={p.possuiVariacoes ? 'Variações' : 'Preço e estoque'}>
          <Tabela legenda="Variações do produto" itens={p.variacoes} chave={(v) => v.id} colunas={[
            { titulo: p.possuiVariacoes ? 'Variação' : 'Item', principal: true, celula: (v) => <><span className="font-semibold">{v.descricao || p.nome}</span><span className="block text-sm text-suave">{v.sku}</span></> },
            { titulo: 'Custo', direita: true, celula: (v) => reais(v.custo) },
            { titulo: 'Preço', direita: true, celula: (v) => <strong>{reais(v.precoVenda)}</strong> },
            { titulo: 'Estoque', direita: true, celula: (v) => <span className="inline-flex items-center gap-2">{v.ativo && v.estoqueAtual <= v.estoqueMinimo && <Selo tom={v.estoqueAtual === 0 ? 'perigo' : 'aviso'}>{v.estoqueAtual === 0 ? 'Zerado' : 'Baixo'}</Selo>}{v.estoqueAtual}</span> },
            { titulo: 'Mínimo', direita: true, celula: (v) => v.estoqueMinimo },
            { titulo: 'Situação', celula: (v) => (v.ativo ? <Selo tom="ok">Ativa</Selo> : <Selo>Inativa</Selo>) },
            { titulo: 'Ações', direita: true, celula: (v) => <span className="inline-flex gap-1"><Botao variante="sutil" tamanho="pequeno" onClick={() => setMovimentando(v)}><ArrowLeftRight className="size-4" aria-hidden />Movimentar</Botao><Botao variante="sutil" tamanho="pequeno" aria-label={`Editar ${v.descricao || p.nome}`} onClick={() => setVariacao(v)}><Pencil className="size-4" /></Botao></span> },
          ]} />
        </Cartao>
        <Fotos produto={p} aoMudar={atualizar} />
      </div>
      {editando && <EditarProduto produto={p} aoFechar={() => setEditando(false)} aoSalvar={atualizar}
        aoAjustarEstoque={!p.possuiVariacoes && p.variacoes[0] ? () => { setEditando(false); setMovimentando(p.variacoes[0]!) } : undefined} />}
      {variacao && <FormularioVariacao produto={p} variacao={variacao === 'nova' ? null : variacao} aoFechar={() => setVariacao(null)} aoSalvar={atualizar}
        aoAjustarEstoque={(v) => { setVariacao(null); setMovimentando(v) }} />}
      {movimentando && <ModalMovimentacao alvo={{ id: movimentando.id, nome: [p.nome, movimentando.descricao].filter(Boolean).join(' — '), estoque: movimentando.estoqueAtual, custo: movimentando.custo }} aoFechar={() => setMovimentando(null)} aoSalvar={atualizar} />}
    </>
  )
}

function Fotos({ produto, aoMudar }: { produto: Produto; aoMudar: () => void }) {
  const avisar = useAvisar()
  const entrada = useRef<HTMLInputElement>(null)
  const enviar = useMutation({
    mutationFn: async (arquivos: File[]) => {
      for (const a of arquivos) {
        const dados = new FormData()
        dados.append('arquivo', await prepararFoto(a), 'foto.jpg')
        await api.post<Imagem>(`/produtos/${produto.id}/imagens`, dados)
      }
    },
    onSettled: aoMudar,
    onError: (e) => avisar('erro', mensagemDe(e)),
  })
  const acao = useMutation({ mutationFn: (f: () => Promise<void>) => f(), onSuccess: aoMudar, onError: (e) => avisar('erro', mensagemDe(e)) })
  return (
    <Cartao titulo="Fotos" acao={<><input ref={entrada} type="file" accept="image/*" multiple className="sr-only" tabIndex={-1} aria-label="Escolher fotos" onChange={(e) => { const l = [...(e.target.files ?? [])]; e.target.value = ''; if (l.length) enviar.mutate(l) }} />
      <Botao variante="contorno" tamanho="pequeno" ocupado={enviar.isPending} onClick={() => entrada.current?.click()}>{!enviar.isPending && <ImagePlus className="size-4" aria-hidden />}Adicionar fotos</Botao></>}>
      {produto.imagens.length === 0 ? <p className="px-5 pb-5 text-suave">Nenhuma foto. A foto principal aparece na lista e na tela de venda.</p> : (
        <ul className="flex flex-wrap gap-3 px-5 pb-5">
          {produto.imagens.map((i) => (
            <li key={i.id} className="relative">
              <img src={i.url} alt={`Foto de ${produto.nome}`} className={`size-32 rounded-lg border-2 object-cover ${i.principal ? 'border-linha-500' : 'border-borda'}`} />
              <div className="absolute inset-x-1 bottom-1 flex justify-between">
                <button type="button" disabled={i.principal} aria-label={i.principal ? 'Foto principal' : 'Tornar principal'} onClick={() => acao.mutate(() => api.put(`/produtos/${produto.id}/imagens/${i.id}/principal`))} className="rounded-md bg-white/90 p-1.5"><Star className={`size-4 ${i.principal ? 'fill-linha-500 text-linha-500' : 'text-suave'}`} /></button>
                <button type="button" aria-label="Remover foto" onClick={() => { if (window.confirm('Remover esta foto?')) acao.mutate(() => api.delete(`/produtos/${produto.id}/imagens/${i.id}`)) }} className="rounded-md bg-white/90 p-1.5 text-perigo"><Trash2 className="size-4" /></button>
              </div>
            </li>
          ))}
        </ul>
      )}
    </Cartao>
  )
}

/** Atalho do formulário de edição para a movimentação de estoque (o saldo nunca é editado direto: fica no histórico). */
function AtalhoEstoque({ estoque, aoAjustar }: { estoque: number; aoAjustar: () => void }) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-tela px-3 py-2">
      <span className="text-sm">Estoque atual: <strong className="num">{estoque}</strong> <span className="text-suave">— muda por entrada, saída ou ajuste, com histórico.</span></span>
      <Botao variante="contorno" tamanho="pequeno" onClick={aoAjustar}><ArrowLeftRight className="size-4" aria-hidden />Ajustar estoque</Botao>
    </div>
  )
}

function EditarProduto({ produto, aoFechar, aoSalvar, aoAjustarEstoque }: { produto: Produto; aoFechar: () => void; aoSalvar: () => void; aoAjustarEstoque?: () => void }) {
  const avisar = useAvisar()
  const categorias = useCategorias()
  const marcas = useMarcas()
  const f = useFormulario({ nome: produto.nome, descricao: produto.descricao ?? '', categoriaId: produto.categoriaId, marcaId: produto.marcaId, ativo: produto.ativo })
  const categoriaPendente = useRef<string | null>(null)
  const marcaPendente = useRef<string | null>(null)
  const salvar = useMutation({
    mutationFn: async () => api.put(`/produtos/${produto.id}`, {
      ...f.dados,
      categoriaId: await valorFinal('categorias', categoriaPendente, categorias.data ?? [], f.dados.categoriaId),
      marcaId: await valorFinal('marcas', marcaPendente, marcas.data ?? [], f.dados.marcaId),
    }),
    onSuccess: () => { avisar('ok', 'Produto atualizado.'); aoSalvar() },
  })
  const erros = camposDe(salvar.error)
  return (
    <Modal titulo="Editar produto" aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <Campo rotulo="Nome" erro={erros.nome} ajuda="Vendas já feitas mantêm o nome antigo."><Entrada required maxLength={160} {...f.texto('nome')} /></Campo>
        <Campo rotulo="Categoria"><SelecaoClassificacao recurso="categorias" nome="categoria" itens={categorias.data ?? []} valor={f.dados.categoriaId} aoMudar={(v) => f.mudar('categoriaId', v)} pendente={categoriaPendente} /></Campo>
        <Campo rotulo="Marca"><SelecaoClassificacao recurso="marcas" nome="marca" itens={marcas.data ?? []} valor={f.dados.marcaId} aoMudar={(v) => f.mudar('marcaId', v)} pendente={marcaPendente} /></Campo>
        <Campo rotulo="Descrição" erro={erros.descricao}><Area maxLength={2000} {...f.texto('descricao')} /></Campo>
        <Marcador rotulo="Produto ativo (pode ser vendido)" checked={f.dados.ativo} onChange={(e) => f.mudar('ativo', e.target.checked)} />
        {aoAjustarEstoque && <AtalhoEstoque estoque={produto.variacoes[0]?.estoqueAtual ?? 0} aoAjustar={aoAjustarEstoque} />}
        <Alerta erro={salvar.error} />
        <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div>
      </form>
    </Modal>
  )
}

function FormularioVariacao({ produto, variacao, aoFechar, aoSalvar, aoAjustarEstoque }: { produto: Produto; variacao: Variacao | null; aoFechar: () => void; aoSalvar: () => void; aoAjustarEstoque: (v: Variacao) => void }) {
  const avisar = useAvisar()
  const loja = useLoja()
  const [chave] = useChave()
  const ultima = produto.variacoes.at(-1)
  const f = useFormulario({
    sku: variacao?.sku ?? '', tamanho: variacao?.tamanho ?? '', cor: variacao?.cor ?? '', modelo: variacao?.modelo ?? '',
    custo: paraCentavos(variacao?.custo ?? ultima?.custo ?? 0), precoVenda: paraCentavos(variacao?.precoVenda ?? ultima?.precoVenda ?? 0),
    estoqueMinimo: (variacao?.estoqueMinimo ?? null) as number | null, estoqueInicial: null as number | null, ativo: variacao?.ativo ?? true,
  })
  const salvar = useMutation({
    mutationFn: () => {
      const corpo = { ...f.dados, sku: f.dados.sku || null, custo: deCentavos(f.dados.custo), precoVenda: deCentavos(f.dados.precoVenda) }
      return variacao ? api.put(`/variacoes/${variacao.id}`, corpo) : api.post(`/produtos/${produto.id}/variacoes`, corpo, chave)
    },
    onSuccess: () => { avisar('ok', 'Variação salva.'); aoSalvar() },
  })
  const erros = camposDe(salvar.error)
  return (
    <Modal titulo={variacao ? 'Editar preço e dados' : 'Nova variação'} aoFechar={aoFechar}>
      <form className="grid grid-cols-2 gap-4" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        {produto.possuiVariacoes && <><Campo rotulo="Tamanho" erro={erros.tamanho}><Entrada maxLength={30} {...f.texto('tamanho')} /></Campo><Campo rotulo="Cor" erro={erros.cor}><Entrada maxLength={40} {...f.texto('cor')} /></Campo><Campo rotulo="Modelo" erro={erros.modelo}><Entrada maxLength={60} {...f.texto('modelo')} /></Campo></>}
        <Campo rotulo="SKU" erro={erros.sku}><Entrada maxLength={60} required={!!variacao} placeholder="Automático" {...f.texto('sku')} /></Campo>
        <Campo rotulo="Custo" erro={erros.custo}><EntradaMoeda centavos={f.dados.custo} aoMudar={(v) => f.mudar('custo', v)} /></Campo>
        <Campo rotulo="Preço de venda" erro={erros.precoVenda}><EntradaMoeda centavos={f.dados.precoVenda} aoMudar={(v) => f.mudar('precoVenda', v)} /></Campo>
        <Campo rotulo="Estoque mínimo" erro={erros.estoqueMinimo}><EntradaInteiro required={!!variacao} placeholder={String(loja.data?.estoqueMinimoPadrao ?? 0)} valor={f.dados.estoqueMinimo} aoMudar={(v) => f.mudar('estoqueMinimo', v)} /></Campo>
        {!variacao && <Campo rotulo="Estoque inicial" erro={erros.estoqueInicial}><EntradaInteiro placeholder="0" valor={f.dados.estoqueInicial} aoMudar={(v) => f.mudar('estoqueInicial', v)} /></Campo>}
        {variacao && <Marcador className="col-span-2" rotulo="Ativa (pode ser vendida)" checked={f.dados.ativo} onChange={(e) => f.mudar('ativo', e.target.checked)} />}
        <div className="col-span-2 space-y-4">
          {variacao && <p className="text-sm text-suave">Mudanças de preço e custo valem para as próximas vendas.</p>}
          {variacao && <AtalhoEstoque estoque={variacao.estoqueAtual} aoAjustar={() => aoAjustarEstoque(variacao)} />}
          <Alerta erro={salvar.error} />
          <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div>
        </div>
      </form>
    </Modal>
  )
}
