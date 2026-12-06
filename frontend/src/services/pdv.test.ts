import { describe, expect, it } from 'vitest'
import { calcularTroco, montarPagamentos, preverParcelas, somarMeses } from './pdv.ts'

describe('troco', () => {
  it('calcula o troco quando o entregue cobre o dinheiro', () => {
    expect(calcularTroco(10000, 7350)).toEqual({ troco: 2650, falta: 0 })
    expect(calcularTroco(7350, 7350)).toEqual({ troco: 0, falta: 0 })
  })
  it('mostra quanto falta quando o entregue é menor', () => {
    expect(calcularTroco(5000, 7350)).toEqual({ troco: 0, falta: 2350 })
  })
  it('sem valor entregue ou sem dinheiro não há troco', () => {
    expect(calcularTroco(0, 7350)).toEqual({ troco: 0, falta: 0 })
    expect(calcularTroco(5000, 0)).toEqual({ troco: 0, falta: 0 })
  })
})

describe('parcelas', () => {
  it('divide em partes iguais com os centavos na primeira (igual ao servidor)', () => {
    const p = preverParcelas(10000, 3, '2026-12-10')
    expect(p.map((x) => x.centavos)).toEqual([3334, 3333, 3333])
    expect(p.map((x) => x.vencimento)).toEqual(['2026-12-10', '2027-01-10', '2027-02-10'])
  })
  it('a soma das parcelas é sempre o total', () => {
    for (let n = 1; n <= 24; n++) {
      for (const v of [24, 100, 9999, 123457, 1000001]) {
        if (v < n) continue
        expect(preverParcelas(v, n, '2026-01-01').reduce((s, x) => s + x.centavos, 0)).toBe(v)
      }
    }
  })
  it('vencimento no fim do mês segue LocalDate.plusMonths', () => {
    expect(preverParcelas(40000, 4, '2027-01-31').map((x) => x.vencimento)).toEqual(['2027-01-31', '2027-02-28', '2027-03-31', '2027-04-30'])
    expect(somarMeses('2027-12-31', 2)).toBe('2028-02-29')
  })
  it('entradas inválidas não geram parcelas', () => {
    expect(preverParcelas(10000, 0, '2026-12-10')).toEqual([])
    expect(preverParcelas(10000, 25, '2026-12-10')).toEqual([])
    expect(preverParcelas(2, 3, '2026-12-10')).toEqual([])
    expect(preverParcelas(10000, 2, '')).toEqual([])
  })
})

describe('montagem dos pagamentos', () => {
  it('à vista: a última forma recebe o restante', () => {
    expect(montarPagamentos('AVISTA', [{ forma: 'PIX', centavos: 3000 }, { forma: 'DINHEIRO', centavos: 0 }], [], 10000))
      .toEqual([{ forma: 'PIX', centavos: 3000 }, { forma: 'DINHEIRO', centavos: 7000 }])
  })
  it('fiado e parcelado: entrada opcional e o restante a prazo', () => {
    expect(montarPagamentos('FIADO', [], [], 10000)).toEqual([{ forma: 'FIADO', centavos: 10000 }])
    expect(montarPagamentos('PARCELADO', [], [{ forma: 'PIX', centavos: 2500 }], 10000))
      .toEqual([{ forma: 'PIX', centavos: 2500 }, { forma: 'CREDIARIO', centavos: 7500 }])
  })
})
