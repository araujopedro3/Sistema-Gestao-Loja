package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DashboardERelatoriosApiTest extends ApiTestBase {

    private final LocalDate hoje = LocalDate.now();
    private long v;
    private long c;

    @BeforeEach
    void cenario() {
        v = produtoSimples("Camisa", "30", "100", 10);
        c = cliente("Maria");
        vender(v, 2, null, pag("PIX", "200")).criado();
        vender(v, 3, c, pag("FIADO", "250") + "," + pag("DINHEIRO", "50")).criado();
        postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":70,\"forma\":\"PIX\"}").criado();
        long x = vender(v, 1, null, pag("PIX", "100")).criado().id();
        postar("/api/vendas/" + x + "/cancelamento", "{\"motivo\":\"x\"}").ok();
        postar("/api/contas-pagar", """
            {"descricao":"Sacolas","categoria":"OUTROS","valor":25,"vencimento":"%s","pagamentoAVista":{"forma":"PIX"}}""".formatted(hoje)).criado();
        postar("/api/contas-pagar", """
            {"descricao":"Aluguel","categoria":"ALUGUEL","valor":1000,"vencimento":"%s"}""".formatted(hoje.plusDays(5))).criado();
    }

    private String periodo() { return "?de=%s&ate=%s".formatted(hoje, hoje); }

    @Test
    void dashboardDistingueVendidoRecebidoEAReceber() {
        var d = get("/api/dashboard" + periodo()).ok().corpo();
        valor(d.at("/vendas/total"), "500");
        assertThat(d.at("/vendas/quantidade").asInt()).isEqualTo(2);
        valor(d.at("/vendas/ticketMedio"), "250");
        valor(d.at("/recebido/total"), "320");
        valor(d.at("/recebido/naVenda"), "250");
        valor(d.at("/recebido/caderneta"), "70");
        valor(d.at("/aReceber/total"), "180");
        valor(d.at("/aReceber/vencido"), "0");
        valor(d.at("/contas/pagasNoPeriodo"), "25");
        valor(d.at("/contas/despesasDoPeriodo"), "1025");
        valor(d.at("/contas/emAberto"), "1000");
        valor(d.at("/resultadoBruto/receita"), "500");
        valor(d.at("/resultadoBruto/custo"), "150");
        valor(d.at("/resultadoBruto/resultado"), "350");
        assertThat(d.at("/resultadoBruto/criterio").asText()).isNotBlank();
        assertThat(d.path("serie")).hasSize(1);
        valor(d.at("/serie/0/vendido"), "500");
        valor(d.at("/serie/0/recebido"), "320");
    }

    @Test
    void dashboardDePeriodoSemMovimentoZeraVendasMasMantemPosicaoAReceber() {
        var d = get("/api/dashboard?de=2020-01-01&ate=2020-01-31").ok().corpo();
        valor(d.at("/vendas/total"), "0");
        valor(d.at("/vendas/ticketMedio"), "0");
        valor(d.at("/recebido/total"), "0");
        valor(d.at("/aReceber/total"), "180");
        assertThat(d.path("serie")).hasSize(31);
    }

    @Test
    void dashboardMostraEstoqueBaixo() {
        vender(v, 4, null, pag("PIX", "400")).criado();
        var d = get("/api/dashboard" + periodo()).ok().corpo();
        assertThat(d.at("/estoqueBaixo/quantidade").asInt()).isEqualTo(1);
        assertThat(d.at("/estoqueBaixo/itens/0/estoqueAtual").asInt()).isEqualTo(1);
    }

    @Test
    void relatorioDeVendasPorPeriodo() {
        var r = get("/api/relatorios/vendas" + periodo()).ok().corpo();
        valor(r.path("total"), "500");
        valor(r.path("custo"), "150");
        assertThat(r.path("porDia")).hasSize(1);
        assertThat(r.at("/canceladas/quantidade").asInt()).isEqualTo(1);
        assertThat(r.path("porForma").findValuesAsText("forma")).containsExactlyInAnyOrder("PIX", "DINHEIRO", "FIADO");
        var soma = BigDecimal.ZERO;
        for (var f : r.path("porForma")) soma = soma.add(f.path("valor").decimalValue());
        assertThat(soma).isEqualByComparingTo("500");
    }

    @Test
    void produtosMaisVendidosIgnoramCanceladas() {
        var r = get("/api/relatorios/produtos-mais-vendidos" + periodo()).ok().corpo();
        assertThat(r).hasSize(1);
        assertThat(r.at("/0/quantidade").asInt()).isEqualTo(5);
        valor(r.at("/0/total"), "500");
    }

    @Test
    void descontoDaVendaERateadoNosMaisVendidos() {
        postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1}],"desconto":10,"pagamentos":[{"forma":"PIX","valor":90}]}""".formatted(v)).criado();
        valor(get("/api/relatorios/produtos-mais-vendidos" + periodo()).ok().corpo().at("/0/total"), "590");
    }

    @Test
    void relatorioDeEstoqueValorizado() {
        var r = get("/api/relatorios/estoque").ok().corpo();
        assertThat(r.path("unidades").asInt()).isEqualTo(5);
        valor(r.path("valorCusto"), "150");
        valor(r.path("valorVenda"), "500");
    }

    @Test
    void inadimplenciaSomenteComVencimentoDefinido() {
        var r = get("/api/relatorios/inadimplencia").ok().corpo();
        valor(r.path("totalVencido"), "0");
        valor(r.path("totalSemVencimento"), "180");
        assertThat(r.path("contas")).isEmpty();
        long conta = jdbc.queryForObject("SELECT id FROM conta_receber", Long.class);
        jdbc.update("UPDATE venda SET data_venda = DATE_SUB(data_venda, INTERVAL 30 DAY)");
        put("/api/caderneta/contas/" + conta + "/vencimento", "{\"vencimento\":\"%s\"}".formatted(hoje.minusDays(10))).ok();
        r = get("/api/relatorios/inadimplencia").ok().corpo();
        valor(r.path("totalVencido"), "180");
        valor(r.path("totalSemVencimento"), "0");
        assertThat(r.at("/contas/0/diasAtraso").asInt()).isEqualTo(10);
    }

    @Test
    void previsaoSimplesBaseadaNoHistorico() {
        var r = get("/api/relatorios/previsao").ok().corpo();
        assertThat(r.path("janelas")).hasSize(3);
        assertThat(r.at("/janelas/0/dias").asInt()).isEqualTo(30);
        assertThat(r.at("/janelas/0/diasComHistorico").asInt()).isEqualTo(1);
        valor(r.at("/janelas/0/mediaDiaria"), "500");
        valor(r.at("/janelas/0/contasAPagar"), "1000");
        assertThat(r.path("criterio").asText()).isNotBlank();
    }

    @Test
    void configuracoesDaLoja() {
        put("/api/configuracoes/loja", "{\"nome\":\"Boutique Teste\",\"telefone\":\"48 3333-0000\",\"estoqueMinimoPadrao\":3}").ok();
        var r = get("/api/configuracoes/loja").ok().corpo();
        assertThat(r.path("nome").asText()).isEqualTo("Boutique Teste");
        assertThat(r.path("estoqueMinimoPadrao").asInt()).isEqualTo(3);
        put("/api/configuracoes/loja", "{\"nome\":\"\",\"estoqueMinimoPadrao\":-1}").erro(400, "VALIDACAO");
        put("/api/configuracoes/loja", "{\"nome\":\"Minha loja\",\"estoqueMinimoPadrao\":1}").ok();
    }
}
