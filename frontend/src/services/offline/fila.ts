import { ApiErro } from '../api.ts'
import type { Armazenamento, EventoSync, TipoEvento } from './armazenamento.ts'
import type { ResultadoEnvio, SyncAdapter } from './sync.ts'

export type ResultadoRegistro<T> = { estado: 'enviado'; resposta: T; completa: boolean } | { estado: 'pendente'; mensagem: string }

export interface NovoEvento {
  /** UUID do evento: o mesmo em todas as tentativas (Idempotency-Key). */
  id: string
  tipo: TipoEvento
  caminho: string
  corpo: unknown
  resumo: string
  /** Criado sem sessão validada pelo servidor: só é enviado depois que o administrador confirmar. */
  aguardaConfirmacao?: boolean
}

export interface ResumoFila { pendentes: number; erros: number; aguardandoConfirmacao: number; precisaEntrar: boolean; ultimoErro: string | null }

/** Erro interno do servidor que se repete: depois disso o evento vira "erro" e a fila segue. */
export const MAX_FALHAS_SERVIDOR = 3

let contador = 0
const proximaSeq = () => Date.now() * 1000 + (contador++ % 1000)

/** Compara o conteúdo da operação ignorando o carimbo de hora do caixa (muda a cada clique). */
function mesmoConteudo(a: unknown, b: unknown): boolean {
  const limpar = (c: unknown) => JSON.stringify(c, (k, v: unknown) => (k === 'registradoNoCaixaEm' ? undefined : v))
  return limpar(a) === limpar(b)
}

/**
 * Fila local de sincronização. Cada operação é gravada no navegador ANTES do envio;
 * depois é enviada em ordem. Sem conexão, fica pendente e o caixa continua trabalhando.
 */
export class FilaSync {
  private ouvintes = new Set<() => void>()
  private eventos: EventoSync[] = []
  private processando: Promise<void> | null = null
  private repetir = false
  private precisaEntrar = false
  /** Respostas das tentativas desta sessão (não são persistidas: só o id do recurso é). */
  private respostas = new Map<string, unknown>()

  constructor(private readonly armazenamento: Armazenamento, private readonly adapter: SyncAdapter) {}

  async carregar() {
    this.eventos = await this.armazenamento.listarEventos()
    this.avisar()
  }

  /**
   * Grava o evento e tenta enviar na hora. Se o servidor recusar agora (o caixa está vendo), o evento é descartado
   * e o erro é lançado para a tela mostrar. Sem conexão, devolve 'pendente'.
   */
  async registrar<T>(novo: NovoEvento): Promise<ResultadoRegistro<T>> {
    const existente = await this.armazenamento.lerEvento(novo.id)
    if (existente && existente.status !== 'descartado') {
      // Mesma chave com outro conteúdo (ex.: rascunho recuperado e editado): nunca enviar o conteúdo antigo calado.
      if (!mesmoConteudo(existente.corpo, novo.corpo)) {
        throw new ApiErro(409, 'OPERACAO_DUPLICADA', existente.status === 'enviado'
          ? 'Esta operação já foi enviada com outros dados. Confira em Sincronização antes de repetir.'
          : 'Esta operação já está guardada na fila com outros dados. Confira em Sincronização.')
      }
    } else {
      await this.salvar({ ...novo, seq: proximaSeq(), criadoEm: new Date().toISOString(), status: 'pendente', tentativas: 0, aguardaConfirmacao: novo.aguardaConfirmacao })
    }
    await this.processar()
    const atual = (await this.armazenamento.lerEvento(novo.id))!
    if (atual.status === 'enviado') {
      const guardada = this.respostas.get(atual.id)
      return { estado: 'enviado', resposta: (guardada ?? { id: atual.recursoId }) as T, completa: guardada !== undefined }
    }
    if (atual.status === 'erro') {
      await this.salvar({ ...atual, status: 'descartado' })
      throw new ApiErro(atual.statusErro ?? 422, atual.codigoErro ?? 'RECUSADO', atual.ultimoErro ?? 'O sistema recusou a operação.', atual.camposErro)
    }
    return { estado: 'pendente', mensagem: atual.ultimoErro ?? 'Sem conexão com o sistema.' }
  }

  /** Envia os pendentes em ordem; para no primeiro "indisponível" para não inverter a ordem. Só um envio por vez. */
  processar(): Promise<void> {
    if (this.processando) {
      // Um envio já está em andamento: ele fará mais uma passada para pegar o que foi gravado depois de começar.
      this.repetir = true
      return this.processando
    }
    const executar = async (): Promise<void> => {
      do {
        this.repetir = false
        if (!(await this.enviarPendentes())) break
      } while (this.repetir)
    }
    const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined
    // Entre abas: um único envio por vez no navegador.
    const envio = locks ? locks.request('loja-fila-sync', executar).then(() => undefined) : executar()
    this.processando = envio.finally(() => { this.processando = null })
    return this.processando
  }

  /** Uma passada pela fila. Devolve false se parou por falta de conexão/sessão ou erro do servidor. */
  private async enviarPendentes(): Promise<boolean> {
    let continuar = true
    for (const { id } of await this.armazenamento.listarEventos()) {
      // Sempre relê: o caixa pode ter descartado o evento enquanto a fila andava.
      const e = await this.armazenamento.lerEvento(id)
      if (!e || e.status !== 'pendente' || e.aguardaConfirmacao) continue
      let r: ResultadoEnvio
      try {
        r = await this.adapter.enviar(e)
      } catch {
        r = { tipo: 'indisponivel', mensagem: 'Falha inesperada ao enviar.' }
      }
      const tentativas = e.tentativas + 1
      if (r.tipo === 'ok') {
        this.respostas.set(e.id, r.resposta)
        this.precisaEntrar = false
        // Enviado vale mesmo se o caixa descartou no meio: o servidor já registrou.
        await this.atualizar(e.id, (x) => ({ ...x, tentativas, status: 'enviado', enviadoEm: new Date().toISOString(), recursoId: r.recursoId, ultimoErro: undefined, codigoErro: undefined }), true)
      } else if (r.tipo === 'recusado') {
        await this.atualizar(e.id, (x) => ({ ...x, tentativas, status: 'erro', ultimoErro: r.mensagem, codigoErro: r.codigo, statusErro: r.status, camposErro: r.campos }))
      } else if (r.tipo === 'falha') {
        const desiste = tentativas >= MAX_FALHAS_SERVIDOR
        await this.atualizar(e.id, (x) => ({ ...x, tentativas, status: desiste ? 'erro' : 'pendente', ultimoErro: r.mensagem, statusErro: 500, codigoErro: 'ERRO_INTERNO' }))
        if (!desiste) { continuar = false; break }
      } else {
        this.precisaEntrar = r.tipo === 'sessao'
        await this.atualizar(e.id, (x) => ({ ...x, tentativas, ultimoErro: r.mensagem }))
        continuar = false
        break
      }
    }
    this.eventos = await this.armazenamento.listarEventos()
    this.avisar()
    return continuar
  }

  /** Grava o resultado sobre a versão atual do evento (sem desfazer um descarte feito durante o envio). */
  private async atualizar(id: string, f: (e: EventoSync) => EventoSync, mesmoDescartado = false) {
    const atual = await this.armazenamento.lerEvento(id)
    if (!atual || (atual.status === 'descartado' && !mesmoDescartado)) return
    await this.salvar(f(atual))
  }

  /** Recolocar na fila um evento recusado (ex.: depois de dar entrada no estoque). Mesmo UUID: não duplica. */
  async reenviar(id: string) {
    const e = await this.armazenamento.lerEvento(id)
    if (!e || e.status !== 'erro') return
    await this.salvar({ ...e, status: 'pendente', tentativas: 0 })
    await this.processar()
  }

  /** O administrador confirma o envio de operações feitas sem sessão validada. */
  async confirmar(ids: string[]) {
    for (const id of ids) await this.atualizar(id, (e) => ({ ...e, aguardaConfirmacao: false }))
    await this.processar()
  }

  /** Retira da fila sem apagar: o registro fica no histórico como descartado. */
  async descartar(id: string) {
    const e = await this.armazenamento.lerEvento(id)
    if (!e || e.status === 'enviado') return
    await this.salvar({ ...e, status: 'descartado' })
  }

  evento(id: string) { return this.armazenamento.lerEvento(id) }

  async limparAoSair() {
    await this.armazenamento.limparAoSair()
    await this.carregar()
  }

  lista(): EventoSync[] { return this.eventos }

  resumo(): ResumoFila {
    const pendentes = this.eventos.filter((e) => e.status === 'pendente')
    return {
      pendentes: pendentes.length,
      erros: this.eventos.filter((e) => e.status === 'erro').length,
      aguardandoConfirmacao: pendentes.filter((e) => e.aguardaConfirmacao).length,
      precisaEntrar: this.precisaEntrar && pendentes.length > 0,
      ultimoErro: pendentes[0]?.ultimoErro ?? null,
    }
  }

  /** Itens de vendas ainda não enviadas, para descontar do estoque mostrado no caixa sem conexão. */
  reservado(): Map<number, number> {
    const m = new Map<number, number>()
    for (const e of this.eventos) {
      if (e.tipo !== 'VENDA' || e.status !== 'pendente') continue
      for (const i of (e.corpo as { itens?: { variacaoId: number; quantidade: number }[] }).itens ?? []) m.set(i.variacaoId, (m.get(i.variacaoId) ?? 0) + i.quantidade)
    }
    return m
  }

  /** Valor a prazo (fiado + parcelado), em centavos, de vendas ainda não enviadas do cliente — para o limite sem conexão. */
  creditoPendente(clienteId: number): number {
    let total = 0
    for (const e of this.eventos) {
      if (e.tipo !== 'VENDA' || e.status !== 'pendente') continue
      const c = e.corpo as { clienteId?: number | null; pagamentos?: { forma: string; valor: number }[] }
      if (c.clienteId !== clienteId) continue
      for (const p of c.pagamentos ?? []) if (p.forma === 'FIADO' || p.forma === 'CREDIARIO') total += Math.round(p.valor * 100)
    }
    return total
  }

  assinar(f: () => void) {
    this.ouvintes.add(f)
    return () => { this.ouvintes.delete(f) }
  }

  private async salvar(e: EventoSync) {
    await this.armazenamento.salvarEvento(e)
    const i = this.eventos.findIndex((x) => x.id === e.id)
    this.eventos = i < 0 ? [...this.eventos, e].sort((a, b) => a.seq - b.seq) : this.eventos.map((x) => (x.id === e.id ? e : x))
    this.avisar()
  }

  private avisar() { for (const f of this.ouvintes) f() }
}
