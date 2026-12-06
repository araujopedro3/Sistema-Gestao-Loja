import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Plus, Trash2 } from 'lucide-react'
import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import { Alerta } from '../components/estados.tsx'
import { Area, Botao, Campo, Entrada, EntradaInteiro, EntradaMoeda, LinkBotao, useFormulario } from '../components/formulario.tsx'
import SelecaoClassificacao, { valorFinal } from '../components/SelecaoClassificacao.tsx'
import { Cabecalho, Cartao } from '../components/visual.tsx'
import { useLoja } from '../hooks/sessao.ts'
import { useChave, useTitulo } from '../hooks/util.ts'
import { api, camposDe } from '../services/api.ts'
import { deCentavos } from '../services/formato.ts'
import { combinar, separarLista } from '../services/grade.ts'
import type { Produto } from '../types/index.ts'
import { useCategorias, useMarcas } from './Produtos.tsx'

interface Linha { chave: number; sku: string; tamanho: string; cor: string; modelo: string; custo: number; preco: number; minimo: number | null; inicial: number | null }
let sequencia = 0
const linhaVazia = (base?: Partial<Linha>): Linha => ({ chave: ++sequencia, sku: '', tamanho: '', cor: '', modelo: '', custo: 0, preco: 0, minimo: null, inicial: null, ...base })

export default function NovoProduto() {
  useTitulo('Novo produto')
  const navegar = useNavigate()
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [chave] = useChave()
  const categorias = useCategorias()
  const marcas = useMarcas()
  const loja = useLoja()
  const f = useFormulario({ nome: '', descricao: '', categoriaId: null as number | null, marcaId: null as number | null, possuiVariacoes: true })
  const [linhas, setLinhas] = useState<Linha[]>([linhaVazia()])
  const [grade, setGrade] = useState({ tamanhos: '', cores: '', modelos: '', custo: 0, preco: 0 })
  const variacoes = f.dados.possuiVariacoes
  const visiveis = variacoes ? linhas : linhas.slice(0, 1)
  const minimoPadrao = loja.data?.estoqueMinimoPadrao ?? 0
  const categoriaPendente = useRef<string | null>(null)
  const marcaPendente = useRef<string | null>(null)

  const salvar = useMutation({
    mutationFn: async () => api.post<Produto>('/produtos', {
      ...f.dados,
      categoriaId: await valorFinal('categorias', categoriaPendente, categorias.data ?? [], f.dados.categoriaId),
      marcaId: await valorFinal('marcas', marcaPendente, marcas.data ?? [], f.dados.marcaId),
      variacoes: visiveis.map((l) => ({
        sku: l.sku || null, tamanho: variacoes ? l.tamanho : null, cor: variacoes ? l.cor : null, modelo: variacoes ? l.modelo : null,
        custo: deCentavos(l.custo), precoVenda: deCentavos(l.preco), estoqueMinimo: l.minimo, estoqueInicial: l.inicial,
      })),
    }, chave),
    onSuccess: (p) => {
      void qc.invalidateQueries()
      avisar('ok', 'Produto cadastrado.')
      navegar(`/produtos/${p.id}`, { replace: true })
    },
  })
  const erros = camposDe(salvar.error)
  const mudar = (chave: number, m: Partial<Linha>) => setLinhas((l) => l.map((x) => (x.chave === chave ? { ...x, ...m } : x)))

  function gerarGrade() {
    const novas = combinar(separarLista(grade.tamanhos), separarLista(grade.cores), separarLista(grade.modelos))
    if (novas.length === 0) return
    const preenchidas = linhas.filter((l) => l.tamanho || l.cor || l.modelo)
    const existe = (c: { tamanho: string; cor: string; modelo: string }) => preenchidas.some((l) => [l.tamanho, l.cor, l.modelo].join('|').toLowerCase() === [c.tamanho, c.cor, c.modelo].join('|').toLowerCase())
    setLinhas([...preenchidas, ...novas.filter((c) => !existe(c)).map((c) => linhaVazia({ ...c, custo: grade.custo, preco: grade.preco }))].slice(0, 200))
  }

  return (
    <form onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
      <Cabecalho titulo="Novo produto" />
      <div className="space-y-5">
        <Cartao className="p-5">
          <div className="grid gap-4 sm:grid-cols-2">
            <Campo rotulo="Nome do produto" erro={erros.nome} className="sm:col-span-2"><Entrada required maxLength={160} autoFocus {...f.texto('nome')} /></Campo>
            <Campo rotulo="Categoria"><SelecaoClassificacao recurso="categorias" nome="categoria" itens={categorias.data ?? []} valor={f.dados.categoriaId} aoMudar={(v) => f.mudar('categoriaId', v)} pendente={categoriaPendente} /></Campo>
            <Campo rotulo="Marca"><SelecaoClassificacao recurso="marcas" nome="marca" itens={marcas.data ?? []} valor={f.dados.marcaId} aoMudar={(v) => f.mudar('marcaId', v)} pendente={marcaPendente} /></Campo>
            <Campo rotulo="Descrição (opcional)" erro={erros.descricao} className="sm:col-span-2"><Area maxLength={2000} {...f.texto('descricao')} /></Campo>
          </div>
          <fieldset className="mt-5">
            <legend className="mb-2 text-sm font-semibold text-denim-900">Como este produto é vendido?</legend>
            <div className="grid gap-2 sm:grid-cols-2">
              {([[true, 'Com variações', 'Tamanhos, cores ou modelos; cada combinação tem seu estoque.'], [false, 'Produto simples', 'Item único, sem tamanho nem cor.']] as const).map(([v, t, d]) => (
                <label key={t} className={`flex gap-3 rounded-lg border p-3 ${variacoes === v ? 'border-denim-700 bg-denim-50' : 'border-borda'}`}>
                  <input type="radio" name="tipo" className="mt-1 accent-denim-700" checked={variacoes === v} onChange={() => f.mudar('possuiVariacoes', v)} />
                  <span><span className="block font-semibold">{t}</span><span className="text-sm text-suave">{d}</span></span>
                </label>
              ))}
            </div>
          </fieldset>
        </Cartao>

        {variacoes && (
          <Cartao titulo="Montar grade" className="pb-5">
            <p className="px-5 text-suave">Separe por vírgula e gere todas as combinações de uma vez.</p>
            <div className="mt-3 grid items-end gap-3 px-5 sm:grid-cols-2 lg:grid-cols-6">
              <Campo rotulo="Tamanhos" className="lg:col-span-1"><Entrada placeholder="P, M, G" value={grade.tamanhos} onChange={(e) => setGrade({ ...grade, tamanhos: e.target.value })} /></Campo>
              <Campo rotulo="Cores"><Entrada placeholder="Preta, Branca" value={grade.cores} onChange={(e) => setGrade({ ...grade, cores: e.target.value })} /></Campo>
              <Campo rotulo="Modelos"><Entrada placeholder="Opcional" value={grade.modelos} onChange={(e) => setGrade({ ...grade, modelos: e.target.value })} /></Campo>
              <Campo rotulo="Custo de todas"><EntradaMoeda centavos={grade.custo} aoMudar={(custo) => setGrade({ ...grade, custo })} /></Campo>
              <Campo rotulo="Preço de todas"><EntradaMoeda centavos={grade.preco} aoMudar={(preco) => setGrade({ ...grade, preco })} /></Campo>
              <Botao variante="contorno" onClick={gerarGrade}>Gerar variações</Botao>
            </div>
          </Cartao>
        )}

        <Cartao titulo={variacoes ? `Variações (${linhas.length})` : 'Preço e estoque'}>
          <ul>
            {visiveis.map((l, n) => {
              const e = (c: string) => erros[`variacoes[${n}].${c}`]
              return (
                <li key={l.chave} className="grid grid-cols-2 items-start gap-3 border-b border-borda px-5 py-3 last:border-0 sm:grid-cols-4 xl:grid-cols-[1fr_1fr_1fr_1.2fr_1fr_1fr_5rem_5rem_2.5rem]">
                  {variacoes && <><Campo rotulo="Tamanho" erro={e('tamanho')}><Entrada maxLength={30} value={l.tamanho} onChange={(x) => mudar(l.chave, { tamanho: x.target.value })} /></Campo>
                    <Campo rotulo="Cor" erro={e('cor')}><Entrada maxLength={40} value={l.cor} onChange={(x) => mudar(l.chave, { cor: x.target.value })} /></Campo>
                    <Campo rotulo="Modelo" erro={e('modelo')}><Entrada maxLength={60} value={l.modelo} onChange={(x) => mudar(l.chave, { modelo: x.target.value })} /></Campo></>}
                  <Campo rotulo="SKU" erro={e('sku')}><Entrada maxLength={60} placeholder="Automático" value={l.sku} onChange={(x) => mudar(l.chave, { sku: x.target.value })} /></Campo>
                  <Campo rotulo="Custo" erro={e('custo')}><EntradaMoeda centavos={l.custo} aoMudar={(custo) => mudar(l.chave, { custo })} /></Campo>
                  <Campo rotulo="Preço de venda" erro={e('precoVenda')}><EntradaMoeda centavos={l.preco} aoMudar={(preco) => mudar(l.chave, { preco })} /></Campo>
                  <Campo rotulo="Estoque" erro={e('estoqueInicial')}><EntradaInteiro placeholder="0" valor={l.inicial} aoMudar={(inicial) => mudar(l.chave, { inicial })} /></Campo>
                  <Campo rotulo="Mínimo" erro={e('estoqueMinimo')}><EntradaInteiro placeholder={String(minimoPadrao)} valor={l.minimo} aoMudar={(minimo) => mudar(l.chave, { minimo })} /></Campo>
                  {variacoes && linhas.length > 1 && <button type="button" aria-label={`Remover variação ${n + 1}`} onClick={() => setLinhas((x) => x.filter((y) => y.chave !== l.chave))} className="mt-6.5 justify-self-end rounded-lg p-2.5 text-suave hover:bg-perigo-fundo hover:text-perigo"><Trash2 className="size-4.5" /></button>}
                </li>
              )
            })}
          </ul>
          {variacoes && <div className="px-5 pb-4"><Botao variante="sutil" tamanho="pequeno" onClick={() => setLinhas((l) => [...l, linhaVazia({ custo: l.at(-1)?.custo, preco: l.at(-1)?.preco })])}><Plus className="size-4" aria-hidden />Adicionar variação</Botao></div>}
        </Cartao>
        <Alerta erro={salvar.error} />
        <div className="flex justify-end gap-2"><LinkBotao to="/produtos" variante="contorno">Cancelar</LinkBotao><Botao type="submit" ocupado={salvar.isPending}>Salvar produto</Botao></div>
      </div>
    </form>
  )
}
