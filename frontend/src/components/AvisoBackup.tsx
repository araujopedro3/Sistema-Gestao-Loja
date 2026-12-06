import { useQuery } from '@tanstack/react-query'
import { TriangleAlert } from 'lucide-react'
import { Link } from 'react-router-dom'
import { api } from '../services/api.ts'
import type { EstadoBackup } from '../types/index.ts'

export const useEstadoBackup = () =>
  useQuery({ queryKey: ['backup'], queryFn: () => api.get<EstadoBackup>('/backup/estado'), staleTime: 5 * 60_000, refetchInterval: 15 * 60_000 })

/** Faixa no topo de todas as telas quando o backup externo falhou ou está atrasado. */
export default function AvisoBackup() {
  const q = useEstadoBackup()
  if (!q.data?.alerta) return null
  return (
    <div role="alert" className="nao-imprimir mb-5 flex flex-wrap items-center gap-x-3 gap-y-1 rounded-xl border border-perigo/30 bg-perigo-fundo px-4 py-3 text-perigo">
      <TriangleAlert className="size-5 shrink-0" aria-hidden />
      <span className="flex-1"><strong>Backup: </strong>{q.data.mensagem}</span>
      <Link to="/configuracoes?aba=backup" className="font-semibold underline">Ver detalhes</Link>
    </div>
  )
}
