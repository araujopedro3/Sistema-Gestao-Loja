/** Reduz a foto no aparelho e respeita a orientação da câmera antes do envio. */
export async function prepararFoto(arquivo: File): Promise<Blob> {
  const img = await createImageBitmap(arquivo, { imageOrientation: 'from-image' }).catch(() => null)
  if (!img) throw new Error('Não foi possível ler esta foto. Use JPG ou PNG.')
  const escala = Math.min(1, 1200 / Math.max(img.width, img.height))
  const tela = document.createElement('canvas')
  tela.width = Math.max(1, Math.round(img.width * escala))
  tela.height = Math.max(1, Math.round(img.height * escala))
  const c = tela.getContext('2d')!
  c.fillStyle = '#fff'
  c.fillRect(0, 0, tela.width, tela.height)
  c.drawImage(img, 0, 0, tela.width, tela.height)
  img.close()
  return new Promise((ok, falha) => tela.toBlob((b) => (b ? ok(b) : falha(new Error('Não foi possível preparar a foto.'))), 'image/jpeg', 0.88))
}
