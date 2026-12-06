package br.com.lojaderoupas.venda;

import br.com.lojaderoupas.shared.Agora;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cópia do que o caixa precisa para vender sem conexão com o sistema (guardada no navegador).
 * Somente leitura; o servidor continua sendo a fonte de verdade e revalida tudo ao receber a venda.
 */
@RestController
@RequestMapping("/api/pdv")
class PdvController {

    record ProdutoCaixa(long id, long produtoId, String produtoNome, String descricao, String sku, BigDecimal precoVenda, int estoqueAtual) {}
    record ClienteCaixa(long id, String nome, String telefone, BigDecimal saldoDevedor, BigDecimal limiteFiado) {}
    record Catalogo(LocalDateTime geradoEm, List<ProdutoCaixa> produtos, List<ClienteCaixa> clientes) {}

    private final JdbcClient jdbc;
    private final Agora agora;

    PdvController(JdbcClient jdbc, Agora agora) {
        this.jdbc = jdbc;
        this.agora = agora;
    }

    @GetMapping("/catalogo")
    Catalogo catalogo() {
        var produtos = jdbc.sql("""
            SELECT v.id, p.id AS produto_id, p.nome AS produto_nome,
                   CONCAT_WS(' / ', NULLIF(v.tamanho, ''), NULLIF(v.cor, ''), NULLIF(v.modelo, '')) AS descricao, v.sku, v.preco_venda, v.estoque_atual
            FROM variacao_produto v JOIN produto p ON p.id = v.produto_id WHERE v.ativo AND p.ativo ORDER BY p.nome, v.id LIMIT 20000""")
            .query(ProdutoCaixa.class).list();
        var clientes = jdbc.sql("""
            SELECT c.id, c.nome, c.telefone, c.limite_fiado,
                   (SELECT COALESCE(SUM(cr.saldo), 0) FROM conta_receber cr WHERE cr.cliente_id = c.id AND cr.status = 'ABERTA') AS saldo_devedor
            FROM cliente c WHERE c.ativo ORDER BY c.nome, c.id LIMIT 20000""").query(ClienteCaixa.class).list();
        return new Catalogo(agora.dataHora(), produtos, clientes);
    }
}
