package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Regras do PDV: crediário, limite de fiado, preço alterado no caixa, troco e reenvio idempotente (fila offline). */
class PdvApiTest extends ApiTestBase {

    private static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Sao_Paulo"));

    private long camiseta;
    private long ana;

    @BeforeEach
    void cenario() {
        camiseta = produtoSimples("Camiseta", "30.00", "100.00", 10);
        ana = cliente("Ana");
    }

    private String crediario(long cliente, int qtd, String entrada, String parcelado, int parcelas, LocalDate primeiro) {
        String pagamentos = (entrada == null ? "" : pag("PIX", entrada) + ",") + pag("CREDIARIO", parcelado);
        return """
            {"clienteId":%d,"itens":[{"variacaoId":%d,"quantidade":%d}],"pagamentos":[%s],"parcelamento":{"quantidade":%d,"primeiroVencimento":"%s"}}
            """.formatted(cliente, camiseta, qtd, pagamentos, parcelas, primeiro);
    }

    // ---- Crediário ----

    @Test
    void crediarioGeraParcelasMensaisSemJurosComCentavosNaPrimeira() {
        var v = postar("/api/vendas", crediario(ana, 1, null, "100.00", 3, HOJE.plusDays(30))).criado().corpo();
        var contas = v.path("contas");
        assertThat(contas).hasSize(3);
        valor(contas.at("/0/valorOriginal"), "33.34");
        valor(contas.at("/1/valorOriginal"), "33.33");
        valor(contas.at("/2/valorOriginal"), "33.33");
        assertThat(contas.at("/0/vencimento").asText()).isEqualTo(HOJE.plusDays(30).toString());
        assertThat(contas.at("/2/vencimento").asText()).isEqualTo(HOJE.plusDays(30).plusMonths(2).toString());
        assertThat(contas.at("/1/parcela").asInt()).isEqualTo(2);
        assertThat(contas.at("/1/totalParcelas").asInt()).isEqualTo(3);
        assertThat(contas.at("/0/tipo").asText()).isEqualTo("CREDIARIO");
        assertThat(v.path("pagamentos")).hasSize(1);
        assertThat(v.at("/pagamentos/0/forma").asText()).isEqualTo("CREDIARIO");
        valor(v.at("/pagamentos/0/valor"), "100.00");
        assertThat(estoqueDe(camiseta)).isEqualTo(9);
        // Um único lançamento na caderneta com o total; o saldo do cliente é a soma das parcelas.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lancamento_caderneta WHERE venda_id = ?", Integer.class, v.path("id").asLong())).isEqualTo(1);
        valor(get("/api/caderneta/clientes/" + ana).ok().corpo().path("saldo"), "100.00");
        conferirInvariantes();
    }

    @Test
    void crediarioComEntradaParcelaSomenteORestante() {
        var v = postar("/api/vendas", crediario(ana, 2, "50.00", "150.00", 2, HOJE.plusMonths(1))).criado().corpo();
        valor(v.at("/contas/0/valorOriginal"), "75.00");
        valor(v.at("/contas/1/valorOriginal"), "75.00");
        assertThat(contar("recebimento")).isEqualTo(1);
        conferirInvariantes();
    }

    @Test
    void crediarioExigeClienteParcelamentoEDataValida() {
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"CREDIARIO","valor":100}],"parcelamento":{"quantidade":2,"primeiroVencimento":"%s"}}
            """.formatted(camiseta, HOJE.plusDays(30))).erro(422, "CLIENTE_OBRIGATORIO");
        postar("/api/vendas", """
            {"clienteId":%d,"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"CREDIARIO","valor":100}]}
            """.formatted(ana, camiseta)).erro(422, "PARCELAMENTO_OBRIGATORIO");
        postar("/api/vendas", crediario(ana, 1, null, "100.00", 2, HOJE.minusDays(1))).erro(422, "VENCIMENTO_INVALIDO");
        postar("/api/vendas", crediario(ana, 1, null, "100.00", 25, HOJE.plusDays(30))).erro(400, "VALIDACAO");
        postar("/api/vendas", crediario(ana, 1, null, "100.00", 0, HOJE.plusDays(30))).erro(400, "VALIDACAO");
        // Fiado e crediário juntos na mesma venda não são permitidos.
        postar("/api/vendas", """
            {"clienteId":%d,"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"FIADO","valor":50},{"forma":"CREDIARIO","valor":50}],
             "parcelamento":{"quantidade":2,"primeiroVencimento":"%s"}}""".formatted(ana, camiseta, HOJE.plusDays(30))).erro(422, "PAGAMENTO_REPETIDO");
        // Parcelamento sem crediário é recusado.
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":100}],"parcelamento":{"quantidade":2,"primeiroVencimento":"%s"}}
            """.formatted(camiseta, HOJE.plusDays(30))).erro(422, "PARCELAMENTO_INVALIDO");
        assertThat(contar("venda")).isZero();
        assertThat(estoqueDe(camiseta)).isEqualTo(10);
    }

    @Test
    void recebimentoParcialDeUmaParcelaEParcelaAtrasada() {
        var v = postar("/api/vendas", """
            {"clienteId":%d,"dataVenda":"%sT10:00:00","itens":[{"variacaoId":%d,"quantidade":2}],"pagamentos":[{"forma":"CREDIARIO","valor":200}],
             "parcelamento":{"quantidade":2,"primeiroVencimento":"%s"}}""".formatted(ana, HOJE.minusDays(40), camiseta, HOJE.minusDays(10))).criado().corpo();
        assertThat(v.at("/contas/0/vencida").asBoolean()).isTrue();
        assertThat(v.at("/contas/1/vencida").asBoolean()).isFalse();
        long segunda = v.at("/contas/1/id").asLong();
        postar("/api/caderneta/clientes/" + ana + "/recebimentos", """
            {"valor":30.00,"forma":"DINHEIRO","contaReceberId":%d}""".formatted(segunda)).criado();
        var extrato = get("/api/caderneta/clientes/" + ana).ok().corpo();
        valor(extrato.path("saldo"), "170.00");
        valor(extrato.path("vencido"), "100.00");
        conferirInvariantes();
    }

    @Test
    void cancelarCrediarioEstornaParcelasPagasEDevolveEstoque() {
        long id = postar("/api/vendas", crediario(ana, 3, null, "300.00", 3, HOJE.plusDays(30))).criado().id();
        postar("/api/caderneta/clientes/" + ana + "/recebimentos", "{\"valor\":150.00,\"forma\":\"PIX\"}").criado();
        var c = postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Desistiu\"}").ok().corpo();
        assertThat(c.path("status").asText()).isEqualTo("CANCELADA");
        for (var conta : c.path("contas")) assertThat(conta.path("status").asText()).isEqualTo("CANCELADA");
        assertThat(estoqueDe(camiseta)).isEqualTo(10);
        valor(get("/api/caderneta/clientes/" + ana).ok().corpo().path("saldo"), "0.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lancamento_caderneta WHERE venda_id = ? AND tipo = 'CANCELAMENTO_VENDA'", Integer.class, id)).isEqualTo(1);
        conferirInvariantes();
    }

    @Test
    void parcelaDoCrediarioNaoPodeFicarSemVencimento() {
        long conta = postar("/api/vendas", crediario(ana, 1, null, "100.00", 2, HOJE.plusDays(30))).criado().corpo().at("/contas/0/id").asLong();
        put("/api/caderneta/contas/" + conta + "/vencimento", "{\"vencimento\":null}").erro(422, "VENCIMENTO_OBRIGATORIO");
    }

    // ---- Limite de fiado ----

    @Test
    void limiteDeFiadoConsideraOQueOClienteJaDeve() {
        long bia = postar("/api/clientes", "{\"nome\":\"Bia\",\"limiteFiado\":250.00}").criado().id();
        valor(get("/api/clientes/" + bia).ok().corpo().path("limiteFiado"), "250.00");
        vender(camiseta, 2, bia, pag("FIADO", "200.00")).criado();
        vender(camiseta, 1, bia, pag("FIADO", "100.00")).erro(422, "LIMITE_FIADO_EXCEDIDO");
        postar("/api/vendas", crediario(bia, 1, null, "100.00", 2, HOJE.plusDays(30))).erro(422, "LIMITE_FIADO_EXCEDIDO");
        // Com entrada, o restante cabe no limite.
        vender(camiseta, 1, bia, pag("PIX", "50.00") + "," + pag("FIADO", "50.00")).criado();
        // À vista não depende do limite.
        vender(camiseta, 1, bia, pag("DINHEIRO", "100.00")).criado();
        assertThat(estoqueDe(camiseta)).isEqualTo(6);
        conferirInvariantes();
    }

    @Test
    void semLimiteCadastradoNaoHaRestricaoELimiteNegativoERecusado() {
        vender(camiseta, 5, ana, pag("FIADO", "500.00")).criado();
        postar("/api/clientes", "{\"nome\":\"Caio\",\"limiteFiado\":-1}").erro(400, "VALIDACAO");
    }

    // ---- Preço alterado e troco ----

    @Test
    void precoAlteradoNoCaixaGuardaOPrecoDeTabelaEAuditoria() {
        var v = postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":2,"precoUnitario":80.00}],"pagamentos":[{"forma":"PIX","valor":160.00}]}""".formatted(camiseta)).criado().corpo();
        valor(v.at("/itens/0/precoUnitario"), "80.00");
        valor(v.at("/itens/0/precoTabela"), "100.00");
        valor(v.path("total"), "160.00");
        assertThat(contar("auditoria WHERE acao = 'PRECO_ALTERADO_NA_VENDA'")).isEqualTo(1);
        // Preço igual ao de tabela não conta como alteração.
        var w = postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1,"precoUnitario":100}],"pagamentos":[{"forma":"PIX","valor":100}]}""".formatted(camiseta)).criado().corpo();
        assertThat(w.at("/itens/0/precoTabela").isNull()).isTrue();
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1,"precoUnitario":-5}],"pagamentos":[]}""".formatted(camiseta)).erro(400, "VALIDACAO");
        conferirInvariantes();
    }

    @Test
    void valorEntregueRegistraOTrocoNoCupom() {
        var v = postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":30},{"forma":"DINHEIRO","valor":70}],"valorEntregue":100}"""
            .formatted(camiseta)).criado().corpo();
        valor(v.path("valorEntregue"), "100.00");
        valor(v.path("troco"), "30.00");
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"DINHEIRO","valor":100}],"valorEntregue":99.99}"""
            .formatted(camiseta)).erro(422, "VALOR_ENTREGUE_INVALIDO");
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":100}],"valorEntregue":100}"""
            .formatted(camiseta)).erro(422, "VALOR_ENTREGUE_INVALIDO");
        assertThat(get("/api/vendas/" + vender(camiseta, 1, null, pag("PIX", "100")).criado().id()).ok().corpo().path("troco").isNull()).isTrue();
    }

    // ---- Reenvio pela fila offline ----

    @Test
    void reenviarAMesmaVendaComOMesmoUuidNaoDuplica() {
        String chave = UUID.randomUUID().toString();
        String corpo = vendaJson(camiseta, 3, null, pag("DINHEIRO", "300.00"));
        long primeira = postar("/api/vendas", corpo, chave).criado().id();
        for (int i = 0; i < 3; i++) assertThat(postar("/api/vendas", corpo, chave).criado().id()).isEqualTo(primeira);
        assertThat(contar("venda")).isEqualTo(1);
        assertThat(estoqueDe(camiseta)).isEqualTo(7);
        assertThat(contar("recebimento")).isEqualTo(1);
        // Mesmo UUID com outros dados é conflito (não grava nada novo).
        postar("/api/vendas", vendaJson(camiseta, 1, null, pag("DINHEIRO", "100.00")), chave).erro(409, "OPERACAO_DUPLICADA");
        conferirInvariantes();
    }

    @Test
    void reenviarOMesmoCancelamentoComOMesmoUuidNaoEstornaDuasVezes() {
        long id = vender(camiseta, 2, null, pag("PIX", "200.00")).criado().id();
        String chave = UUID.randomUUID().toString();
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Troca\"}", chave).ok();
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Troca\"}", chave).ok();
        assertThat(estoqueDe(camiseta)).isEqualTo(10);
        assertThat(contar("movimentacao_estoque WHERE tipo = 'CANCELAMENTO_VENDA'")).isEqualTo(1);
        // Outra chave: a venda já está cancelada.
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Troca\"}").erro(409, "VENDA_JA_CANCELADA");
        conferirInvariantes();
    }

    private static final ZoneId SP = ZoneId.of("America/Sao_Paulo");

    /** Instante com fuso, como o navegador envia (toISOString, em UTC). */
    private static String instante(java.time.LocalDateTime emSaoPaulo) {
        return emSaoPaulo.atZone(SP).toInstant().toString();
    }

    @Test
    void vendaQueChegaAtrasadaPelaFilaFicaComOMomentoDoCaixa() {
        var agora = java.time.LocalDateTime.now(SP).withNano(0);
        String atrasada = """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":100}],"registradoNoCaixaEm":"%s"}""";
        var v = postar("/api/vendas", atrasada.formatted(camiseta, instante(agora.minusHours(3)))).criado().corpo();
        assertThat(v.path("dataVenda").asText()).startsWith(agora.minusHours(3).toString().substring(0, 16));
        assertThat(contar("auditoria WHERE acao = 'VENDA_CONFIRMADA' AND detalhes LIKE '%sem conexão%'")).isEqualTo(1);
        // Envio imediato, relógio do caixa adiantado ou mais de 30 dias: vale o relógio do servidor.
        for (var momento : java.util.List.of(agora.plusHours(2), agora.minusSeconds(30), agora.minusDays(31))) {
            var w = postar("/api/vendas", atrasada.formatted(camiseta, instante(momento))).criado().corpo();
            assertThat(java.time.LocalDateTime.parse(w.path("dataVenda").asText())).isBetween(agora.minusSeconds(5), agora.plusMinutes(5));
        }
        // O fuso do caixa não muda o momento: 3 h atrás em UTC continua sendo 3 h atrás na loja.
        String utc = agora.minusHours(3).atZone(SP).withZoneSameInstant(java.time.ZoneOffset.UTC).toOffsetDateTime().toString();
        var x = postar("/api/vendas", atrasada.formatted(camiseta, utc)).criado().corpo();
        assertThat(x.path("dataVenda").asText()).startsWith(agora.minusHours(3).toString().substring(0, 16));
        // Recebimento da caderneta segue a mesma regra.
        vender(camiseta, 1, ana, pag("FIADO", "100.00")).criado();
        postar("/api/caderneta/clientes/" + ana + "/recebimentos", """
            {"valor":10.00,"forma":"PIX","registradoNoCaixaEm":"%s"}""".formatted(instante(agora))).criado();
        conferirInvariantes();
    }

    @Test
    void vendaAtrasadaUsaOPrecoQueOCaixaViuEVendaNaHoraUsaOPrecoAtual() {
        var agora = java.time.LocalDateTime.now(SP);
        String corpo = """
            {"itens":[{"variacaoId":%d,"quantidade":1,"precoVisto":90.00}],"pagamentos":[{"forma":"PIX","valor":90}],"registradoNoCaixaEm":"%s"}""";
        // Na fila: o cliente pagou o preço que estava no caixa; fica registrado como alteração.
        var v = postar("/api/vendas", corpo.formatted(camiseta, instante(agora.minusHours(1)))).criado().corpo();
        valor(v.at("/itens/0/precoUnitario"), "90.00");
        valor(v.at("/itens/0/precoTabela"), "100.00");
        // Na hora: o servidor usa o preço atual e recusa o pagamento divergente (o caixa atualiza a tela).
        postar("/api/vendas", corpo.formatted(camiseta, instante(agora))).erro(422, "PAGAMENTO_DIVERGENTE");
        conferirInvariantes();
    }

    @Test
    void precoZeroSoComoBonificacaoERegistrada() {
        long brinde = produtoSimples("Meia", "3.00", "15.00", 5);
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1,"precoUnitario":0}],"pagamentos":[]}""".formatted(brinde)).erro(422, "PRECO_ZERO");
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1,"bonificacao":true,"desconto":1}],"pagamentos":[]}""".formatted(brinde)).erro(422, "DESCONTO_INVALIDO");
        var v = postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1},{"variacaoId":%d,"quantidade":2,"bonificacao":true}],"pagamentos":[{"forma":"PIX","valor":100}]}"""
            .formatted(camiseta, brinde)).criado().corpo();
        valor(v.path("total"), "100.00");
        assertThat(v.at("/itens/1/bonificacao").asBoolean()).isTrue();
        assertThat(v.at("/itens/0/bonificacao").asBoolean()).isFalse();
        valor(v.at("/itens/1/precoTabela"), "15.00");
        assertThat(estoqueDe(brinde)).isEqualTo(3);
        assertThat(contar("auditoria WHERE acao = 'BONIFICACAO_NA_VENDA'")).isEqualTo(1);
        conferirInvariantes();
    }

    @Test
    void pagamentoAbateDoTotalQuitandoPrimeiroOQueVenceAntes() {
        // Venda antiga parcelada (parcelas futuras) e venda nova fiado já vencida.
        postar("/api/vendas", """
            {"clienteId":%d,"dataVenda":"%sT10:00:00","itens":[{"variacaoId":%d,"quantidade":3}],"pagamentos":[{"forma":"CREDIARIO","valor":300}],
             "parcelamento":{"quantidade":3,"primeiroVencimento":"%s"}}""".formatted(ana, HOJE.minusDays(20), camiseta, HOJE.plusDays(10))).criado();
        postar("/api/vendas", """
            {"clienteId":%d,"dataVenda":"%sT10:00:00","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"FIADO","valor":100}],"vencimentoFiado":"%s"}"""
            .formatted(ana, HOJE.minusDays(10), camiseta, HOJE.minusDays(2))).criado();
        valor(get("/api/caderneta/clientes/" + ana).ok().corpo().path("vencido"), "100.00");
        postar("/api/caderneta/clientes/" + ana + "/recebimentos", "{\"valor\":150.00,\"forma\":\"PIX\"}").criado();
        var e = get("/api/caderneta/clientes/" + ana).ok().corpo();
        valor(e.path("saldo"), "250.00");
        valor(e.path("vencido"), "0.00");
        conferirInvariantes();
    }

    @Test
    void mesmaFormaDePagamentoDuasVezesERecusada() {
        vender(camiseta, 1, null, pag("PIX", "60.00") + "," + pag("PIX", "40.00")).erro(422, "PAGAMENTO_REPETIDO");
        assertThat(contar("venda")).isZero();
    }

    @Test
    void trocoEVencimentoComLimitesRazoaveis() {
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"DINHEIRO","valor":100}],"valorEntregue":2100.01}"""
            .formatted(camiseta)).erro(422, "VALOR_ENTREGUE_INVALIDO");
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"DINHEIRO","valor":100}],"valorEntregue":2100.00}"""
            .formatted(camiseta)).criado();
        postar("/api/vendas", crediario(ana, 1, null, "100.00", 2, HOJE.plusYears(1).plusDays(1))).erro(422, "VENCIMENTO_INVALIDO");
        postar("/api/vendas", crediario(ana, 1, null, "100.00", 2, HOJE.plusYears(1))).criado();
    }

    // ---- Catálogo, painel e exportação ----

    @Test
    void catalogoDoCaixaTrazProdutosVendaveisEClientesAtivos() {
        vender(camiseta, 1, ana, pag("FIADO", "100.00")).criado();
        var c = get("/api/pdv/catalogo").ok().corpo();
        assertThat(c.path("produtos")).hasSize(1);
        assertThat(c.at("/produtos/0/estoqueAtual").asInt()).isEqualTo(9);
        valor(c.at("/produtos/0/precoVenda"), "100.00");
        assertThat(c.path("clientes")).hasSize(1);
        valor(c.at("/clientes/0/saldoDevedor"), "100.00");
    }

    @Test
    void painelMostraQuemMaisDeve() {
        long bia = cliente("Bia");
        vender(camiseta, 1, ana, pag("FIADO", "100.00")).criado();
        vender(camiseta, 3, bia, pag("FIADO", "300.00")).criado();
        var d = get("/api/dashboard").ok().corpo().path("maioresDevedores");
        assertThat(d).hasSize(2);
        assertThat(d.at("/0/nome").asText()).isEqualTo("Bia");
        valor(d.at("/0/saldo"), "300.00");
    }

    @Test
    void exportacaoTrazTodasAsTabelasSemASenha() {
        vender(camiseta, 1, ana, pag("FIADO", "100.00")).criado();
        var e = get("/api/exportacao").ok().corpo();
        assertThat(e.path("formato").asText()).isEqualTo("loja-roupas-exportacao");
        assertThat(e.path("venda")).hasSize(1);
        assertThat(e.path("conta_receber")).hasSize(1);
        assertThat(e.path("cliente")).hasSize(1);
        assertThat(e.toString()).doesNotContain("senha_hash").doesNotContain("$2a$").doesNotContain("$2b$");
        assertThat(e.has("operacao_idempotente")).isFalse();
        assertThat(e.path("auditoria").size()).isPositive();
        assertThat(e.at("/auditoria/0").has("ip")).isFalse();
    }
}
