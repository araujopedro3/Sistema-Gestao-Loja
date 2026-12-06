package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Defeitos encontrados na revisão independente de QA. */
class RegressaoQaApiTest extends ApiTestBase {

    private final LocalDate hoje = LocalDate.now();

    private long contaDe(long venda) { return jdbc.queryForObject("SELECT id FROM conta_receber WHERE venda_id=?", Long.class, venda); }

    private Resposta vencer(long conta, String data) { return put("/api/caderneta/contas/" + conta + "/vencimento", "{\"vencimento\":\"%s\"}".formatted(data)); }

    @Test
    void vencimentoAcordadoNaoPodeSerAbsurdoNemAnteriorAVenda() {
        long v = produtoSimples("A", "1", "100", 5);
        long conta = contaDe(vender(v, 1, cliente("Ana"), pag("FIADO", "100")).criado().id());
        vencer(conta, hoje.minusDays(1).toString()).erro(422, "VENCIMENTO_INVALIDO");
        vencer(conta, "-5000-01-01").deve(422);
        vencer(conta, "9999-01-01").deve(422);
        vencer(conta, hoje.toString()).ok();
    }

    @Test
    void recebimentoNaoPodeSerAnteriorADivida() {
        long v = produtoSimples("A", "1", "100", 5);
        long c = cliente("Ana");
        vender(v, 1, c, pag("FIADO", "100")).criado();
        postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":10,\"forma\":\"PIX\",\"dataHora\":\"%sT12:00:00\"}".formatted(hoje.minusDays(1)))
            .erro(422, "DATA_ANTERIOR_A_DIVIDA");
        conferirInvariantes();
    }

    @Test
    void extratoMostraADataRealDoRecebimentoEAsDividasAbatidas() {
        long v = produtoSimples("A", "1", "100", 5);
        long c = cliente("Ana");
        long venda = postar("/api/vendas", """
            {"clienteId":%d,"dataVenda":"2026-01-10T10:00:00","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"FIADO","valor":100}]}""".formatted(c, v)).criado().id();
        postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":10,\"forma\":\"PIX\",\"dataHora\":\"2026-01-20T12:00:00\"}").criado();
        var l = get("/api/caderneta/clientes/" + c).ok().corpo().path("lancamentos");
        assertThat(l.at("/0/dataHora").asText()).startsWith("2026-01-20");
        assertThat(l.at("/1/dataHora").asText()).startsWith("2026-01-10");
        assertThat(l.at("/0/abatimentos/0/vendaId").asLong()).isEqualTo(venda);
        valor(l.at("/0/abatimentos/0/valor"), "10");
        assertThat(get("/api/recebimentos").ok().corpo().at("/itens/0/vendasAbatidas").asText()).isEqualTo(String.valueOf(venda));
    }

    @Test
    void maisVendidosSomamExatamenteOTotalVendido() {
        long a = produtoSimples("A", "1", "10", 5), b = produtoSimples("B", "1", "10", 5), c = produtoSimples("C", "1", "10", 5);
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1},{"variacaoId":%d,"quantidade":1},{"variacaoId":%d,"quantidade":1}],"desconto":0.10,
             "pagamentos":[{"forma":"PIX","valor":29.90}]}""".formatted(a, b, c)).criado();
        var soma = BigDecimal.ZERO;
        for (var p : get("/api/relatorios/produtos-mais-vendidos").ok().corpo()) soma = soma.add(p.path("total").decimalValue());
        assertThat(soma).isEqualByComparingTo("29.90");
    }

    @Test
    void estoqueBaixoContaIgualEmTodasAsTelas() {
        produtoSimples("Baixo ativo", "1", "10", 1);
        long inativo = produtoSimples("Baixo inativo", "1", "10", 1);
        long produto = jdbc.queryForObject("SELECT produto_id FROM variacao_produto WHERE id=?", Long.class, inativo);
        put("/api/produtos/" + produto, "{\"nome\":\"Baixo inativo\",\"ativo\":false}").ok();
        assertThat(get("/api/relatorios/estoque").ok().corpo().path("itensBaixos").asInt()).isEqualTo(1);
        assertThat(get("/api/dashboard").ok().corpo().at("/estoqueBaixo/quantidade").asInt()).isEqualTo(1);
        assertThat(get("/api/estoque?situacao=BAIXO").ok().corpo().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/produtos?ativo=false").ok().corpo().at("/itens/0/variacoesBaixas").asInt()).isZero();
    }

    @Test
    void naoTruncaNumerosFracionadosNemAceitaEnumPorPosicao() {
        long v = produtoSimples("A", "1", "10", 5);
        postar("/api/vendas", "{\"itens\":[{\"variacaoId\":%d,\"quantidade\":1.9}],\"pagamentos\":[{\"forma\":\"PIX\",\"valor\":10}]}".formatted(v)).erro(400, "REQUISICAO_INVALIDA");
        postar("/api/vendas", "{\"itens\":[{\"variacaoId\":%d,\"quantidade\":1}],\"pagamentos\":[{\"forma\":0,\"valor\":10}]}".formatted(v)).erro(400, "REQUISICAO_INVALIDA");
        assertThat(estoqueDe(v)).isEqualTo(5);
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "  ", " ", "　"})
    void textoSomenteComEspacosUnicodeEVazio(String branco) {
        postar("/api/categorias", "{\"nome\":\"%s\"}".formatted(branco)).erro(400, "VALIDACAO");
        postar("/api/clientes", "{\"nome\":\"%s\"}".formatted(branco)).erro(400, "VALIDACAO");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/vendas?ate=+999999999-12-31", "/api/vendas?de=-9999-01-01", "/api/dashboard?ate=+999999999-12-31", "/api/recebimentos?ate=+999999999-12-31",
        "/api/estoque/movimentacoes?ate=+999999999-12-31", "/api/contas-pagar?ate=+999999999-12-31"})
    void datasExtremasNaoGeramErroInterno(String url) {
        assertThat(get(url).status()).isIn(400, 422);
    }

    @Test
    void contaAPagarRecusaDatasAbsurdas() {
        postar("/api/contas-pagar", "{\"descricao\":\"X\",\"categoria\":\"OUTROS\",\"valor\":1,\"vencimento\":\"-5000-01-01\"}").deve(422);
        postar("/api/contas-pagar", "{\"descricao\":\"X\",\"categoria\":\"OUTROS\",\"valor\":1,\"vencimento\":\"9999-12-31\"}").deve(422);
    }

    @Test
    void coresQueDiferemApenasPorAcentoSaoAMesmaVariacao() {
        postar("/api/produtos", """
            {"nome":"X","possuiVariacoes":true,"variacoes":[{"cor":"Rose","custo":1,"precoVenda":2},{"cor":"Rosê","custo":1,"precoVenda":2}]}""").erro(422, "VARIACAO_DUPLICADA");
    }

    @Test
    void idempotenciaIgnoraDiferencasDeEscritaDoMesmoValor() {
        long v = produtoSimples("A", "1", "100", 5);
        String chave = UUID.randomUUID().toString();
        long a = postar("/api/vendas", vendaJson(v, 1, null, pag("PIX", "100")), chave).criado().id();
        long b = postar("/api/vendas", vendaJson(v, 1, null, pag("PIX", "100.00")), chave).criado().id();
        assertThat(a).isEqualTo(b);
    }

    @Test
    void cadastroDeProdutoRepetidoNaoDuplica() {
        String chave = UUID.randomUUID().toString();
        String corpo = "{\"nome\":\"X\",\"possuiVariacoes\":false,\"variacoes\":[{\"custo\":1,\"precoVenda\":2,\"estoqueInicial\":5}]}";
        long a = postar("/api/produtos", corpo, chave).criado().id();
        long b = postar("/api/produtos", corpo, chave).criado().id();
        assertThat(a).isEqualTo(b);
        assertThat(contar("movimentacao_estoque")).isEqualTo(1);
    }

    @Test
    void buscaComLetrasNaoUsaOsDigitosDoTelefone() {
        cliente("Zuleica 2");
        cliente("Outra"); // telefone 48999990000
        assertThat(get("/api/clientes?busca=Outra 4").ok().corpo().path("total").asInt()).isZero();
        assertThat(get("/api/clientes?busca=(48) 99999").ok().corpo().path("total").asInt()).isEqualTo(2);
        assertThat(get("/api/caderneta?todos=true&busca=48 99999").ok().corpo().path("total").asInt()).isEqualTo(2);
    }

    @Test
    void fornecedorInativoNaoEntraEmNovosLancamentos() {
        long f = postar("/api/fornecedores", "{\"nome\":\"Antigo\"}").criado().id();
        String conta = "{\"descricao\":\"X\",\"categoria\":\"OUTROS\",\"valor\":1,\"vencimento\":\"%s\",\"fornecedorId\":%d}".formatted(hoje, f);
        long antiga = postar("/api/contas-pagar", conta).criado().id();
        put("/api/fornecedores/" + f, "{\"nome\":\"Antigo\",\"ativo\":false}").ok();
        postar("/api/contas-pagar", conta).erro(422, "FORNECEDOR_INATIVO");
        put("/api/contas-pagar/" + antiga, "{\"descricao\":\"Y\",\"categoria\":\"OUTROS\",\"vencimento\":\"%s\",\"fornecedorId\":%d}".formatted(hoje, f)).ok();
    }

    @Test
    void cancelarUmaVendaDevolveSomenteAParteDelaNoRecebimentoDividido() {
        long v = produtoSimples("A", "1", "100", 5);
        long c = cliente("Ana");
        vender(v, 1, c, pag("FIADO", "100")).criado();
        long venda2 = vender(v, 1, c, pag("FIADO", "100")).criado().id();
        long rec = postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":150,\"forma\":\"PIX\"}").criado().id();
        postar("/api/vendas/" + venda2 + "/cancelamento", "{\"motivo\":\"x\"}").ok();
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "0");
        assertThat(jdbc.queryForObject("SELECT valor FROM recebimento WHERE natureza='ESTORNO'", String.class)).isEqualTo("50.00");
        conferirInvariantes();
        // O restante do mesmo recebimento ainda pode ser estornado, uma única vez.
        valor(postar("/api/caderneta/recebimentos/" + rec + "/estorno", "{\"motivo\":\"x\"}").ok().corpo().path("valor"), "100");
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "100");
        postar("/api/caderneta/recebimentos/" + rec + "/estorno", "{\"motivo\":\"x\"}").erro(409, "JA_ESTORNADO");
        conferirInvariantes();
    }
}
