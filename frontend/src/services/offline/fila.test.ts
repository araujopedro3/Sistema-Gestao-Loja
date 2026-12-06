import { beforeEach, describe, expect, it } from 'vitest'
import { ApiErro } from '../api.ts'
import { ArmazenamentoMemoria } from './armazenamento.ts'
import { FilaSync, MAX_FALHAS_SERVIDOR, type NovoEvento } from './fila.ts'
import { classificar, MockSyncAdapter } from './sync.ts'

const venda = (id: string, variacaoId = 1, quantidade = 1): NovoEvento => ({
  id, tipo: 'VENDA', caminho: '/vendas', resumo: `Venda ${id}`,
  corpo: { itens: [{ variacaoId, quantidade }], pagamentos: [{ forma: 'DINHEIRO', valor: 10 }] },
})

describe('fila de sincronização', () => {
  let armazenamento: ArmazenamentoMemoria
  let servidor: MockSyncAdapter
  let fila: FilaSync

  beforeEach(async () => {
    armazenamento = new ArmazenamentoMemoria()
    servidor = new MockSyncAdapter()
    fila = new FilaSync(armazenamento, servidor)
    await fila.carregar()
  })

  it('com conexão, envia na hora e devolve a resposta do servidor', async () => {
    const r = await fila.registrar<{ id: number }>(venda('a'))
    expect(r).toEqual({ estado: 'enviado', resposta: { id: 1 }, completa: true })
    expect(fila.resumo().pendentes).toBe(0)
    expect((await armazenamento.lerEvento('a'))!.status).toBe('enviado')
  })

  it('sem conexão, grava como pendente e o caixa continua', async () => {
    servidor.online = false
    const r = await fila.registrar(venda('a'))
    expect(r.estado).toBe('pendente')
    expect(fila.resumo().pendentes).toBe(1)
    expect(servidor.recebidos.size).toBe(0)
  })

  it('ao voltar a conexão, envia em ordem e não duplica', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    await fila.registrar(venda('b'))
    await fila.registrar(venda('c'))
    servidor.online = true
    await fila.processar()
    expect([...servidor.recebidos.keys()]).toEqual(['a', 'b', 'c'])
    expect(fila.resumo().pendentes).toBe(0)
    // Processar de novo não reenvia o que já foi enviado.
    const chamadas = servidor.chamadas
    await fila.processar()
    expect(servidor.chamadas).toBe(chamadas)
  })

  it('reenviar o mesmo UUID (ex.: resposta perdida ou clique duplo) não duplica a venda', async () => {
    await fila.registrar(venda('a'))
    // Simula: o servidor gravou, mas o navegador não soube (evento volta a pendente).
    const e = (await armazenamento.lerEvento('a'))!
    await armazenamento.salvarEvento({ ...e, status: 'pendente' })
    await fila.carregar()
    await fila.processar()
    await fila.registrar(venda('a'))
    expect(servidor.recebidos.size).toBe(1)
    expect((await armazenamento.lerEvento('a'))!.recursoId).toBe(1)
  })

  it('para no primeiro envio indisponível para não inverter a ordem', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    await fila.registrar(venda('b'))
    expect(servidor.chamadas).toBe(2) // uma tentativa por registro, sempre começando pelo mais antigo
    await fila.processar()
    expect(servidor.chamadas).toBe(3)
  })

  it('envios simultâneos usam um único processamento', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    servidor.online = true
    await Promise.all([fila.processar(), fila.processar(), fila.processar()])
    expect(servidor.recebidos.size).toBe(1)
    expect(servidor.chamadas).toBe(2)
  })

  it('recusa na hora: lança o erro para a tela e não fica na fila', async () => {
    servidor.recusar = () => 'Estoque insuficiente'
    await expect(fila.registrar(venda('a'))).rejects.toThrow('Estoque insuficiente')
    expect(fila.resumo()).toMatchObject({ pendentes: 0, erros: 0 })
    expect((await armazenamento.lerEvento('a'))!.status).toBe('descartado')
  })

  it('recusa durante a sincronização: vira erro, as seguintes continuam e pode ser reenviada', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    await fila.registrar(venda('b'))
    servidor.online = true
    servidor.recusar = (e) => (e.id === 'a' ? 'Estoque insuficiente' : null)
    await fila.processar()
    expect((await armazenamento.lerEvento('a'))!.status).toBe('erro')
    expect((await armazenamento.lerEvento('b'))!.status).toBe('enviado')
    expect(fila.resumo()).toMatchObject({ pendentes: 0, erros: 1 })
    servidor.recusar = () => null
    await fila.reenviar('a')
    expect((await armazenamento.lerEvento('a'))!.status).toBe('enviado')
    expect(servidor.recebidos.size).toBe(2)
  })

  it('sessão expirada mantém pendente e pede para entrar', async () => {
    servidor.sessaoValida = false
    await fila.registrar(venda('a'))
    expect(fila.resumo()).toMatchObject({ pendentes: 1, precisaEntrar: true })
    servidor.sessaoValida = true
    await fila.processar()
    expect(fila.resumo()).toMatchObject({ pendentes: 0, precisaEntrar: false })
  })

  it('descartar não apaga: o evento fica no histórico', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    await fila.descartar('a')
    servidor.online = true
    await fila.processar()
    expect(servidor.recebidos.size).toBe(0)
    expect((await armazenamento.lerEvento('a'))!.status).toBe('descartado')
  })

  it('reserva o estoque das vendas pendentes', async () => {
    servidor.online = false
    await fila.registrar(venda('a', 7, 2))
    await fila.registrar(venda('b', 7, 1))
    expect(fila.reservado().get(7)).toBe(3)
  })

  it('ao sair, mantém o que ainda não foi enviado', async () => {
    await fila.registrar(venda('a'))
    servidor.online = false
    await fila.registrar(venda('b'))
    await fila.limparAoSair()
    expect(fila.lista().map((e) => e.id)).toEqual(['b'])
  })
})

describe('fila: casos encontrados na revisão', () => {
  let armazenamento: ArmazenamentoMemoria
  let servidor: MockSyncAdapter
  let fila: FilaSync

  beforeEach(async () => {
    armazenamento = new ArmazenamentoMemoria()
    servidor = new MockSyncAdapter()
    fila = new FilaSync(armazenamento, servidor)
    await fila.carregar()
  })

  it('descartar durante o envio impede o envio daquele evento (não duplica)', async () => {
    servidor.online = false
    for (const id of ['a', 'b', 'c']) await fila.registrar(venda(id))
    servidor.online = true
    servidor.enviados.length = 0
    servidor.aoReceber = async (e) => { if (e.id === 'a') await fila.descartar('c') }
    await fila.processar()
    expect(servidor.enviados).toEqual(['a', 'b'])
    expect((await armazenamento.lerEvento('c'))!.status).toBe('descartado')
  })

  it('queda durante o envio não desfaz um descarte', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    servidor.aoReceber = async () => { await fila.descartar('a') }
    await fila.processar()
    expect((await armazenamento.lerEvento('a'))!.status).toBe('descartado')
  })

  it('erro interno que se repete vira "erro" e não trava as vendas seguintes', async () => {
    servidor.online = false
    await fila.registrar(venda('x'))
    await fila.registrar(venda('y'))
    servidor.online = true
    servidor.quebrar = (e) => e.id === 'x'
    for (let i = 0; i < MAX_FALHAS_SERVIDOR; i++) await fila.processar()
    expect((await armazenamento.lerEvento('x'))!.status).toBe('erro')
    expect((await armazenamento.lerEvento('y'))!.status).toBe('enviado')
  })

  it('evento registrado durante um envio em andamento sai na mesma chamada', async () => {
    servidor.online = false
    await fila.registrar(venda('a'))
    servidor.online = true
    let novo: Promise<unknown> | null = null
    servidor.aoReceber = (e) => { if (e.id === 'a') novo = fila.registrar(venda('b')) }
    await fila.processar()
    await expect(novo).resolves.toMatchObject({ estado: 'enviado' })
  })

  it('mesma chave com outro conteúdo é recusada (rascunho editado não envia o antigo)', async () => {
    await fila.registrar(venda('a', 1, 1))
    await expect(fila.registrar(venda('a', 1, 2))).rejects.toMatchObject({ codigo: 'OPERACAO_DUPLICADA' })
    // O carimbo de hora do caixa não conta como conteúdo diferente.
    const comHora = (h: string): NovoEvento => ({ ...venda('h'), corpo: { itens: [], registradoNoCaixaEm: h } })
    await fila.registrar(comHora('2026-01-01T10:00:00Z'))
    await expect(fila.registrar(comHora('2026-01-01T10:00:05Z'))).resolves.toMatchObject({ estado: 'enviado' })
    expect(servidor.recebidos.size).toBe(2)
  })

  it('operação feita sem sessão confirmada só sai depois da confirmação', async () => {
    const r = await fila.registrar({ ...venda('a'), aguardaConfirmacao: true })
    expect(r.estado).toBe('pendente')
    expect(fila.resumo()).toMatchObject({ pendentes: 1, aguardandoConfirmacao: 1 })
    expect(servidor.recebidos.size).toBe(0)
    await fila.confirmar(['a'])
    expect(servidor.recebidos.size).toBe(1)
  })

  it('recusa guarda o status e os campos do servidor', async () => {
    servidor.recusar = () => 'Quantidade inválida'
    await expect(fila.registrar(venda('a'))).rejects.toMatchObject({ status: 422, codigo: 'REGRA' })
  })

  it('soma o valor a prazo pendente por cliente (limite sem conexão)', async () => {
    servidor.online = false
    await fila.registrar({ ...venda('a'), corpo: { clienteId: 5, pagamentos: [{ forma: 'PIX', valor: 10 }, { forma: 'FIADO', valor: 40.5 }] } })
    await fila.registrar({ ...venda('b'), corpo: { clienteId: 5, pagamentos: [{ forma: 'CREDIARIO', valor: 100 }] } })
    await fila.registrar({ ...venda('c'), corpo: { clienteId: 6, pagamentos: [{ forma: 'FIADO', valor: 999 }] } })
    expect(fila.creditoPendente(5)).toBe(14050)
  })
})

describe('classificação das respostas do servidor', () => {
  it('distingue queda, sessão e recusa', () => {
    expect(classificar(new ApiErro(0, 'SEM_CONEXAO', 'x')).tipo).toBe('indisponivel')
    expect(classificar(new ApiErro(503, 'ERRO', 'x')).tipo).toBe('indisponivel')
    expect(classificar(new ApiErro(500, 'ERRO_INTERNO', 'x')).tipo).toBe('falha')
    expect(classificar(new ApiErro(401, 'NAO_AUTENTICADO', 'x')).tipo).toBe('sessao')
    expect(classificar(new ApiErro(422, 'ESTOQUE_INSUFICIENTE', 'x'))).toMatchObject({ tipo: 'recusado', codigo: 'ESTOQUE_INSUFICIENTE' })
    expect(classificar(new ApiErro(409, 'OPERACAO_DUPLICADA', 'x')).tipo).toBe('recusado')
    expect(classificar(new ApiErro(409, 'TENTE_NOVAMENTE', 'x')).tipo).toBe('indisponivel')
  })
})
