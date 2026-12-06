import type { CatalogoCaixa } from '../../types/index.ts'

/** pendente: aguardando envio · enviado: confirmado pelo servidor · erro: recusado pelo servidor · descartado: retirado da fila pelo caixa. */
export type StatusEvento = 'pendente' | 'enviado' | 'erro' | 'descartado'
export type TipoEvento = 'VENDA' | 'CANCELAMENTO_VENDA' | 'RECEBIMENTO' | 'MOVIMENTACAO_ESTOQUE'

/** Toda operação que altera dados vira um evento com UUID gerado no navegador (usado como Idempotency-Key). */
export interface EventoSync {
  id: string
  seq: number
  tipo: TipoEvento
  caminho: string
  corpo: unknown
  resumo: string
  criadoEm: string
  status: StatusEvento
  tentativas: number
  ultimoErro?: string
  codigoErro?: string
  statusErro?: number
  camposErro?: Record<string, string>
  /** Criado sem sessão validada (sistema fora do ar ao abrir): só sai depois que o administrador confirmar. */
  aguardaConfirmacao?: boolean
  enviadoEm?: string
  recursoId?: number
}

/** Camada de repositório: a fila e o caixa não sabem onde os dados ficam. */
export interface Armazenamento {
  listarEventos(): Promise<EventoSync[]>
  lerEvento(id: string): Promise<EventoSync | undefined>
  salvarEvento(e: EventoSync): Promise<void>
  lerCatalogo(): Promise<CatalogoCaixa | null>
  salvarCatalogo(c: CatalogoCaixa): Promise<void>
  /** Ao sair da conta: apaga a cópia do catálogo e o histórico já enviado; preserva o que ainda não chegou ao servidor. */
  limparAoSair(): Promise<void>
}

const ordenar = (l: EventoSync[]) => l.sort((a, b) => a.seq - b.seq)

export class ArmazenamentoMemoria implements Armazenamento {
  private eventos = new Map<string, EventoSync>()
  private catalogo: CatalogoCaixa | null = null
  async listarEventos() { return ordenar([...this.eventos.values()].map((e) => structuredClone(e))) }
  async lerEvento(id: string) { const e = this.eventos.get(id); return e && structuredClone(e) }
  async salvarEvento(e: EventoSync) { this.eventos.set(e.id, structuredClone(e)) }
  async lerCatalogo() { return this.catalogo && structuredClone(this.catalogo) }
  async salvarCatalogo(c: CatalogoCaixa) { this.catalogo = structuredClone(c) }
  async limparAoSair() {
    this.catalogo = null
    for (const [id, e] of this.eventos) if (e.status === 'enviado' || e.status === 'descartado') this.eventos.delete(id)
  }
}

const BANCO = 'loja-pdv'
const VERSAO = 1

function promessa<T>(r: IDBRequest<T>): Promise<T> {
  return new Promise((ok, falha) => { r.onsuccess = () => ok(r.result); r.onerror = () => falha(r.error) })
}

function concluida(t: IDBTransaction): Promise<void> {
  return new Promise((ok, falha) => { t.oncomplete = () => ok(); t.onerror = () => falha(t.error); t.onabort = () => falha(t.error) })
}

/** IndexedDB: sobrevive a recarga, fechamento do navegador e queda do sistema (diferente do sessionStorage/localStorage). */
export class ArmazenamentoIndexedDb implements Armazenamento {
  private banco: Promise<IDBDatabase> | null = null

  private abrir(): Promise<IDBDatabase> {
    this.banco ??= new Promise((ok, falha) => {
      const r = indexedDB.open(BANCO, VERSAO)
      r.onupgradeneeded = () => {
        const db = r.result
        if (!db.objectStoreNames.contains('eventos')) db.createObjectStore('eventos', { keyPath: 'id' }).createIndex('seq', 'seq')
        if (!db.objectStoreNames.contains('catalogo')) db.createObjectStore('catalogo')
      }
      r.onsuccess = () => ok(r.result)
      r.onerror = () => { this.banco = null; falha(r.error) }
      r.onblocked = () => falha(new Error('Feche as outras abas do sistema e tente novamente.'))
    })
    return this.banco
  }

  async listarEventos() {
    const db = await this.abrir()
    return promessa(db.transaction('eventos').objectStore('eventos').index('seq').getAll() as IDBRequest<EventoSync[]>)
  }

  async lerEvento(id: string) {
    const db = await this.abrir()
    return promessa(db.transaction('eventos').objectStore('eventos').get(id) as IDBRequest<EventoSync | undefined>)
  }

  async salvarEvento(e: EventoSync) {
    const db = await this.abrir()
    const t = db.transaction('eventos', 'readwrite')
    t.objectStore('eventos').put(e)
    await concluida(t) // só retorna depois de gravado em disco pelo navegador
  }

  async lerCatalogo() {
    const db = await this.abrir()
    return (await promessa(db.transaction('catalogo').objectStore('catalogo').get('atual') as IDBRequest<CatalogoCaixa | undefined>)) ?? null
  }

  async salvarCatalogo(c: CatalogoCaixa) {
    const db = await this.abrir()
    const t = db.transaction('catalogo', 'readwrite')
    t.objectStore('catalogo').put(c, 'atual')
    await concluida(t)
  }

  async limparAoSair() {
    const db = await this.abrir()
    const t = db.transaction(['eventos', 'catalogo'], 'readwrite')
    t.objectStore('catalogo').clear()
    const eventos = t.objectStore('eventos')
    const todos = await promessa(eventos.getAll() as IDBRequest<EventoSync[]>)
    for (const e of todos) if (e.status === 'enviado' || e.status === 'descartado') eventos.delete(e.id)
    await concluida(t)
  }
}
