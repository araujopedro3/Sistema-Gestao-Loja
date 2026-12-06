import { api, ApiErro } from '../api.ts'
import type { EventoSync } from './armazenamento.ts'

/**
 * ok: o servidor confirmou (agora ou numa tentativa anterior com o mesmo UUID).
 * indisponivel: sem conexão / servidor fora do ar — tentar de novo mais tarde, sem pular a ordem.
 * falha: o servidor respondeu com erro interno — tenta poucas vezes e depois vira "erro" para não travar a fila.
 * sessao: é preciso entrar de novo — o evento continua pendente.
 * recusado: o servidor validou e recusou (ex.: estoque insuficiente) — reenviar igual não resolve.
 */
export type ResultadoEnvio =
  | { tipo: 'ok'; resposta: unknown; recursoId?: number }
  | { tipo: 'indisponivel'; mensagem: string }
  | { tipo: 'falha'; mensagem: string }
  | { tipo: 'sessao'; mensagem: string }
  | { tipo: 'recusado'; mensagem: string; codigo: string; status: number; campos?: Record<string, string> }

/** Destino da fila. Trocar o adapter liga a fila a outro backend sem mudar o caixa. */
export interface SyncAdapter {
  enviar(evento: EventoSync): Promise<ResultadoEnvio>
}

/** Envia ao backend Spring deste sistema; o UUID do evento vai como Idempotency-Key (reenvio não duplica). */
export class HttpSyncAdapter implements SyncAdapter {
  async enviar(e: EventoSync): Promise<ResultadoEnvio> {
    try {
      const resposta = await api.post<unknown>(e.caminho, e.corpo, e.id)
      const id = (resposta as { id?: unknown } | undefined)?.id
      return { tipo: 'ok', resposta, recursoId: typeof id === 'number' ? id : undefined }
    } catch (erro) {
      // Cancelamento guardado de uma venda que já foi cancelada por outro caminho: o objetivo foi atingido.
      if (e.tipo === 'CANCELAMENTO_VENDA' && erro instanceof ApiErro && erro.codigo === 'VENDA_JA_CANCELADA') return { tipo: 'ok', resposta: undefined }
      return classificar(erro)
    }
  }
}

export function classificar(erro: unknown): ResultadoEnvio {
  if (!(erro instanceof ApiErro)) return { tipo: 'indisponivel', mensagem: 'Falha inesperada ao enviar. Nova tentativa em instantes.' }
  if (erro.status === 0 || erro.codigo === 'RESPOSTA_INVALIDA' || erro.status === 502 || erro.status === 503 || erro.status === 504) return { tipo: 'indisponivel', mensagem: erro.message }
  if (erro.status >= 500) return { tipo: 'falha', mensagem: erro.message }
  if (erro.status === 401 || erro.status === 403) return { tipo: 'sessao', mensagem: 'Entre novamente no sistema para enviar as operações guardadas.' }
  if (erro.status === 429 || erro.codigo === 'TENTE_NOVAMENTE') return { tipo: 'indisponivel', mensagem: erro.message }
  return { tipo: 'recusado', mensagem: erro.message, codigo: erro.codigo, status: erro.status, campos: erro.campos }
}

/**
 * Servidor simulado em memória, para testes e demonstração. Guarda o que recebeu por UUID:
 * reenviar o mesmo evento devolve a mesma resposta, como o backend real.
 */
export class MockSyncAdapter implements SyncAdapter {
  online = true
  sessaoValida = true
  /** Devolva uma mensagem para simular recusa de regra de negócio. */
  recusar: (e: EventoSync) => string | null = () => null
  /** Devolva true para simular erro interno do servidor (500). */
  quebrar: (e: EventoSync) => boolean = () => false
  /** Chamado antes de responder (para simular ações do caixa durante o envio). */
  aoReceber: (e: EventoSync) => void | Promise<void> = () => {}
  readonly recebidos = new Map<string, { recursoId: number; corpo: unknown }>()
  readonly enviados: string[] = []
  chamadas = 0
  private proximoId = 1

  async enviar(e: EventoSync): Promise<ResultadoEnvio> {
    this.chamadas++
    this.enviados.push(e.id)
    await this.aoReceber(e)
    if (!this.online) return { tipo: 'indisponivel', mensagem: 'Sem conexão (simulado).' }
    if (!this.sessaoValida) return { tipo: 'sessao', mensagem: 'Sessão expirada (simulado).' }
    const anterior = this.recebidos.get(e.id)
    if (anterior) return { tipo: 'ok', resposta: { id: anterior.recursoId }, recursoId: anterior.recursoId }
    if (this.quebrar(e)) return { tipo: 'falha', mensagem: 'Erro interno (simulado).' }
    const motivo = this.recusar(e)
    if (motivo) return { tipo: 'recusado', mensagem: motivo, codigo: 'REGRA', status: 422 }
    const recursoId = this.proximoId++
    this.recebidos.set(e.id, { recursoId, corpo: e.corpo })
    return { tipo: 'ok', resposta: { id: recursoId }, recursoId }
  }
}
