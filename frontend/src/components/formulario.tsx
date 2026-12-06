import { LoaderCircle, Search, X } from 'lucide-react'
import { useEffect, useId, useState, type ButtonHTMLAttributes, type InputHTMLAttributes, type ReactElement, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes, cloneElement } from 'react'
import { Link, type LinkProps } from 'react-router-dom'
import { centavosDigitados, mascaraMoeda } from '../services/formato.ts'

type Variante = 'primario' | 'contorno' | 'sutil' | 'perigo' | 'destaque'
const base = 'inline-flex items-center justify-center gap-2 rounded-lg font-semibold whitespace-nowrap transition-colors disabled:opacity-55 disabled:cursor-not-allowed'
const tamanhos = { normal: 'min-h-[42px] px-4', pequeno: 'min-h-9 px-3 text-sm', grande: 'min-h-13 px-6 text-lg' }
const variantes: Record<Variante, string> = {
  primario: 'bg-denim-900 text-white hover:bg-denim-800',
  destaque: 'bg-linha-600 text-white hover:bg-linha-700',
  contorno: 'border border-[#b9c2d3] bg-white text-denim-900 hover:bg-denim-50',
  sutil: 'text-denim-700 hover:bg-denim-100',
  perigo: 'border border-perigo/40 bg-white text-perigo hover:bg-perigo-fundo',
}
interface Estilo { variante?: Variante; tamanho?: keyof typeof tamanhos }

export function classeBotao({ variante = 'primario', tamanho = 'normal' }: Estilo = {}) {
  return `${base} ${tamanhos[tamanho]} ${variantes[variante]}`
}

export function Botao({ variante, tamanho, ocupado, className = '', children, type = 'button', disabled, ...p }: ButtonHTMLAttributes<HTMLButtonElement> & Estilo & { ocupado?: boolean }) {
  return (
    <button type={type} disabled={disabled || ocupado} aria-busy={ocupado || undefined} className={`${classeBotao({ variante, tamanho })} ${className}`} {...p}>
      {ocupado && <LoaderCircle className="size-4 animate-spin" aria-hidden />}{children}
    </button>
  )
}

export function LinkBotao({ variante, tamanho, className = '', ...p }: LinkProps & Estilo) {
  return <Link className={`${classeBotao({ variante, tamanho })} ${className}`} {...p} />
}

export function Campo({ rotulo, erro, ajuda, className = '', children }: { rotulo: string; erro?: string; ajuda?: ReactNode; className?: string; children: ReactElement<{ id?: string; 'aria-invalid'?: boolean; 'aria-describedby'?: string }> }) {
  const id = useId()
  const descricao = erro || ajuda ? `${id}-d` : undefined
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1 block text-sm font-semibold text-denim-900">{rotulo}</label>
      {cloneElement(children, { id, 'aria-invalid': erro ? true : undefined, 'aria-describedby': descricao })}
      {(erro || ajuda) && <p id={descricao} className={`mt-1 text-sm ${erro ? 'text-perigo' : 'text-suave'}`}>{erro || ajuda}</p>}
    </div>
  )
}

export const Entrada = ({ className = '', ...p }: InputHTMLAttributes<HTMLInputElement>) => <input className={`campo ${className}`} {...p} />
export const Area = ({ className = '', ...p }: TextareaHTMLAttributes<HTMLTextAreaElement>) => <textarea rows={3} className={`campo ${className}`} {...p} />
export const Selecao = ({ className = '', ...p }: SelectHTMLAttributes<HTMLSelectElement>) => <select className={`campo ${className}`} {...p} />

type PropsMoeda = Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'> & { centavos: number; aoMudar: (centavos: number) => void }

/** Entrada de dinheiro: os dígitos preenchem da direita para a esquerda, como em maquininhas. */
export function EntradaMoeda({ centavos, aoMudar, className = '', ...p }: PropsMoeda) {
  return (
    <span className="relative block">
      <span className="pointer-events-none absolute inset-y-0 left-3 flex items-center text-suave" aria-hidden>R$</span>
      <input className={`campo num pl-9! text-right ${className}`} inputMode="numeric" autoComplete="off" value={mascaraMoeda(centavos)}
        onFocus={(e) => e.currentTarget.select()} onChange={(e) => aoMudar(centavosDigitados(e.target.value))} {...p} />
    </span>
  )
}

/**
 * Número inteiro não negativo; permite apagar o campo durante a digitação.
 * Texto que não é inteiro ("1,5", "-3") fica visível e marcado como inválido (valor null) — nunca vira outro número calado.
 */
export function EntradaInteiro({ valor, aoMudar, className = '', ...p }: Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'> & { valor: number | null; aoMudar: (v: number | null) => void }) {
  const [invalido, setInvalido] = useState<string | null>(null)
  // Valor definido por fora (ex.: botões + e −) substitui o texto inválido.
  useEffect(() => { if (valor !== null) setInvalido(null) }, [valor])
  return (
    <input className={`campo num text-right ${className}`} inputMode="numeric" autoComplete="off" value={invalido ?? valor ?? ''}
      title={invalido !== null ? 'Use somente números inteiros.' : p.title}
      onFocus={(e) => e.currentTarget.select()}
      {...p}
      aria-invalid={invalido !== null || p['aria-invalid']}
      onChange={(e) => {
        const t = e.target.value.trim()
        if (/^\d{0,6}$/.test(t)) {
          setInvalido(null)
          aoMudar(t === '' ? null : Number(t))
        } else {
          setInvalido(t.slice(0, 12))
          aoMudar(null)
        }
      }} />
  )
}

export function Busca({ valor, aoMudar, rotulo, ...p }: { valor: string; aoMudar: (v: string) => void; rotulo: string } & Omit<InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'>) {
  return (
    <div className="relative min-w-full flex-1 sm:max-w-sm sm:min-w-56">
      <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-suave" aria-hidden />
      <input type="search" aria-label={rotulo} placeholder={rotulo} className="campo pl-9! [&::-webkit-search-cancel-button]:hidden" value={valor} onChange={(e) => aoMudar(e.target.value)} {...p} />
      {valor && <button type="button" aria-label="Limpar busca" onClick={() => aoMudar('')} className="absolute top-1/2 right-2 -translate-y-1/2 rounded p-1 text-suave hover:bg-denim-100"><X className="size-4" /></button>}
    </div>
  )
}

export function Marcador({ rotulo, className = '', ...p }: InputHTMLAttributes<HTMLInputElement> & { rotulo: ReactNode }) {
  return (
    <label className={`inline-flex min-h-9 items-center gap-2 ${className}`}>
      <input type="checkbox" className="size-4.5 accent-denim-700" {...p} /><span>{rotulo}</span>
    </label>
  )
}

/** Estado de formulário simples por nome de campo. */
export function useFormulario<T extends object>(inicial: T) {
  const [dados, setDados] = useState(inicial)
  const texto = (k: keyof T) => ({
    value: (dados[k] as string | null) ?? '',
    onChange: (e: { target: { value: string } }) => setDados((d) => ({ ...d, [k]: e.target.value })),
  })
  const mudar = <K extends keyof T>(k: K, v: T[K]) => setDados((d) => ({ ...d, [k]: v }))
  return { dados, setDados, texto, mudar }
}
