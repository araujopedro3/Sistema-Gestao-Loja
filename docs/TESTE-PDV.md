# Testar o PDV (caixa) — guia passo a passo

Branch: `pdv`. Nada disso está na `main` até você aprovar.

## 1. Instalar e rodar

Pré-requisitos neste PC já existem (JDK 21, Node, MySQL 8). Em um PowerShell, na pasta do projeto:

```powershell
git switch pdv

# 1ª vez (compila tudo e cria o administrador do banco de teste):
$env:ADMIN_EMAIL = 'voce@teste.com'; $env:ADMIN_SENHA = 'uma-senha-longa'
.\scripts\testar-pdv.ps1 -Compilar

# Próximas vezes:
.\scripts\testar-pdv.ps1
```

Abra **http://localhost:8081** no Chrome ou Edge e entre. `Ctrl+C` no PowerShell encerra o sistema.

> Use o `testar-pdv.ps1` (sistema compilado, como na loja) para testar o modo sem conexão e o PWA.
> O `iniciar-dev.ps1` (porta 5173) serve para desenvolvimento e **não** ativa o PWA.

O banco usado é o de desenvolvimento (`127.0.0.1:3307`), separado do banco da loja (`C:\LojaRoupas`).

## 2. Dados de exemplo

**Configurações → Exportar dados → Carregar dados de exemplo.**

O botão só aparece com `APP_DEMO_HABILITADO=true` (o `testar-pdv.ps1` liga isso) e só funciona num banco **sem produtos**. Os nomes terminam em "(exemplo)".

Ele cria:
- 4 roupas com tamanhos e cores, algumas abaixo do estoque mínimo;
- 3 clientes: Ana, com limite de fiado de R$ 500; Bruno; e Carla, com limite de R$ 1.000;
- 5 vendas: à vista com troco, dividida Pix + débito, **fiado atrasado** do Bruno (comprado há 40 dias, venceu há 10), fiado sem vencimento da Ana e **parcelado 3x** da Carla com entrada.

Se o banco de desenvolvimento já tiver produtos, crie um banco vazio ou me peça para preparar um.

## 3. Checklist de teste manual

Marque cada item:

**Venda à vista com troco**
- [ ] Nova venda. Aperte **F3**: o cursor vai para a busca.
- [ ] Digite "camiseta" e aperte **Enter**: o item entra no carrinho.
- [ ] Use + e −. Remova um item pela lixeira.
- [ ] Forma Dinheiro. Em "Valor entregue" digite um valor maior: aparece **Troco**. Com um valor menor aparece **Falta**, e o botão fica bloqueado.
- [ ] Aperte **F9**: a venda é confirmada e o **cupom não fiscal** mostra nº, data, itens, total, forma, dinheiro entregue e troco.
- [ ] **Imprimir cupom** / **Salvar PDF**: na janela de impressão, escolha "Salvar como PDF".

**Preço alterado**
- [ ] No item, clique no preço (ícone de lápis). Mude o valor: só é possível confirmar marcando "Confirmo a alteração".
- [ ] Confirme a venda: no cupom aparece "tabela R$ …" ao lado do preço cobrado. Em Configurações → Registro de atividades aparece "Preco alterado na venda".

**Bonificação (brinde)**
- [ ] No preço do item, tente R$ 0,00: não deixa ("Preço R$ 0,00 só como bonificação").
- [ ] Na mesma janela, marque "Confirmo que … sai sem cobrar" e clique **Dar como bonificação**: o item fica com a etiqueta "Bonificação" e R$ 0,00; o cupom mostra "Bonificação" e o preço de tabela; em Registro de atividades aparece "Bonificacao na venda".

**Produto sem estoque e cadastro rápido**
- [ ] Busque um produto com estoque 0: ele aparece como "sem estoque" e, ao escolher, surge um aviso e ele não entra no carrinho.
- [ ] Com itens no carrinho, clique **Novo produto**, cadastre (nome, preço, quantidade): ele entra no carrinho e os itens anteriores continuam lá.
- [ ] Em Cliente → "Cadastrar novo cliente": o carrinho também continua.

**Fiado**
- [ ] Aba **Fiado** sem cliente: aparece "Selecione o cliente…" e não deixa confirmar.
- [ ] Com cliente, confirme. Na Caderneta do cliente aparece "Fiado", com o saldo.
- [ ] Limite: em Clientes → editar cliente → marque "Limitar o valor em fiado e parcelado" com, por exemplo, R$ 100. Uma venda fiado de R$ 150 é **recusada** com mensagem mostrando quanto ainda está disponível.

**Parcelado (crediário sem juros)**
- [ ] Aba **Parcelado**, escolha o cliente, 3 parcelas e o 1º vencimento: a prévia mostra as 3 parcelas e as datas. Os centavos que sobram ficam na 1ª parcela.
- [ ] Opcional: "Adicionar entrada" (ex.: Pix): só o restante é parcelado.
- [ ] Confirme. O cupom lista as parcelas. Na Caderneta aparecem "Parcela 1/3", "2/3" e "3/3".
- [ ] Clique **Recebi** numa parcela e pague só uma parte: ela fica "Paga em parte" e o saldo diminui.
- [ ] **Receber pagamento** (botão geral da caderneta): não há escolha de compra; o valor abate do total devido, quitando primeiro o que está atrasado.
- [ ] Com os dados de exemplo, o **Bruno** aparece com **Atrasada** (vermelho) e no Início, em "Quem mais deve".

**Cancelamento com devolução de estoque**
- [ ] Anote o estoque de um produto em Estoque. Venda 2 unidades e confira: o estoque caiu 2.
- [ ] Abra a venda → **Cancelar venda** → motivo. O estoque volta, e em Estoque → histórico aparece a movimentação "Cancelamento". A venda continua listada como **Cancelada**: nada é apagado.
- [ ] Cancele uma venda parcelada já paga em parte: o valor pago aparece como devolvido e as parcelas ficam canceladas.

**Sem conexão (offline) — o mais importante**
- [ ] Abra **Nova venda** uma vez com o sistema funcionando (isso guarda a cópia local de produtos e clientes).
- [ ] Derrube a conexão de um destes jeitos:
  - **A (simples):** Sincronização (clique em "Conectado", no menu) → marque **Simular queda do sistema nesta aba**;
  - **B (navegador):** F12 → aba **Rede/Network** → mude "Sem limitação" para **Offline**;
  - **C (real):** feche o PowerShell do `testar-pdv.ps1` (o servidor para).
- [ ] O indicador muda para **Sem conexão**.
- [ ] Faça 2 vendas: aparece "Venda … guardada" e o indicador mostra **2 pendentes**. A busca continua funcionando e o estoque mostrado já desconta essas vendas.
- [ ] Teste o pior caso: **feche o navegador**, abra de novo em http://localhost:8081 e confira que o indicador ainda mostra **2 pendentes**. No caso C o app abre pela cópia do PWA.
- [ ] Religue: desmarque a simulação, volte a Rede para "Sem limitação" ou rode `.\scripts\testar-pdv.ps1` de novo. Em poucos segundos as pendências somem. No caso C, se o servidor reiniciou, o sistema pede login e envia logo depois.
- [ ] Em **Sincronização**, as vendas aparecem como **Enviado**, com link para a venda. Em **Vendas** existem exatamente 2 vendas novas, sem duplicar, e o estoque caiu só uma vez por venda.
- [ ] Clique "Enviar agora" de novo: nada é duplicado.

**PWA (abrir sem rede)**
- [ ] No Chrome/Edge, use o ícone "Instalar" na barra de endereço: o sistema abre em janela própria.
- [ ] Com o servidor parado (caso C). abra o app instalado: o caixa abre com o aviso "Sem conexão com o sistema".

**Exportação**
- [ ] Configurações → Exportar dados → **Exportar JSON**: baixa `loja-dados-AAAAMMDD-HHMM.json`, sem a senha.

## 4. Testes automatizados

| Comando | O que testa |
|---|---|
| `cd backend; .\mvnw.cmd test` | 219 testes com MySQL real: baixa de estoque atômica (venda inteira recusada se um item faltar), reenvio com o mesmo UUID sem duplicar (venda e cancelamento), parcelas, limite de fiado, preço alterado, troco, data de vendas que chegam atrasadas, concorrência |
| `cd frontend; npm test` | 45 testes: fila offline (ordem, idempotência, queda, recusa, sessão), cálculo de troco e parcelas (igual ao servidor), busca local |
| `.\scripts\build.ps1 -PularTestes; cd frontend; npm run e2e` | 24 jornadas no Chrome, incluindo parcelado, preço alterado + troco com F3/F9, venda sem conexão que sincroniza sem duplicar, PWA abrindo sem rede |

Os testes do backend e as jornadas usam o banco na porta 3307 (`.\scripts\dev-db.ps1`).

## 5. O que NÃO ficou pronto ou é frágil

1. **Sem conexão, o caixa só faz vendas novas.** Telas de consulta (relatórios, caderneta, detalhes da venda) precisam do servidor. Cancelar e receber pagamento sem conexão só funcionam se a tela já estava aberta.
2. **O cupom da venda feita sem conexão** só existe depois do envio (em Sincronização → link da venda). Não há impressão de cupom provisório.
3. **Sem conexão, estoque e limite de fiado são conferidos com a cópia local** (descontando o que já está na fila); a palavra final é do servidor no envio. Se alguém vendeu a mesma peça em outro lugar, a venda fica **Recusada** na Sincronização: dê entrada no estoque e **Reenviar**, ou **Descartar**. Se o preço mudou enquanto o sistema estava fora do ar, vale o preço que o cliente pagou (registrado como preço alterado).
4. **Cópia local do catálogo:** atualizada ao abrir Nova venda. Produto cadastrado ou preço alterado enquanto o sistema estava fora do ar não aparece nela.
5. **Datas sem conexão:** venda e recebimento ficam com o horário do caixa (até 30 dias de atraso; registrado no Registro de atividades e mostrado como "lançada no sistema em…"). Cancelamento e movimentação de estoque guardados na fila ficam com o horário do envio.
6. **Sessão sem conexão:** o caixa continua por até 8 h após o último login. Se o app foi **aberto** com o sistema fora do ar (sem login confirmado), as operações ficam "Aguarda sua confirmação" e só são enviadas depois que você conferir em Sincronização. A cópia local tem nomes e telefones de clientes e é apagada ao clicar em **Sair**. As operações ainda não enviadas são mantidas.
7. **Data da venda:** continua editável, por sua decisão. O detalhe da venda mostra quando ela foi lançada no sistema, se for diferente da data da venda.
8. **Importar JSON não foi feito, de propósito.** A recuperação continua sendo o backup cifrado, que é testado. A exportação serve para conferência.
9. **Modo sem conexão testado no Chrome e no Edge** (Chromium). Firefox e Safari não foram testados.
10. **Venda por peso** não existe (como pedido). Nota fiscal também não; o cupom é não fiscal.
