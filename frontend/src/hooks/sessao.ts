import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiErro, semConexao } from '../services/api.ts'
import { abertaSemConexao, confirmarSessao, esquecerAoSair, esquecerUsuario, fila, lembrarUsuario, sessaoEncerrada, usuarioSemConexao } from '../services/offline/index.ts'
import { limparRascunho } from '../services/rascunho.ts'
import type { Loja, Usuario } from '../types/index.ts'

export function useEu() {
  return useQuery({
    queryKey: ['eu'],
    queryFn: async () => {
      try {
        const u = await api.get<Usuario>('/auth/me')
        lembrarUsuario(u)
        confirmarSessao()
        return u
      } catch (e) {
        if (e instanceof ApiErro && e.status === 401) {
          // Servidor no ar e sessão encerrada: não deixa a tela abrir sozinha depois, sem conexão.
          esquecerUsuario()
          sessaoEncerrada()
          return null
        }
        // Sistema fora do ar: o caixa continua com quem entrou há pouco (vendas vão para a fila local).
        const u = semConexao(e) ? usuarioSemConexao() : null
        if (u) {
          abertaSemConexao()
          return { ...u, semConexao: true }
        }
        throw e
      }
    },
    staleTime: 5 * 60_000,
    refetchInterval: (q) => (q.state.data?.semConexao ? 15_000 : false),
  })
}

export function useEntrar() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (d: { email: string; senha: string }) => api.post<Usuario>('/auth/login', d),
    onSuccess: (u) => {
      lembrarUsuario(u)
      confirmarSessao()
      qc.setQueryData(['eu'], u)
      void fila.processar()
    },
    onError: () => {},
  })
}

const saidaVoluntaria = { current: false }
export const useSaidaVoluntaria = () => saidaVoluntaria

export function useSair() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<void>('/auth/logout'),
    onSuccess: () => {
      saidaVoluntaria.current = true
      limparRascunho()
      void esquecerAoSair()
      // Primeiro encerra a sessão na tela; depois descarta os dados em memória.
      qc.setQueryData(['eu'], null)
      qc.removeQueries({ predicate: (q) => q.queryKey[0] !== 'eu' })
    },
  })
}

export function useLoja() {
  return useQuery({ queryKey: ['loja'], queryFn: () => api.get<Loja>('/configuracoes/loja'), staleTime: 5 * 60_000 })
}
