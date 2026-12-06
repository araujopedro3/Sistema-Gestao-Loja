import { useState, type ReactNode } from 'react'
import { camposDe } from '../services/api.ts'
import { Alerta } from './estados.tsx'
import { Area, Botao, Campo } from './formulario.tsx'
import Modal from './Modal.tsx'

/** Confirmação de operação sensível, com motivo obrigatório (fica registrado no histórico). */
export default function ModalMotivo({ titulo, explicacao, acao, ocupado, erro, aoConfirmar, aoFechar }: {
  titulo: string; explicacao: ReactNode; acao: string; ocupado: boolean; erro: unknown; aoConfirmar: (motivo: string) => void; aoFechar: () => void
}) {
  const [motivo, setMotivo] = useState('')
  return (
    <Modal titulo={titulo} aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); aoConfirmar(motivo) }}>
        <div className="text-suave">{explicacao}</div>
        <Campo rotulo="Motivo" erro={camposDe(erro).motivo}><Area autoFocus required maxLength={200} value={motivo} onChange={(e) => setMotivo(e.target.value)} /></Campo>
        <Alerta erro={erro} />
        <div className="flex flex-wrap justify-end gap-2">
          <Botao variante="contorno" onClick={aoFechar}>Voltar</Botao>
          <Botao type="submit" variante="perigo" ocupado={ocupado}>{acao}</Botao>
        </div>
      </form>
    </Modal>
  )
}
