import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Check, Plus, X } from 'lucide-react'
import { useState, type RefObject } from 'react'
import { api, ApiErro, mensagemDe } from '../services/api.ts'
import type { Classificacao } from '../types/index.ts'
import { Botao, Entrada, Selecao } from './formulario.tsx'

type Recurso = 'categorias' | 'marcas'

/**
 * Devolve o id da categoria/marca com esse nome: reaproveita a existente (sem diferenciar maiúsculas)
 * ou cria uma nova. Usado quando o formulário é salvo com um nome digitado e ainda não confirmado no ✓.
 */
export async function garantirClassificacao(recurso: Recurso, nome: string, itens: Classificacao[]): Promise<number> {
  const alvo = nome.trim().toLocaleLowerCase('pt-BR')
  const existente = itens.find((c) => c.nome.trim().toLocaleLowerCase('pt-BR') === alvo)
  if (existente) return existente.id
  try {
    return (await api.post<Classificacao>(`/${recurso}`, { nome: nome.trim() })).id
  } catch (e) {
    // Criada em outra aba entre a listagem e agora: busca de novo.
    if (e instanceof ApiErro && e.codigo === 'NOME_DUPLICADO') {
      const atual = (await api.get<Classificacao[]>(`/${recurso}`)).find((c) => c.nome.trim().toLocaleLowerCase('pt-BR') === alvo)
      if (atual) return atual.id
    }
    throw e
  }
}

/** Resolve o valor final do campo no envio do formulário: nome pendente (digitado e não confirmado) tem prioridade. */
export async function valorFinal(recurso: Recurso, pendente: RefObject<string | null>, itens: Classificacao[], selecionado: number | null): Promise<number | null> {
  const nome = pendente.current?.trim()
  return nome ? garantirClassificacao(recurso, nome, itens) : selecionado
}

/**
 * Lista de categorias ou marcas com cadastro rápido no próprio formulário.
 * `pendente` recebe o nome digitado e ainda não salvo, para o formulário não descartá-lo calado ao ser enviado.
 */
export default function SelecaoClassificacao({ recurso, nome, itens, valor, aoMudar, id, pendente }: { recurso: Recurso; nome: string; itens: Classificacao[]; valor: number | null; aoMudar: (id: number | null) => void; id?: string; pendente?: RefObject<string | null> }) {
  const qc = useQueryClient()
  const [novo, setNovoEstado] = useState<string | null>(null)
  const setNovo = (v: string | null) => {
    setNovoEstado(v)
    if (pendente) pendente.current = v
  }
  const criar = useMutation({
    mutationFn: (n: string) => garantirClassificacao(recurso, n, itens),
    onSuccess: async (idCriado) => {
      await qc.invalidateQueries({ queryKey: [recurso] })
      aoMudar(idCriado)
      setNovo(null)
    },
  })
  if (novo !== null) {
    const salvar = () => { if (novo.trim()) criar.mutate(novo) }
    return (
      <div>
        <div className="flex gap-1.5">
          <Entrada id={id} autoFocus maxLength={80} placeholder={`Nome da ${nome}`} value={novo} onChange={(e) => setNovo(e.target.value)} onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); salvar() } if (e.key === 'Escape') setNovo(null) }} />
          <Botao variante="contorno" className="px-3!" aria-label={`Salvar ${nome}`} ocupado={criar.isPending} onClick={salvar}>{!criar.isPending && <Check className="size-4" />}</Botao>
          <Botao variante="sutil" className="px-3!" aria-label="Cancelar" onClick={() => setNovo(null)}><X className="size-4" /></Botao>
        </div>
        {criar.isError ? <p className="mt-1 text-sm text-perigo">{mensagemDe(criar.error)}</p>
          : novo.trim() && <p className="mt-1 text-sm text-suave">Será salva ao clicar no ✓ ou ao salvar o produto.</p>}
      </div>
    )
  }
  return (
    <div className="flex gap-1.5">
      <Selecao id={id} value={valor ?? ''} onChange={(e) => aoMudar(e.target.value ? Number(e.target.value) : null)}>
        <option value="">Sem {nome}</option>
        {itens.filter((c) => c.ativo || c.id === valor).map((c) => <option key={c.id} value={c.id}>{c.nome}</option>)}
      </Selecao>
      <Botao variante="contorno" className="px-3!" aria-label={`Nova ${nome}`} onClick={() => { criar.reset(); setNovo('') }}><Plus className="size-4" /></Botao>
    </div>
  )
}
