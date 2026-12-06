package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Testes de integração pela API HTTP, com segurança e MySQL reais (schema exclusivo *_test). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestBase {

    protected static final String EMAIL = "admin@teste.local";
    protected static final String SENHA = "SenhaDeTeste#1";

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    protected MockHttpSession sessao;

    @BeforeEach
    void prepararBanco() throws Exception {
        try (Connection c = dataSource.getConnection()) {
            if (!c.getCatalog().endsWith("_test")) {
                throw new IllegalStateException("Recusado: limpeza permitida apenas em schema *_test (" + c.getCatalog() + ")");
            }
        }
        jdbc.execute("UPDATE alocacao_recebimento SET estorna_alocacao_id = NULL");
        jdbc.execute("UPDATE recebimento SET estorno_de_id = NULL, natureza = 'ENTRADA' WHERE estorno_de_id IS NOT NULL");
        jdbc.execute("UPDATE pagamento_realizado SET estorno_de_id = NULL, natureza = 'PAGAMENTO' WHERE estorno_de_id IS NOT NULL");
        List.of("auditoria", "operacao_idempotente", "alocacao_recebimento", "lancamento_caderneta", "recebimento",
                "conta_receber", "pagamento_realizado", "conta_pagar", "movimentacao_estoque", "item_venda", "venda",
                "imagem_produto", "variacao_produto", "produto", "categoria", "marca", "fornecedor", "cliente")
            .forEach(t -> jdbc.execute("DELETE FROM " + t));
        sessao = entrar(EMAIL, SENHA);
    }

    protected MockHttpSession entrar(String email, String senha) throws Exception {
        var r = mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.createObjectNode().put("email", email).put("senha", senha).toString())).andReturn();
        assertThat(r.getResponse().getStatus()).as("login").isEqualTo(200);
        return (MockHttpSession) r.getRequest().getSession(false);
    }

    protected record Resposta(int status, JsonNode corpo) {
        public Resposta ok() { return deve(200); }
        public Resposta criado() { return deve(201); }
        public Resposta deve(int esperado) {
            assertThat(status).as("status HTTP; corpo: %s", corpo).isEqualTo(esperado);
            return this;
        }
        public Resposta erro(int esperado, String codigo) {
            deve(esperado);
            assertThat(corpo.path("codigo").asText()).as("código; corpo: %s", corpo).isEqualTo(codigo);
            return this;
        }
        public long id() { return corpo.path("id").asLong(); }
    }

    protected Resposta chamar(HttpMethod metodo, String url, String corpo, String chave) {
        try {
            var req = MockMvcRequestBuilders.request(metodo, url).session(sessao).with(csrf());
            if (corpo != null) req.contentType(MediaType.APPLICATION_JSON).content(corpo);
            if (chave != null) req.header("Idempotency-Key", chave);
            var r = mvc.perform(req).andReturn().getResponse();
            String texto = r.getContentAsString(StandardCharsets.UTF_8);
            return new Resposta(r.getStatus(), texto.isBlank() ? json.createObjectNode() : json.readTree(texto));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    protected Resposta get(String url) { return chamar(HttpMethod.GET, url, null, null); }
    protected Resposta postar(String url, String corpo) { return chamar(HttpMethod.POST, url, corpo, UUID.randomUUID().toString()); }
    protected Resposta postar(String url, String corpo, String chave) { return chamar(HttpMethod.POST, url, corpo, chave); }
    protected Resposta put(String url, String corpo) { return chamar(HttpMethod.PUT, url, corpo, null); }

    protected static void valor(JsonNode n, String esperado) {
        assertThat(n.isNumber()).as("esperado número, veio: '%s'", n).isTrue();
        assertThat(n.decimalValue()).isEqualByComparingTo(esperado);
    }

    // ---- Cenários ----

    /** Produto simples; devolve o id da variação vendável. */
    protected long produtoSimples(String nome, String custo, String preco, int estoque) {
        return postar("/api/produtos", """
            {"nome":"%s","possuiVariacoes":false,"variacoes":[{"custo":%s,"precoVenda":%s,"estoqueMinimo":2,"estoqueInicial":%d}]}
            """.formatted(nome, custo, preco, estoque)).criado().corpo().at("/variacoes/0/id").asLong();
    }

    protected long cliente(String nome) {
        return postar("/api/clientes", "{\"nome\":\"%s\",\"telefone\":\"48999990000\"}".formatted(nome)).criado().id();
    }

    protected Resposta vender(long variacao, int qtd, Long cliente, String pagamentos) {
        return postar("/api/vendas", vendaJson(variacao, qtd, cliente, pagamentos));
    }

    protected String vendaJson(long variacao, int qtd, Long cliente, String pagamentos) {
        return """
            {"clienteId":%s,"itens":[{"variacaoId":%d,"quantidade":%d}],"pagamentos":[%s]}
            """.formatted(cliente, variacao, qtd, pagamentos);
    }

    protected static String pag(String forma, String valor) {
        return "{\"forma\":\"%s\",\"valor\":%s}".formatted(forma, valor);
    }

    protected int estoqueDe(long variacao) {
        return jdbc.queryForObject("SELECT estoque_atual FROM variacao_produto WHERE id = ?", Integer.class, variacao);
    }

    protected int contar(String tabela) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabela, Integer.class);
    }

    /** Invariantes que devem valer após qualquer sequência de operações. */
    protected void conferirInvariantes() {
        semDivergencia("estoque = soma das movimentações", """
            SELECT COUNT(*) FROM variacao_produto v WHERE v.estoque_atual <>
              (SELECT COALESCE(SUM(m.quantidade),0) FROM movimentacao_estoque m WHERE m.variacao_id = v.id)""");
        semDivergencia("caderneta = soma dos saldos em aberto", """
            SELECT COUNT(*) FROM cliente c WHERE
              (SELECT COALESCE(SUM(l.valor),0) FROM lancamento_caderneta l WHERE l.cliente_id = c.id) <>
              (SELECT COALESCE(SUM(r.saldo),0) FROM conta_receber r WHERE r.cliente_id = c.id)""");
        semDivergencia("saldo a receber = original - alocado", """
            SELECT COUNT(*) FROM conta_receber cr WHERE cr.status <> 'CANCELADA' AND cr.saldo <> cr.valor_original -
              (SELECT COALESCE(SUM(IF(r.natureza='ENTRADA', a.valor, -a.valor)),0) FROM alocacao_recebimento a
               JOIN recebimento r ON r.id = a.recebimento_id WHERE a.conta_receber_id = cr.id)""");
        semDivergencia("recebimento da caderneta = soma das alocações", """
            SELECT COUNT(*) FROM recebimento r WHERE r.origem = 'CADERNETA' AND r.valor <>
              (SELECT COALESCE(SUM(a.valor),0) FROM alocacao_recebimento a WHERE a.recebimento_id = r.id)""");
        semDivergencia("saldo a pagar = original - pagamentos", """
            SELECT COUNT(*) FROM conta_pagar cp WHERE cp.status <> 'CANCELADA' AND cp.saldo <> cp.valor_original -
              (SELECT COALESCE(SUM(IF(p.natureza='PAGAMENTO', p.valor, -p.valor)),0) FROM pagamento_realizado p
               WHERE p.conta_pagar_id = cp.id)""");
        semDivergencia("total da venda = recebido na venda + fiado", """
            SELECT COUNT(*) FROM venda v WHERE v.status = 'CONFIRMADA' AND v.total <>
              (SELECT COALESCE(SUM(IF(r.natureza='ENTRADA', r.valor, -r.valor)),0) FROM recebimento r WHERE r.venda_id = v.id)
              + (SELECT COALESCE(SUM(cr.valor_original),0) FROM conta_receber cr WHERE cr.venda_id = v.id)""");
        semDivergencia("venda cancelada não retém dinheiro nem dívida", """
            SELECT COUNT(*) FROM venda v WHERE v.status = 'CANCELADA' AND (
              (SELECT COALESCE(SUM(IF(r.natureza='ENTRADA', r.valor, -r.valor)),0) FROM recebimento r WHERE r.venda_id = v.id) <> 0
              OR (SELECT COALESCE(SUM(cr.saldo),0) FROM conta_receber cr WHERE cr.venda_id = v.id) <> 0)""");
    }

    private void semDivergencia(String regra, String sql) {
        assertThat(jdbc.queryForObject(sql, Integer.class)).as(regra).isZero();
    }
}
