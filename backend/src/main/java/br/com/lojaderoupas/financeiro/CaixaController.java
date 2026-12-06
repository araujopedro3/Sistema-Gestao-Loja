package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Periodo;
import br.com.lojaderoupas.shared.Texto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consultas do dinheiro que efetivamente entrou e saiu. */
@RestController
@RequestMapping("/api")
class CaixaController {

    private static final int LIMITE_LANCAMENTOS = 500;

    /** Valores com sinal: entradas positivas, saídas negativas (estornos invertem o sinal). */
    private static final String MOVIMENTO = """
        (SELECT 'RECEBIMENTO' AS tipo, r.natureza, r.id, r.data_hora, r.forma, IF(r.natureza = 'ENTRADA', r.valor, -r.valor) AS valor,
                r.venda_id, r.cliente_id, NULL AS conta_pagar_id,
                IF(r.origem = 'VENDA', CONCAT('Venda nº ', r.venda_id), CONCAT('Caderneta — ', COALESCE(c.nome, ''))) AS descricao
         FROM recebimento r LEFT JOIN cliente c ON c.id = r.cliente_id
         UNION ALL
         SELECT 'PAGAMENTO', p.natureza, p.id, p.data_hora, p.forma, IF(p.natureza = 'PAGAMENTO', -p.valor, p.valor),
                NULL, NULL, p.conta_pagar_id, cp.descricao
         FROM pagamento_realizado p JOIN conta_pagar cp ON cp.id = p.conta_pagar_id) m
        """;

    public record Dia(LocalDate data, BigDecimal entradas, BigDecimal saidas, BigDecimal resultado) {}

    public record LancamentoCaixa(String tipo, String natureza, long id, LocalDateTime dataHora, String forma, BigDecimal valor, Long vendaId, Long clienteId,
                                  Long contaPagarId, String descricao) {}

    public record PorForma(String forma, BigDecimal entradas, BigDecimal saidas) {}

    public record FluxoCaixa(LocalDate de, LocalDate ate, BigDecimal acumuladoAnterior, BigDecimal entradas, BigDecimal saidas, BigDecimal resultado,
                             BigDecimal acumuladoFinal, List<Dia> dias, List<PorForma> formas, List<LancamentoCaixa> lancamentos, boolean lancamentosLimitados) {}

    public record RecebimentoItem(long id, String natureza, String origem, LocalDateTime dataHora, BigDecimal valor, String forma, Long vendaId, Long clienteId,
                                  String cliente, String observacao, Long estornoDeId, boolean estornado, String vendasAbatidas) {}

    private final JdbcClient jdbc;
    private final Paginacao paginacao;
    private final Agora agora;

    CaixaController(JdbcClient jdbc, Paginacao paginacao, Agora agora) {
        this.jdbc = jdbc;
        this.paginacao = paginacao;
        this.agora = agora;
    }

    @GetMapping("/fluxo-caixa")
    FluxoCaixa fluxo(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate) {
        Periodo p = Periodo.ouMesAtual(de, ate, agora.hoje());
        String somas = "COALESCE(SUM(IF(m.tipo = 'RECEBIMENTO', m.valor, 0)), 0) AS entradas, COALESCE(SUM(IF(m.tipo = 'PAGAMENTO', -m.valor, 0)), 0) AS saidas";
        String noPeriodo = " WHERE m.data_hora >= :inicio AND m.data_hora < :fim ";
        var dias = jdbc.sql("SELECT DATE(m.data_hora) AS data, " + somas + ", COALESCE(SUM(m.valor), 0) AS resultado FROM " + MOVIMENTO + noPeriodo
            + "GROUP BY DATE(m.data_hora) ORDER BY 1").param("inicio", p.inicio()).param("fim", p.fimExclusivo()).query(Dia.class).list();
        var formas = jdbc.sql("SELECT m.forma, " + somas + " FROM " + MOVIMENTO + noPeriodo + "GROUP BY m.forma ORDER BY m.forma")
            .param("inicio", p.inicio()).param("fim", p.fimExclusivo()).query(PorForma.class).list();
        var lancamentos = jdbc.sql("SELECT m.* FROM " + MOVIMENTO + noPeriodo + "ORDER BY m.data_hora DESC, m.tipo, m.id DESC LIMIT " + (LIMITE_LANCAMENTOS + 1))
            .param("inicio", p.inicio()).param("fim", p.fimExclusivo()).query(LancamentoCaixa.class).list();
        BigDecimal anterior = jdbc.sql("SELECT COALESCE(SUM(m.valor), 0) FROM " + MOVIMENTO + " WHERE m.data_hora < ?").param(p.inicio()).query(BigDecimal.class).single();
        BigDecimal entradas = dias.stream().map(Dia::entradas).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal saidas = dias.stream().map(Dia::saidas).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal resultado = entradas.subtract(saidas);
        boolean limitado = lancamentos.size() > LIMITE_LANCAMENTOS;
        return new FluxoCaixa(p.de(), p.ate(), anterior, entradas, saidas, resultado, anterior.add(resultado), dias, formas,
            limitado ? lancamentos.subList(0, LIMITE_LANCAMENTOS) : lancamentos, limitado);
    }

    @GetMapping("/recebimentos")
    Pagina<RecebimentoItem> recebimentos(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate,
                                         @RequestParam(required = false) String busca, @RequestParam(required = false) FormaPagamento forma,
                                         @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "30") int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("de", Datas.inicioDoDia(de));
        p.put("ate", Datas.fimDoDia(ate));
        p.put("busca", Texto.contem(busca));
        p.put("forma", forma == null ? null : forma.name());
        return paginacao.buscar(RecebimentoItem.class, """
            r.id, r.natureza, r.origem, r.data_hora, r.valor, r.forma, r.venda_id, r.cliente_id, c.nome AS cliente, r.observacao, r.estorno_de_id,
            (r.natureza = 'ENTRADA' AND r.valor <= COALESCE((SELECT SUM(e.valor) FROM recebimento e WHERE e.estorno_de_id = r.id), 0)) AS estornado,
            (SELECT GROUP_CONCAT(DISTINCT cr.venda_id ORDER BY cr.venda_id) FROM alocacao_recebimento a JOIN conta_receber cr ON cr.id = a.conta_receber_id
             WHERE a.recebimento_id = r.id) AS vendas_abatidas""", """
            FROM recebimento r LEFT JOIN cliente c ON c.id = r.cliente_id
            WHERE (:de IS NULL OR r.data_hora >= :de) AND (:ate IS NULL OR r.data_hora < :ate)
              AND (:busca IS NULL OR c.nome LIKE :busca) AND (:forma IS NULL OR r.forma = :forma)""", "r.data_hora DESC, r.id DESC", p, pagina, tamanho);
    }
}
