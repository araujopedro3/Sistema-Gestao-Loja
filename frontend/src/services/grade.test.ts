import { expect, it } from 'vitest'
import { combinar, separarLista } from './grade.ts'

it('separa e elimina repetidos', () => expect(separarLista(' P, M ,, m; G')).toEqual(['P', 'M', 'G']))
it('gera todas as combinações', () => {
  expect(combinar(['P', 'M'], ['Preta', 'Branca'], [])).toHaveLength(4)
  expect(combinar([], ['Azul'], [])).toEqual([{ tamanho: '', cor: 'Azul', modelo: '' }])
  expect(combinar([], [], [])).toEqual([])
})
