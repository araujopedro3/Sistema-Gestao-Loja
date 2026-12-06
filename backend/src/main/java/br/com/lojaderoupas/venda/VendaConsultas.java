package br.com.lojaderoupas.venda;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.venda.VendaDtos.Cliente;
import br.com.lojaderoupas.venda.VendaDtos.ContaReceber;
import br.com.lojaderoupas.venda.VendaDtos.Item;
import br.com.lojaderoupas.venda.VendaDtos.Pagamento;
import br.com.lojaderoupas.venda.VendaDtos.VendaDetalhe;
import br.com.lojaderoupas.venda.VendaDtos.VendaResumo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class VendaConsultas {

    private final JdbcClient jdbc;
    private final Paginacao paginacao;
    private final Agora agora;

    VendaConsultas(JdbcClient jdbc, Paginacao paginacao, Agora agora) {
        this.jdbc = jdbc;
        this.paginacao = paginacao;
        this.agora = agora;
    }

    Pagina<VendaResumo> listar(LocalDate de, LocalDate ate, String status, Long clienteId, String busca, int pagina, int tamanho) {
        String digitos = Texto.limparOuVazio(busca).replace("#", "");
        var p = new HashMap<String, Object>();
        p.put("de", Datas.inicioDoDia(de));
        p.put("ate", Datas.fimDoDia(ate));
        p.put("status", Texto.limpar(status));
        p.put("cliente", clienteId);
        p.put("busca", Texto.contem(busca));
        p.put("numero", digitos.matches("\\d{1,15}") ? Long.valueOf(digitos) : null);
        return paginacao.buscar(VendaResumo.class, """
            v.id, v.data_venda, v.status, v.cliente_id, c.nome AS cliente,
            (SELECT SUM(i.quantidade) FROM item_venda i WHERE i.venda_id = v.id) AS pecas, v.total,
            CONCAT_WS(',', (SELECT GROUP_CONCAT(DISTINCT r.forma ORDER BY r.forma) FROM recebimento r WHERE r.venda_id = v.id AND r.natureza = 'ENTRADA'),
                      (SELECT GROUP_CONCAT(DISTINCT cr.tipo) FROM conta_receber cr WHERE cr.venda_id = v.id)) AS formas""", """
            FROM venda v LEFT JOIN cliente c ON c.id = v.cliente_id
            WHERE (:de IS NULL OR v.data_venda >= :de) AND (:ate IS NULL OR v.data_venda < :ate) AND (:status IS NULL OR v.status = :status)
              AND (:cliente IS NULL OR v.cliente_id = :cliente) AND (:busca IS NULL OR c.nome LIKE :busca OR v.id = :numero)""",
            "v.data_venda DESC, v.id DESC", p, pagina, tamanho);
    }

    private record Base(long id, String status, LocalDateTime dataVenda, Long clienteId, String cliente, BigDecimal subtotal, BigDecimal desconto, BigDecimal total,
                        BigDecimal custoTotal, BigDecimal valorEntregue, String observacao, LocalDateTime criadoEm, LocalDateTime canceladaEm,
                        String motivoCancelamento) {}

    VendaDetalhe obter(long id) {
        Base b = jdbc.sql("""
            SELECT v.id, v.status, v.data_venda, v.cliente_id, c.nome AS cliente, v.subtotal, v.desconto, v.total, v.custo_total, v.valor_entregue, v.observacao, v.criado_em,
                   v.cancelada_em, v.motivo_cancelamento
            FROM venda v LEFT JOIN cliente c ON c.id = v.cliente_id WHERE v.id = ?""").param(id).query(Base.class).optional()
            .orElseThrow(() -> ApiException.naoEncontrado("Venda"));
        var itens = jdbc.sql("SELECT id, variacao_id, produto_nome, variacao_descricao, sku, quantidade, preco_unitario, preco_tabela, custo_unitario, desconto, total, (preco_unitario = 0 AND preco_tabela IS NOT NULL) AS bonificacao FROM item_venda WHERE venda_id = ? ORDER BY id")
            .param(id).query(Item.class).list();
        var pagamentos = jdbc.sql("""
            SELECT forma, valor FROM recebimento WHERE venda_id = :id AND natureza = 'ENTRADA'
            UNION ALL SELECT tipo, SUM(valor_original) FROM conta_receber WHERE venda_id = :id GROUP BY tipo""").param("id", id).query(Pagamento.class).list();
        var contas = jdbc.sql("""
            SELECT id, tipo, parcela, total_parcelas, valor_original, saldo, vencimento, status,
                   (status = 'ABERTA' AND vencimento IS NOT NULL AND vencimento < :hoje) AS vencida
            FROM conta_receber WHERE venda_id = :id ORDER BY parcela""").param("id", id).param("hoje", agora.hoje()).query(ContaReceber.class).list();
        BigDecimal emDinheiro = pagamentos.stream().filter(p -> "DINHEIRO".equals(p.forma())).map(Pagamento::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal troco = b.valorEntregue() == null ? null : b.valorEntregue().subtract(emDinheiro);
        return new VendaDetalhe(b.id(), b.status(), b.dataVenda(), b.clienteId() == null ? null : new Cliente(b.clienteId(), b.cliente()), b.subtotal(), b.desconto(),
            b.total(), b.custoTotal(), b.valorEntregue(), troco, b.observacao(), b.criadoEm(), b.canceladaEm(), b.motivoCancelamento(), itens, pagamentos, contas);
    }
}
