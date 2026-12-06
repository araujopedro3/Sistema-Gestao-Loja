import { QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App.tsx'
import { ProvedorAvisos } from './components/avisos.tsx'
import './index.css'
import { ApiErro } from './services/api.ts'
import { carregarNomeLoja } from './services/identidade.ts'
import { iniciarSincronizacao } from './services/offline/index.ts'

const cliente = new QueryClient({
  queryCache: new QueryCache({
    onError: (e, query) => {
      // Sessão expirada em qualquer consulta: volta ao login.
      if (e instanceof ApiErro && e.status === 401 && query.queryKey[0] !== 'eu') encerrarSessao()
    },
  }),
  defaultOptions: {
    // networkMode 'always': o servidor roda no próprio PC da loja. Sem internet (navigator.onLine = false) ele continua
    // acessível, então nada pode ficar pausado; se o servidor cair, a falha vira "sem conexão" e a fila local assume.
    queries: { staleTime: 10_000, networkMode: 'always', retry: (n, e) => n < 1 && !(e instanceof ApiErro && e.status >= 400 && e.status < 500) },
    mutations: {
      networkMode: 'always',
      onError: (e) => {
        if (e instanceof ApiErro && e.status === 401) encerrarSessao()
      },
    },
  },
})

function encerrarSessao() {
  cliente.setQueryData(['eu'], null)
}

iniciarSincronizacao()
void carregarNomeLoja()

// PWA: abre sem rede depois da primeira visita (somente no build de produção; o servidor de desenvolvimento não usa cache).
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => { void navigator.serviceWorker.register('/sw.js').catch(() => {}) })
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <QueryClientProvider client={cliente}>
      <BrowserRouter>
        <ProvedorAvisos>
          <App />
        </ProvedorAvisos>
      </BrowserRouter>
    </QueryClientProvider>
  </React.StrictMode>,
)
