/** Evita que a planilha interprete texto do usuário como fórmula. */
function celula(v: string | number | null | undefined): string {
  if (v === null || v === undefined) return ''
  if (typeof v === 'number') return String(v).replace('.', ',')
  const seguro = /^[=+\-@\t\r]/.test(v) ? `'${v}` : v
  return `"${seguro.replaceAll('"', '""')}"`
}

export function montarCsv(cabecalho: string[], linhas: (string | number | null | undefined)[][]): string {
  return [cabecalho, ...linhas].map((l) => l.map(celula).join(';')).join('\r\n')
}

export function baixarCsv(nome: string, cabecalho: string[], linhas: (string | number | null | undefined)[][]) {
  const blob = new Blob(['﻿' + montarCsv(cabecalho, linhas)], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${nome}.csv`
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
