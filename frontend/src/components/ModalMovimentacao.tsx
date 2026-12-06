import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { useChave } from '../hooks/util.ts'
import { camposDe } from '../services/api.ts'
import { executar, MENSAGEM_GUARDADA } from '../services/offline/index.ts'
import { deCentavos, paraCentavos } from '../services/formato.ts'
import type { Movimentacao } from '../types/index.ts'
import { useAvisar } from './avisos.tsx'
import { Alerta } from './estados.tsx'
import { Botao, Campo, Entrada, EntradaInteiro, EntradaMoeda, Marcador } from './formulario.tsx'
import Modal from './Modal.tsx'
import { SeletorFornecedor } from './Seletor.tsx'

const TIPOS = [['ENTRADA', 'Entrada', 'Compra de fornecedor'], ['SAIDA', 'Saída', 'Perda, defeito, uso interno'], ['AJUSTE', 'Ajuste', 'Contagem de estoque']] as const
type Tipo = (typeof TIPOS)[number][0]

export default function ModalMovimentacao({ alvo, aoFechar, aoSalvar }: { alvo: { id: number; nome: string; estoque: number; custo: number }; aoFechar: () => void; aoSalvar: () => void }) {
  const avisar = useAvisar()
  const [chave] = useChave()
  const [tipo, setTipo] = useState<Tipo>('ENTRADA')
  const [quantidade, setQuantidade] = useState<number | null>(null)
  const [motivo, setMotivo] = useState('')
  const [custo, setCusto] = useState(paraCentavos(alvo.custo))
  const [atualizarCusto, setAtualizarCusto] = useState(true)
  const [fornecedor, setFornecedor] = useState<{ id: number; nome: string } | null>(null)
  const entrada = tipo === 'ENTRADA'
  const novo = quantidade === null ? null : tipo === 'AJUSTE' ? quantidade : alvo.estoque + (entrada ? quantidade : -quantidade)
  const salvar = useMutation({
    mutationFn: () => executar<Movimentacao>({
      id: chave, tipo: 'MOVIMENTACAO_ESTOQUE', caminho: '/estoque/movimentacoes', resumo: `${TIPOS.find((t) => t[0] === tipo)![1]} de ${quantidade} · ${alvo.nome}`,
      corpo: {
        variacaoId: alvo.id, tipo, quantidade, motivo, saldoVisto: tipo === 'AJUSTE' ? alvo.estoque : null,
        custoUnitario: entrada ? deCentavos(custo) : null, atualizarCusto: entrada ? atualizarCusto : null, fornecedorId: entrada ? fornecedor?.id ?? null : null,
      },
    }),
    onSuccess: (r) => {
      if (r.estado === 'pendente') avisar('ok', MENSAGEM_GUARDADA)
      else if (!r.completa) avisar('ok', 'Estoque atualizado.')
      else avisar('ok', `Estoque atualizado: ${r.resposta.saldoPosterior} ${r.resposta.saldoPosterior === 1 ? 'unidade' : 'unidades'}.`)
      aoSalvar()
    },
  })
  const erros = camposDe(salvar.error)
  return (
    <Modal titulo="Movimentar estoque" aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <p><strong>{alvo.nome}</strong><span className="block text-suave">Saldo atual: {alvo.estoque}</span></p>
        <div className="grid grid-cols-3 gap-2" role="group" aria-label="Tipo de movimentação">
          {TIPOS.map(([t, n, d]) => <button key={t} type="button" aria-pressed={tipo === t} onClick={() => { setTipo(t); setQuantidade(null) }} className={`rounded-lg border p-2 text-left ${tipo === t ? 'border-denim-700 bg-denim-50' : 'border-borda hover:bg-tela'}`}><span className="block font-semibold">{n}</span><span className="block text-xs text-suave">{d}</span></button>)}
        </div>
        <Campo rotulo={tipo === 'AJUSTE' ? 'Quantidade contada' : 'Quantidade'} erro={erros.quantidade} ajuda={novo !== null ? (novo < 0 ? `Só há ${alvo.estoque} em estoque.` : `Novo saldo: ${novo}`) : undefined}><EntradaInteiro required autoFocus valor={quantidade} aoMudar={setQuantidade} /></Campo>
        {entrada && (
          <>
            <Campo rotulo="Custo unitário" erro={erros.custoUnitario}><EntradaMoeda centavos={custo} aoMudar={setCusto} /></Campo>
            <Marcador rotulo="Usar como novo custo do produto" checked={atualizarCusto} onChange={(e) => setAtualizarCusto(e.target.checked)} />
            <Campo rotulo="Fornecedor"><SeletorFornecedor fornecedor={fornecedor} aoMudar={setFornecedor} /></Campo>
          </>
        )}
        <Campo rotulo="Motivo" erro={erros.motivo}><Entrada required maxLength={200} placeholder={entrada ? 'Ex.: reposição da coleção' : tipo === 'SAIDA' ? 'Ex.: peça com defeito' : 'Ex.: contagem mensal'} value={motivo} onChange={(e) => setMotivo(e.target.value)} /></Campo>
        <Alerta erro={salvar.error} />
        <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending} disabled={quantidade === null || (novo ?? 0) < 0}>Registrar</Botao></div>
      </form>
    </Modal>
  )
}
