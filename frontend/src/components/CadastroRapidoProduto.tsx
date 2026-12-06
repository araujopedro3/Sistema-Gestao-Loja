import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useChave } from '../hooks/util.ts'
import { api, camposDe } from '../services/api.ts'
import { deCentavos } from '../services/formato.ts'
import type { VariacaoVendavel } from '../types/index.ts'
import { useAvisar } from './avisos.tsx'
import { Alerta } from './estados.tsx'
import { Botao, Campo, Entrada, EntradaInteiro, EntradaMoeda } from './formulario.tsx'
import Modal from './Modal.tsx'

interface ProdutoCriado {
  id: number; nome: string
  variacoes: { id: number; sku: string; descricao: string; precoVenda: number; custo: number; estoqueAtual: number }[]
}

/** Cadastro mínimo de produto simples durante a venda; o carrinho continua intacto. Detalhes (fotos, grade) depois, em Produtos. */
export default function CadastroRapidoProduto({ aoFechar, aoCriar }: { aoFechar: () => void; aoCriar: (v: VariacaoVendavel) => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [chave] = useChave()
  const [nome, setNome] = useState('')
  const [preco, setPreco] = useState(0)
  const [custo, setCusto] = useState(0)
  const [estoque, setEstoque] = useState<number | null>(1)
  const salvar = useMutation({
    mutationFn: () => api.post<ProdutoCriado>('/produtos', {
      nome: nome.trim(), possuiVariacoes: false,
      variacoes: [{ custo: deCentavos(custo), precoVenda: deCentavos(preco), estoqueMinimo: 0, estoqueInicial: estoque ?? 0 }],
    }, chave),
    onSuccess: (p) => {
      void qc.invalidateQueries({ predicate: (q) => q.queryKey[0] !== 'eu' })
      const v = p.variacoes[0]!
      avisar('ok', `${p.nome} cadastrado.`)
      aoCriar({ id: v.id, produtoId: p.id, produtoNome: p.nome, descricao: v.descricao, sku: v.sku, precoVenda: v.precoVenda, custo: v.custo, estoqueAtual: v.estoqueAtual, imagem: null })
    },
  })
  const erros = camposDe(salvar.error)
  const invalido = !nome.trim() || preco <= 0 || !estoque || estoque < 1
  return (
    <Modal titulo="Cadastro rápido de produto" aoFechar={aoFechar}>
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); e.stopPropagation(); if (!invalido) salvar.mutate() }}>
        <p className="text-sm text-suave sm:col-span-2">O produto entra no estoque e já vai para o carrinho. Fotos, categoria e tamanhos podem ser completados depois em Produtos.</p>
        <Campo rotulo="Nome" erro={erros.nome} className="sm:col-span-2"><Entrada required maxLength={160} autoFocus autoComplete="off" value={nome} onChange={(e) => setNome(e.target.value)} /></Campo>
        <Campo rotulo="Preço de venda" erro={erros['variacoes[0].precoVenda']}><EntradaMoeda centavos={preco} aoMudar={setPreco} aria-invalid={preco <= 0} /></Campo>
        <Campo rotulo="Custo (opcional)" erro={erros['variacoes[0].custo']}><EntradaMoeda centavos={custo} aoMudar={setCusto} /></Campo>
        <Campo rotulo="Quantidade em estoque" ajuda="Quantas peças há na loja agora."><EntradaInteiro valor={estoque} aoMudar={setEstoque} aria-invalid={!estoque || estoque < 1} /></Campo>
        <div className="space-y-4 sm:col-span-2">
          <Alerta erro={salvar.error} />
          <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending} disabled={invalido}>Cadastrar e adicionar</Botao></div>
        </div>
      </form>
    </Modal>
  )
}

/** Alterar o preço de um item exige confirmação explícita; o preço de tabela fica registrado na venda. */
export function ModalPreco({ nome, tabela, atual, bonificado, aoFechar, aoConfirmar, aoBonificar }: { nome: string; tabela: number; atual: number; bonificado?: boolean; aoFechar: () => void; aoConfirmar: (centavos: number) => void; aoBonificar: () => void }) {
  const [novo, setNovo] = useState(bonificado ? tabela : atual)
  const [confirmado, setConfirmado] = useState(false)
  const [brinde, setBrinde] = useState(false)
  const zero = novo === 0 && tabela > 0
  const formatar = (c: number) => (c / 100).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
  return (
    <Modal titulo={`Preço de ${nome}`} aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); e.stopPropagation(); if (confirmado) aoConfirmar(novo) }}>
        <p className="text-suave">Preço de tabela: <strong className="text-tinta">{formatar(tabela)}</strong>. O novo preço vale só para esta venda e fica registrado.</p>
        <Campo rotulo="Novo preço por unidade" erro={zero ? 'Preço R$ 0,00 só como bonificação (abaixo).' : undefined}><EntradaMoeda autoFocus centavos={novo} aoMudar={(c) => { setNovo(c); setConfirmado(false) }} /></Campo>
        <label className="flex items-start gap-2 rounded-lg bg-tela p-3 text-sm">
          <input type="checkbox" className="mt-0.5 size-4" checked={confirmado} onChange={(e) => setConfirmado(e.target.checked)} />
          <span>Confirmo a alteração de {formatar(tabela)} para <strong>{formatar(novo)}</strong>.</span>
        </label>
        <div className="flex flex-wrap justify-end gap-2">
          {(atual !== tabela || bonificado) && <Botao variante="sutil" onClick={() => aoConfirmar(tabela)}>Voltar ao preço de tabela</Botao>}
          <Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao>
          <Botao type="submit" disabled={!confirmado || zero || (novo === atual && !bonificado)}>Alterar preço</Botao>
        </div>
        {!bonificado && (
          <div className="space-y-2 rounded-lg border border-dashed border-linha-500 p-3">
            <p className="font-semibold">Bonificação (brinde)</p>
            <p className="text-sm text-suave">A peça sai do estoque sem cobrar. Fica registrada na venda, no cupom e no registro de atividades.</p>
            <label className="flex items-start gap-2 text-sm"><input type="checkbox" className="mt-0.5 size-4" checked={brinde} onChange={(e) => setBrinde(e.target.checked)} /><span>Confirmo que {nome} sai <strong>sem cobrar</strong>.</span></label>
            <Botao variante="contorno" tamanho="pequeno" disabled={!brinde} onClick={aoBonificar}>Dar como bonificação</Botao>
          </div>
        )}
      </form>
    </Modal>
  )
}
