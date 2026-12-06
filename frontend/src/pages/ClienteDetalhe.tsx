import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { BookOpen, Pencil } from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Carregando, ErroCarregar } from '../components/estados.tsx'
import FormularioCliente from '../components/FormularioCliente.tsx'
import { Botao, LinkBotao } from '../components/formulario.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Indicador, Par, Selo } from '../components/visual.tsx'
import { useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { cpf, data, dataHora, numero, reais, telefone } from '../services/formato.ts'
import type { Cliente, Pagina, VendaResumo } from '../types/index.ts'
import { formasTexto } from './Vendas.tsx'

export default function ClienteDetalhe() {
  const { id } = useParams()
  const [editando, setEditando] = useState(false)
  const [pagina, setPagina] = useState(0)
  const q = useQuery({ queryKey: ['cliente', id], queryFn: () => api.get<Cliente>(`/clientes/${id}`) })
  const compras = useQuery({ queryKey: ['vendas', 'cliente', id, pagina], queryFn: () => api.get<Pagina<VendaResumo>>('/vendas', { clienteId: id, pagina }), placeholderData: keepPreviousData })
  useTitulo(q.data?.nome ?? 'Cliente')
  if (q.isPending) return <Cartao><Carregando /></Cartao>
  if (q.isError) return <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>
  const c = q.data
  return (
    <>
      <Cabecalho titulo={<span className="flex flex-wrap items-center gap-3">{c.nome}{!c.ativo && <Selo>Inativo</Selo>}</span>} descricao={telefone(c.telefone)}
        acoes={<><Botao variante="contorno" onClick={() => setEditando(true)}><Pencil className="size-4" aria-hidden />Editar</Botao><LinkBotao to={`/caderneta/${c.id}`}><BookOpen className="size-4" aria-hidden />Caderneta</LinkBotao></>} />
      <div className="grid items-start gap-5 lg:grid-cols-[1fr_20rem]">
        <div className="space-y-5">
          <section aria-label="Resumo" className="cartao grid gap-5 p-5 sm:grid-cols-3">
            <Indicador rotulo="Deve na caderneta" valor={reais(c.saldoDevedor)} detalhe={c.limiteFiado !== null ? `limite de fiado ${reais(c.limiteFiado)}` : "sem limite de fiado"} />
            <Indicador rotulo="Total comprado" valor={reais(c.totalComprado)} />
            <Indicador rotulo="Compras" valor={numero(c.quantidadeCompras)} detalhe={c.ultimaCompra ? `última em ${data(c.ultimaCompra)}` : 'ainda não comprou'} />
          </section>
          <Cartao titulo="Histórico de compras">
            <ListaPaginada consulta={compras} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhuma compra registrada' }}>
              {(itens) => (
                <Tabela legenda="Compras do cliente" itens={itens} chave={(v) => v.id} colunas={[
                  { titulo: 'Venda', principal: true, celula: (v) => <Link to={`/vendas/${v.id}`} className="font-semibold text-denim-700 hover:underline">Nº {v.id}</Link> },
                  { titulo: 'Data', celula: (v) => dataHora(v.dataVenda) },
                  { titulo: 'Pagamento', celula: (v) => formasTexto(v.formas) },
                  { titulo: 'Situação', celula: (v) => (v.status === 'CANCELADA' ? <Selo tom="perigo">Cancelada</Selo> : <Selo tom="ok">Confirmada</Selo>) },
                  { titulo: 'Total', direita: true, celula: (v) => <strong className={v.status === 'CANCELADA' ? 'font-normal line-through' : ''}>{reais(v.total)}</strong> },
                ]} />
              )}
            </ListaPaginada>
          </Cartao>
        </div>
        <Cartao titulo="Cadastro">
          <dl className="px-5 pb-5"><Par rotulo="Telefone">{telefone(c.telefone)}</Par><Par rotulo="CPF">{cpf(c.cpf)}</Par><Par rotulo="E-mail">{c.email ?? '—'}</Par><Par rotulo="Endereço">{c.endereco ?? '—'}</Par>{c.observacoes && <p className="mt-3 border-t border-borda pt-3 whitespace-pre-line text-suave">{c.observacoes}</p>}</dl>
        </Cartao>
      </div>
      {editando && <FormularioCliente cliente={c} aoFechar={() => setEditando(false)} aoSalvar={() => setEditando(false)} />}
    </>
  )
}
