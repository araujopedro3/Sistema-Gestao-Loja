import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api, camposDe } from '../services/api.ts'
import { cpf as formatarCpf } from '../services/formato.ts'
import type { Cliente } from '../types/index.ts'
import { useAvisar } from './avisos.tsx'
import { Alerta } from './estados.tsx'
import { useState } from 'react'
import { deCentavos, paraCentavos } from '../services/formato.ts'
import { Area, Botao, Campo, Entrada, EntradaMoeda, Marcador, useFormulario } from './formulario.tsx'
import Modal from './Modal.tsx'

export default function FormularioCliente({ cliente, aoFechar, aoSalvar }: { cliente?: Cliente; aoFechar: () => void; aoSalvar: (c: Cliente) => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const f = useFormulario({
    nome: cliente?.nome ?? '', cpf: cliente?.cpf ? formatarCpf(cliente.cpf) : '', telefone: cliente?.telefone ?? '', email: cliente?.email ?? '',
    endereco: cliente?.endereco ?? '', observacoes: cliente?.observacoes ?? '', ativo: cliente?.ativo ?? true,
  })
  // Limite de fiado + parcelado em aberto; desmarcado = sem limite.
  const [comLimite, setComLimite] = useState(cliente?.limiteFiado != null)
  const [limite, setLimite] = useState(cliente?.limiteFiado != null ? paraCentavos(cliente.limiteFiado) : 0)
  const corpo = () => ({ ...f.dados, limiteFiado: comLimite ? deCentavos(limite) : null })
  const salvar = useMutation({
    mutationFn: () => (cliente ? api.put<Cliente>(`/clientes/${cliente.id}`, corpo()) : api.post<Cliente>('/clientes', corpo())),
    onSuccess: (c) => {
      void qc.invalidateQueries()
      avisar('ok', cliente ? 'Cliente atualizado.' : 'Cliente cadastrado.')
      aoSalvar(c)
    },
  })
  const erros = camposDe(salvar.error)
  return (
    <Modal titulo={cliente ? 'Editar cliente' : 'Novo cliente'} aoFechar={aoFechar}>
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); e.stopPropagation(); salvar.mutate() }}>
        <Campo rotulo="Nome" erro={erros.nome} className="sm:col-span-2"><Entrada required maxLength={160} autoFocus autoComplete="off" {...f.texto('nome')} /></Campo>
        <Campo rotulo="Telefone" erro={erros.telefone}><Entrada type="tel" maxLength={20} autoComplete="off" {...f.texto('telefone')} /></Campo>
        <Campo rotulo="CPF (opcional)" erro={erros.cpf}><Entrada inputMode="numeric" maxLength={14} autoComplete="off" {...f.texto('cpf')} /></Campo>
        <Campo rotulo="E-mail (opcional)" erro={erros.email} className="sm:col-span-2"><Entrada type="email" maxLength={160} autoComplete="off" {...f.texto('email')} /></Campo>
        <Campo rotulo="Endereço (opcional)" erro={erros.endereco} className="sm:col-span-2"><Entrada maxLength={255} autoComplete="off" {...f.texto('endereco')} /></Campo>
        <Campo rotulo="Observações (opcional)" erro={erros.observacoes} className="sm:col-span-2"><Area maxLength={1000} {...f.texto('observacoes')} /></Campo>
        <div className="space-y-2 rounded-lg bg-tela p-3 sm:col-span-2">
          <Marcador rotulo="Limitar o valor em fiado e parcelado" checked={comLimite} onChange={(e) => setComLimite(e.target.checked)} />
          {comLimite && <Campo rotulo="Limite de fiado" erro={erros.limiteFiado} ajuda="A venda a prazo é recusada se o que o cliente já deve mais a nova compra passar deste valor."><EntradaMoeda centavos={limite} aoMudar={setLimite} /></Campo>}
        </div>
        {cliente && <Marcador className="sm:col-span-2" rotulo="Cliente ativo (pode comprar)" checked={f.dados.ativo} onChange={(e) => f.mudar('ativo', e.target.checked)} />}
        <div className="space-y-4 sm:col-span-2">
          <Alerta erro={salvar.error} />
          <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div>
        </div>
      </form>
    </Modal>
  )
}
