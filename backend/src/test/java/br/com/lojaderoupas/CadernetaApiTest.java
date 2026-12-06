package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CadernetaApiTest extends ApiTestBase {

    private long v;
    private long c;

    @BeforeEach
    void cenario() {
        v = produtoSimples("Camisa", "30", "100", 50);
        c = cliente("Maria");
    }

    private String urlReceber() { return "/api/caderneta/clientes/" + c + "/recebimentos"; }
    private Resposta receber(String valor) { return postar(urlReceber(), "{\"valor\":%s,\"forma\":\"DINHEIRO\"}".formatted(valor)); }
    private JsonNode extrato() { return get("/api/caderneta/clientes/" + c).ok().corpo(); }
    private void vencer(long conta, LocalDate data) {
        put("/api/caderneta/contas/" + conta + "/vencimento", "{\"vencimento\":%s}".formatted(data == null ? null : "\"" + data + "\"")).ok();
    }

    @Test
    void vendaFiadoCriaDebitoSemVencimentoNemAtraso() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        var e = extrato();
        valor(e.path("saldo"), "100");
        valor(e.path("vencido"), "0");
        assertThat(e.at("/contas/0/vencimento").isNull()).isTrue();
        assertThat(e.at("/contas/0/vencida").asBoolean()).isFalse();
        assertThat(contar("recebimento")).isZero();
    }

    @Test
    void pagamentoMistoGeraDebitoApenasDaParteFiado() {
        vender(v, 2, c, pag("FIADO", "150") + "," + pag("PIX", "50")).criado();
        valor(extrato().path("saldo"), "150");
        conferirInvariantes();
    }

    @Test
    void recebimentoParcialReduzSaldoEPreservaHistorico() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        receber("30.50").criado();
        receber("19.50").criado();
        var e = extrato();
        valor(e.path("saldo"), "50");
        assertThat(e.path("lancamentos")).hasSize(3);
        valor(e.at("/lancamentos/0/saldoApos"), "50"); // mais recente primeiro
        valor(e.at("/contas/0/valorOriginal"), "100");
        conferirInvariantes();
    }

    @Test
    void abateDaDividaMaisAntigaParaAMaisNova() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        vender(v, 1, c, pag("FIADO", "100")).criado();
        var r = receber("130").criado().corpo();
        assertThat(r.path("alocacoes")).hasSize(2);
        valor(r.at("/alocacoes/0/valor"), "100");
        valor(r.at("/alocacoes/1/valor"), "30");
        assertThat(jdbc.queryForList("SELECT status FROM conta_receber ORDER BY id", String.class)).containsExactly("QUITADA", "ABERTA");
        conferirInvariantes();
    }

    @Test
    void permiteEscolherADivida() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        long venda2 = vender(v, 1, c, pag("FIADO", "100")).criado().id();
        long conta2 = jdbc.queryForObject("SELECT id FROM conta_receber WHERE venda_id=?", Long.class, venda2);
        postar(urlReceber(), "{\"valor\":100.01,\"forma\":\"PIX\",\"contaReceberId\":%d}".formatted(conta2)).erro(422, "RECEBIMENTO_EXCEDE_SALDO");
        postar(urlReceber(), "{\"valor\":100,\"forma\":\"PIX\",\"contaReceberId\":%d}".formatted(conta2)).criado();
        assertThat(jdbc.queryForList("SELECT status FROM conta_receber ORDER BY id", String.class)).containsExactly("ABERTA", "QUITADA");
    }

    @Test
    void naoAbateDividaDeOutroCliente() {
        long outro = cliente("Outra");
        vender(v, 1, outro, pag("FIADO", "100")).criado();
        long conta = jdbc.queryForObject("SELECT id FROM conta_receber", Long.class);
        vender(v, 1, c, pag("FIADO", "100")).criado();
        postar(urlReceber(), "{\"valor\":10,\"forma\":\"PIX\",\"contaReceberId\":%d}".formatted(conta)).erro(404, "NAO_ENCONTRADO");
    }

    @Test
    void recebimentoNaoPodeExcederADivida() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        receber("100.01").erro(422, "RECEBIMENTO_EXCEDE_SALDO");
        receber("0").erro(400, "VALIDACAO");
        receber("-5").erro(400, "VALIDACAO");
        receber("10.001").erro(400, "VALIDACAO");
        postar(urlReceber(), "{\"valor\":10,\"forma\":\"FIADO\"}").erro(422, "FORMA_INVALIDA");
        valor(extrato().path("saldo"), "100");
        assertThat(contar("recebimento")).isZero();
    }

    @Test
    void recebimentoDuplicadoNaoAbateDuasVezes() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        String chave = UUID.randomUUID().toString();
        long a = postar(urlReceber(), "{\"valor\":40,\"forma\":\"PIX\"}", chave).criado().id();
        long b = postar(urlReceber(), "{\"valor\":40,\"forma\":\"PIX\"}", chave).criado().id();
        assertThat(a).isEqualTo(b);
        valor(extrato().path("saldo"), "60");
    }

    @Test
    void mesmaChaveParaOutroClienteEConflito() {
        long outro = cliente("Outra");
        vender(v, 1, c, pag("FIADO", "100")).criado();
        vender(v, 1, outro, pag("FIADO", "100")).criado();
        String chave = UUID.randomUUID().toString();
        postar(urlReceber(), "{\"valor\":40,\"forma\":\"PIX\"}", chave).criado();
        postar("/api/caderneta/clientes/" + outro + "/recebimentos", "{\"valor\":40,\"forma\":\"PIX\"}", chave).erro(409, "OPERACAO_DUPLICADA");
    }

    @Test
    void estornoDevolveADividaUmaUnicaVez() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        long rec = receber("100").criado().id();
        valor(extrato().path("saldo"), "0");
        postar("/api/caderneta/recebimentos/" + rec + "/estorno", "{\"motivo\":\"Lançado errado\"}").ok();
        valor(extrato().path("saldo"), "100");
        postar("/api/caderneta/recebimentos/" + rec + "/estorno", "{\"motivo\":\"de novo\"}").erro(409, "JA_ESTORNADO");
        long estorno = jdbc.queryForObject("SELECT id FROM recebimento WHERE natureza='ESTORNO'", Long.class);
        postar("/api/caderneta/recebimentos/" + estorno + "/estorno", "{\"motivo\":\"x\"}").erro(422, "ESTORNO_INVALIDO");
        conferirInvariantes();
    }

    @Test
    void recebimentoFeitoNaVendaNaoPodeSerEstornadoIsoladamente() {
        vender(v, 1, null, pag("PIX", "100")).criado();
        long rec = jdbc.queryForObject("SELECT id FROM recebimento", Long.class);
        postar("/api/caderneta/recebimentos/" + rec + "/estorno", "{\"motivo\":\"x\"}").erro(422, "ESTORNO_INVALIDO");
    }

    @Test
    void atrasoSoExisteComVencimentoAcordado() {
        postar("/api/vendas", """
            {"clienteId":%d,"dataVenda":"2026-01-05T10:00:00","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"FIADO","valor":100}]}""".formatted(c, v)).criado();
        long conta = jdbc.queryForObject("SELECT id FROM conta_receber", Long.class);
        vencer(conta, LocalDate.now().minusDays(3));
        valor(extrato().path("vencido"), "100");
        assertThat(extrato().at("/contas/0/vencida").asBoolean()).isTrue();
        vencer(conta, LocalDate.now());
        valor(extrato().path("vencido"), "0");
        vencer(conta, null);
        valor(extrato().path("vencido"), "0");
    }

    @Test
    void vencimentoInformadoNaVenda() {
        postar("/api/vendas", """
            {"clienteId":%d,"vencimentoFiado":"%s","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"FIADO","valor":100}]}"""
            .formatted(c, LocalDate.now().plusDays(30), v)).criado();
        assertThat(extrato().at("/contas/0/vencimento").asText()).isEqualTo(LocalDate.now().plusDays(30).toString());
    }

    @Test
    void contaQuitadaNaoAceitaNovoVencimento() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        long conta = jdbc.queryForObject("SELECT id FROM conta_receber", Long.class);
        receber("100").criado();
        put("/api/caderneta/contas/" + conta + "/vencimento", "{\"vencimento\":\"2030-01-01\"}").erro(422, "CONTA_NAO_ABERTA");
    }

    @Test
    void adminMarcaCompraComoRecebidaComDataEDepoisComoNaoRecebida() {
        postar("/api/vendas", """
            {"clienteId":%d,"dataVenda":"2026-01-05T10:00:00","itens":[{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"FIADO","valor":100}]}""".formatted(c, v)).criado();
        long conta = jdbc.queryForObject("SELECT id FROM conta_receber", Long.class);
        postar(urlReceber(), "{\"valor\":100,\"forma\":\"PIX\",\"dataHora\":\"2026-01-20T12:00:00\",\"contaReceberId\":%d}".formatted(conta)).criado();
        assertThat(extrato().at("/contas/0/status").asText()).isEqualTo("QUITADA");
        var e = postar("/api/caderneta/contas/" + conta + "/nao-recebido", null).ok().corpo();
        valor(e.path("saldo"), "100");
        assertThat(e.at("/contas/0/status").asText()).isEqualTo("ABERTA");
        assertThat(e.path("lancamentos")).hasSize(3); // compra, pagamento e estorno continuam no histórico
        postar("/api/caderneta/contas/" + conta + "/nao-recebido", null).erro(422, "NADA_RECEBIDO");
        conferirInvariantes();
    }

    @Test
    void naoRecebidoDesfazSomenteACompraEscolhida() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        long venda2 = vender(v, 1, c, pag("FIADO", "100")).criado().id();
        receber("200").criado();
        long conta2 = jdbc.queryForObject("SELECT id FROM conta_receber WHERE venda_id=?", Long.class, venda2);
        valor(postar("/api/caderneta/contas/" + conta2 + "/nao-recebido", null).ok().corpo().path("saldo"), "100");
        var pagamento = extrato().path("lancamentos").get(1);
        assertThat(pagamento.path("estornado").asBoolean()).as("estorno parcial não marca tudo como estornado").isFalse();
        valor(pagamento.path("valorEstornado"), "100");
        postar("/api/caderneta/contas/999999/nao-recebido", null).erro(404, "NAO_ENCONTRADO");
        conferirInvariantes();
    }

    @Test
    void listaDevedores() {
        cliente("Sem dívida");
        vender(v, 1, c, pag("FIADO", "100")).criado();
        var l = get("/api/caderneta").ok().corpo().path("itens");
        assertThat(l).hasSize(1);
        valor(l.at("/0/saldo"), "100");
        assertThat(get("/api/caderneta?todos=true").ok().corpo().path("itens")).hasSize(2);
    }

    @Test
    void clienteMostraHistoricoDeComprasEDebitos() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        vender(v, 1, c, pag("PIX", "100")).criado();
        var r = get("/api/clientes/" + c).ok().corpo();
        valor(r.path("saldoDevedor"), "100");
        valor(r.path("totalComprado"), "200");
        assertThat(r.path("quantidadeCompras").asInt()).isEqualTo(2);
    }

    @Test
    void clienteValidaCpfEUnicidade() {
        postar("/api/clientes", "{\"nome\":\"X\",\"cpf\":\"111.111.111-11\"}").erro(422, "CPF_INVALIDO");
        postar("/api/clientes", "{\"nome\":\"X\",\"cpf\":\"529.982.247-25\"}").criado();
        postar("/api/clientes", "{\"nome\":\"Y\",\"cpf\":\"52998224725\"}").erro(409, "CPF_DUPLICADO");
    }

    @Test
    void clienteInativoNaoCompraFiadoMasPodeQuitar() {
        vender(v, 1, c, pag("FIADO", "100")).criado();
        put("/api/clientes/" + c, "{\"nome\":\"Maria\",\"ativo\":false}").ok();
        vender(v, 1, c, pag("FIADO", "100")).erro(422, "CLIENTE_INATIVO");
        receber("100").criado();
    }
}
