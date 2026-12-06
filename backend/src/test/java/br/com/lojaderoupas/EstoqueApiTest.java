package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EstoqueApiTest extends ApiTestBase {

    private long v;

    @BeforeEach
    void cenario() { v = produtoSimples("Calça jeans", "50", "129.90", 5); }

    private Resposta mover(String tipo, int qtd, String extra) {
        return postar("/api/estoque/movimentacoes",
            "{\"variacaoId\":%d,\"tipo\":\"%s\",\"quantidade\":%d,\"motivo\":\"Teste\"%s}".formatted(v, tipo, qtd, extra));
    }

    @Test
    void entradaSomaEPodeAtualizarCusto() {
        var r = mover("ENTRADA", 10, ",\"custoUnitario\":55.50,\"atualizarCusto\":true").criado().corpo();
        assertThat(r.path("saldoAnterior").asInt()).isEqualTo(5);
        assertThat(r.path("saldoPosterior").asInt()).isEqualTo(15);
        assertThat(estoqueDe(v)).isEqualTo(15);
        assertThat(jdbc.queryForObject("SELECT custo FROM variacao_produto WHERE id=?", String.class, v)).isEqualTo("55.50");
        conferirInvariantes();
    }

    @Test
    void saidaReduzENaoPermiteNegativo() {
        mover("SAIDA", 2, "").criado();
        assertThat(estoqueDe(v)).isEqualTo(3);
        mover("SAIDA", 4, "").erro(422, "ESTOQUE_INSUFICIENTE");
        assertThat(estoqueDe(v)).isEqualTo(3);
        conferirInvariantes();
    }

    @Test
    void ajusteDefineOSaldoContado() {
        var r = mover("AJUSTE", 8, ",\"saldoVisto\":5").criado().corpo();
        assertThat(r.path("quantidade").asInt()).isEqualTo(3);
        assertThat(estoqueDe(v)).isEqualTo(8);
        mover("AJUSTE", 0, ",\"saldoVisto\":8").criado();
        assertThat(estoqueDe(v)).isZero();
        conferirInvariantes();
    }

    @Test
    void ajusteComSaldoDesatualizadoERecusado() {
        mover("SAIDA", 1, "").criado();
        mover("AJUSTE", 8, ",\"saldoVisto\":5").erro(409, "SALDO_DESATUALIZADO");
        mover("AJUSTE", 4, ",\"saldoVisto\":4").erro(422, "AJUSTE_SEM_DIFERENCA");
    }

    @Test
    void motivoObrigatorioEQuantidadePositiva() {
        postar("/api/estoque/movimentacoes", "{\"variacaoId\":%d,\"tipo\":\"ENTRADA\",\"quantidade\":1,\"motivo\":\" \"}".formatted(v)).erro(400, "VALIDACAO");
        mover("ENTRADA", 0, "").erro(422, "QUANTIDADE_INVALIDA");
        mover("ENTRADA", -3, "").erro(400, "VALIDACAO");
    }

    @Test
    void naoPermiteForjarMovimentacaoDeVenda() {
        mover("VENDA", 1, "").erro(422, "TIPO_INVALIDO");
        mover("CANCELAMENTO_VENDA", 1, "").erro(422, "TIPO_INVALIDO");
        assertThat(estoqueDe(v)).isEqualTo(5);
    }

    @Test
    void repeticaoDaMesmaOperacaoNaoDuplica() {
        String chave = UUID.randomUUID().toString();
        String corpo = "{\"variacaoId\":%d,\"tipo\":\"ENTRADA\",\"quantidade\":3,\"motivo\":\"Compra\"}".formatted(v);
        long a = postar("/api/estoque/movimentacoes", corpo, chave).criado().id();
        long b = postar("/api/estoque/movimentacoes", corpo, chave).criado().id();
        assertThat(a).isEqualTo(b);
        assertThat(estoqueDe(v)).isEqualTo(8);
    }

    @Test
    void chaveDeIdempotenciaObrigatoria() {
        postar("/api/estoque/movimentacoes", "{\"variacaoId\":%d,\"tipo\":\"ENTRADA\",\"quantidade\":3,\"motivo\":\"x\"}".formatted(v), null)
            .erro(400, "REQUISICAO_INVALIDA");
        postar("/api/estoque/movimentacoes", "{\"variacaoId\":%d,\"tipo\":\"ENTRADA\",\"quantidade\":3,\"motivo\":\"x\"}".formatted(v), "nao-uuid")
            .erro(400, "REQUISICAO_INVALIDA");
    }

    @Test
    void listaEstoqueBaixo() {
        assertThat(get("/api/estoque?situacao=BAIXO").ok().corpo().path("itens")).isEmpty();
        mover("SAIDA", 3, "").criado();
        var baixo = get("/api/estoque?situacao=BAIXO").ok().corpo().path("itens");
        assertThat(baixo).hasSize(1);
        assertThat(baixo.at("/0/estoqueAtual").asInt()).isEqualTo(2);
    }
}
