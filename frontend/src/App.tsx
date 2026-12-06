import { useRef } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { CarregandoTela } from './components/estados.tsx'
import { useEu, useSaidaVoluntaria } from './hooks/sessao.ts'
import Layout from './layouts/Layout.tsx'
import Caderneta from './pages/Caderneta.tsx'
import CadernetaCliente from './pages/CadernetaCliente.tsx'
import ClienteDetalhe from './pages/ClienteDetalhe.tsx'
import Clientes from './pages/Clientes.tsx'
import Configuracoes from './pages/Configuracoes.tsx'
import ContasPagar from './pages/ContasPagar.tsx'
import Estoque from './pages/Estoque.tsx'
import FluxoCaixa from './pages/FluxoCaixa.tsx'
import Fornecedores from './pages/Fornecedores.tsx'
import Inicio from './pages/Inicio.tsx'
import Login from './pages/Login.tsx'
import NovaVenda from './pages/NovaVenda.tsx'
import NovoProduto from './pages/NovoProduto.tsx'
import ProdutoDetalhe from './pages/ProdutoDetalhe.tsx'
import Produtos from './pages/Produtos.tsx'
import Recebimentos from './pages/Recebimentos.tsx'
import Relatorios from './pages/Relatorios.tsx'
import Sincronizacao from './pages/Sincronizacao.tsx'
import VendaDetalhe from './pages/VendaDetalhe.tsx'
import Vendas from './pages/Vendas.tsx'

export default function App() {
  const eu = useEu()
  // Distingue "saiu pelo menu" de "a sessão expirou", para avisar no login.
  const esteveLogado = useRef(false)
  const saiu = useSaidaVoluntaria()
  if (eu.data) { esteveLogado.current = true; saiu.current = false }
  if (eu.isPending) return <CarregandoTela />
  if (!eu.data) return <Login indisponivel={eu.isError} expirada={esteveLogado.current && !saiu.current} />
  return (
    <Routes>
      <Route element={<Layout usuario={eu.data} />}>
        <Route index element={<Inicio />} />
        <Route path="vendas" element={<Vendas />} />
        <Route path="vendas/nova" element={<NovaVenda />} />
        <Route path="vendas/:id" element={<VendaDetalhe />} />
        <Route path="produtos" element={<Produtos />} />
        <Route path="produtos/novo" element={<NovoProduto />} />
        <Route path="produtos/:id" element={<ProdutoDetalhe />} />
        <Route path="estoque" element={<Estoque />} />
        <Route path="clientes" element={<Clientes />} />
        <Route path="clientes/:id" element={<ClienteDetalhe />} />
        <Route path="caderneta" element={<Caderneta />} />
        <Route path="caderneta/:id" element={<CadernetaCliente />} />
        <Route path="financeiro/contas" element={<ContasPagar />} />
        <Route path="financeiro/recebimentos" element={<Recebimentos />} />
        <Route path="financeiro/caixa" element={<FluxoCaixa />} />
        <Route path="fornecedores" element={<Fornecedores />} />
        <Route path="relatorios" element={<Relatorios />} />
        <Route path="configuracoes" element={<Configuracoes />} />
        <Route path="sincronizacao" element={<Sincronizacao />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  )
}
