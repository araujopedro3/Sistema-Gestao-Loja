package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class VendaApiTest extends ApiTestBase {

    private long v;

    @BeforeEach
    void cenario() { v = produtoSimples("Vestido midi", "80.00", "199.90", 5); }

    @Test
    void confirmaVendaBaixaEstoqueERegistraRecebimento() {
        var r = vender(v, 2, null, pag("DINHEIRO", "300.00") + "," + pag("PIX", "99.80")).criado().corpo();
        valor(r.path("total"), "399.80");
        valor(r.path("custoTotal"), "160.00");
        assertThat(r.path("status").asText()).isEqualTo("CONFIRMADA");
        assertThat(r.path("pagamentos")).hasSize(2);
        assertThat(estoqueDe(v)).isEqualTo(3);
        assertThat(contar("recebimento")).isEqualTo(2);
        conferirInvariantes();
    }

    @Test
    void aplicaDescontoNoItemENaVenda() {
        var r = postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":2,"desconto":19.80}],"desconto":30.00,"pagamentos":[{"forma":"PIX","valor":350.00}]}""".formatted(v)).criado().corpo();
        valor(r.at("/itens/0/total"), "380.00");
        valor(r.path("subtotal"), "380.00");
        valor(r.path("desconto"), "30.00");
        valor(r.path("total"), "350.00");
        conferirInvariantes();
    }

    @Test
    void recusaDescontoMaiorQueOValor() {
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1,"desconto":200}],"pagamentos":[]}""".formatted(v)).erro(422, "DESCONTO_INVALIDO");
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"desconto":200,"pagamentos":[]}""".formatted(v)).erro(422, "DESCONTO_INVALIDO");
    }

    @Test
    void recusaVendaAcimaDoEstoqueSemEfeitosColaterais() {
        vender(v, 6, null, pag("PIX", "1199.40")).erro(422, "ESTOQUE_INSUFICIENTE");
        assertThat(estoqueDe(v)).isEqualTo(5);
        assertThat(contar("venda")).isZero();
        assertThat(contar("recebimento")).isZero();
    }

    @Test
    void recusaVendaInteiraQuandoUmItemNaoTemEstoque() {
        long outro = produtoSimples("Blusa", "20", "50", 1);
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1},{"variacaoId":%d,"quantidade":2}],"pagamentos":[{"forma":"PIX","valor":299.90}]}"""
            .formatted(v, outro)).erro(422, "ESTOQUE_INSUFICIENTE");
        assertThat(estoqueDe(v)).isEqualTo(5);
        assertThat(estoqueDe(outro)).isEqualTo(1);
    }

    @Test
    void somaDosPagamentosDeveSerIgualAoTotal() {
        vender(v, 1, null, pag("PIX", "199.89")).erro(422, "PAGAMENTO_DIVERGENTE");
        vender(v, 1, null, pag("PIX", "199.91")).erro(422, "PAGAMENTO_DIVERGENTE");
        vender(v, 1, null, "").erro(422, "PAGAMENTO_DIVERGENTE");
        assertThat(estoqueDe(v)).isEqualTo(5);
    }

    @Test
    void recusaVendaSemItensItemRepetidoEQuantidadeInvalida() {
        postar("/api/vendas", "{\"itens\":[],\"pagamentos\":[]}").erro(400, "VALIDACAO");
        vender(v, 0, null, pag("PIX", "1")).erro(400, "VALIDACAO");
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1},{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":399.80}]}"""
            .formatted(v, v)).erro(422, "ITEM_REPETIDO");
        vender(999999, 1, null, pag("PIX", "1")).erro(404, "NAO_ENCONTRADO");
    }

    @Test
    void fiadoExigeClienteEApareceUmaVez() {
        vender(v, 1, null, pag("FIADO", "199.90")).erro(422, "CLIENTE_OBRIGATORIO");
        long c = cliente("Ana");
        vender(v, 1, c, pag("FIADO", "100") + "," + pag("FIADO", "99.90")).erro(422, "PAGAMENTO_REPETIDO");
    }

    @Test
    void vencimentoSoFazSentidoComFiadoENaoPodeSerAnteriorAVenda() {
        long c = cliente("Ana");
        String modelo = """
            {"clienteId":%d,"vencimentoFiado":"%s","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"%s","valor":199.90}]}""";
        postar("/api/vendas", modelo.formatted(c, LocalDate.now().minusDays(1), v, "FIADO")).erro(422, "VENCIMENTO_INVALIDO");
        postar("/api/vendas", modelo.formatted(c, LocalDate.now().plusDays(1), v, "PIX")).erro(422, "VENCIMENTO_INVALIDO");
    }

    @Test
    void dataFuturaERecusada() {
        postar("/api/vendas", """
            {"dataVenda":"%s","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":199.90}]}"""
            .formatted(LocalDateTime.now().plusDays(2), v)).erro(422, "DATA_FUTURA");
    }

    @Test
    void vendaRetroativaUsaADataInformada() {
        var r = postar("/api/vendas", """
            {"dataVenda":"2026-01-15T10:30:00","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":199.90}]}""".formatted(v)).criado().corpo();
        assertThat(r.path("dataVenda").asText()).startsWith("2026-01-15T10:30");
        assertThat(jdbc.queryForObject("SELECT DATE(data_hora) FROM recebimento", String.class)).isEqualTo("2026-01-15");
    }

    @Test
    void mudancaDePrecoECustoNaoAlteraVendaAntiga() {
        long id = vender(v, 1, null, pag("PIX", "199.90")).criado().id();
        long produto = jdbc.queryForObject("SELECT produto_id FROM variacao_produto WHERE id=?", Long.class, v);
        String sku = jdbc.queryForObject("SELECT sku FROM variacao_produto WHERE id=?", String.class, v);
        put("/api/variacoes/" + v, "{\"sku\":\"%s\",\"custo\":999,\"precoVenda\":888,\"estoqueMinimo\":1,\"ativo\":true}".formatted(sku)).ok();
        put("/api/produtos/" + produto, "{\"nome\":\"Nome novo\",\"ativo\":true}").ok();
        var venda = get("/api/vendas/" + id).ok().corpo();
        valor(venda.path("total"), "199.90");
        valor(venda.at("/itens/0/precoUnitario"), "199.90");
        valor(venda.at("/itens/0/custoUnitario"), "80.00");
        assertThat(venda.at("/itens/0/produtoNome").asText()).isEqualTo("Vestido midi");
    }

    @Test
    void confirmacaoDuplicadaBaixaEstoqueUmaUnicaVez() {
        String chave = UUID.randomUUID().toString();
        String corpo = vendaJson(v, 2, null, pag("PIX", "399.80"));
        long a = postar("/api/vendas", corpo, chave).criado().id();
        long b = postar("/api/vendas", corpo, chave).criado().id();
        assertThat(a).isEqualTo(b);
        assertThat(estoqueDe(v)).isEqualTo(3);
        assertThat(contar("venda")).isEqualTo(1);
        assertThat(contar("recebimento")).isEqualTo(1);
    }

    @Test
    void mesmaChaveComDadosDiferentesEConflito() {
        String chave = UUID.randomUUID().toString();
        postar("/api/vendas", vendaJson(v, 1, null, pag("PIX", "199.90")), chave).criado();
        postar("/api/vendas", vendaJson(v, 2, null, pag("PIX", "399.80")), chave).erro(409, "OPERACAO_DUPLICADA");
        assertThat(estoqueDe(v)).isEqualTo(4);
    }

    @Test
    void tentativaRecusadaPodeSerCorrigidaComAMesmaChave() {
        String chave = UUID.randomUUID().toString();
        postar("/api/vendas", vendaJson(v, 9, null, pag("PIX", "1799.10")), chave).erro(422, "ESTOQUE_INSUFICIENTE");
        postar("/api/vendas", vendaJson(v, 1, null, pag("PIX", "199.90")), chave).criado();
    }

    @Test
    void cancelamentoEstornaEstoqueERecebimentoPreservandoHistorico() {
        long id = vender(v, 2, null, pag("PIX", "399.80")).criado().id();
        var r = postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Cliente desistiu\"}").ok().corpo();
        assertThat(r.path("status").asText()).isEqualTo("CANCELADA");
        valor(r.path("total"), "399.80");
        assertThat(estoqueDe(v)).isEqualTo(5);
        assertThat(jdbc.queryForList("SELECT tipo FROM movimentacao_estoque ORDER BY id", String.class))
            .containsExactly("ENTRADA", "VENDA", "CANCELAMENTO_VENDA");
        assertThat(jdbc.queryForList("SELECT natureza FROM recebimento ORDER BY id", String.class)).containsExactly("ENTRADA", "ESTORNO");
        assertThat(contar("venda")).isEqualTo(1);
        conferirInvariantes();
    }

    @Test
    void naoCancelaDuasVezesEMotivoEObrigatorio() {
        long id = vender(v, 1, null, pag("PIX", "199.90")).criado().id();
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"\"}").erro(400, "VALIDACAO");
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"x\"}").ok();
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"x\"}").erro(409, "VENDA_JA_CANCELADA");
        assertThat(estoqueDe(v)).isEqualTo(5);
    }

    @Test
    void cancelamentoDeVendaFiadoZeraODebito() {
        long c = cliente("Ana");
        long id = vender(v, 1, c, pag("FIADO", "150.00") + "," + pag("PIX", "49.90")).criado().id();
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Defeito\"}").ok();
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "0");
        assertThat(jdbc.queryForList("SELECT tipo FROM lancamento_caderneta ORDER BY id", String.class))
            .containsExactly("DEBITO_VENDA", "CANCELAMENTO_VENDA");
        conferirInvariantes();
    }

    @Test
    void cancelaVendaFiadoJaRecebidaDevolvendoOQueFoiPago() {
        long c = cliente("Ana");
        long id = vender(v, 1, c, pag("FIADO", "199.90")).criado().id();
        postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":50,\"forma\":\"PIX\"}").criado();
        postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"Devolução\"}").ok();
        assertThat(estoqueDe(v)).isEqualTo(5);
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "0");
        assertThat(jdbc.queryForList("SELECT tipo FROM lancamento_caderneta ORDER BY id", String.class))
            .containsExactly("DEBITO_VENDA", "PAGAMENTO", "ESTORNO_PAGAMENTO", "CANCELAMENTO_VENDA");
        assertThat(jdbc.queryForList("SELECT natureza FROM recebimento ORDER BY id", String.class)).containsExactly("ENTRADA", "ESTORNO");
        conferirInvariantes();
    }

    @Test
    void naoExisteExclusaoNemEdicaoDeVenda() {
        long id = vender(v, 1, null, pag("PIX", "199.90")).criado().id();
        chamar(HttpMethod.DELETE, "/api/vendas/" + id, null, null).deve(405);
        chamar(HttpMethod.PUT, "/api/vendas/" + id, "{}", null).deve(405);
    }

    @Test
    void listaComFiltros() {
        long c = cliente("Beatriz");
        vender(v, 1, c, pag("FIADO", "199.90")).criado();
        long cancelada = vender(v, 1, null, pag("PIX", "199.90")).criado().id();
        postar("/api/vendas/" + cancelada + "/cancelamento", "{\"motivo\":\"x\"}").ok();
        assertThat(get("/api/vendas").ok().corpo().path("total").asInt()).isEqualTo(2);
        assertThat(get("/api/vendas?status=CANCELADA").ok().corpo().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/vendas?clienteId=" + c).ok().corpo().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/vendas?de=2000-01-01&ate=2000-12-31").ok().corpo().path("total").asInt()).isZero();
    }
}
