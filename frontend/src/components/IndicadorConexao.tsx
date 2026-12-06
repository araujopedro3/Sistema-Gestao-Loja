import { CloudOff, Wifi } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useConexao, useFila } from '../services/offline/index.ts'

/**
 * Sempre visível, só o ícone: verde conectado, âmbar sem conexão. Um número no canto indica operações
 * aguardando envio (âmbar) ou que exigem atenção (vermelho). O texto completo fica na dica e para leitores de tela.
 */
export default function IndicadorConexao() {
  const { online, simulando } = useConexao()
  const { resumo } = useFila()
  const situacao = online ? 'Conectado' : simulando ? 'Sem conexão (simulado)' : 'Sem conexão'
  const avisos = [
    resumo.pendentes > 0 && `${resumo.pendentes} ${resumo.pendentes === 1 ? 'pendente' : 'pendentes'}`,
    resumo.precisaEntrar && 'entre de novo para enviar',
    resumo.aguardandoConfirmacao > 0 && `${resumo.aguardandoConfirmacao} p/ conferir`,
    resumo.erros > 0 && `${resumo.erros} com erro`,
  ].filter(Boolean) as string[]
  const urgente = resumo.erros > 0 || resumo.precisaEntrar
  const contagem = resumo.pendentes + resumo.aguardandoConfirmacao + resumo.erros
  const dica = [situacao, ...avisos].join(' · ') + '. Ver a fila de sincronização.'
  return (
    <Link to="/sincronizacao" aria-live="polite" title={dica}
      className="relative grid size-9 shrink-0 place-items-center rounded-lg hover:bg-denim-800/60">
      {online ? <Wifi className="size-5 text-emerald-400" aria-hidden /> : <CloudOff className="size-5 text-amber-400" aria-hidden />}
      <span className="sr-only"><span data-testid="conexao">{situacao}</span>{resumo.pendentes > 0 && <span data-testid="pendentes">, {avisos[0]}</span>}
        {avisos.slice(resumo.pendentes > 0 ? 1 : 0).map((a) => `, ${a}`)}</span>
      {(contagem > 0 || urgente) && (
        <span aria-hidden className={`absolute -top-0.5 -right-0.5 grid min-w-4.5 place-items-center rounded-full px-1 text-[11px] leading-4.5 font-bold ${urgente ? 'bg-red-600 text-white' : 'bg-amber-500 text-denim-950'}`}>
          {contagem > 0 ? (contagem > 99 ? '99+' : contagem) : '!'}
        </span>
      )}
    </Link>
  )
}
