import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus } from 'lucide-react'
import { useState } from 'react'
import { useAvisar } from '../components/avisos.tsx'
import { Alerta } from '../components/estados.tsx'
import { Area, Botao, Busca, Campo, Entrada, Marcador, useFormulario } from '../components/formulario.tsx'
import Modal from '../components/Modal.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { Cabecalho, Cartao, Selo } from '../components/visual.tsx'
import { useAtrasado, useTitulo } from '../hooks/util.ts'
import { api, camposDe } from '../services/api.ts'
import { telefone } from '../services/formato.ts'
import type { Fornecedor, Pagina } from '../types/index.ts'

export default function Fornecedores() {
  useTitulo('Fornecedores')
  const [busca, setBusca] = useState('')
  const [pagina, setPagina] = useState(0)
  const [aberto, setAberto] = useState<Fornecedor | 'novo' | null>(null)
  const termo = useAtrasado(busca)
  const q = useQuery({ queryKey: ['fornecedores', termo, pagina], queryFn: () => api.get<Pagina<Fornecedor>>('/fornecedores', { busca: termo, pagina }), placeholderData: keepPreviousData })
  return (
    <>
      <Cabecalho titulo="Fornecedores" acoes={<Botao onClick={() => setAberto('novo')}><Plus className="size-5" aria-hidden />Novo fornecedor</Botao>} />
      <div className="mb-4 flex"><Busca rotulo="Nome ou documento" valor={busca} aoMudar={(v) => { setBusca(v); setPagina(0) }} /></div>
      <Cartao>
        <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhum fornecedor encontrado', texto: 'Vincule fornecedores às entradas de estoque e às contas a pagar.' }}>
          {(itens) => (
            <Tabela legenda="Fornecedores" itens={itens} chave={(f) => f.id} colunas={[
              { titulo: 'Fornecedor', principal: true, celula: (f) => <span className="flex items-center gap-2 font-semibold">{f.nome}{!f.ativo && <Selo>Inativo</Selo>}</span> },
              { titulo: 'CNPJ/CPF', celula: (f) => f.documento }, { titulo: 'Telefone', celula: (f) => f.telefone && telefone(f.telefone) }, { titulo: 'E-mail', celula: (f) => f.email },
              { titulo: 'Ações', direita: true, celula: (f) => <Botao variante="sutil" tamanho="pequeno" onClick={() => setAberto(f)}><Pencil className="size-4" aria-hidden />Editar</Botao> },
            ]} />
          )}
        </ListaPaginada>
      </Cartao>
      {aberto && <Formulario fornecedor={aberto === 'novo' ? null : aberto} aoFechar={() => setAberto(null)} />}
    </>
  )
}

function Formulario({ fornecedor, aoFechar }: { fornecedor: Fornecedor | null; aoFechar: () => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const f = useFormulario({ nome: fornecedor?.nome ?? '', documento: fornecedor?.documento ?? '', telefone: fornecedor?.telefone ?? '', email: fornecedor?.email ?? '', observacoes: fornecedor?.observacoes ?? '', ativo: fornecedor?.ativo ?? true })
  const salvar = useMutation({
    mutationFn: () => (fornecedor ? api.put(`/fornecedores/${fornecedor.id}`, f.dados) : api.post('/fornecedores', f.dados)),
    onSuccess: () => { void qc.invalidateQueries(); avisar('ok', 'Fornecedor salvo.'); aoFechar() },
  })
  const erros = camposDe(salvar.error)
  return (
    <Modal titulo={fornecedor ? 'Editar fornecedor' : 'Novo fornecedor'} aoFechar={aoFechar}>
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <Campo rotulo="Nome" erro={erros.nome} className="sm:col-span-2"><Entrada required autoFocus maxLength={160} {...f.texto('nome')} /></Campo>
        <Campo rotulo="CNPJ ou CPF" erro={erros.documento}><Entrada maxLength={20} {...f.texto('documento')} /></Campo>
        <Campo rotulo="Telefone" erro={erros.telefone}><Entrada type="tel" maxLength={20} {...f.texto('telefone')} /></Campo>
        <Campo rotulo="E-mail" erro={erros.email} className="sm:col-span-2"><Entrada type="email" maxLength={160} {...f.texto('email')} /></Campo>
        <Campo rotulo="Observações" erro={erros.observacoes} className="sm:col-span-2"><Area maxLength={1000} {...f.texto('observacoes')} /></Campo>
        {fornecedor && <Marcador rotulo="Ativo" checked={f.dados.ativo} onChange={(e) => f.mudar('ativo', e.target.checked)} />}
        <div className="space-y-4 sm:col-span-2"><Alerta erro={salvar.error} /><div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div></div>
      </form>
    </Modal>
  )
}
