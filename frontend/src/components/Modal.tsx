import { X } from 'lucide-react'
import { useEffect, useId, useRef, type ReactNode } from 'react'

/** Diálogo nativo: foco preso e tecla Esc tratados pelo navegador. Montar somente quando aberto. */
export default function Modal({ titulo, aoFechar, children, largo }: { titulo: string; aoFechar: () => void; children: ReactNode; largo?: boolean }) {
  const ref = useRef<HTMLDialogElement>(null)
  const id = useId()
  useEffect(() => {
    const d = ref.current!
    if (!d.open) d.showModal()
    document.body.style.overflow = 'hidden'
    return () => { document.body.style.overflow = '' }
  }, [])
  return (
    <dialog ref={ref} aria-labelledby={id} onCancel={(e) => { e.preventDefault(); aoFechar() }}
      className={`m-auto max-h-[92dvh] w-[calc(100%-1.5rem)] rounded-2xl bg-white p-0 shadow-2xl backdrop:bg-denim-950/55 ${largo ? 'max-w-3xl' : 'max-w-lg'}`}>
      <div className="sticky top-0 z-10 flex items-center justify-between gap-3 bg-white px-5 pt-4 pb-3">
        <h2 id={id} className="text-xl font-bold">{titulo}</h2>
        <button type="button" onClick={aoFechar} aria-label="Fechar" className="rounded-lg p-2 text-suave hover:bg-denim-100"><X className="size-5" /></button>
      </div>
      <div className="costura-clara mx-5" aria-hidden />
      <div className="px-5 py-4">{children}</div>
    </dialog>
  )
}
