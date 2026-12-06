package br.com.lojaderoupas.estoque;

import br.com.lojaderoupas.estoque.EstoqueDtos.MovimentacaoResponse;
import br.com.lojaderoupas.estoque.EstoqueDtos.NovaMovimentacao;
import br.com.lojaderoupas.estoque.EstoqueDtos.SaldoResponse;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.HashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/estoque")
class EstoqueController {

    private static final String DESCRICAO = "CONCAT_WS(' / ', NULLIF(v.tamanho, ''), NULLIF(v.cor, ''), NULLIF(v.modelo, '')) AS descricao";
    private static final String COLUNAS_MOV = "m.id, m.data_hora, v.id AS variacao_id, p.id AS produto_id, p.nome AS produto_nome, " + DESCRICAO
        + ", v.sku, m.tipo, m.quantidade, m.saldo_anterior, m.saldo_posterior, m.custo_unitario, m.motivo, m.origem, i.venda_id, f.nome AS fornecedor";
    private static final String ORIGEM_MOV = """
        FROM movimentacao_estoque m JOIN variacao_produto v ON v.id = m.variacao_id JOIN produto p ON p.id = v.produto_id
        LEFT JOIN item_venda i ON i.id = m.item_venda_id LEFT JOIN fornecedor f ON f.id = m.fornecedor_id
        WHERE (:id IS NULL OR m.id = :id) AND (:variacao IS NULL OR m.variacao_id = :variacao) AND (:produto IS NULL OR p.id = :produto)
          AND (:tipo IS NULL OR m.tipo = :tipo) AND (:de IS NULL OR m.data_hora >= :de) AND (:ate IS NULL OR m.data_hora < :ate)
          AND (:busca IS NULL OR p.nome LIKE :busca OR v.sku LIKE :busca)""";

    private final EstoqueService service;
    private final Paginacao paginacao;

    EstoqueController(EstoqueService service, Paginacao paginacao) {
        this.service = service;
        this.paginacao = paginacao;
    }

    enum Situacao { BAIXO, ZERADO, DISPONIVEL }

    @GetMapping
    Pagina<SaldoResponse> saldos(@RequestParam(required = false) String busca, @RequestParam(required = false) Situacao situacao,
                                 @RequestParam(required = false) Long categoriaId,
                                 @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "30") int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("busca", Texto.contem(busca));
        p.put("categoria", categoriaId);
        String filtro = situacao == null ? "" : switch (situacao) {
            case BAIXO -> " AND v.estoque_atual <= v.estoque_minimo";
            case ZERADO -> " AND v.estoque_atual = 0";
            case DISPONIVEL -> " AND v.estoque_atual > 0";
        };
        return paginacao.buscar(SaldoResponse.class,
            "v.id AS variacao_id, p.id AS produto_id, p.nome AS produto_nome, " + DESCRICAO + ", v.sku, c.nome AS categoria, v.estoque_atual, v.estoque_minimo, v.custo, v.preco_venda, (v.ativo AND p.ativo) AS ativo",
            """
            FROM variacao_produto v JOIN produto p ON p.id = v.produto_id LEFT JOIN categoria c ON c.id = p.categoria_id
            WHERE v.ativo AND p.ativo AND (:busca IS NULL OR p.nome LIKE :busca OR v.sku LIKE :busca OR v.cor LIKE :busca)
              AND (:categoria IS NULL OR p.categoria_id = :categoria)""" + filtro, "p.nome, v.id", p, pagina, tamanho);
    }

    @GetMapping("/movimentacoes")
    Pagina<MovimentacaoResponse> movimentacoes(@RequestParam(required = false) Long variacaoId, @RequestParam(required = false) Long produtoId,
                                               @RequestParam(required = false) TipoMovimentacao tipo, @RequestParam(required = false) String busca,
                                               @RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate,
                                               @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "30") int tamanho) {
        var p = filtros();
        p.put("variacao", variacaoId);
        p.put("produto", produtoId);
        p.put("tipo", tipo == null ? null : tipo.name());
        p.put("busca", Texto.contem(busca));
        p.put("de", Datas.inicioDoDia(de));
        p.put("ate", Datas.fimDoDia(ate));
        return paginacao.buscar(MovimentacaoResponse.class, COLUNAS_MOV, ORIGEM_MOV, "m.id DESC", p, pagina, tamanho);
    }

    @PostMapping("/movimentacoes")
    @ResponseStatus(HttpStatus.CREATED)
    MovimentacaoResponse movimentar(@RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovaMovimentacao r) {
        var p = filtros();
        p.put("id", service.movimentar(chave, r));
        return paginacao.buscar(MovimentacaoResponse.class, COLUNAS_MOV, ORIGEM_MOV, "m.id", p, 0, 1).itens().getFirst();
    }

    private static HashMap<String, Object> filtros() {
        var p = new HashMap<String, Object>();
        for (String k : new String[] {"id", "variacao", "produto", "tipo", "busca", "de", "ate"}) p.put(k, null);
        return p;
    }
}
