import { useState } from 'react'
import { Alerta } from '../components/estados.tsx'
import { Botao, Campo, Entrada } from '../components/formulario.tsx'
import { useEntrar } from '../hooks/sessao.ts'
import { useTitulo } from '../hooks/util.ts'
import { ApiErro } from '../services/api.ts'
import { useNomeLoja } from '../services/identidade.ts'

export default function Login({ indisponivel, expirada }: { indisponivel: boolean; expirada: boolean }) {
  useTitulo('Entrar')
  const nomeLoja = useNomeLoja()
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const entrar = useEntrar()
  return (
    <div className="grid min-h-dvh place-items-center bg-denim-900 px-4 py-10">
      <main className="w-full max-w-sm rounded-2xl bg-white px-6 pt-8 pb-8 shadow-2xl sm:px-8">
        <img src="/icone.svg" alt="" width={64} height={64} className="mx-auto mb-4 size-16 rounded-2xl" />
        <h1 className="text-center text-2xl font-bold">{nomeLoja}</h1>
        <p className="mt-1 text-center text-suave">Entre para abrir o seu dia.</p>
        <div className="costura my-6" aria-hidden />
        <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); entrar.mutate({ email, senha }) }}>
          {indisponivel && !entrar.isError && <Alerta erro={new ApiErro(0, '', 'O sistema não respondeu. Verifique a conexão e tente entrar.')} />}
          {expirada && !entrar.isError && <p role="status" className="rounded-lg bg-aviso-fundo px-3 py-2.5 text-aviso">Sua sessão terminou. Entre de novo para continuar de onde parou.</p>}
          <Campo rotulo="E-mail"><Entrada type="email" autoComplete="username" required autoFocus value={email} onChange={(e) => setEmail(e.target.value)} /></Campo>
          <Campo rotulo="Senha"><Entrada type="password" autoComplete="current-password" required value={senha} onChange={(e) => setSenha(e.target.value)} /></Campo>
          <Alerta erro={entrar.error} />
          <Botao type="submit" className="w-full" ocupado={entrar.isPending}>Entrar</Botao>
        </form>
      </main>
    </div>
  )
}
