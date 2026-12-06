import { describe, expect, it } from 'vitest'
import { centavosDigitados, cpf, data, dataHora, dataHoraParaApi, hojeIso, mascaraMoeda, paraCentavos, telefone } from './formato.ts'

describe('dinheiro', () => {
  it('soma em centavos sem erro de ponto flutuante', () => {
    expect(paraCentavos(0.1) + paraCentavos(0.2)).toBe(30)
    expect(paraCentavos(1.005 * 1000) / 1000).toBeCloseTo(100.5)
    expect(paraCentavos(59.9) * 3).toBe(17970)
    expect(paraCentavos(19.99)).toBe(1999)
    expect(paraCentavos(999999999.99)).toBe(99999999999)
  })
  it('interpreta a digitação como centavos', () => {
    expect(centavosDigitados('')).toBe(0)
    expect(centavosDigitados('1.234,56')).toBe(123456)
    expect(centavosDigitados('abc5')).toBe(5)
    expect(centavosDigitados('9'.repeat(20))).toBe(99999999999)
  })
  it('formata a máscara em reais', () => {
    expect(mascaraMoeda(123456)).toBe('1.234,56')
    expect(mascaraMoeda(5)).toBe('0,05')
  })
})

describe('datas', () => {
  it('não converte fuso', () => {
    expect(data('2026-01-01')).toBe('01/01/2026')
    expect(dataHora('2026-01-01T23:59:10')).toBe('01/01/2026 às 23:59')
    expect(data(null)).toBe('—')
  })
  it('hoje usa a hora do servidor; outro dia usa meio-dia', () => {
    expect(dataHoraParaApi(hojeIso())).toBeNull()
    expect(dataHoraParaApi(null)).toBeNull()
    expect(dataHoraParaApi('2026-01-05')).toBe('2026-01-05T12:00:00')
  })
})

describe('documentos', () => {
  it('formata telefone e CPF', () => {
    expect(telefone('48999990000')).toBe('(48) 99999-0000')
    expect(telefone('4833330000')).toBe('(48) 3333-0000')
    expect(telefone('ramal 2')).toBe('ramal 2')
    expect(cpf('52998224725')).toBe('529.982.247-25')
  })
})
