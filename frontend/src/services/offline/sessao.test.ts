import { describe, expect, it } from 'vitest'
import { abertaSemConexao, aguardaConferencia, confirmarSessao, sessaoEncerrada } from './index.ts'

describe('conferência de operações feitas sem conexão', () => {
  it('login confirmado nesta aba e depois queda de conexão: o caixa segue sem pedir conferência', () => {
    sessaoEncerrada()
    confirmarSessao()
    abertaSemConexao() // a reconferência do login falhou porque o sistema caiu
    expect(aguardaConferencia()).toBe(false)
  })

  it('aba aberta com o sistema fora do ar (sessão nunca confirmada): pede conferência', () => {
    sessaoEncerrada()
    abertaSemConexao()
    expect(aguardaConferencia()).toBe(true)
    // Quando o servidor confirma o login, as próximas operações seguem normais.
    confirmarSessao()
    expect(aguardaConferencia()).toBe(false)
  })
})
