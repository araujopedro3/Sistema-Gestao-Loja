import { useSyncExternalStore } from 'react'
import type { CatalogoCaixa, Usuario } from '../../types/index.ts'
import { api, ApiErro } from '../api.ts'
import { ArmazenamentoIndexedDb, ArmazenamentoMemoria, type Armazenamento } from './armazenamento.ts'
import { assinarConexao, estaOnline, simulandoQueda, verificarConexao } from './conexao.ts'
import { FilaSync, type NovoEvento, type ResultadoRegistro } from './fila.ts'
import { HttpSyncAdapter } from './sync.ts'

/** Sem IndexedDB (navegação privada antiga), a fila funciona só em memória — e o indicador avisa. */
export const persistente = typeof indexedDB !== 'undefined'
const armazenamento: Armazenamento = persistente ? new ArmazenamentoIndexedDb() : new ArmazenamentoMemoria()
export const fila = new FilaSync(armazenamento, new HttpSyncAdapter())

let catalogo: CatalogoCaixa | null = null
let iniciado = false

/** Carrega a fila gravada, envia o que ficou pendente e passa a reenviar quando a conexão voltar. */
export function iniciarSincronizacao() {
  if (iniciado) return
  iniciado = true
  void fila.carregar().then(() => fila.processar())
  void armazenamento.lerCatalogo().then((c) => { catalogo ??= c }).catch(() => {})
  let estavaOnline = estaOnline()
  assinarConexao(() => {
    const agora = estaOnline()
    if (agora && !estavaOnline) void fila.processar()
    estavaOnline = agora
  })
  window.addEventListener('online', () => { void verificarConexao() })
  // Sem conexão ou com pendências, confere o servidor a cada 15 s; senão, a cada minuto.
  const verificar = async () => {
    const pendente = fila.resumo().pendentes > 0
    if (!estaOnline() || pendente) {
      if (await verificarConexao()) void fila.processar()
    }
  }
  setInterval(() => { void verificar() }, 15_000)
}

/** Atualiza a cópia local usada para vender sem conexão (produtos, preços, estoque e clientes). */
export async function atualizarCatalogo() {
  try {
    const c = await api.get<CatalogoCaixa>('/pdv/catalogo')
    catalogo = c
    await armazenamento.salvarCatalogo(c)
  } catch {
    // sem conexão: segue com a cópia anterior
  }
}

export const catalogoLocal = () => catalogo

// ---- Sessão para o modo sem conexão ----

const CHAVE_USUARIO = 'pdv-ultimo-usuario'
/** Igual ao tempo de sessão do servidor: depois disso, sem conexão, a tela pede login. */
const VALIDADE_MS = 8 * 60 * 60 * 1000

/**
 * Operações só aguardam conferência quando a aba foi ABERTA com o sistema fora do ar (sessão nunca confirmada
 * pelo servidor nesta aba). Se o login foi confirmado nesta aba e depois a conexão caiu, o caixa segue normal.
 */
let semSessaoValidada = false
let sessaoConfirmadaNestaAba = false
export function confirmarSessao() { sessaoConfirmadaNestaAba = true; semSessaoValidada = false }
export function sessaoEncerrada() { sessaoConfirmadaNestaAba = false; semSessaoValidada = false }
export function abertaSemConexao() { semSessaoValidada = !sessaoConfirmadaNestaAba }
export const aguardaConferencia = () => semSessaoValidada

export function esquecerUsuario() {
  try { localStorage.removeItem(CHAVE_USUARIO) } catch { /* opcional */ }
}

export function lembrarUsuario(u: Usuario) {
  try { localStorage.setItem(CHAVE_USUARIO, JSON.stringify({ u, em: Date.now() })) } catch { /* opcional */ }
}

export function usuarioSemConexao(): Usuario | null {
  try {
    const r = JSON.parse(localStorage.getItem(CHAVE_USUARIO) ?? 'null') as { u: Usuario; em: number } | null
    return r && Date.now() - r.em < VALIDADE_MS ? r.u : null
  } catch {
    return null
  }
}

/** Ao sair: esquece o usuário e a cópia do catálogo; o que não foi enviado continua guardado. */
export async function esquecerAoSair() {
  try { localStorage.removeItem(CHAVE_USUARIO) } catch { /* opcional */ }
  catalogo = null
  await fila.limparAoSair()
}

// ---- Hooks ----

export function useFila() {
  const eventos = useSyncExternalStore((f) => fila.assinar(f), () => fila.lista())
  return { eventos, resumo: fila.resumo() }
}

export function useConexao() {
  const online = useSyncExternalStore(assinarConexao, estaOnline)
  const simulando = useSyncExternalStore(assinarConexao, simulandoQueda)
  return { online, simulando }
}

// ---- Uso pelas telas ----

/**
 * Grava a operação na fila e tenta enviar. Devolve a resposta do servidor, ou 'pendente' se o sistema não respondeu
 * (a operação fica guardada e será enviada sozinha). Recusa do servidor e sessão expirada viram erro para a tela,
 * como antes; com sessão expirada a operação sai da fila e é refeita depois do login (o rascunho é preservado).
 */
export async function executar<T>(evento: NovoEvento): Promise<ResultadoRegistro<T>> {
  // Feito sem sessão validada (ex.: alguém abriu o app com o servidor fora do ar): só envia após o administrador confirmar.
  const r = await fila.registrar<T>(semSessaoValidada ? { ...evento, aguardaConfirmacao: true } : evento)
  if (r.estado === 'pendente' && fila.resumo().precisaEntrar) {
    await fila.descartar(evento.id)
    throw new ApiErro(401, 'NAO_AUTENTICADO', 'Sua sessão expirou. Entre novamente para continuar.')
  }
  return r
}

export const MENSAGEM_GUARDADA = 'Sem conexão com o sistema: a operação foi guardada neste computador e será enviada automaticamente quando a conexão voltar.'
