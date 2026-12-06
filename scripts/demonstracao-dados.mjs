// DADOS DE DEMONSTRAÇÃO — somente para o sistema de demonstração (scripts/demonstracao.ps1, banco loja_demonstracao).
// Tudo é criado pela API, passando pelas mesmas regras e transações de uma operação real. Nomes, telefones e
// fornecedores são fictícios. Uso: node scripts/demonstracao-dados.mjs <url> <email> <senha>
import { randomUUID } from 'node:crypto'

const [base, email, senha] = process.argv.slice(2)
if (!base || !email || !senha) { console.error('Uso: node demonstracao-dados.mjs <url> <email> <senha>'); process.exit(2) }

// ---------- HTTP com sessão e CSRF ----------
const cookies = new Map()
function guardarCookies(r) {
  for (const c of r.headers.getSetCookie?.() ?? []) { const [par] = c.split(';'); const i = par.indexOf('='); cookies.set(par.slice(0, i), par.slice(i + 1)) }
}
const cabecalhoCookie = () => [...cookies].map(([k, v]) => `${k}=${v}`).join('; ')
async function chamar(metodo, caminho, corpo) {
  const headers = { Accept: 'application/json', Cookie: cabecalhoCookie() }
  if (corpo !== undefined) headers['Content-Type'] = 'application/json'
  if (metodo !== 'GET') { headers['X-XSRF-TOKEN'] = decodeURIComponent(cookies.get('XSRF-TOKEN') ?? ''); headers['Idempotency-Key'] = randomUUID() }
  const r = await fetch(base + '/api' + caminho, { method: metodo, headers, body: corpo === undefined ? undefined : JSON.stringify(corpo) })
  guardarCookies(r)
  const texto = await r.text()
  if (!r.ok) throw new Error(`${metodo} ${caminho} → ${r.status}: ${texto.slice(0, 400)}`)
  return texto ? JSON.parse(texto) : null
}
const get = (c) => chamar('GET', c)
const post = (c, b) => chamar('POST', c, b ?? {})
const put = (c, b) => chamar('PUT', c, b)

// ---------- datas e sorteio reproduzível ----------
let semente = 20261205
const sorte = () => { semente = (semente * 1103515245 + 12345) % 2147483648; return semente / 2147483648 }
const um = (lista) => lista[Math.floor(sorte() * lista.length)]
const entre = (a, b) => a + Math.floor(sorte() * (b - a + 1))
const d2 = (n) => String(n).padStart(2, '0')
const agora = new Date()
function dia(deslocamento) { const d = new Date(agora); d.setDate(d.getDate() + deslocamento); return d }
const isoDia = (d) => `${d.getFullYear()}-${d2(d.getMonth() + 1)}-${d2(d.getDate())}`
const isoMomento = (d, h, m) => `${isoDia(d)}T${d2(h)}:${d2(m)}:00`
const centavos = (v) => Math.round(v * 100)
const reais = (c) => Number((c / 100).toFixed(2))

// ---------- início ----------
await get('/auth/csrf')
await post('/auth/login', { email, senha })
await get('/auth/csrf')
const existentes = await get('/produtos?tamanho=1')
if (existentes.total > 0) { console.error('O banco de demonstração já tem produtos; use -Recriar para começar do zero.'); process.exit(3) }

await put('/configuracoes/loja', {
  nome: 'Loja Demonstração', documento: '', telefone: '(11) 90000-0000', email: 'demonstracao@loja.local',
  endereco: 'Endereço de demonstração', estoqueMinimoPadrao: 3,
})

const cat = {}
for (const n of ['Blusas e camisetas', 'Calças', 'Vestidos', 'Saias', 'Bermudas e shorts', 'Casacos', 'Moda íntima', 'Acessórios']) cat[n] = (await post('/categorias', { nome: n })).id
const marca = {}
for (const n of ['Marca própria', 'Flor de Algodão', 'Urbano Jeans', 'Brisa Praia']) marca[n] = (await post('/marcas', { nome: n })).id

const forn = {}
for (const [nome, tel] of [['Confecções Aurora', '(11) 90000-1001'], ['Jeans do Vale Atacado', '(11) 90000-1002'], ['Distribuidora Primavera', '(11) 90000-1003']]) {
  forn[nome] = (await post('/fornecedores', { nome, documento: '', telefone: tel, email: '', observacoes: 'Fornecedor fictício (demonstração).', ativo: true })).id
}

// [nome, categoria, marca, custo, preço, mínimo, grade [tamanho, cor, estoque]]
const catalogo = [
  ['Camiseta básica algodão', 'Blusas e camisetas', 'Flor de Algodão', 22, 49.9, 4, [['P', 'Branca', 9], ['M', 'Branca', 12], ['G', 'Branca', 8], ['M', 'Preta', 10], ['G', 'Preta', 6]]],
  ['Blusa de viscose estampada', 'Blusas e camisetas', 'Marca própria', 38, 89.9, 3, [['P', 'Floral', 5], ['M', 'Floral', 7], ['G', 'Floral', 4]]],
  ['Regata canelada', 'Blusas e camisetas', 'Flor de Algodão', 15, 39.9, 4, [['P', 'Off-white', 8], ['M', 'Off-white', 9], ['M', 'Rosa', 6]]],
  ['Camisa de linho', 'Blusas e camisetas', 'Marca própria', 65, 149.9, 2, [['M', 'Areia', 4], ['G', 'Areia', 3]]],
  ['Calça jeans skinny', 'Calças', 'Urbano Jeans', 70, 159.9, 3, [['36', 'Azul escuro', 5], ['38', 'Azul escuro', 7], ['40', 'Azul escuro', 6], ['42', 'Azul escuro', 3]]],
  ['Calça pantalona', 'Calças', 'Marca própria', 60, 139.9, 2, [['P', 'Preta', 4], ['M', 'Preta', 5], ['G', 'Preta', 2]]],
  ['Calça de moletom', 'Calças', 'Flor de Algodão', 42, 99.9, 3, [['M', 'Mescla', 6], ['G', 'Mescla', 4]]],
  ['Vestido midi floral', 'Vestidos', 'Marca própria', 85, 199.9, 2, [['P', 'Verde', 3], ['M', 'Verde', 4], ['G', 'Verde', 2]]],
  ['Vestido tubinho', 'Vestidos', 'Marca própria', 70, 169.9, 2, [['P', 'Preto', 3], ['M', 'Preto', 3]]],
  ['Saia midi plissada', 'Saias', 'Marca própria', 48, 119.9, 2, [['P', 'Caramelo', 4], ['M', 'Caramelo', 5]]],
  ['Short jeans', 'Bermudas e shorts', 'Urbano Jeans', 40, 89.9, 3, [['36', 'Azul claro', 5], ['38', 'Azul claro', 6], ['40', 'Azul claro', 4]]],
  ['Bermuda de sarja', 'Bermudas e shorts', 'Urbano Jeans', 45, 99.9, 3, [['40', 'Bege', 4], ['42', 'Bege', 5], ['44', 'Bege', 3]]],
  ['Jaqueta jeans', 'Casacos', 'Urbano Jeans', 95, 229.9, 2, [['M', 'Azul', 3], ['G', 'Azul', 2]]],
  ['Cardigã de tricô', 'Casacos', 'Flor de Algodão', 55, 129.9, 2, [['Único', 'Cinza', 5]]],
  ['Biquíni cortininha', 'Moda íntima', 'Brisa Praia', 30, 79.9, 3, [['P', 'Coral', 5], ['M', 'Coral', 6]]],
  ['Meia cano curto (par)', 'Acessórios', 'Flor de Algodão', 4, 12.9, 10, [['', '', 40]]],
  ['Cinto de couro', 'Acessórios', 'Marca própria', 25, 69.9, 2, [['Único', 'Marrom', 6]]],
  ['Bolsa transversal', 'Acessórios', 'Marca própria', 60, 149.9, 2, [['Único', 'Preta', 2]]],
]
const variacoes = [] // { id, preco (centavos), estoque, nome }
// Estoque folgado, exceto duas peças que ficam propositalmente com estoque baixo na demonstração.
const fator = (nome) => (['Bolsa transversal', 'Vestido tubinho'].includes(nome) ? 1 : 3)
for (const [nome, c, m, custo, preco, minimo, grade] of catalogo) {
  const simples = grade.length === 1 && !grade[0][0] && !grade[0][1]
  const p = await post('/produtos', {
    nome, descricao: 'Produto de demonstração.', categoriaId: cat[c], marcaId: marca[m], possuiVariacoes: !simples,
    variacoes: grade.map(([tamanho, cor, estoque]) => ({ tamanho: tamanho || null, cor: cor || null, custo, precoVenda: preco, estoqueMinimo: minimo, estoqueInicial: estoque * fator(nome) })),
  })
  p.variacoes.forEach((v, i) => variacoes.push({ id: v.id, preco: centavos(preco), estoque: grade[i][2] * fator(nome), nome }))
}

// Clientes fictícios: [nome, telefone, limite de fiado]
const nomesClientes = [
  ['Maria Aparecida Santos', '(11) 90000-2001', 600], ['Juliana Ferreira', '(11) 90000-2002', 400], ['Patrícia Oliveira', '(11) 90000-2003', 800],
  ['Fernanda Costa', '(11) 90000-2004', null], ['Rosângela Lima', '(11) 90000-2005', 500], ['Camila Rodrigues', '(11) 90000-2006', null],
  ['Sônia Almeida', '(11) 90000-2007', 300], ['Beatriz Souza', '(11) 90000-2008', null], ['Lúcia Pereira', '(11) 90000-2009', 1000],
  ['Renata Gomes', '(11) 90000-2010', null],
]
const clientes = []
for (const [nome, telefone, limiteFiado] of nomesClientes) clientes.push((await post('/clientes', { nome, telefone, limiteFiado })).id)
const [maria, juliana, patricia, , rosangela, , sonia, , lucia] = clientes

// ---------- vendas ----------
function itensSorteados() {
  const itens = []
  const n = um([1, 1, 1, 2, 2, 3])
  for (let k = 0; k < n; k++) {
    const disp = variacoes.filter((v) => v.estoque > 1 && !itens.some((i) => i.variacaoId === v.id))
    const v = um(disp)
    const q = v.nome.startsWith('Meia') ? entre(1, 3) : 1
    v.estoque -= q
    itens.push({ variacaoId: v.id, quantidade: q, preco: v.preco })
  }
  return itens
}
const totalDe = (itens) => itens.reduce((s, i) => s + i.preco * i.quantidade, 0)
const semPreco = (itens) => itens.map(({ variacaoId, quantidade }) => ({ variacaoId, quantidade }))
let vendas = 0
async function vender({ quando, itens = itensSorteados(), forma, clienteId, extra = {} }) {
  const total = totalDe(itens)
  let pagamentos
  if (forma === 'DIVIDIDO') { const pix = Math.round(total * 0.6); pagamentos = [{ forma: 'PIX', valor: reais(pix) }, { forma: 'DEBITO', valor: reais(total - pix) }] }
  else pagamentos = [{ forma, valor: reais(total) }]
  const corpo = { clienteId: clienteId ?? null, dataVenda: quando, itens: semPreco(itens), pagamentos, ...extra }
  if (forma === 'DINHEIRO') corpo.valorEntregue = reais(Math.ceil(total / 5000) * 5000)
  await post('/vendas', corpo)
  vendas++
}
const formas = ['PIX', 'PIX', 'PIX', 'DINHEIRO', 'DINHEIRO', 'DEBITO', 'CREDITO', 'CREDITO', 'DIVIDIDO']

// Últimos 30 dias (sem domingos), 1 a 4 vendas por dia.
for (let k = 30; k >= 1; k--) {
  const d = dia(-k)
  if (d.getDay() === 0) continue
  const n = d.getDay() === 6 ? entre(3, 5) : entre(1, 3)
  for (let i = 0; i < n; i++) await vender({ quando: isoMomento(d, entre(9, 18), entre(0, 59)), forma: um(formas), clienteId: sorte() < 0.4 ? um(clientes) : null })
}

// Fiado atrasado: compra há 40 dias, vencimento combinado há 10 dias.
await vender({ quando: isoMomento(dia(-40), 15, 20), forma: 'FIADO', clienteId: sonia, itens: [{ variacaoId: variacoes.find((v) => v.nome === 'Vestido tubinho').id, quantidade: 1, preco: centavos(169.9) }], extra: { vencimentoFiado: isoDia(dia(-10)) } })
// Fiados em aberto, vencendo nos próximos dias.
await vender({ quando: isoMomento(dia(-12), 11, 5), forma: 'FIADO', clienteId: maria, extra: { vencimentoFiado: isoDia(dia(5)) } })
await vender({ quando: isoMomento(dia(-6), 16, 40), forma: 'FIADO', clienteId: rosangela, extra: { vencimentoFiado: isoDia(dia(10)) } })
await vender({ quando: isoMomento(dia(-3), 10, 15), forma: 'FIADO', clienteId: juliana })
// Crediário parcelado sem juros (entrada no Pix + 3x).
{
  const itens = [{ variacaoId: variacoes.find((v) => v.nome === 'Jaqueta jeans').id, quantidade: 1, preco: centavos(229.9) }, { variacaoId: variacoes.find((v) => v.nome === 'Calça jeans skinny').id, quantidade: 1, preco: centavos(159.9) }]
  variacoes.filter((v) => itens.some((i) => i.variacaoId === v.id)).forEach((v) => v.estoque--)
  const total = totalDe(itens); const entrada = 8980
  await post('/vendas', { clienteId: lucia, dataVenda: isoMomento(dia(-20), 14, 30), itens: semPreco(itens), pagamentos: [{ forma: 'PIX', valor: reais(entrada) }, { forma: 'CREDIARIO', valor: reais(total - entrada) }], parcelamento: { quantidade: 3, primeiroVencimento: isoDia(dia(10)) } })
  vendas++
}
{
  const itens = [{ variacaoId: variacoes.find((v) => v.nome === 'Vestido midi floral').id, quantidade: 1, preco: centavos(199.9) }]
  variacoes.find((v) => v.id === itens[0].variacaoId).estoque--
  await post('/vendas', { clienteId: patricia, dataVenda: isoMomento(dia(-8), 17, 10), itens: semPreco(itens), pagamentos: [{ forma: 'CREDIARIO', valor: 199.9 }], parcelamento: { quantidade: 2, primeiroVencimento: isoDia(dia(22)) } })
  vendas++
}

// Vendas de hoje, só em horários que já passaram.
const minutosAgora = agora.getHours() * 60 + agora.getMinutes() - 5
for (const [h, m] of [[9, 20], [10, 45], [11, 30], [14, 10], [15, 55], [17, 25]]) {
  if (h * 60 + m <= minutosAgora) await vender({ quando: isoMomento(dia(0), h, m), forma: um(formas), clienteId: sorte() < 0.4 ? um(clientes) : null })
}

// ---------- caderneta: recebimento parcial ----------
await post(`/caderneta/clientes/${rosangela}/recebimentos`, { valor: 40, forma: 'PIX', observacao: 'Pagou uma parte.' })

// ---------- estoque: reposição comprada do fornecedor ----------
for (const nome of ['Camiseta básica algodão', 'Short jeans']) {
  for (const v of variacoes.filter((x) => x.nome === nome).slice(0, 2)) {
    await post('/estoque/movimentacoes', { variacaoId: v.id, tipo: 'ENTRADA', quantidade: 6, motivo: 'Reposição (demonstração)', fornecedorId: nome.startsWith('Short') ? forn['Jeans do Vale Atacado'] : forn['Confecções Aurora'] })
  }
}

// ---------- contas a pagar ----------
const conta = (descricao, categoria, valor, vencimento, extra = {}) => post('/contas-pagar', { descricao, categoria, valor, competencia: isoDia(dia(0)), vencimento: isoDia(vencimento), ...extra })
await conta('Aluguel da loja', 'ALUGUEL', 1800, dia(5))
const luz = await conta('Conta de luz', 'UTILIDADES', 245.6, dia(-2))
await post(`/contas-pagar/${luz.id}/pagamentos`, { valor: 245.6, forma: 'PIX' })
await conta('Internet', 'UTILIDADES', 119.9, dia(-1))
const pedido = await conta('Pedido de camisetas e regatas', 'MERCADORIAS', 1250, dia(12), { fornecedorId: forn['Confecções Aurora'] })
await post(`/contas-pagar/${pedido.id}/pagamentos`, { valor: 500, forma: 'BOLETO', observacao: 'Primeira parte.' })
await conta('Boleto jeans (2ª parcela)', 'MERCADORIAS', 980, dia(20), { fornecedorId: forn['Jeans do Vale Atacado'] })
await conta('Sacolas e etiquetas', 'OUTROS', 86.5, dia(0), { pagamentoAVista: { forma: 'DINHEIRO' } })
await conta('Impulsionamento no Instagram', 'MARKETING', 60, dia(-4), { pagamentoAVista: { forma: 'CREDITO' } })

const baixos = variacoes.filter((v) => v.estoque <= 2).length
console.log(`Dados de demonstração carregados: ${variacoes.length} variações em ${catalogo.length} produtos, ${clientes.length} clientes, ${vendas} vendas (30 dias), 3 fornecedores, 7 contas a pagar; ~${baixos} itens com estoque baixo.`)
