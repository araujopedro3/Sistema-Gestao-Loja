import { dataIso, diasAtras, hojeIso } from '../services/formato.ts'

export interface Periodo { de: string; ate: string }

function inicioDoMes(): string {
  const d = new Date()
  return dataIso(new Date(d.getFullYear(), d.getMonth(), 1))
}
function mesPassado(): Periodo {
  const d = new Date()
  return { de: dataIso(new Date(d.getFullYear(), d.getMonth() - 1, 1)), ate: dataIso(new Date(d.getFullYear(), d.getMonth(), 0)) }
}

export const mesAtual = (): Periodo => ({ de: inicioDoMes(), ate: hojeIso() })

const atalhos: [string, () => Periodo][] = [
  ['Hoje', () => ({ de: hojeIso(), ate: hojeIso() })],
  ['7 dias', () => ({ de: diasAtras(6), ate: hojeIso() })],
  ['30 dias', () => ({ de: diasAtras(29), ate: hojeIso() })],
  ['Este mês', mesAtual],
  ['Mês passado', mesPassado],
]

export default function FiltroPeriodo({ periodo, aoMudar }: { periodo: Periodo; aoMudar: (p: Periodo) => void }) {
  return (
    <div className="nao-imprimir flex flex-wrap items-center gap-2" role="group" aria-label="Período">
      <div className="flex max-w-full overflow-x-auto rounded-lg border border-[#b9c2d3] bg-white">
        {atalhos.map(([nome, f]) => {
          const p = f()
          const ativo = p.de === periodo.de && p.ate === periodo.ate
          return (
            <button key={nome} type="button" aria-pressed={ativo} onClick={() => aoMudar(p)}
              className={`min-h-10 border-r border-borda px-3 text-sm font-semibold whitespace-nowrap last:border-0 ${ativo ? 'bg-denim-900 text-white' : 'text-denim-900 hover:bg-denim-50'}`}>{nome}</button>
          )
        })}
      </div>
      <div className="flex items-center gap-1.5">
        <input type="date" aria-label="De" className="campo w-auto! px-2! text-sm" value={periodo.de} max={periodo.ate} onChange={(e) => e.target.value && aoMudar({ de: e.target.value, ate: e.target.value > periodo.ate ? e.target.value : periodo.ate })} />
        <span className="text-suave">a</span>
        <input type="date" aria-label="Até" className="campo w-auto! px-2! text-sm" value={periodo.ate} min={periodo.de} onChange={(e) => e.target.value && aoMudar({ de: e.target.value < periodo.de ? e.target.value : periodo.de, ate: e.target.value })} />
      </div>
    </div>
  )
}
