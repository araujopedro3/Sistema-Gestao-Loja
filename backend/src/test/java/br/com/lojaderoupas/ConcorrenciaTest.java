package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ConcorrenciaTest extends ApiTestBase {

    /** Dispara n chamadas simultâneas (cada uma recebe seu índice) e devolve os status HTTP. */
    private List<Integer> emParalelo(int n, IntFunction<Resposta> acao) {
        try (var pool = Executors.newFixedThreadPool(n)) {
            var largada = new CountDownLatch(1);
            List<Future<Integer>> fs = IntStream.range(0, n).mapToObj(i -> pool.submit(() -> {
                largada.await();
                return acao.apply(i).status();
            })).toList();
            largada.countDown();
            return fs.stream().map(f -> {
                try { return f.get(); } catch (Exception e) { throw new AssertionError(e); }
            }).toList();
        }
    }

    private static long quantos(List<Integer> l, int status) { return l.stream().filter(s -> s == status).count(); }

    @Test
    void vendasConcorrentesNuncaVendemAcimaDoEstoque() {
        long v = produtoSimples("Última peça", "10", "20", 5);
        var r = emParalelo(16, i -> vender(v, 1, null, pag("PIX", "20")));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(5);
        assertThat(quantos(r, 422)).isEqualTo(11);
        assertThat(estoqueDe(v)).isZero();
        assertThat(contar("venda")).isEqualTo(5);
        conferirInvariantes();
    }

    @Test
    void vendasComItensEmOrdemInversaNaoEntramEmDeadlock() {
        long a = produtoSimples("A", "10", "20", 50);
        long b = produtoSimples("B", "10", "20", 50);
        var r = emParalelo(16, i -> postar("/api/vendas", """
            {"itens":[{"variacaoId":%d,"quantidade":1},{"variacaoId":%d,"quantidade":1}],"pagamentos":[{"forma":"PIX","valor":40}]}"""
            .formatted(i % 2 == 0 ? a : b, i % 2 == 0 ? b : a)));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(16);
        assertThat(estoqueDe(a)).isEqualTo(34);
        conferirInvariantes();
    }

    @Test
    void cliqueDuploSimultaneoConfirmaUmaUnicaVenda() {
        long v = produtoSimples("Saia", "10", "20", 10);
        String chave = UUID.randomUUID().toString();
        String corpo = vendaJson(v, 1, null, pag("PIX", "20"));
        var r = emParalelo(8, i -> postar("/api/vendas", corpo, chave));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(8);
        assertThat(contar("venda")).isEqualTo(1);
        assertThat(estoqueDe(v)).isEqualTo(9);
        conferirInvariantes();
    }

    @Test
    void recebimentosConcorrentesNaoExcedemADivida() {
        long v = produtoSimples("Casaco", "10", "100", 1);
        long c = cliente("Carla");
        vender(v, 1, c, pag("FIADO", "100")).criado();
        var r = emParalelo(8, i -> postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":40,\"forma\":\"PIX\"}"));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(2);
        assertThat(quantos(r, 422)).isEqualTo(6);
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "20");
        conferirInvariantes();
    }

    @Test
    void cancelamentosConcorrentesEstornamUmaUnicaVez() {
        long v = produtoSimples("Bota", "10", "100", 3);
        long id = vender(v, 1, null, pag("PIX", "100")).criado().id();
        var r = emParalelo(6, i -> postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"x\"}"));
        assertThat(quantos(r, 200)).as("%s", r).isEqualTo(1);
        assertThat(quantos(r, 409)).isEqualTo(5);
        assertThat(estoqueDe(v)).isEqualTo(3);
        conferirInvariantes();
    }

    @Test
    void cancelamentoERecebimentoConcorrentesMantemConsistencia() {
        for (int n = 0; n < 6; n++) {
            long v = produtoSimples("Peça " + n, "10", "100", 3);
            long c = cliente("Cliente " + n);
            long id = vender(v, 1, c, pag("FIADO", "100")).criado().id();
            var r = emParalelo(2, i -> i == 0
                ? postar("/api/vendas/" + id + "/cancelamento", "{\"motivo\":\"x\"}")
                : postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":40,\"forma\":\"PIX\"}"));
            assertThat(r.getFirst()).as("o cancelamento sempre conclui: %s", r).isEqualTo(200);
            valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "0");
            conferirInvariantes();
        }
    }

    @Test
    void marcarNaoRecebidoEmParaleloDesfazUmaUnicaVez() {
        long v = produtoSimples("Capa", "10", "100", 3);
        long c = cliente("Eva");
        vender(v, 1, c, pag("FIADO", "100")).criado();
        long conta = jdbc.queryForObject("SELECT id FROM conta_receber", Long.class);
        postar("/api/caderneta/clientes/" + c + "/recebimentos", "{\"valor\":100,\"forma\":\"PIX\"}").criado();
        var r = emParalelo(6, i -> postar("/api/caderneta/contas/" + conta + "/nao-recebido", null));
        assertThat(quantos(r, 200)).as("%s", r).isEqualTo(1);
        assertThat(quantos(r, 422)).isEqualTo(5);
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "100");
        conferirInvariantes();
    }

    @Test
    void vendasFiadoConcorrentesMantemCadernetaConsistente() {
        long v = produtoSimples("Regata", "10", "30", 20);
        long c = cliente("Duda");
        var r = emParalelo(10, i -> vender(v, 1, c, pag("FIADO", "30")));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(10);
        valor(get("/api/caderneta/clientes/" + c).ok().corpo().path("saldo"), "300");
        assertThat(jdbc.queryForObject("SELECT MAX(saldo_apos) FROM lancamento_caderneta", String.class)).isEqualTo("300.00");
        conferirInvariantes();
    }

    @Test
    void entradasESaidasConcorrentesNaoPerdemMovimentacao() {
        long v = produtoSimples("Lenço", "10", "30", 20);
        var r = emParalelo(12, i -> postar("/api/estoque/movimentacoes",
            "{\"variacaoId\":%d,\"tipo\":\"%s\",\"quantidade\":1,\"motivo\":\"x\"}".formatted(v, i % 2 == 0 ? "ENTRADA" : "SAIDA")));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(12);
        assertThat(estoqueDe(v)).isEqualTo(20);
        conferirInvariantes();
    }

    @Test
    void pagamentosConcorrentesDeContaNaoExcedemOSaldo() {
        long id = postar("/api/contas-pagar", """
            {"descricao":"Aluguel","categoria":"ALUGUEL","valor":100,"vencimento":"2026-01-10"}""").criado().id();
        var r = emParalelo(6, i -> postar("/api/contas-pagar/" + id + "/pagamentos", "{\"valor\":60,\"forma\":\"PIX\"}"));
        assertThat(quantos(r, 201)).as("%s", r).isEqualTo(1);
        conferirInvariantes();
    }
}
