export interface Pagina<T> { itens: T[]; total: number; pagina: number; tamanho: number }
export interface Usuario { nome: string; email: string; /** Sistema fora do ar: sessão lembrada localmente (modo caixa sem conexão). */ semConexao?: boolean }

export interface Classificacao { id: number; nome: string; ativo: boolean; produtos: number }

export interface ProdutoResumo {
  id: number; nome: string; categoria: string | null; marca: string | null; possuiVariacoes: boolean; ativo: boolean
  variacoes: number; estoqueTotal: number; precoMinimo: number; precoMaximo: number; variacoesBaixas: number; imagem: string | null
  valorEstoque: number; lucroPotencial: number
}
export interface Variacao {
  id: number; sku: string; tamanho: string; cor: string; modelo: string; descricao: string; custo: number; precoVenda: number
  estoqueAtual: number; estoqueMinimo: number; ativo: boolean
}
export interface Imagem { id: number; url: string; principal: boolean }
export interface Produto {
  id: number; nome: string; descricao: string | null; categoriaId: number | null; marcaId: number | null; possuiVariacoes: boolean
  ativo: boolean; variacoes: Variacao[]; imagens: Imagem[]
}
export interface VariacaoVendavel {
  id: number; produtoId: number; produtoNome: string; descricao: string; sku: string; precoVenda: number; custo: number; estoqueAtual: number; imagem: string | null
}

export type TipoMovimentacao = 'ENTRADA' | 'SAIDA' | 'AJUSTE' | 'VENDA' | 'CANCELAMENTO_VENDA'
export interface Saldo {
  variacaoId: number; produtoId: number; produtoNome: string; descricao: string; sku: string; categoria: string | null
  estoqueAtual: number; estoqueMinimo: number; custo: number; precoVenda: number; ativo: boolean
}
export interface Movimentacao {
  id: number; dataHora: string; variacaoId: number; produtoId: number; produtoNome: string; descricao: string; sku: string; tipo: TipoMovimentacao
  quantidade: number; saldoAnterior: number; saldoPosterior: number; custoUnitario: number | null; motivo: string; origem: string
  vendaId: number | null; fornecedor: string | null
}

export interface ClienteResumo { id: number; nome: string; telefone: string | null; ativo: boolean; saldoDevedor: number; limiteFiado: number | null; ultimaCompra: string | null }
export interface Cliente {
  id: number; nome: string; cpf: string | null; telefone: string | null; email: string | null; endereco: string | null; observacoes: string | null
  ativo: boolean; limiteFiado: number | null; saldoDevedor: number; totalComprado: number; quantidadeCompras: number; ultimaCompra: string | null
}
export interface Fornecedor { id: number; nome: string; documento: string | null; telefone: string | null; email: string | null; observacoes: string | null; ativo: boolean }

export type FormaPagamento = 'DINHEIRO' | 'PIX' | 'DEBITO' | 'CREDITO' | 'FIADO' | 'CREDIARIO'
export type TipoConta = 'FIADO' | 'CREDIARIO'
export type StatusVenda = 'CONFIRMADA' | 'CANCELADA'
export interface VendaResumo {
  id: number; dataVenda: string; status: StatusVenda; clienteId: number | null; cliente: string | null; pecas: number; total: number; formas: string
}
export interface Venda {
  id: number; status: StatusVenda; dataVenda: string; cliente: { id: number; nome: string } | null; subtotal: number; desconto: number; total: number
  custoTotal: number; valorEntregue: number | null; troco: number | null; observacao: string | null; criadoEm: string; canceladaEm: string | null; motivoCancelamento: string | null
  itens: { id: number; variacaoId: number; produtoNome: string; variacaoDescricao: string; sku: string; quantidade: number; precoUnitario: number; precoTabela: number | null; bonificacao: boolean; custoUnitario: number; desconto: number; total: number }[]
  pagamentos: { forma: FormaPagamento; valor: number }[]
  contas: { id: number; tipo: TipoConta; parcela: number; totalParcelas: number; valorOriginal: number; saldo: number; vencimento: string | null; status: StatusConta; vencida: boolean }[]
}

export type StatusConta = 'ABERTA' | 'QUITADA' | 'CANCELADA'
export interface Devedor {
  clienteId: number; nome: string; telefone: string | null; ativo: boolean; saldo: number; vencido: number; proximoVencimento: string | null; ultimoPagamento: string | null
}
export interface ContaCaderneta { id: number; vendaId: number; dataVenda: string; tipo: TipoConta; parcela: number; totalParcelas: number; valorOriginal: number; saldo: number; vencimento: string | null; status: StatusConta; vencida: boolean }
export interface LancamentoCaderneta {
  id: number; dataHora: string; registradoEm: string; tipo: 'DEBITO_VENDA' | 'PAGAMENTO' | 'ESTORNO_PAGAMENTO' | 'CANCELAMENTO_VENDA'; descricao: string; valor: number; saldoApos: number
  vendaId: number | null; recebimentoId: number | null; forma: string | null; estornado: boolean; valorEstornado: number; abatimentos: { contaReceberId: number; vendaId: number; valor: number }[]
}
export interface Extrato {
  clienteId: number; nome: string; telefone: string | null; ativo: boolean; saldo: number; vencido: number; contas: ContaCaderneta[]; lancamentos: LancamentoCaderneta[]
}

export interface ContaPagarResumo {
  id: number; descricao: string; categoria: string; fornecedorId: number | null; fornecedor: string | null; valorOriginal: number; saldo: number
  competencia: string; vencimento: string; status: StatusConta; vencida: boolean
}
export interface PagamentoConta { id: number; natureza: 'PAGAMENTO' | 'ESTORNO'; valor: number; forma: string; dataHora: string; observacao: string | null; estornado: boolean }
export interface ContaPagar {
  id: number; descricao: string; categoria: string; fornecedor: { id: number; nome: string } | null; valorOriginal: number; saldo: number; competencia: string
  vencimento: string; status: StatusConta; vencida: boolean; observacao: string | null; motivoCancelamento: string | null; pagamentos: PagamentoConta[]
}
export interface TotaisPagar { emAberto: number; vencido: number; venceEm7Dias: number }

export interface Recebimento {
  id: number; natureza: 'ENTRADA' | 'ESTORNO'; origem: 'VENDA' | 'CADERNETA'; dataHora: string; valor: number; forma: string; vendaId: number | null
  clienteId: number | null; cliente: string | null; observacao: string | null; estornoDeId: number | null; estornado: boolean; vendasAbatidas: string | null
}
export interface FluxoCaixa {
  de: string; ate: string; acumuladoAnterior: number; entradas: number; saidas: number; resultado: number; acumuladoFinal: number
  dias: { data: string; entradas: number; saidas: number; resultado: number }[]
  formas: { forma: string; entradas: number; saidas: number }[]
  lancamentos: { tipo: 'RECEBIMENTO' | 'PAGAMENTO'; natureza: string; id: number; dataHora: string; forma: string; valor: number; vendaId: number | null; clienteId: number | null; contaPagarId: number | null; descricao: string }[]
  lancamentosLimitados: boolean
}

export interface Dashboard {
  de: string; ate: string
  vendas: { total: number; quantidade: number; ticketMedio: number }
  recebido: { total: number; naVenda: number; caderneta: number }
  aReceber: { total: number; vencido: number; clientes: number }
  contas: { pagasNoPeriodo: number; despesasDoPeriodo: number; emAberto: number; vencidas: number }
  resultadoBruto: { receita: number; custo: number; resultado: number; margemPercentual: number; criterio: string }
  estoqueBaixo: { quantidade: number; itens: { variacaoId: number; produtoId: number; produtoNome: string; descricao: string; sku: string; estoqueAtual: number; estoqueMinimo: number }[] }
  maioresDevedores: { clienteId: number; nome: string; saldo: number; vencido: number }[]
  agrupamento: 'DIA' | 'MES'
  serie: { rotulo: string; vendido: number; recebido: number }[]
}

export interface RelatorioVendas {
  quantidade: number; pecas: number; total: number; descontos: number; custo: number; resultadoBruto: number; ticketMedio: number
  canceladas: { quantidade: number; total: number }
  porDia: { data: string; quantidade: number; total: number; custo: number }[]
  porForma: { forma: string; valor: number }[]
}
export interface MaisVendido { produtoId: number; nome: string; categoria: string | null; quantidade: number; total: number; custo: number }
export interface RelatorioEstoque {
  unidades: number; valorCusto: number; valorVenda: number; itensBaixos: number
  itens: { variacaoId: number; produtoNome: string; descricao: string; sku: string; categoria: string | null; estoqueAtual: number; estoqueMinimo: number; custo: number; precoVenda: number; valorCusto: number; valorVenda: number; ativo: boolean }[]
}
export interface Inadimplencia {
  totalVencido: number; totalAVencer: number; totalSemVencimento: number
  contas: { contaId: number; clienteId: number; cliente: string; telefone: string | null; vendaId: number; tipo: TipoConta; parcela: number; totalParcelas: number; vencimento: string; diasAtraso: number; valorOriginal: number; saldo: number }[]
}
export interface Previsao {
  criterio: string; semVencimento: number
  janelas: { dias: number; diasComHistorico: number; vendidoNaJanela: number; mediaDiaria: number; projecaoVendas: number; contasAReceber: number; contasAPagar: number }[]
}

export interface Loja { nome: string; documento: string | null; telefone: string | null; email: string | null; endereco: string | null; estoqueMinimoPadrao: number }
export interface EstadoBackup {
  configurado: boolean; alerta: boolean; situacao: 'OK' | 'FALHA' | 'ATRASADO' | 'SEM_BACKUP' | 'ILEGIVEL' | 'NAO_CONFIGURADO'; mensagem: string
  ultimaExecucao: string | null; ultimoSucesso: string | null; arquivo: string | null; horasDesdeUltimoSucesso: number | null
}
export interface Auditoria { id: number; dataHora: string; usuario: string | null; acao: string; entidade: string; entidadeId: number | null; detalhes: string | null; ip: string | null }

/** Cópia local usada pelo caixa quando o sistema não responde. */
export interface CatalogoCaixa {
  geradoEm: string
  produtos: { id: number; produtoId: number; produtoNome: string; descricao: string; sku: string; precoVenda: number; estoqueAtual: number }[]
  clientes: { id: number; nome: string; telefone: string | null; saldoDevedor: number; limiteFiado: number | null }[]
}
