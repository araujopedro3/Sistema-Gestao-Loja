package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.produto.ProdutoDtos.ProdutoResumo;
import br.com.lojaderoupas.produto.ProdutoDtos.VariacaoVendavel;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import java.util.HashMap;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class ProdutoConsultas {

    private static final String IMAGEM =
        "(SELECT CONCAT('/api/imagens/', i.arquivo) FROM imagem_produto i WHERE i.produto_id = p.id ORDER BY i.principal DESC, i.id LIMIT 1)";

    private final Paginacao paginacao;
    private final JdbcClient jdbc;

    ProdutoConsultas(Paginacao paginacao, JdbcClient jdbc) {
        this.paginacao = paginacao;
        this.jdbc = jdbc;
    }

    Pagina<ProdutoResumo> listar(String busca, Long categoriaId, Long marcaId, Boolean ativo, int pagina, int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("busca", Texto.contem(busca));
        p.put("categoria", categoriaId);
        p.put("marca", marcaId);
        p.put("ativo", ativo);
        return paginacao.buscar(ProdutoResumo.class, """
            p.id, p.nome, c.nome AS categoria, m.nome AS marca, p.possui_variacoes, p.ativo,
            (SELECT COUNT(*) FROM variacao_produto v WHERE v.produto_id = p.id) AS variacoes,
            (SELECT COALESCE(SUM(v.estoque_atual), 0) FROM variacao_produto v WHERE v.produto_id = p.id) AS estoque_total,
            (SELECT COALESCE(MIN(v.preco_venda), 0) FROM variacao_produto v WHERE v.produto_id = p.id) AS preco_minimo,
            (SELECT COALESCE(MAX(v.preco_venda), 0) FROM variacao_produto v WHERE v.produto_id = p.id) AS preco_maximo,
            (SELECT COUNT(*) FROM variacao_produto v WHERE v.produto_id = p.id AND v.ativo AND p.ativo AND v.estoque_atual <= v.estoque_minimo) AS variacoes_baixas,
            """ + IMAGEM + """
             AS imagem,
            (SELECT COALESCE(SUM(v.custo * v.estoque_atual), 0) FROM variacao_produto v WHERE v.produto_id = p.id) AS valor_estoque,
            (SELECT COALESCE(SUM((v.preco_venda - v.custo) * v.estoque_atual), 0) FROM variacao_produto v WHERE v.produto_id = p.id) AS lucro_potencial""", """
            FROM produto p LEFT JOIN categoria c ON c.id = p.categoria_id LEFT JOIN marca m ON m.id = p.marca_id
            WHERE (:busca IS NULL OR p.nome LIKE :busca
                   OR EXISTS (SELECT 1 FROM variacao_produto v WHERE v.produto_id = p.id AND v.sku LIKE :busca))
              AND (:categoria IS NULL OR p.categoria_id = :categoria) AND (:marca IS NULL OR p.marca_id = :marca)
              AND (:ativo IS NULL OR p.ativo = :ativo)""", "p.nome, p.id", p, pagina, tamanho);
    }

    /** Itens que podem ser vendidos; cada palavra da busca deve aparecer em nome, SKU, atributos ou marca. */
    List<VariacaoVendavel> vendaveis(String busca) {
        var sql = new StringBuilder("""
            SELECT v.id, p.id AS produto_id, p.nome AS produto_nome,
              CONCAT_WS(' / ', NULLIF(v.tamanho, ''), NULLIF(v.cor, ''), NULLIF(v.modelo, '')) AS descricao,
              v.sku, v.preco_venda, v.custo, v.estoque_atual, """ + IMAGEM + """
             AS imagem
            FROM variacao_produto v JOIN produto p ON p.id = v.produto_id LEFT JOIN marca m ON m.id = p.marca_id
            WHERE v.ativo AND p.ativo""");
        var parametros = new HashMap<String, Object>();
        String texto = Texto.limparOuVazio(busca);
        parametros.put("exato", texto);
        String[] palavras = texto.split("\\s+");
        for (int i = 0; i < Math.min(palavras.length, 6); i++) {
            if (palavras[i].isEmpty()) continue;
            sql.append(" AND CONCAT_WS(' ', p.nome, v.sku, v.tamanho, v.cor, v.modelo, m.nome) LIKE :palavra").append(i);
            parametros.put("palavra" + i, Texto.contem(palavras[i]));
        }
        sql.append(" ORDER BY (v.sku = :exato) DESC, (v.estoque_atual > 0) DESC, p.nome, v.id LIMIT 40");
        return jdbc.sql(sql.toString()).params(parametros).query(VariacaoVendavel.class).list();
    }
}
