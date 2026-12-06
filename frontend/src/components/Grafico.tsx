import { useId, useLayoutEffect, useRef, useState } from 'react'
import { data, reais, resumido } from '../services/formato.ts'

interface Ponto { rotulo: string; vendido: number; recebido: number }
const SERIES = [
  { chave: 'vendido', nome: 'Vendido', cor: '#3B62B0' },
  { chave: 'recebido', nome: 'Recebido', cor: '#CF7A33' },
] as const

const MESES = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']
const curto = (r: string) => (r.length === 7 ? `${MESES[Number(r.slice(5)) - 1]}/${r.slice(2, 4)}` : `${r.slice(8)}/${r.slice(5, 7)}`)
const longo = (r: string) => (r.length === 7 ? `${MESES[Number(r.slice(5)) - 1]} de ${r.slice(0, 4)}` : data(r))

/** Passo "redondo" para até 4 divisões do eixo. */
function escala(min: number, max: number) {
  const bruto = (max - min || 100) / 4
  const pot = 10 ** Math.floor(Math.log10(bruto))
  const passo = [1, 2, 2.5, 5, 10].map((m) => m * pot).find((p) => p >= bruto)!
  const base = Math.floor(min / passo) * passo
  const marcas: number[] = []
  for (let v = base; v < max + passo; v += passo) marcas.push(v)
  return marcas
}

export default function Grafico({ pontos, agrupamento }: { pontos: Ponto[]; agrupamento: 'DIA' | 'MES' }) {
  const caixa = useRef<HTMLDivElement>(null)
  const [largura, setLargura] = useState(640)
  const [ativo, setAtivo] = useState<number | null>(null)
  const [tabela, setTabela] = useState(false)
  const idDesc = useId()
  useLayoutEffect(() => {
    const el = caixa.current!
    const o = new ResizeObserver(() => setLargura(Math.max(260, el.clientWidth)))
    o.observe(el)
    return () => o.disconnect()
  }, [tabela])

  const alt = 250, m = { t: 14, d: 14, b: 28, e: 52 }
  const marcas = escala(Math.min(0, ...pontos.map((p) => p.recebido)), Math.max(1, ...pontos.flatMap((p) => [p.vendido, p.recebido])))
  const y0 = marcas[0]!, y1 = marcas.at(-1)!
  const x = (i: number) => m.e + (pontos.length === 1 ? (largura - m.e - m.d) / 2 : (i * (largura - m.e - m.d)) / (pontos.length - 1))
  const y = (v: number) => m.t + (1 - (v - y0) / (y1 - y0)) * (alt - m.t - m.b)
  const caminho = (k: 'vendido' | 'recebido') => pontos.map((p, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)} ${y(p[k]).toFixed(1)}`).join('')
  const passoX = Math.max(1, Math.ceil(pontos.length / Math.max(2, Math.floor((largura - m.e) / 70))))
  const p = ativo === null ? null : pontos[ativo]

  function apontar(clientX: number) {
    const r = caixa.current!.getBoundingClientRect()
    const i = Math.round(((clientX - r.left - m.e) / (largura - m.e - m.d)) * (pontos.length - 1))
    setAtivo(Math.max(0, Math.min(pontos.length - 1, Number.isFinite(i) ? i : 0)))
  }

  return (
    <div className="px-5 pb-4">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2 text-sm">
        <ul className="flex gap-4">{SERIES.map((s) => <li key={s.chave} className="flex items-center gap-2"><span className="h-0.5 w-5 rounded" style={{ background: s.cor }} aria-hidden />{s.nome}</li>)}</ul>
        <button type="button" onClick={() => setTabela(!tabela)} className="nao-imprimir rounded px-2 py-1 font-semibold text-denim-700 hover:bg-denim-100">{tabela ? 'Ver gráfico' : 'Ver tabela'}</button>
      </div>
      {tabela ? (
        <div className="max-h-64 overflow-auto">
          <table className="num w-full text-sm"><thead><tr className="text-left text-suave"><th scope="col" className="py-1">{agrupamento === 'DIA' ? 'Dia' : 'Mês'}</th><th scope="col" className="text-right">Vendido</th><th scope="col" className="text-right">Recebido</th></tr></thead>
            <tbody>{pontos.map((q) => <tr key={q.rotulo} className="border-t border-borda"><td className="py-1">{longo(q.rotulo)}</td><td className="text-right">{reais(q.vendido)}</td><td className="text-right">{reais(q.recebido)}</td></tr>)}</tbody></table>
        </div>
      ) : (
        <div ref={caixa} className="relative" style={{ touchAction: 'pan-y' }}>
          <svg width={largura} height={alt} role="img" tabIndex={0} aria-describedby={idDesc} aria-label="Valores vendidos e recebidos no período" className="block max-w-full"
            onPointerMove={(e) => apontar(e.clientX)} onPointerDown={(e) => apontar(e.clientX)} onPointerLeave={() => setAtivo(null)} onBlur={() => setAtivo(null)}
            onKeyDown={(e) => {
              if (e.key === 'ArrowRight') setAtivo((a) => Math.min(pontos.length - 1, (a ?? -1) + 1))
              if (e.key === 'ArrowLeft') setAtivo((a) => Math.max(0, (a ?? pontos.length) - 1))
            }}>
            <desc id={idDesc}>Use as setas para percorrer os valores ou abra a tabela.</desc>
            {marcas.map((v) => (
              <g key={v}><line x1={m.e} x2={largura - m.d} y1={y(v)} y2={y(v)} stroke={v === 0 ? '#b9c2d3' : '#e6eaf1'} />
                <text x={m.e - 8} y={y(v)} dy="0.32em" textAnchor="end" fontSize="12" fill="#566176">{resumido(v)}</text></g>
            ))}
            {pontos.map((q, i) => i % passoX === 0 && <text key={q.rotulo} x={x(i)} y={alt - 8} textAnchor="middle" fontSize="12" fill="#566176">{curto(q.rotulo)}</text>)}
            {ativo !== null && <line x1={x(ativo)} x2={x(ativo)} y1={m.t} y2={alt - m.b} stroke="#7c879b" />}
            {SERIES.map((s) => <path key={s.chave} d={caminho(s.chave)} fill="none" stroke={s.cor} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />)}
            {SERIES.map((s) => (ativo !== null || pontos.length === 1) && (
              <circle key={s.chave} cx={x(ativo ?? 0)} cy={y(pontos[ativo ?? 0]![s.chave])} r="4.5" fill={s.cor} stroke="#fff" strokeWidth="2" />
            ))}
          </svg>
          {p && (
            <div className="pointer-events-none absolute top-1 rounded-lg border border-borda bg-white px-3 py-2 text-sm shadow-lg" style={x(ativo!) > largura / 2 ? { right: largura - x(ativo!) + 10 } : { left: x(ativo!) + 10 }}>
              <p className="text-suave">{longo(p.rotulo)}</p>
              {SERIES.map((s) => <p key={s.chave} className="flex items-center gap-2"><span className="h-0.5 w-3.5 rounded" style={{ background: s.cor }} aria-hidden /><strong className="num">{reais(p[s.chave])}</strong><span className="text-suave">{s.nome}</span></p>)}
            </div>
          )}
        </div>
      )}
    </div>
  )
}
