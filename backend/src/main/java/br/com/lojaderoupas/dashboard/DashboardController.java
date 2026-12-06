package br.com.lojaderoupas.dashboard;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Periodo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
class DashboardController {

    static final String CRITERIO_RESULTADO = "Vendas confirmadas no período (já com descontos) menos o custo das peças registrado no momento de cada venda. "
        + "Não considera despesas, impostos, taxas de cartão nem vendas canceladas.";
    private static final long DIAS_PARA_AGRUPAR_POR_MES = 92;

    record Vendas(BigDecimal total, long quantidade, BigDecimal ticketMedio) {}
    record Recebido(BigDecimal total, BigDecimal naVenda, BigDecimal caderneta) {}
    record AReceber(BigDecimal total, BigDecimal vencido, long clientes) {}
    record Contas(BigDecimal pagasNoPeriodo, BigDecimal despesasDoPeriodo, BigDecimal emAberto, BigDecimal vencidas) {}
    record Resultado(BigDecimal receita, BigDecimal custo, BigDecimal resultado, BigDecimal margemPercentual, String criterio) {}
    record ItemBaixo(long variacaoId, long produtoId, String produtoNome, String descricao, String sku, int estoqueAtual, int estoqueMinimo) {}
    record EstoqueBaixo(long quantidade, List<ItemBaixo> itens) {}
    record Ponto(String rotulo, BigDecimal vendido, BigDecimal recebido) {}
    record Devedor(long clienteId, String nome, BigDecimal saldo, BigDecimal vencido) {}
    record Dashboard(LocalDate de, LocalDate ate, Vendas vendas, Recebido recebido, AReceber aReceber, Contas contas, Resultado resultadoBruto,
                     EstoqueBaixo estoqueBaixo, List<Devedor> maioresDevedores, String agrupamento, List<Ponto> serie) {}

    private record SomaVendas(BigDecimal total, BigDecimal custo, long quantidade) {}
    private record SomaDia(LocalDate data, BigDecimal valor) {}

    private final JdbcClient jdbc;
    private final Agora agora;

    DashboardController(JdbcClient jdbc, Agora agora) {
        this.jdbc = jdbc;
        this.agora = agora;
    }

    @GetMapping
    Dashboard obter(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate) {
        LocalDate hoje = agora.hoje();
        Periodo p = Periodo.ouMesAtual(de, ate, hoje);
        Map<String, Object> periodo = Map.of("inicio", p.inicio(), "fim", p.fimExclusivo());

        var v = jdbc.sql("""
            SELECT COALESCE(SUM(total), 0) AS total, COALESCE(SUM(custo_total), 0) AS custo, COUNT(*) AS quantidade
            FROM venda WHERE status = 'CONFIRMADA' AND data_venda >= :inicio AND data_venda < :fim""").params(periodo).query(SomaVendas.class).single();
        BigDecimal ticket = v.quantidade() == 0 ? Moeda.ZERO : v.total().divide(BigDecimal.valueOf(v.quantidade()), 2, RoundingMode.HALF_EVEN);

        var recebido = jdbc.sql("""
            SELECT COALESCE(SUM(x.valor), 0) AS total, COALESCE(SUM(IF(x.origem = 'VENDA', x.valor, 0)), 0) AS na_venda,
                   COALESCE(SUM(IF(x.origem = 'CADERNETA', x.valor, 0)), 0) AS caderneta
            FROM (SELECT origem, IF(natureza = 'ENTRADA', valor, -valor) AS valor FROM recebimento WHERE data_hora >= :inicio AND data_hora < :fim) x""")
            .params(periodo).query(Recebido.class).single();

        var aReceber = jdbc.sql("""
            SELECT COALESCE(SUM(saldo), 0) AS total, COALESCE(SUM(IF(vencimento < ?, saldo, 0)), 0) AS vencido, COUNT(DISTINCT cliente_id) AS clientes
            FROM conta_receber WHERE status = 'ABERTA'""").param(hoje).query(AReceber.class).single();

        var contas = jdbc.sql("""
            SELECT (SELECT COALESCE(SUM(IF(natureza = 'PAGAMENTO', valor, -valor)), 0) FROM pagamento_realizado WHERE data_hora >= :inicio AND data_hora < :fim) AS pagas_no_periodo,
                   (SELECT COALESCE(SUM(valor_original), 0) FROM conta_pagar WHERE status <> 'CANCELADA' AND competencia BETWEEN :de AND :ate) AS despesas_do_periodo,
                   (SELECT COALESCE(SUM(saldo), 0) FROM conta_pagar WHERE status = 'ABERTA') AS em_aberto,
                   (SELECT COALESCE(SUM(saldo), 0) FROM conta_pagar WHERE status = 'ABERTA' AND vencimento < :hoje) AS vencidas""")
            .params(periodo).param("de", p.de()).param("ate", p.ate()).param("hoje", hoje).query(Contas.class).single();

        BigDecimal resultado = v.total().subtract(v.custo());
        BigDecimal margem = v.total().signum() == 0 ? BigDecimal.ZERO : resultado.multiply(BigDecimal.valueOf(100)).divide(v.total(), 1, RoundingMode.HALF_EVEN);

        boolean porMes = p.dias() > DIAS_PARA_AGRUPAR_POR_MES;
        return new Dashboard(p.de(), p.ate(), new Vendas(v.total(), v.quantidade(), ticket), recebido, aReceber, contas,
            new Resultado(v.total(), v.custo(), resultado, margem, CRITERIO_RESULTADO), estoqueBaixo(), maioresDevedores(hoje), porMes ? "MES" : "DIA", serie(p, porMes, periodo));
    }

    /** Posição de hoje (independe do período): quem deve mais em fiado e crediário. */
    private List<Devedor> maioresDevedores(LocalDate hoje) {
        return jdbc.sql("""
            SELECT c.id AS cliente_id, c.nome, SUM(cr.saldo) AS saldo, SUM(IF(cr.vencimento < ?, cr.saldo, 0)) AS vencido
            FROM conta_receber cr JOIN cliente c ON c.id = cr.cliente_id WHERE cr.status = 'ABERTA'
            GROUP BY c.id, c.nome ORDER BY saldo DESC, c.nome LIMIT 5""").param(hoje).query(Devedor.class).list();
    }

    private EstoqueBaixo estoqueBaixo() {
        String origem = " FROM variacao_produto v JOIN produto p ON p.id = v.produto_id WHERE v.ativo AND p.ativo AND v.estoque_atual <= v.estoque_minimo";
        long total = jdbc.sql("SELECT COUNT(*)" + origem).query(Long.class).single();
        var itens = jdbc.sql("""
            SELECT v.id AS variacao_id, p.id AS produto_id, p.nome AS produto_nome,
                   CONCAT_WS(' / ', NULLIF(v.tamanho, ''), NULLIF(v.cor, ''), NULLIF(v.modelo, '')) AS descricao, v.sku, v.estoque_atual, v.estoque_minimo""" + origem
            + " ORDER BY v.estoque_atual - v.estoque_minimo, p.nome LIMIT 8").query(ItemBaixo.class).list();
        return new EstoqueBaixo(total, itens);
    }

    private List<Ponto> serie(Periodo p, boolean porMes, Map<String, Object> periodo) {
        var vendido = somar("SELECT DATE(data_venda) AS data, SUM(total) AS valor FROM venda WHERE status = 'CONFIRMADA' AND data_venda >= :inicio AND data_venda < :fim GROUP BY 1", porMes, periodo);
        var recebido = somar("SELECT DATE(data_hora) AS data, SUM(IF(natureza = 'ENTRADA', valor, -valor)) AS valor FROM recebimento WHERE data_hora >= :inicio AND data_hora < :fim GROUP BY 1", porMes, periodo);
        var pontos = new ArrayList<Ponto>();
        for (LocalDate d = porMes ? p.de().withDayOfMonth(1) : p.de(); !d.isAfter(p.ate()); d = porMes ? d.plusMonths(1) : d.plusDays(1)) {
            String rotulo = rotulo(d, porMes);
            pontos.add(new Ponto(rotulo, vendido.getOrDefault(rotulo, Moeda.ZERO), recebido.getOrDefault(rotulo, Moeda.ZERO)));
        }
        return pontos;
    }

    private Map<String, BigDecimal> somar(String sql, boolean porMes, Map<String, Object> periodo) {
        Function<SomaDia, String> chave = s -> rotulo(s.data(), porMes);
        return jdbc.sql(sql).params(periodo).query(SomaDia.class).list().stream()
            .collect(Collectors.toMap(chave, SomaDia::valor, BigDecimal::add));
    }

    private static String rotulo(LocalDate d, boolean porMes) { return porMes ? d.toString().substring(0, 7) : d.toString(); }
}
