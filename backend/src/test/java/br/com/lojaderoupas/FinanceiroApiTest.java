package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FinanceiroApiTest extends ApiTestBase {

    private final LocalDate hoje = LocalDate.now();

    private Resposta conta(String valor, LocalDate vencimento, String extra) {
        return postar("/api/contas-pagar", """
            {"descricao":"Conta de luz","categoria":"UTILIDADES","valor":%s,"vencimento":"%s"%s}""".formatted(valor, vencimento, extra));
    }

    @Test
    void contaAPagarComPagamentosParciais() {
        long id = conta("200", hoje.plusDays(5), "").criado().id();
        postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":80,\"forma\":\"PIX\"}").criado();
        var c = get("/api/contas-pagar/" + id).ok().corpo();
        valor(c.path("saldo"), "120");
        assertThat(c.path("status").asText()).isEqualTo("ABERTA");
        postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":120.01,\"forma\":\"PIX\"}").erro(422, "PAGAMENTO_EXCEDE_SALDO");
        postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":120,\"forma\":\"BOLETO\"}").criado();
        c = get("/api/contas-pagar/" + id).ok().corpo();
        assertThat(c.path("status").asText()).isEqualTo("QUITADA");
        assertThat(c.path("pagamentos")).hasSize(2);
        conferirInvariantes();
    }

    @Test
    void despesaAVistaJaNasceQuitada() {
        var c = conta("59.90", hoje, ",\"pagamentoAVista\":{\"forma\":\"DINHEIRO\"}").criado().corpo();
        assertThat(c.path("status").asText()).isEqualTo("QUITADA");
        assertThat(c.path("pagamentos")).hasSize(1);
        conferirInvariantes();
    }

    @Test
    void estornoDePagamentoReabreAConta() {
        long id = conta("100", hoje, "").criado().id();
        long p = postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":100,\"forma\":\"PIX\"}").criado().id();
        postar("/api/contas-pagar/pagamentos/" + p + "/estorno", "{\"motivo\":\"Erro\"}").ok();
        postar("/api/contas-pagar/pagamentos/" + p + "/estorno", "{\"motivo\":\"Erro\"}").erro(409, "JA_ESTORNADO");
        var c = get("/api/contas-pagar/" + id).ok().corpo();
        valor(c.path("saldo"), "100");
        assertThat(c.path("status").asText()).isEqualTo("ABERTA");
        assertThat(c.path("pagamentos")).hasSize(2);
        conferirInvariantes();
    }

    @Test
    void cancelamentoSoSemPagamentosLiquidos() {
        long id = conta("100", hoje, "").criado().id();
        long p = postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":10,\"forma\":\"PIX\"}").criado().id();
        postar("/api/contas-pagar/" + id + "/cancelamento", "{\"motivo\":\"x\"}").erro(422, "CONTA_COM_PAGAMENTO");
        postar("/api/contas-pagar/pagamentos/" + p + "/estorno", "{\"motivo\":\"x\"}").ok();
        var c = postar("/api/contas-pagar/" + id + "/cancelamento", "{\"motivo\":\"x\"}").ok().corpo();
        assertThat(c.path("status").asText()).isEqualTo("CANCELADA");
        postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":10,\"forma\":\"PIX\"}").erro(422, "CONTA_NAO_ABERTA");
        postar("/api/contas-pagar/" + id + "/cancelamento", "{\"motivo\":\"x\"}").erro(422, "CONTA_NAO_ABERTA");
    }

    @Test
    void edicaoNaoAlteraOValor() {
        long id = conta("100", hoje, "").criado().id();
        put("/api/contas-pagar/" + id, """
            {"descricao":"Luz loja","categoria":"UTILIDADES","vencimento":"%s","valor":1}""".formatted(hoje.plusDays(1))).ok();
        var c = get("/api/contas-pagar/" + id).ok().corpo();
        valor(c.path("valorOriginal"), "100");
        assertThat(c.path("descricao").asText()).isEqualTo("Luz loja");
    }

    @Test
    void filtraVencidasEAbertas() {
        conta("10", hoje.minusDays(1), "").criado();
        conta("20", hoje.plusDays(1), "").criado();
        assertThat(get("/api/contas-pagar?situacao=VENCIDA").ok().corpo().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/contas-pagar?situacao=ABERTA").ok().corpo().path("total").asInt()).isEqualTo(2);
    }

    @Test
    void fluxoDeCaixaConsideraApenasDinheiroMovimentado() {
        long v = produtoSimples("Camisa", "30", "100", 10);
        long c = cliente("Maria");
        vender(v, 1, null, pag("PIX", "100")).criado();
        vender(v, 1, c, pag("FIADO", "100")).criado();
        postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":40,\"forma\":\"DINHEIRO\"}").criado();
        long cancelada = vender(v, 1, null, pag("DEBITO", "100")).criado().id();
        postar("/api/vendas/" + cancelada + "/cancelamento", "{\"motivo\":\"x\"}").ok();
        conta("30", hoje, ",\"pagamentoAVista\":{\"forma\":\"PIX\"}").criado();
        conta("500", hoje.plusDays(10), "").criado();
        var f = get("/api/fluxo-caixa?de=%s&ate=%s".formatted(hoje, hoje)).ok().corpo();
        valor(f.path("entradas"), "140");
        valor(f.path("saidas"), "30");
        valor(f.path("resultado"), "110");
        assertThat(f.path("dias")).hasSize(1);
        assertThat(f.path("lancamentos").size()).isEqualTo(5); // 3 recebimentos + 1 estorno + 1 pagamento
    }

    @Test
    void recebimentoTemDataValorMeioEVinculo() {
        long v = produtoSimples("Camisa", "30", "100", 10);
        long venda = vender(v, 1, null, pag("PIX", "100")).criado().id();
        var r = get("/api/recebimentos").ok().corpo().at("/itens/0");
        valor(r.path("valor"), "100");
        assertThat(r.path("forma").asText()).isEqualTo("PIX");
        assertThat(r.path("dataHora").asText()).isNotBlank();
        assertThat(r.path("vendaId").asLong()).isEqualTo(venda);
    }

    @Test
    void periodoInvalidoERecusado() {
        get("/api/fluxo-caixa?de=2026-02-01&ate=2026-01-01").erro(422, "PERIODO_INVALIDO");
        get("/api/fluxo-caixa?de=abc&ate=2026-01-01").erro(400, "REQUISICAO_INVALIDA");
        get("/api/dashboard?de=1900-01-01&ate=2026-01-01").erro(422, "PERIODO_INVALIDO");
    }

    @Test
    void fornecedorPodeSerVinculadoAConta() {
        long f = postar("/api/fornecedores", "{\"nome\":\"Malharia Sul\"}").criado().id();
        var c = conta("80", hoje, ",\"fornecedorId\":" + f).criado().corpo();
        assertThat(c.at("/fornecedor/nome").asText()).isEqualTo("Malharia Sul");
        conta("80", hoje, ",\"fornecedorId\":999999").erro(404, "NAO_ENCONTRADO");
    }
}
