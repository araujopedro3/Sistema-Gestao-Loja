import { useQuery } from '@tanstack/react-query'
import { RefreshCw, Trash2, Upload } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import { Vazio } from '../components/estados.tsx'
import { Botao, Marcador } from '../components/formulario.tsx'
import { Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Indicador, Selo } from '../components/visual.tsx'
import { useTitulo } from '../hooks/util.ts'
import { api } from '../services/api.ts'
import { definirSimulacao, verificarConexao } from '../services/offline/conexao.ts'
import type { EventoSync } from '../services/offline/armazenamento.ts'
import { fila, persistente, useConexao, useFila } from '../services/offline/index.ts'
import { dataHora } from '../services/formato.ts'

const SITUACAO: Record<EventoSync['status'], [string, 'cobre' | 'ok' | 'perigo' | 'neutro']> = {
  pendente: ['Pendente', 'cobre'], enviado: ['Enviado', 'ok'], erro: ['Recusado', 'perigo'], descartado: ['Descartado', 'neutro'],
}

export default function Sincronizacao() {
  useTitulo('Sincronização')
  const avisar = useAvisar()
  const { online, simulando } = useConexao()
  const { eventos, resumo } = useFila()
  const [enviando, setEnviando] = useState(false)
  const demo = useQuery({ queryKey: ['demo', simulando], queryFn: () => api.get<{ habilitado: boolean }>('/demo'), staleTime: Infinity, retry: false, placeholderData: (anterior) => anterior })
  const lista = [...eventos].reverse()

  async function enviarAgora() {
    setEnviando(true)
    try {
      await verificarConexao()
      await fila.processar()
      const r = fila.resumo()
      avisar(r.pendentes === 0 ? 'ok' : 'erro', r.pendentes === 0 ? 'Fila sincronizada.' : r.precisaEntrar ? 'Entre novamente no sistema para enviar.' : 'O sistema ainda não respondeu. Nova tentativa automática em instantes.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <>
      <Cabecalho titulo="Sincronização" descricao="Operações feitas neste computador e o envio ao sistema"
        acoes={<Botao variante="destaque" ocupado={enviando} disabled={resumo.pendentes === 0} onClick={() => void enviarAgora()}><Upload className="size-4" aria-hidden />Enviar agora</Botao>} />
      <div className="space-y-5">
        <section aria-label="Resumo" className="cartao grid gap-5 p-5 sm:grid-cols-3">
          <Indicador rotulo="Conexão com o sistema" valor={online ? 'Conectado' : 'Sem conexão'} tom={online ? 'ok' : 'perigo'} detalhe={online ? 'As operações são enviadas na hora.' : 'O caixa continua funcionando; o envio é automático quando voltar.'} />
          <Indicador rotulo="Aguardando envio" valor={resumo.pendentes} detalhe={resumo.precisaEntrar ? 'É preciso entrar novamente no sistema.' : resumo.ultimoErro ?? 'Enviadas em ordem, sem duplicar.'} />
          <Indicador rotulo="Recusadas pelo sistema" valor={resumo.erros} tom={resumo.erros > 0 ? 'perigo' : undefined} detalhe="Confira o motivo; reenviar só resolve se a situação mudou." />
        </section>
        {resumo.aguardandoConfirmacao > 0 && (
          <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-aviso-fundo px-4 py-3 text-aviso">
            <p><strong>{resumo.aguardandoConfirmacao} {resumo.aguardandoConfirmacao === 1 ? 'operação feita' : 'operações feitas'} com o sistema fora do ar e sem login confirmado.</strong> Confira na lista abaixo antes de enviar.</p>
            <Botao variante="destaque" tamanho="pequeno" onClick={() => void fila.confirmar(eventos.filter((e) => e.status === 'pendente' && e.aguardaConfirmacao).map((e) => e.id))}>Conferi, enviar todas</Botao>
          </div>
        )}
        {!persistente && <p className="rounded-lg bg-perigo-fundo px-4 py-3 text-perigo">Este navegador não permite guardar dados localmente: as operações sem conexão se perdem ao fechar a aba. Use o Chrome ou o Edge fora da janela anônima.</p>}

        <Cartao titulo="Operações">
          {lista.length === 0 ? <Vazio titulo="Nenhuma operação guardada" texto="Vendas, cancelamentos, recebimentos e movimentações feitos sem conexão aparecem aqui até serem enviados." /> : (
            <Tabela legenda="Operações da fila" itens={lista} chave={(e) => e.id} colunas={[
              { titulo: 'Operação', principal: true, celula: (e) => <span><span className="font-semibold">{e.resumo}</span>{e.ultimoErro && e.status !== 'enviado' && <span className="block text-sm text-suave">{e.ultimoErro}</span>}<span className="block font-mono text-xs text-suave">{e.id}</span></span> },
              { titulo: 'Feita em', celula: (e) => <span className="num">{dataHora(e.criadoEm.length > 19 ? toLocal(e.criadoEm) : e.criadoEm)}</span> },
              { titulo: 'Situação', celula: (e) => e.status === 'pendente' && e.aguardaConfirmacao ? <Selo tom="aviso">Aguarda sua confirmação</Selo> : <Selo tom={SITUACAO[e.status][1]}>{SITUACAO[e.status][0]}</Selo> },
              { titulo: 'Tentativas', direita: true, celula: (e) => e.tentativas },
              { titulo: 'Resultado', celula: (e) => e.status === 'enviado' && e.recursoId && e.tipo === 'VENDA' ? <Link className="font-semibold text-denim-700 hover:underline" to={`/vendas/${e.recursoId}`}>Venda nº {e.recursoId}</Link> : null },
              { titulo: 'Ações', direita: true, celula: (e) => (
                <span className="inline-flex gap-1">
                  {e.status === 'erro' && <Botao variante="contorno" tamanho="pequeno" onClick={() => void fila.reenviar(e.id)}><RefreshCw className="size-4" aria-hidden />Reenviar</Botao>}
                  {(e.status === 'erro' || e.status === 'pendente') && <Botao variante="sutil" tamanho="pequeno" onClick={() => { if (window.confirm(`Descartar "${e.resumo}"? Ela não será enviada ao sistema (o registro fica aqui como descartado).`)) void fila.descartar(e.id) }}><Trash2 className="size-4" aria-hidden />Descartar</Botao>}
                </span>
              ) },
            ]} />
          )}
        </Cartao>

        {(demo.data?.habilitado || simulando) && (
          <Cartao titulo="Teste do modo sem conexão (somente demonstração)">
            <div className="space-y-2 px-5 pb-5">
              <Marcador rotulo="Simular queda do sistema nesta aba" checked={simulando} onChange={(e) => { definirSimulacao(e.target.checked); if (!e.target.checked) void enviarAgora() }} />
              <p className="text-sm text-suave">Com a simulação ligada, a aba age como se o servidor tivesse parado: vendas vão para a fila. Desligue para ver a fila ser enviada sem duplicar. Para um teste real, use as Ferramentas do desenvolvedor (F12 → Rede → Offline) ou feche o programa do servidor.</p>
            </div>
          </Cartao>
        )}
      </div>
    </>
  )
}

/** criadoEm é ISO em UTC; mostra no horário local. */
function toLocal(iso: string): string {
  const d = new Date(iso)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}
