package br.com.lojaderoupas.relatorio;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Periodo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/relatorios")
class RelatorioController {

    record VendaDia(LocalDate data, long quantidade, BigDecimal total, BigDecimal custo) {}
    record Forma(String forma, BigDecimal valor) {}
    record Canceladas(long quantidade, BigDecimal total) {}
    record RelatorioVendas(LocalDate de, LocalDate ate, long quantidade, long pecas, BigDecimal total, BigDecimal descontos, BigDecimal custo, BigDecimal resultadoBruto,
                           BigDecimal ticketMedio, Canceladas canceladas, List<VendaDia> porDia, List<Forma> porForma) {}

    record MaisVendido(long produtoId, String nome, String categoria, long quantidade, BigDecimal total, BigDecimal custo) {}

    record ItemEstoque(long variacaoId, String produtoNome, String descricao, String sku, String categoria, int estoqueAtual, int estoqueMinimo, BigDecimal custo,
                       BigDecimal precoVenda, BigDecimal valorCusto, BigDecimal valorVenda, boolean ativo) {}
    record RelatorioEstoque(long unidades, BigDecimal valorCusto, BigDecimal valorVenda, long itensBaixos, List<ItemEstoque> itens) {}

    record ContaVencida(long contaId, long clienteId, String cliente, String telefone, long vendaId, String tipo, int parcela, int totalParcelas, LocalDate vencimento, long diasAtraso, BigDecimal valorOriginal, BigDecimal saldo) {}
    record Inadimplencia(BigDecimal totalVencido, BigDecimal totalAVencer, BigDecimal totalSemVencimento, List<ContaVencida> contas) {}

    record Janela(int dias, long diasComHistorico, BigDecimal vendidoNaJanela, BigDecimal mediaDiaria, BigDecimal projecaoVendas, BigDecimal contasAReceber, BigDecimal contasAPagar) {}
    record Previsao(String criterio, BigDecimal semVencimento, List<Janela> janelas) {}

    private final JdbcClient jdbc;
    private final Agora agora;

    RelatorioController(JdbcClient jdbc, Agora agora) {
        this.jdbc = jdbc;
        this.agora = agora;
    }

    private Map<String, Object> parametros(Periodo p) { return Map.of("inicio", p.inicio(), "fim", p.fimExclusivo()); }

    private static final String NO_PERIODO = " v.data_venda >= :inicio AND v.data_venda < :fim ";
    private static final String CONFIRMADAS = " v.status = 'CONFIRMADA' AND" + NO_PERIODO;

    @GetMapping("/vendas")
    RelatorioVendas vendas(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate) {
        Periodo p = Periodo.ouMesAtual(de, ate, agora.hoje());
        var q = parametros(p);
        var porDia = jdbc.sql("SELECT DATE(v.data_venda) AS data, COUNT(*) AS quantidade, SUM(v.total) AS total, SUM(v.custo_total) AS custo FROM venda v WHERE"
            + CONFIRMADAS + "GROUP BY 1 ORDER BY 1").params(q).query(VendaDia.class).list();
        long quantidade = porDia.stream().mapToLong(VendaDia::quantidade).sum();
        BigDecimal total = porDia.stream().map(VendaDia::total).reduce(Moeda.ZERO, BigDecimal::add);
        BigDecimal custo = porDia.stream().map(VendaDia::custo).reduce(Moeda.ZERO, BigDecimal::add);
        long pecas = jdbc.sql("SELECT COALESCE(SUM(i.quantidade), 0) FROM item_venda i JOIN venda v ON v.id = i.venda_id WHERE" + CONFIRMADAS).params(q).query(Long.class).single();
        BigDecimal descontos = jdbc.sql("SELECT COALESCE(SUM(v.desconto + (SELECT SUM(i.desconto) FROM item_venda i WHERE i.venda_id = v.id)), 0) FROM venda v WHERE" + CONFIRMADAS)
            .params(q).query(BigDecimal.class).single();
        var porForma = jdbc.sql("""
            SELECT x.forma, SUM(x.valor) AS valor FROM (
              SELECT r.forma, r.valor FROM recebimento r JOIN venda v ON v.id = r.venda_id WHERE r.natureza = 'ENTRADA' AND""" + CONFIRMADAS + """
              UNION ALL SELECT cr.tipo, cr.valor_original FROM conta_receber cr JOIN venda v ON v.id = cr.venda_id WHERE""" + CONFIRMADAS + """
            ) x GROUP BY x.forma ORDER BY 2 DESC""").params(q).query(Forma.class).list();
        var canceladas = jdbc.sql("SELECT COUNT(*) AS quantidade, COALESCE(SUM(v.total), 0) AS total FROM venda v WHERE v.status = 'CANCELADA' AND" + NO_PERIODO)
            .params(q).query(Canceladas.class).single();
        BigDecimal ticket = quantidade == 0 ? Moeda.ZERO : total.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.HALF_EVEN);
        return new RelatorioVendas(p.de(), p.ate(), quantidade, pecas, total, descontos, custo, total.subtract(custo), ticket, canceladas, porDia, porForma);
    }

    /** O desconto dado no total da venda é rateado proporcionalmente entre os itens. */
    @GetMapping("/produtos-mais-vendidos")
    List<MaisVendido> maisVendidos(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate) {
        var q = parametros(Periodo.ouMesAtual(de, ate, agora.hoje()));
        BigDecimal total = jdbc.sql("SELECT COALESCE(SUM(v.total), 0) FROM venda v WHERE" + CONFIRMADAS).params(q).query(BigDecimal.class).single();
        var linhas = jdbc.sql("""
            SELECT p.id AS produto_id, p.nome, c.nome AS categoria, SUM(i.quantidade) AS quantidade,
                   SUM(i.total - COALESCE(v.desconto * i.total / NULLIF(v.subtotal, 0), 0)) AS total,
                   SUM(i.custo_unitario * i.quantidade) AS custo
            FROM item_venda i JOIN venda v ON v.id = i.venda_id JOIN variacao_produto va ON va.id = i.variacao_id
            JOIN produto p ON p.id = va.produto_id LEFT JOIN categoria c ON c.id = p.categoria_id
            WHERE""" + CONFIRMADAS + "GROUP BY p.id, p.nome, c.nome ORDER BY quantidade DESC, total DESC, p.id").params(q).query(MaisVendido.class).list();
        return arredondarSemPerda(linhas, total);
    }

    /** Arredonda para centavos distribuindo a sobra (maiores frações primeiro), de modo que a soma seja o total vendido. */
    static List<MaisVendido> arredondarSemPerda(List<MaisVendido> linhas, BigDecimal total) {
        BigDecimal centavo = new BigDecimal("0.01");
        var valores = new ArrayList<>(linhas.stream().map(l -> l.total().setScale(2, RoundingMode.FLOOR)).toList());
        int sobra = total.subtract(valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add)).movePointRight(2).intValue();
        IntStream.range(0, linhas.size()).boxed()
            .sorted(Comparator.comparing((Integer i) -> linhas.get(i).total().subtract(valores.get(i))).reversed())
            .limit(Math.max(0, sobra)).toList().forEach(i -> valores.set(i, valores.get(i).add(centavo)));
        return IntStream.range(0, linhas.size()).mapToObj(i -> {
            var l = linhas.get(i);
            return new MaisVendido(l.produtoId(), l.nome(), l.categoria(), l.quantidade(), valores.get(i), l.custo());
        }).toList();
    }

    @GetMapping("/estoque")
    RelatorioEstoque estoque() {
        var itens = jdbc.sql("""
            SELECT v.id AS variacao_id, p.nome AS produto_nome, CONCAT_WS(' / ', NULLIF(v.tamanho, ''), NULLIF(v.cor, ''), NULLIF(v.modelo, '')) AS descricao,
                   v.sku, c.nome AS categoria, v.estoque_atual, v.estoque_minimo, v.custo, v.preco_venda,
                   v.custo * v.estoque_atual AS valor_custo, v.preco_venda * v.estoque_atual AS valor_venda, (v.ativo AND p.ativo) AS ativo
            FROM variacao_produto v JOIN produto p ON p.id = v.produto_id LEFT JOIN categoria c ON c.id = p.categoria_id
            WHERE (v.ativo AND p.ativo) OR v.estoque_atual > 0 ORDER BY p.nome, v.id""").query(ItemEstoque.class).list();
        return new RelatorioEstoque(itens.stream().mapToLong(ItemEstoque::estoqueAtual).sum(),
            itens.stream().map(ItemEstoque::valorCusto).reduce(Moeda.ZERO, BigDecimal::add),
            itens.stream().map(ItemEstoque::valorVenda).reduce(Moeda.ZERO, BigDecimal::add),
            itens.stream().filter(i -> i.ativo() && i.estoqueAtual() <= i.estoqueMinimo()).count(), itens);
    }

    private record Totais(BigDecimal vencido, BigDecimal aVencer, BigDecimal semVencimento) {}

    /** Só há atraso quando existe vencimento acordado; dívidas sem vencimento aparecem à parte. */
    @GetMapping("/inadimplencia")
    Inadimplencia inadimplencia() {
        LocalDate hoje = agora.hoje();
        var t = jdbc.sql("""
            SELECT COALESCE(SUM(IF(vencimento < :hoje, saldo, 0)), 0) AS vencido, COALESCE(SUM(IF(vencimento >= :hoje, saldo, 0)), 0) AS a_vencer,
                   COALESCE(SUM(IF(vencimento IS NULL, saldo, 0)), 0) AS sem_vencimento
            FROM conta_receber WHERE status = 'ABERTA'""").param("hoje", hoje).query(Totais.class).single();
        var contas = jdbc.sql("""
            SELECT cr.id AS conta_id, c.id AS cliente_id, c.nome AS cliente, c.telefone, cr.venda_id, cr.tipo, cr.parcela, cr.total_parcelas, cr.vencimento, DATEDIFF(:hoje, cr.vencimento) AS dias_atraso,
                   cr.valor_original, cr.saldo
            FROM conta_receber cr JOIN cliente c ON c.id = cr.cliente_id
            WHERE cr.status = 'ABERTA' AND cr.vencimento < :hoje ORDER BY cr.vencimento, c.nome""").param("hoje", hoje).query(ContaVencida.class).list();
        return new Inadimplencia(t.vencido(), t.aVencer(), t.semVencimento(), contas);
    }

    @GetMapping("/previsao")
    Previsao previsao() {
        LocalDate hoje = agora.hoje();
        LocalDate primeira = jdbc.sql("SELECT DATE(MIN(data_venda)) FROM venda WHERE status = 'CONFIRMADA'").query(LocalDate.class).optional().orElse(null);
        BigDecimal semVencimento = jdbc.sql("SELECT COALESCE(SUM(saldo), 0) FROM conta_receber WHERE status = 'ABERTA' AND vencimento IS NULL").query(BigDecimal.class).single();
        var janelas = Stream.of(30, 60, 90).map(n -> janela(n, hoje, primeira)).toList();
        return new Previsao("Média diária das vendas confirmadas nos últimos 30, 60 ou 90 dias (ou desde a primeira venda, se mais recente) multiplicada pelo mesmo número de dias à frente. "
            + "Contas a receber e a pagar consideram somente valores em aberto com vencimento até o fim de cada janela, incluindo os já vencidos. É uma estimativa simples, não uma garantia.",
            semVencimento, janelas);
    }

    private Janela janela(int n, LocalDate hoje, LocalDate primeira) {
        LocalDate inicio = hoje.minusDays(n - 1L);
        long dias = primeira == null ? 0 : Math.max(0, Math.min(n, ChronoUnit.DAYS.between(primeira, hoje) + 1));
        BigDecimal vendido = jdbc.sql("SELECT COALESCE(SUM(total), 0) FROM venda WHERE status = 'CONFIRMADA' AND data_venda >= ? AND data_venda < ?")
            .params(inicio.atStartOfDay(), hoje.plusDays(1).atStartOfDay()).query(BigDecimal.class).single();
        BigDecimal media = dias == 0 ? Moeda.ZERO : vendido.divide(BigDecimal.valueOf(dias), 2, RoundingMode.HALF_EVEN);
        BigDecimal projecao = dias == 0 ? Moeda.ZERO : vendido.multiply(BigDecimal.valueOf(n)).divide(BigDecimal.valueOf(dias), 2, RoundingMode.HALF_EVEN);
        LocalDate limite = hoje.plusDays(n);
        return new Janela(n, dias, vendido, media, projecao, emAberto("conta_receber", limite), emAberto("conta_pagar", limite));
    }

    private BigDecimal emAberto(String tabela, LocalDate limite) {
        return jdbc.sql("SELECT COALESCE(SUM(saldo), 0) FROM " + tabela + " WHERE status = 'ABERTA' AND vencimento <= ?").param(limite).query(BigDecimal.class).single();
    }
}
