/**
 * Situação da conexão com o SISTEMA (servidor da loja), não só com a internet: no PC da loja o servidor roda
 * na própria máquina, então "sem conexão" significa que o programa não está respondendo.
 */
type Ouvinte = () => void

const CHAVE_SIMULACAO = 'simular-sem-conexao'
const ouvintes = new Set<Ouvinte>()
let online = true
let simulando = lerSimulacao()

function lerSimulacao(): boolean {
  try {
    return typeof sessionStorage !== 'undefined' && sessionStorage.getItem(CHAVE_SIMULACAO) === '1'
  } catch {
    return false
  }
}

function avisar() { for (const f of ouvintes) f() }

export function estaOnline() { return online && !simulando }
export function simulandoQueda() { return simulando }

/** Chamado pelo cliente da API a cada resposta (ok) ou falha de rede. */
export function registrarResultado(ok: boolean) {
  if (online === ok) return
  online = ok
  avisar()
}

/** Somente para testes manuais (modo demonstração): faz o sistema se comportar como se o servidor tivesse caído. */
export function definirSimulacao(ligar: boolean) {
  simulando = ligar
  try {
    if (ligar) sessionStorage.setItem(CHAVE_SIMULACAO, '1')
    else sessionStorage.removeItem(CHAVE_SIMULACAO)
  } catch {
    // sem sessionStorage a simulação vale só até recarregar
  }
  avisar()
}

export function assinarConexao(f: Ouvinte) {
  ouvintes.add(f)
  return () => { ouvintes.delete(f) }
}

/** Pergunta ao servidor se está de pé (rota pública, sem dados). */
export async function verificarConexao(): Promise<boolean> {
  if (simulando) return false
  try {
    const r = await fetch('/api/saude', { cache: 'no-store', credentials: 'same-origin' })
    registrarResultado(r.ok)
    return r.ok
  } catch {
    registrarResultado(false)
    return false
  }
}
