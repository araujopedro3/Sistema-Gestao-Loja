package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.financeiro.CadernetaDtos.Alocacao;
import br.com.lojaderoupas.financeiro.CadernetaDtos.Conta;
import br.com.lojaderoupas.financeiro.CadernetaDtos.Devedor;
import br.com.lojaderoupas.financeiro.CadernetaDtos.Extrato;
import br.com.lojaderoupas.financeiro.CadernetaDtos.Lancamento;
import br.com.lojaderoupas.financeiro.CadernetaDtos.ReciboResponse;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class CadernetaConsultas {

    private final JdbcClient jdbc;
    private final Paginacao paginacao;
    private final Agora agora;

    CadernetaConsultas(JdbcClient jdbc, Paginacao paginacao, Agora agora) {
        this.jdbc = jdbc;
        this.paginacao = paginacao;
        this.agora = agora;
    }

    Pagina<Devedor> listar(String busca, boolean todos, boolean somenteVencidos, int pagina, int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("busca", Texto.contem(busca));
        p.put("digitos", Texto.contemDigitos(busca));
        p.put("hoje", agora.hoje());
        String filtro = somenteVencidos ? " AND COALESCE(s.vencido, 0) > 0" : todos ? "" : " AND COALESCE(s.saldo, 0) > 0";
        return paginacao.buscar(Devedor.class, """
            c.id AS cliente_id, c.nome, c.telefone, c.ativo, COALESCE(s.saldo, 0) AS saldo, COALESCE(s.vencido, 0) AS vencido, s.proximo_vencimento,
            (SELECT MAX(r.data_hora) FROM recebimento r WHERE r.cliente_id = c.id AND r.origem = 'CADERNETA' AND r.natureza = 'ENTRADA'
               AND r.valor > COALESCE((SELECT SUM(e.valor) FROM recebimento e WHERE e.estorno_de_id = r.id), 0)) AS ultimo_pagamento""", """
            FROM cliente c LEFT JOIN (
              SELECT cliente_id, SUM(saldo) AS saldo, SUM(IF(vencimento < :hoje, saldo, 0)) AS vencido,
                     MIN(vencimento) AS proximo_vencimento
              FROM conta_receber WHERE status = 'ABERTA' GROUP BY cliente_id) s ON s.cliente_id = c.id
            WHERE (:busca IS NULL OR c.nome LIKE :busca OR c.telefone LIKE :busca
                OR (:digitos IS NOT NULL AND REGEXP_REPLACE(c.telefone, '[^0-9]', '') LIKE :digitos))""" + filtro, "COALESCE(s.saldo, 0) DESC, c.nome", p, pagina, tamanho);
    }

    private record AlocacaoBase(long recebimentoId, long contaReceberId, long vendaId, BigDecimal valor) {}

    private record LancamentoBase(long id, LocalDateTime dataHora, LocalDateTime registradoEm, String tipo, String descricao, BigDecimal valor, BigDecimal saldoApos,
                                  Long vendaId, Long recebimentoId, String forma, boolean estornado, BigDecimal valorEstornado) {}

    private record ClienteBase(long id, String nome, String telefone, boolean ativo) {}

    Extrato extrato(long clienteId) {
        var c = jdbc.sql("SELECT id, nome, telefone, ativo FROM cliente WHERE id = ?").param(clienteId).query(ClienteBase.class).optional()
            .orElseThrow(() -> ApiException.naoEncontrado("Cliente"));
        var contas = jdbc.sql("""
            SELECT cr.id, cr.venda_id, v.data_venda, cr.tipo, cr.parcela, cr.total_parcelas, cr.valor_original, cr.saldo, cr.vencimento, cr.status,
                   (cr.status = 'ABERTA' AND cr.vencimento IS NOT NULL AND cr.vencimento < :hoje) AS vencida
            FROM conta_receber cr JOIN venda v ON v.id = cr.venda_id WHERE cr.cliente_id = :id
            ORDER BY (cr.status = 'ABERTA') DESC, v.data_venda, cr.venda_id, cr.parcela""").param("hoje", agora.hoje()).param("id", clienteId).query(Conta.class).list();
        var abatimentos = jdbc.sql("""
            SELECT a.recebimento_id, a.conta_receber_id, cr.venda_id, a.valor FROM alocacao_recebimento a
            JOIN conta_receber cr ON cr.id = a.conta_receber_id WHERE cr.cliente_id = ? ORDER BY a.id""").param(clienteId).query(AlocacaoBase.class).list().stream()
            .collect(Collectors.groupingBy(a -> (Long) a.recebimentoId(),
                Collectors.mapping(a -> new Alocacao(a.contaReceberId(), a.vendaId(), a.valor()), Collectors.toList())));
        var lancamentos = jdbc.sql("""
            SELECT l.id, CASE WHEN l.tipo = 'DEBITO_VENDA' THEN v.data_venda ELSE COALESCE(r.data_hora, l.data_hora) END AS data_hora,
                   l.data_hora AS registrado_em, l.tipo, l.descricao, l.valor, l.saldo_apos, l.venda_id, l.recebimento_id, r.forma,
                   COALESCE(r.natureza = 'ENTRADA' AND r.valor <= COALESCE((SELECT SUM(e.valor) FROM recebimento e WHERE e.estorno_de_id = r.id), 0), FALSE) AS estornado,
                   COALESCE((SELECT SUM(e.valor) FROM recebimento e WHERE e.estorno_de_id = r.id), 0) AS valor_estornado
            FROM lancamento_caderneta l LEFT JOIN recebimento r ON r.id = l.recebimento_id LEFT JOIN venda v ON v.id = l.venda_id
            WHERE l.cliente_id = ? ORDER BY l.id DESC""").param(clienteId).query(LancamentoBase.class).list().stream().map(l -> new Lancamento(l.id(), l.dataHora(),
                l.registradoEm(), l.tipo(), l.descricao(), l.valor(), l.saldoApos(), l.vendaId(), l.recebimentoId(), l.forma(), l.estornado(), l.valorEstornado(),
                abatimentos.getOrDefault(l.recebimentoId(), List.of()))).toList();
        BigDecimal saldo = contas.stream().map(Conta::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal vencido = contas.stream().filter(Conta::vencida).map(Conta::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Extrato(c.id(), c.nome(), c.telefone(), c.ativo(), saldo, vencido, contas, lancamentos);
    }

    private record ReciboBase(long id, long clienteId, String cliente, BigDecimal valor, String forma, LocalDateTime dataHora, String natureza) {}

    ReciboResponse recibo(long id) {
        var r = jdbc.sql("""
            SELECT r.id, r.cliente_id, c.nome AS cliente, r.valor, r.forma, r.data_hora, r.natureza
            FROM recebimento r JOIN cliente c ON c.id = r.cliente_id WHERE r.id = ?""").param(id).query(ReciboBase.class).single();
        var alocacoes = jdbc.sql("""
            SELECT a.conta_receber_id, cr.venda_id, a.valor FROM alocacao_recebimento a JOIN conta_receber cr ON cr.id = a.conta_receber_id
            WHERE a.recebimento_id = ? ORDER BY a.id""").param(id).query(Alocacao.class).list();
        BigDecimal saldo = jdbc.sql("SELECT COALESCE(SUM(saldo), 0) FROM conta_receber WHERE cliente_id = ?").param(r.clienteId()).query(BigDecimal.class).single();
        return new ReciboResponse(r.id(), r.clienteId(), r.cliente(), r.valor(), r.forma(), r.dataHora(), r.natureza(), saldo, alocacoes);
    }
}
