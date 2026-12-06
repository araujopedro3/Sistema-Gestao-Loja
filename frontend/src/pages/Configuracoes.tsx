import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Database, FileJson, Pencil } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useAvisar } from '../components/avisos.tsx'
import { Alerta, Carregando, ErroCarregar, Vazio } from '../components/estados.tsx'
import { Botao, Campo, Entrada, EntradaInteiro, Marcador, useFormulario } from '../components/formulario.tsx'
import Modal from '../components/Modal.tsx'
import { ListaPaginada, Tabela } from '../components/Tabela.tsx'
import { useEstadoBackup } from '../components/AvisoBackup.tsx'
import { Abas, Cabecalho, Cartao, Par, Selo } from '../components/visual.tsx'
import { useLoja } from '../hooks/sessao.ts'
import { useTitulo } from '../hooks/util.ts'
import { api, camposDe } from '../services/api.ts'
import { bancoSemProdutos, carregarDadosDeExemplo } from '../services/demo.ts'
import { dataHora } from '../services/formato.ts'
import type { Auditoria, Classificacao, Loja, Pagina } from '../types/index.ts'
import { useCategorias, useMarcas } from './Produtos.tsx'

const ABAS = [['loja', 'Loja'], ['classificacoes', 'Categorias e marcas'], ['seguranca', 'Senha'], ['backup', 'Backup'], ['dados', 'Exportar dados'], ['auditoria', 'Registro de atividades']] as const

export default function Configuracoes() {
  useTitulo('Configurações')
  const [params, setParams] = useSearchParams()
  const aba = ABAS.find(([a]) => a === params.get('aba'))?.[0] ?? 'loja'
  const loja = useLoja()
  return (
    <>
      <Cabecalho titulo="Configurações" />
      <Abas rotulo="Configurações" abas={ABAS} atual={aba} aoMudar={(a) => setParams({ aba: a })} />
      {aba === 'loja' && (loja.isPending ? <Cartao><Carregando /></Cartao> : loja.isError ? <Cartao><ErroCarregar erro={loja.error} tentar={() => void loja.refetch()} /></Cartao> : <FormularioLoja loja={loja.data} />)}
      {aba === 'classificacoes' && <div className="grid items-start gap-5 lg:grid-cols-2"><Classificacoes titulo="Categorias" nome="categoria" recurso="categorias" /><Classificacoes titulo="Marcas" nome="marca" recurso="marcas" /></div>}
      {aba === 'seguranca' && <Senha />}
      {aba === 'backup' && <Backup />}
      {aba === 'dados' && <Dados />}
      {aba === 'auditoria' && <Atividades />}
    </>
  )
}

function FormularioLoja({ loja }: { loja: Loja }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const f = useFormulario<Loja>(loja)
  const salvar = useMutation({ mutationFn: () => api.put<Loja>('/configuracoes/loja', { ...f.dados, estoqueMinimoPadrao: f.dados.estoqueMinimoPadrao ?? 0 }), onSuccess: (l) => { qc.setQueryData(['loja'], l); avisar('ok', 'Dados da loja salvos.') } })
  const erros = camposDe(salvar.error)
  return (
    <Cartao className="max-w-2xl p-5">
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <Campo rotulo="Nome da loja" erro={erros.nome} className="sm:col-span-2"><Entrada required maxLength={120} {...f.texto('nome')} /></Campo>
        <Campo rotulo="CNPJ ou CPF" erro={erros.documento}><Entrada maxLength={20} {...f.texto('documento')} /></Campo>
        <Campo rotulo="Telefone" erro={erros.telefone}><Entrada type="tel" maxLength={20} {...f.texto('telefone')} /></Campo>
        <Campo rotulo="E-mail" erro={erros.email} className="sm:col-span-2"><Entrada type="email" maxLength={160} {...f.texto('email')} /></Campo>
        <Campo rotulo="Endereço" erro={erros.endereco} className="sm:col-span-2"><Entrada maxLength={255} {...f.texto('endereco')} /></Campo>
        <Campo rotulo="Estoque mínimo padrão" erro={erros.estoqueMinimoPadrao} ajuda="Usado em novos produtos quando o mínimo não é informado."><EntradaInteiro valor={f.dados.estoqueMinimoPadrao} aoMudar={(v) => f.mudar('estoqueMinimoPadrao', v as number)} /></Campo>
        <div className="space-y-4 sm:col-span-2"><Alerta erro={salvar.error} /><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div>
      </form>
    </Cartao>
  )
}

function Classificacoes({ titulo, nome, recurso }: { titulo: string; nome: string; recurso: 'categorias' | 'marcas' }) {
  const categorias = useCategorias()
  const marcas = useMarcas()
  const q = recurso === 'categorias' ? categorias : marcas
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [novo, setNovo] = useState('')
  const [editando, setEditando] = useState<Classificacao | null>(null)
  const criar = useMutation({ mutationFn: () => api.post(`/${recurso}`, { nome: novo }), onSuccess: () => { void qc.invalidateQueries(); setNovo(''); avisar('ok', 'Cadastro salvo.') } })
  return (
    <Cartao titulo={titulo}>
      <form className="px-5 pb-4" onSubmit={(e) => { e.preventDefault(); criar.mutate() }}>
        <div className="flex gap-2"><Entrada required maxLength={80} aria-label={`Nova ${nome}`} placeholder={`Nova ${nome}`} value={novo} onChange={(e) => setNovo(e.target.value)} /><Botao type="submit" ocupado={criar.isPending}>Adicionar</Botao></div>
        <div className="mt-2"><Alerta erro={criar.error} /></div>
      </form>
      {q.isPending ? <Carregando /> : q.isError ? <ErroCarregar erro={q.error} tentar={() => void q.refetch()} /> : q.data.length === 0 ? <Vazio titulo={`Nenhuma ${nome} cadastrada`} /> : (
        <Tabela legenda={titulo} itens={q.data} chave={(c) => c.id} colunas={[
          { titulo: 'Nome', principal: true, celula: (c) => <span className="flex items-center gap-2 font-semibold">{c.nome}{!c.ativo && <Selo>Inativa</Selo>}</span> },
          { titulo: 'Produtos', direita: true, celula: (c) => c.produtos },
          { titulo: 'Ações', direita: true, celula: (c) => <Botao variante="sutil" tamanho="pequeno" aria-label={`Editar ${c.nome}`} onClick={() => setEditando(c)}><Pencil className="size-4" /></Botao> },
        ]} />
      )}
      {editando && <EditarClassificacao item={editando} nome={nome} recurso={recurso} aoFechar={() => setEditando(null)} />}
    </Cartao>
  )
}

function EditarClassificacao({ item, nome, recurso, aoFechar }: { item: Classificacao; nome: string; recurso: string; aoFechar: () => void }) {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const f = useFormulario({ nome: item.nome, ativo: item.ativo })
  const salvar = useMutation({ mutationFn: () => api.put(`/${recurso}/${item.id}`, f.dados), onSuccess: () => { void qc.invalidateQueries(); avisar('ok', 'Cadastro salvo.'); aoFechar() } })
  return (
    <Modal titulo={`Editar ${nome}`} aoFechar={aoFechar}>
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); salvar.mutate() }}>
        <Campo rotulo="Nome" erro={camposDe(salvar.error).nome}><Entrada required autoFocus maxLength={80} {...f.texto('nome')} /></Campo>
        <Marcador rotulo="Ativa (aparece nos cadastros)" checked={f.dados.ativo} onChange={(e) => f.mudar('ativo', e.target.checked)} />
        <Alerta erro={salvar.error} />
        <div className="flex justify-end gap-2"><Botao variante="contorno" onClick={aoFechar}>Cancelar</Botao><Botao type="submit" ocupado={salvar.isPending}>Salvar</Botao></div>
      </form>
    </Modal>
  )
}

function Senha() {
  const avisar = useAvisar()
  const vazio = { senhaAtual: '', novaSenha: '', confirmacao: '' }
  const f = useFormulario(vazio)
  const salvar = useMutation({ mutationFn: () => api.post('/auth/alterar-senha', { senhaAtual: f.dados.senhaAtual, novaSenha: f.dados.novaSenha }), onSuccess: () => { f.setDados(vazio); avisar('ok', 'Senha alterada. Os outros aparelhos foram desconectados.') } })
  const erros = camposDe(salvar.error)
  const diferente = f.dados.confirmacao !== '' && f.dados.confirmacao !== f.dados.novaSenha
  return (
    <Cartao className="max-w-md p-5">
      <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); if (!diferente) salvar.mutate() }}>
        <Campo rotulo="Senha atual" erro={erros.senhaAtual}><Entrada type="password" required autoComplete="current-password" {...f.texto('senhaAtual')} /></Campo>
        <Campo rotulo="Nova senha" erro={erros.novaSenha} ajuda="De 10 a 64 caracteres."><Entrada type="password" required minLength={10} maxLength={64} autoComplete="new-password" {...f.texto('novaSenha')} /></Campo>
        <Campo rotulo="Repita a nova senha" erro={diferente ? 'As senhas não são iguais.' : undefined}><Entrada type="password" required autoComplete="new-password" {...f.texto('confirmacao')} /></Campo>
        <Alerta erro={salvar.error} />
        <Botao type="submit" ocupado={salvar.isPending} disabled={diferente}>Alterar senha</Botao>
      </form>
    </Cartao>
  )
}

function Backup() {
  const q = useEstadoBackup()
  if (q.isPending) return <Cartao><Carregando /></Cartao>
  if (q.isError) return <Cartao><ErroCarregar erro={q.error} tentar={() => void q.refetch()} /></Cartao>
  const e = q.data
  const tom = e.situacao === 'OK' ? 'ok' : e.configurado ? 'perigo' : 'neutro'
  return (
    <Cartao className="max-w-2xl p-5">
      <div className="flex flex-wrap items-center gap-3"><Selo tom={tom}>{{ OK: 'Em dia', FALHA: 'Falhou', ATRASADO: 'Atrasado', SEM_BACKUP: 'Nenhum backup', ILEGIVEL: 'Estado ilegível', NAO_CONFIGURADO: 'Não configurado' }[e.situacao]}</Selo><span>{e.mensagem}</span></div>
      <dl className="mt-4">
        <Par rotulo="Último backup concluído">{e.ultimoSucesso ? dataHora(e.ultimoSucesso.slice(0, 19)) : '—'}</Par>
        <Par rotulo="Arquivo">{e.arquivo ?? '—'}</Par>
        <Par rotulo="Última tentativa">{e.ultimaExecucao ? dataHora(e.ultimaExecucao.slice(0, 19)) : '—'}</Par>
      </dl>
      <p className="mt-4 text-sm text-suave">Os backups são cifrados e enviados ao Google Drive todos os dias às 2h (ou assim que o computador for ligado). Restauração e diagnóstico: veja docs/BACKUP.md.</p>
    </Cartao>
  )
}

/** Exportação para conferência/arquivo pessoal. A recuperação oficial continua sendo a restauração do backup cifrado. */
function Dados() {
  const qc = useQueryClient()
  const avisar = useAvisar()
  const [baixando, setBaixando] = useState(false)
  const demo = useQuery({ queryKey: ['demo'], queryFn: () => api.get<{ habilitado: boolean }>('/demo'), staleTime: Infinity })
  const vazio = useQuery({ queryKey: ['banco-vazio'], queryFn: bancoSemProdutos, enabled: !!demo.data?.habilitado })
  const exemplo = useMutation({
    mutationFn: carregarDadosDeExemplo,
    onSuccess: (m) => { void qc.invalidateQueries(); avisar('ok', m) },
  })
  async function exportar() {
    setBaixando(true)
    try {
      const r = await fetch('/api/exportacao', { credentials: 'same-origin' })
      if (!r.ok) {
        const msg = await r.json().then((e: { mensagem?: string }) => e.mensagem).catch(() => undefined)
        throw new Error(r.status === 401 ? 'Sua sessão expirou. Entre novamente.' : msg ?? 'Não foi possível exportar agora.')
      }
      const nome = /filename="([^"]+)"/.exec(r.headers.get('Content-Disposition') ?? '')?.[1] ?? 'loja-dados.json'
      const url = URL.createObjectURL(await r.blob())
      const a = Object.assign(document.createElement('a'), { href: url, download: nome })
      a.click()
      URL.revokeObjectURL(url)
      avisar('ok', `Arquivo ${nome} baixado.`)
    } catch (e) {
      avisar('erro', e instanceof Error && e.message ? e.message : 'Sem conexão com o sistema.')
    } finally {
      setBaixando(false)
    }
  }
  return (
    <div className="grid max-w-3xl gap-5">
      <Cartao className="p-5">
        <h2 className="text-lg font-bold">Exportar todos os dados</h2>
        <p className="mt-1 text-suave">Gera um arquivo JSON com produtos, estoque e histórico, clientes, vendas, caderneta, contas e o registro de atividades (sem a senha). Serve para conferência ou para guardar uma cópia legível.</p>
        <p className="mt-2 rounded-lg bg-aviso-fundo px-3 py-2 text-sm text-aviso"><strong>O arquivo não é cifrado e contém dados pessoais</strong> (CPF, telefone, endereço e dívidas dos clientes). Não o guarde em pasta sincronizada com a nuvem nem envie a terceiros; apague quando não precisar mais.</p>
        <p className="mt-2 text-sm text-suave">Para <strong>recuperar</strong> o sistema use o backup automático cifrado (aba Backup): ele é testado e restaura tudo de uma vez. A importação de JSON não foi incluída para não criar um segundo caminho de restauração que possa sobrescrever dados por engano.</p>
        <Botao className="mt-4" variante="contorno" ocupado={baixando} onClick={() => void exportar()}><FileJson className="size-4" aria-hidden />Exportar JSON</Botao>
      </Cartao>
      {demo.data?.habilitado && (
        <Cartao className="border-2 border-dashed border-linha-500 p-5">
          <h2 className="text-lg font-bold">Dados de exemplo (somente demonstração)</h2>
          <p className="mt-1 text-suave">Cria roupas com tamanhos, clientes e vendas de exemplo — à vista com troco, dividida, um fiado atrasado e um parcelado. Os nomes terminam em “(exemplo)”. Disponível apenas no ambiente de desenvolvimento e com o banco sem produtos.</p>
          <Alerta erro={exemplo.error} />
          <Botao className="mt-4" variante="contorno" ocupado={exemplo.isPending} disabled={vazio.data === false || exemplo.isSuccess} onClick={() => exemplo.mutate()}><Database className="size-4" aria-hidden />Carregar dados de exemplo</Botao>
          {vazio.data === false && !exemplo.isSuccess && <p className="mt-2 text-sm text-suave">Já existem produtos cadastrados neste banco.</p>}
        </Cartao>
      )}
    </div>
  )
}

function Atividades() {
  const [pagina, setPagina] = useState(0)
  const q = useQuery({ queryKey: ['auditoria', pagina], queryFn: () => api.get<Pagina<Auditoria>>('/auditoria', { pagina }), placeholderData: keepPreviousData })
  const humano = (s: string) => { const t = s.toLowerCase().replaceAll('_', ' '); return t.charAt(0).toUpperCase() + t.slice(1) }
  return (
    <Cartao>
      <ListaPaginada consulta={q} aoMudarPagina={setPagina} vazio={{ titulo: 'Nenhuma atividade registrada' }}>
        {(itens) => (
          <Tabela legenda="Registro de atividades" itens={itens} chave={(a) => a.id} colunas={[
            { titulo: 'Atividade', principal: true, celula: (a) => <span className="font-semibold">{humano(a.acao)}{a.entidadeId && <span className="font-normal text-suave"> · nº {a.entidadeId}</span>}</span> },
            { titulo: 'Data', celula: (a) => <span className="num">{dataHora(a.dataHora)}</span> }, { titulo: 'Usuário', celula: (a) => a.usuario ?? '—' }, { titulo: 'Detalhes', celula: (a) => a.detalhes }, { titulo: 'Endereço', celula: (a) => <span className="num text-sm text-suave">{a.ip}</span> },
          ]} />
        )}
      </ListaPaginada>
    </Cartao>
  )
}
