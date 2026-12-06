import { registrarResultado, simulandoQueda } from './offline/conexao.ts'

export class ApiErro extends Error {
  readonly status: number
  readonly codigo: string
  readonly campos: Record<string, string>

  constructor(status: number, codigo: string, mensagem: string, campos: Record<string, string> = {}) {
    super(mensagem)
    this.status = status
    this.codigo = codigo
    this.campos = campos
  }
}

type Parametros = Record<string, string | number | boolean | null | undefined>

function lerCookie(nome: string): string | undefined {
  const par = document.cookie.split('; ').find((c) => c.startsWith(`${nome}=`))
  return par && decodeURIComponent(par.slice(nome.length + 1))
}

async function tokenCsrf(): Promise<string> {
  let token = lerCookie('XSRF-TOKEN')
  if (!token) {
    await fetch('/api/auth/csrf', { credentials: 'same-origin' })
    token = lerCookie('XSRF-TOKEN')
  }
  return token ?? ''
}

interface Opcoes {
  params?: Parametros
  corpo?: unknown
  chave?: string
}

async function requisitar<T>(metodo: string, caminho: string, { params, corpo, chave }: Opcoes = {}): Promise<T> {
  const busca = new URLSearchParams()
  for (const [k, v] of Object.entries(params ?? {})) if (v !== null && v !== undefined && v !== '') busca.set(k, String(v))
  const url = `/api${caminho}${busca.size ? `?${busca}` : ''}`
  const headers: Record<string, string> = { Accept: 'application/json' }
  let body: BodyInit | undefined
  if (corpo instanceof FormData) body = corpo
  else if (corpo !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(corpo)
  }
  if (chave) headers['Idempotency-Key'] = chave

  let resposta: Response
  try {
    if (simulandoQueda()) throw new Error('queda simulada')
    if (metodo !== 'GET') headers['X-XSRF-TOKEN'] = await tokenCsrf()
    resposta = await fetch(url, { method: metodo, headers, body, credentials: 'same-origin' })
  } catch {
    registrarResultado(false)
    throw new ApiErro(0, 'SEM_CONEXAO', 'Sem conexão com o sistema. Confira se o programa da loja está aberto e tente novamente.')
  }
  registrarResultado(resposta.status < 500)
  if (resposta.status === 204) return undefined as T
  const texto = await resposta.text()
  let dados: unknown
  try {
    dados = texto ? JSON.parse(texto) : undefined
  } catch {
    throw new ApiErro(resposta.status, 'RESPOSTA_INVALIDA', 'O sistema está indisponível no momento. Tente novamente em instantes.')
  }
  if (!resposta.ok) {
    const e = (dados ?? {}) as { codigo?: string; mensagem?: string; campos?: Record<string, string> }
    throw new ApiErro(resposta.status, e.codigo ?? 'ERRO', e.mensagem ?? 'Não foi possível concluir a operação.', e.campos)
  }
  return dados as T
}

export const api = {
  get: <T>(caminho: string, params?: Parametros) => requisitar<T>('GET', caminho, { params }),
  post: <T>(caminho: string, corpo?: unknown, chave?: string) => requisitar<T>('POST', caminho, { corpo, chave }),
  put: <T>(caminho: string, corpo?: unknown) => requisitar<T>('PUT', caminho, { corpo }),
  delete: <T>(caminho: string) => requisitar<T>('DELETE', caminho),
}

export function mensagemDe(e: unknown): string {
  return e instanceof Error ? e.message : 'Não foi possível concluir a operação.'
}

export function camposDe(e: unknown): Record<string, string> {
  return e instanceof ApiErro ? e.campos : {}
}

export const semConexao = (e: unknown) => e instanceof ApiErro && e.status === 0
