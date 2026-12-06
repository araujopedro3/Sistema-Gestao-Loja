import { novaChave } from '../hooks/util.ts'
import { api } from './api.ts'
import { somarMeses } from './pdv.ts'
import { diasAtras, hojeIso } from './formato.ts'
import type { Pagina } from '../types/index.ts'

/**
 * DADOS DE DEMONSTRAÇÃO — só aparecem com APP_DEMO_HABILITADO=true (scripts/iniciar-dev.ps1) e num banco sem produtos.
 * Tudo é criado pela API, passando pelas mesmas regras e transações de uma operação real; os nomes levam "(exemplo)".
 */
interface Variacao { id: number; tamanho: string; cor: string; precoVenda: number }
interface Produto { id: number; variacoes: Variacao[] }

const post = <T>(caminho: string, corpo: unknown) => api.post<T>(caminho, corpo, novaChave())

async function produto(nome: string, custo: number, preco: number, grade: [string, string, number][], minimo = 3): Promise<Variacao[]> {
  const simples = grade.length === 1 && !grade[0]![0] && !grade[0]![1]
  const p = await post<Produto>('/produtos', {
    nome: `${nome} (exemplo)`, possuiVariacoes: !simples,
    variacoes: grade.map(([tamanho, cor, estoque]) => ({ tamanho: tamanho || null, cor: cor || null, custo, precoVenda: preco, estoqueMinimo: minimo, estoqueInicial: estoque })),
  })
  return p.variacoes
}

async function cliente(nome: string, telefone: string, limiteFiado: number | null) {
  return (await post<{ id: number }>('/clientes', { nome: `${nome} (exemplo)`, telefone, limiteFiado })).id
}

export async function bancoSemProdutos(): Promise<boolean> {
  return (await api.get<Pagina<unknown>>('/produtos', { tamanho: 1 })).total === 0
}

export async function carregarDadosDeExemplo(): Promise<string> {
  if (!(await bancoSemProdutos())) throw new Error('Os dados de exemplo só podem ser carregados num banco sem produtos.')
  const camiseta = await produto('Camiseta básica', 25, 59.9, [['P', 'Branca', 8], ['M', 'Branca', 10], ['G', 'Branca', 6], ['M', 'Preta', 7]])
  const calca = await produto('Calça jeans', 70, 159.9, [['38', 'Azul', 4], ['40', 'Azul', 5], ['42', 'Azul', 2]])
  const vestido = await produto('Vestido midi', 80, 199.9, [['P', 'Verde', 3], ['M', 'Verde', 1]], 2)
  const meia = await produto('Meia cano curto', 5, 14.9, [['', '', 30]], 10)

  const ana = await cliente('Ana Souza', '48999990001', 500)
  const bruno = await cliente('Bruno Lima', '48999990002', null)
  const carla = await cliente('Carla Dias', '48999990003', 1000)

  const v = (x: Variacao, quantidade: number) => ({ variacaoId: x.id, quantidade })
  // À vista em dinheiro com troco.
  await post('/vendas', { itens: [v(camiseta[1]!, 2), v(meia[0]!, 1)], pagamentos: [{ forma: 'DINHEIRO', valor: 134.7 }], valorEntregue: 150 })
  // À vista dividida Pix + débito.
  await post('/vendas', { itens: [v(calca[1]!, 1)], pagamentos: [{ forma: 'PIX', valor: 100 }, { forma: 'DEBITO', valor: 59.9 }] })
  // Fiado ATRASADO: compra há 40 dias, vencimento combinado há 10 dias.
  await post('/vendas', { clienteId: bruno, dataVenda: `${diasAtras(40)}T15:00:00`, itens: [v(vestido[0]!, 1)], pagamentos: [{ forma: 'FIADO', valor: 199.9 }], vencimentoFiado: diasAtras(10) })
  // Fiado sem vencimento (nunca aparece como atrasado).
  await post('/vendas', { clienteId: ana, itens: [v(camiseta[0]!, 1)], pagamentos: [{ forma: 'FIADO', valor: 59.9 }] })
  // Parcelado 3x sem juros com entrada no Pix.
  await post('/vendas', {
    clienteId: carla, itens: [v(calca[0]!, 1), v(camiseta[3]!, 1)],
    pagamentos: [{ forma: 'PIX', valor: 39.8 }, { forma: 'CREDIARIO', valor: 180 }], parcelamento: { quantidade: 3, primeiroVencimento: somarMeses(hojeIso(), 1) },
  })
  return 'Dados de exemplo carregados: 4 produtos (com tamanhos), 3 clientes, 5 vendas — incluindo um fiado atrasado e um parcelado em 3x.'
}
