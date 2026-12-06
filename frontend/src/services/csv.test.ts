import { expect, it } from 'vitest'
import { montarCsv } from './csv.ts'

it('gera CSV no padrão brasileiro e neutraliza fórmulas', () => {
  expect(montarCsv(['A', 'B'], [['=HYPERLINK("x")', 10.5], ['ok; "aspas"', null]])).toBe(
    '"A";"B"\r\n"\'=HYPERLINK(""x"")";10,5\r\n"ok; ""aspas""";',
  )
})
