package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.financeiro.ContaPagarDtos.ContaDetalhe;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.ContaResumo;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.EditarConta;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.NovaConta;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.NovoPagamento;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.Pagamento;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.Referencia;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.Totais;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.MotivoRequest;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/contas-pagar")
class ContaPagarController {

    enum Situacao { ABERTA, VENCIDA, QUITADA, CANCELADA }

    private static final String PAGAMENTO = """
        SELECT p.id, p.natureza, p.valor, p.forma, p.data_hora, p.observacao,
               EXISTS (SELECT 1 FROM pagamento_realizado e WHERE e.estorno_de_id = p.id) AS estornado
        FROM pagamento_realizado p WHERE\s""";

    private final ContaPagarService service;
    private final Paginacao paginacao;
    private final JdbcClient jdbc;
    private final Agora agora;

    ContaPagarController(ContaPagarService service, Paginacao paginacao, JdbcClient jdbc, Agora agora) {
        this.service = service;
        this.paginacao = paginacao;
        this.jdbc = jdbc;
        this.agora = agora;
    }

    @GetMapping
    Pagina<ContaResumo> listar(@RequestParam(required = false) String busca, @RequestParam(required = false) Situacao situacao,
                               @RequestParam(required = false) CategoriaDespesa categoria, @RequestParam(required = false) LocalDate de,
                               @RequestParam(required = false) LocalDate ate,
                               @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("hoje", agora.hoje());
        p.put("busca", Texto.contem(busca));
        p.put("categoria", categoria == null ? null : categoria.name());
        p.put("de", Datas.filtro(de));
        p.put("ate", Datas.filtro(ate));
        String filtro = situacao == null ? "" : switch (situacao) {
            case ABERTA -> " AND c.status = 'ABERTA'";
            case VENCIDA -> " AND c.status = 'ABERTA' AND c.vencimento < :hoje";
            case QUITADA -> " AND c.status = 'QUITADA'";
            case CANCELADA -> " AND c.status = 'CANCELADA'";
        };
        return paginacao.buscar(ContaResumo.class, """
            c.id, c.descricao, c.categoria, c.fornecedor_id, f.nome AS fornecedor, c.valor_original, c.saldo, c.competencia, c.vencimento, c.status,
            (c.status = 'ABERTA' AND c.vencimento < :hoje) AS vencida""", """
            FROM conta_pagar c LEFT JOIN fornecedor f ON f.id = c.fornecedor_id
            WHERE (:busca IS NULL OR c.descricao LIKE :busca OR f.nome LIKE :busca) AND (:categoria IS NULL OR c.categoria = :categoria)
              AND (:de IS NULL OR c.vencimento >= :de) AND (:ate IS NULL OR c.vencimento <= :ate)""" + filtro,
            "(c.status = 'ABERTA') DESC, IF(c.status = 'ABERTA', c.vencimento, NULL), c.vencimento DESC, c.id DESC", p, pagina, tamanho);
    }

    @GetMapping("/totais")
    Totais totais() {
        return jdbc.sql("""
            SELECT COALESCE(SUM(saldo), 0) AS em_aberto, COALESCE(SUM(IF(vencimento < :hoje, saldo, 0)), 0) AS vencido,
                   COALESCE(SUM(IF(vencimento BETWEEN :hoje AND :limite, saldo, 0)), 0) AS vence_em_7_dias
            FROM conta_pagar WHERE status = 'ABERTA'""").param("hoje", agora.hoje()).param("limite", agora.hoje().plusDays(7))
            .query((rs, i) -> new Totais(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3))).single();
    }

    private record Base(long id, String descricao, String categoria, Long fornecedorId, String fornecedor, BigDecimal valorOriginal, BigDecimal saldo,
                        LocalDate competencia, LocalDate vencimento, String status, boolean vencida, String observacao, String motivoCancelamento) {}

    @GetMapping("/{id}")
    ContaDetalhe obter(@PathVariable long id) {
        Base b = jdbc.sql("""
            SELECT c.id, c.descricao, c.categoria, c.fornecedor_id, f.nome AS fornecedor, c.valor_original, c.saldo, c.competencia, c.vencimento, c.status,
                   (c.status = 'ABERTA' AND c.vencimento < :hoje) AS vencida, c.observacao, c.motivo_cancelamento
            FROM conta_pagar c LEFT JOIN fornecedor f ON f.id = c.fornecedor_id WHERE c.id = :id""")
            .param("hoje", agora.hoje()).param("id", id).query(Base.class).optional().orElseThrow(() -> ApiException.naoEncontrado("Conta"));
        var pagamentos = jdbc.sql(PAGAMENTO + "p.conta_pagar_id = ? ORDER BY p.id").param(id).query(Pagamento.class).list();
        return new ContaDetalhe(b.id(), b.descricao(), b.categoria(), b.fornecedorId() == null ? null : new Referencia(b.fornecedorId(), b.fornecedor()),
            b.valorOriginal(), b.saldo(), b.competencia(), b.vencimento(), b.status(), b.vencida(), b.observacao(), b.motivoCancelamento(), pagamentos);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ContaDetalhe criar(@RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovaConta r) { return obter(service.criar(chave, r)); }

    @PutMapping("/{id}")
    ContaDetalhe editar(@PathVariable long id, @Valid @RequestBody EditarConta r) {
        service.editar(id, r);
        return obter(id);
    }

    @PostMapping("/{id}/pagamentos")
    @ResponseStatus(HttpStatus.CREATED)
    Pagamento pagar(@PathVariable long id, @RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovoPagamento r) {
        return jdbc.sql(PAGAMENTO + "p.id = ?").param(service.pagar(chave, id, r)).query(Pagamento.class).single();
    }

    @PostMapping("/pagamentos/{id}/estorno")
    ContaDetalhe estornar(@PathVariable long id, @Valid @RequestBody MotivoRequest r) { return obter(service.estornar(id, r.motivo())); }

    @PostMapping("/{id}/cancelamento")
    ContaDetalhe cancelar(@PathVariable long id, @Valid @RequestBody MotivoRequest r) {
        service.cancelar(id, r.motivo());
        return obter(id);
    }
}
