package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.cliente.ClienteService;
import br.com.lojaderoupas.financeiro.CadernetaDtos.NovoRecebimento;
import br.com.lojaderoupas.security.UsuarioAtual;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.Idempotencia;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Débitos, recebimentos e estornos da caderneta.
 * Toda operação bloqueia primeiro o cliente, serializando saldo e livro-razão.
 */
@Service
public class CadernetaService {

    private final ClienteService clientes;
    private final ContaReceberRepository contas;
    private final RecebimentoRepository recebimentos;
    private final AlocacaoRepository alocacoes;
    private final LancamentoRepository lancamentos;
    private final JdbcClient jdbc;
    private final Idempotencia idempotencia;
    private final AuditoriaService auditoria;
    private final UsuarioAtual usuario;
    private final Agora agora;

    CadernetaService(ClienteService clientes, ContaReceberRepository contas, RecebimentoRepository recebimentos, AlocacaoRepository alocacoes,
                     LancamentoRepository lancamentos, JdbcClient jdbc, Idempotencia idempotencia, AuditoriaService auditoria, UsuarioAtual usuario, Agora agora) {
        this.clientes = clientes;
        this.contas = contas;
        this.recebimentos = recebimentos;
        this.alocacoes = alocacoes;
        this.lancamentos = lancamentos;
        this.jdbc = jdbc;
        this.idempotencia = idempotencia;
        this.auditoria = auditoria;
        this.usuario = usuario;
        this.agora = agora;
    }

    // ---- Chamadas pela venda (cliente já bloqueado) ----

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarDebito(long clienteId, long vendaId, BigDecimal valor, LocalDate vencimento) {
        contas.save(new ContaReceber(clienteId, vendaId, FormaPagamento.FIADO, 1, 1, valor, vencimento, agora.dataHora()));
        lancar(clienteId, "DEBITO_VENDA", valor, vendaId, null, "Venda nº " + vendaId);
    }

    /** Crediário: uma conta a receber por parcela e um único lançamento na caderneta com o total. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarCrediario(long clienteId, long vendaId, List<Parcelas.Parcela> parcelas) {
        BigDecimal total = Moeda.ZERO;
        for (Parcelas.Parcela p : parcelas) {
            contas.save(new ContaReceber(clienteId, vendaId, FormaPagamento.CREDIARIO, p.numero(), parcelas.size(), p.valor(), p.vencimento(), agora.dataHora()));
            total = total.add(p.valor());
        }
        lancar(clienteId, "DEBITO_VENDA", total, vendaId, null, "Venda nº " + vendaId + " (crediário em " + parcelas.size() + "x)");
    }

    /** Soma do que o cliente deve hoje (cliente já bloqueado pela transação). */
    @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal saldoEmAberto(long clienteId) {
        return jdbc.sql("SELECT COALESCE(SUM(saldo), 0) FROM conta_receber WHERE cliente_id = ? AND status = 'ABERTA'").param(clienteId).query(BigDecimal.class).single();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelarDebito(long vendaId) {
        var daVenda = contas.bloquearPorVenda(vendaId);
        if (daVenda.isEmpty()) return;
        BigDecimal total = Moeda.ZERO;
        for (ContaReceber c : daVenda) {
            desfazerRecebimentos(c, "Cancelamento da venda nº " + vendaId);
            c.cancelar();
            total = total.add(c.getValorOriginal());
        }
        lancar(daVenda.getFirst().getClienteId(), "CANCELAMENTO_VENDA", total.negate(), vendaId, null, "Cancelamento da venda nº " + vendaId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarRecebimentoDaVenda(long vendaId, Long clienteId, BigDecimal valor, FormaPagamento forma, LocalDateTime quando) {
        recebimentos.save(Recebimento.naVenda(vendaId, clienteId, valor, forma, quando, usuario.id(), agora.dataHora()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void estornarRecebimentosDaVenda(long vendaId, String motivo) {
        for (Recebimento r : recebimentos.findByVendaIdAndNaturezaOrderById(vendaId, Recebimento.ENTRADA)) {
            recebimentos.save(r.estorno(r.getValor(), motivo, usuario.id(), agora.dataHora()));
        }
    }

    // ---- Recebimentos da caderneta ----

    private record Operacao(long clienteId, NovoRecebimento dados) {}

    public long receber(String chave, long clienteId, NovoRecebimento r) {
        return idempotencia.executar(chave, "RECEBIMENTO_CADERNETA", new Operacao(clienteId, r), () -> receber(clienteId, r));
    }

    private long receber(long clienteId, NovoRecebimento r) {
        if (!r.forma().isRecebimento()) throw ApiException.regra("FORMA_INVALIDA", "Escolha dinheiro, Pix, débito ou crédito.");
        BigDecimal valor = Moeda.de(r.valor());
        LocalDateTime quando = agora.informadaOuDoCaixa(r.dataHora(), r.registradoNoCaixaEm());
        clientes.bloquear(clienteId);
        Map<Long, LocalDate> datas = datasDasCompras(clienteId, quando.toLocalDate());
        List<ContaReceber> abertas = contasParaAbater(clienteId, r.contaReceberId(), datas);
        BigDecimal devido = abertas.stream().map(ContaReceber::getSaldo).reduce(Moeda.ZERO, BigDecimal::add);
        if (valor.compareTo(devido) > 0) {
            throw ApiException.regra("RECEBIMENTO_EXCEDE_SALDO", "O valor informado é maior que o saldo em aberto (R$ " + devido.toPlainString().replace('.', ',') + ").");
        }
        Recebimento rec = recebimentos.save(Recebimento.naCaderneta(clienteId, valor, r.forma(), quando, Texto.limpar(r.observacao()), usuario.id(), agora.dataHora()));
        BigDecimal resta = valor;
        for (ContaReceber c : abertas) {
            if (resta.signum() == 0) break;
            if (quando.toLocalDate().isBefore(datas.get(c.getId()))) {
                throw ApiException.regra("DATA_ANTERIOR_A_DIVIDA", "A data do pagamento é anterior à compra da venda nº " + c.getVendaId() + ".");
            }
            BigDecimal parte = resta.min(c.getSaldo());
            c.abater(parte);
            alocacoes.save(new AlocacaoRecebimento(rec.getId(), c.getId(), parte));
            resta = resta.subtract(parte);
        }
        lancar(clienteId, "PAGAMENTO", valor.negate(), null, rec.getId(), "Pagamento recebido");
        auditoria.registrar("RECEBIMENTO_REGISTRADO", "RECEBIMENTO", rec.getId(), "valor " + valor + " " + r.forma());
        return rec.getId();
    }

    /** Contas abertas do cliente, bloqueadas, da venda mais antiga para a mais nova. */
    private List<ContaReceber> contasParaAbater(long clienteId, Long contaId, Map<Long, LocalDate> datas) {
        List<ContaReceber> abertas = contas.bloquearAbertas(clienteId);
        if (contaId != null) {
            return List.of(abertas.stream().filter(c -> c.getId().equals(contaId)).findFirst()
                .orElseThrow(() -> ApiException.naoEncontrado("Dívida em aberto")));
        }
        var porId = abertas.stream().collect(Collectors.toMap(ContaReceber::getId, Function.identity()));
        return datas.keySet().stream().map(porId::get).filter(Objects::nonNull).toList();
    }

    private record DataCompra(long id, LocalDate data, LocalDate vencimento) {}

    /**
     * Ordem de abatimento de um pagamento sobre o total devedor (decisão do proprietário, 26/11/2026):
     * primeiro as compras feitas até a data do pagamento; entre elas, o que vence antes
     * (fiado sem vencimento conta pela data da compra), depois a compra mais antiga e a parcela.
     * Assim uma dívida atrasada é quitada antes de parcelas que ainda vão vencer.
     */
    private Map<Long, LocalDate> datasDasCompras(long clienteId, LocalDate dataPagamento) {
        var datas = new LinkedHashMap<Long, LocalDate>();
        jdbc.sql("""
            SELECT cr.id, DATE(v.data_venda) AS data, cr.vencimento FROM conta_receber cr JOIN venda v ON v.id = cr.venda_id
            WHERE cr.cliente_id = ? AND cr.status = 'ABERTA' ORDER BY v.data_venda, cr.venda_id, cr.parcela, cr.id""")
            .param(clienteId).query(DataCompra.class).list().stream()
            .sorted(java.util.Comparator.comparing((DataCompra d) -> d.data().isAfter(dataPagamento))
                .thenComparing(d -> d.vencimento() != null ? d.vencimento() : d.data()))
            .forEach(d -> datas.put(d.id(), d.data()));
        return datas;
    }

    @Transactional
    public long estornar(long recebimentoId, String motivo) {
        Recebimento r = recebimentos.findById(recebimentoId).orElseThrow(() -> ApiException.naoEncontrado("Recebimento"));
        if (!r.podeSerEstornadoNaCaderneta()) {
            throw ApiException.regra("ESTORNO_INVALIDO", "Este lançamento não pode ser estornado aqui. Recebimentos feitos na venda são estornados pelo cancelamento da venda.");
        }
        clientes.bloquear(r.getClienteId());
        var partes = alocacoes.pendentesDoRecebimento(recebimentoId);
        if (partes.isEmpty()) throw ApiException.conflito("JA_ESTORNADO", "Este recebimento já foi estornado.");
        var porId = contas.bloquear(partes.stream().map(AlocacaoRecebimento::getContaReceberId).toList()).stream()
            .collect(Collectors.toMap(ContaReceber::getId, Function.identity()));
        return devolver(r, partes, porId, motivo.strip());
    }

    /** O admin informa que uma compra fiado não foi recebida: devolve ao saldo tudo o que estava lançado para ela. */
    @Transactional
    public long marcarNaoRecebido(long contaId) {
        long clienteId = jdbc.sql("SELECT cliente_id FROM conta_receber WHERE id = ?").param(contaId).query(Long.class).optional()
            .orElseThrow(() -> ApiException.naoEncontrado("Compra fiado"));
        clientes.bloquear(clienteId);
        ContaReceber c = contas.bloquear(List.of(contaId)).getFirst();
        if (!desfazerRecebimentos(c, "Venda nº " + c.getVendaId() + " marcada como não recebida")) {
            throw ApiException.regra("NADA_RECEBIDO", "Não há pagamento lançado para esta compra.");
        }
        return clienteId;
    }

    /** Devolve somente a parte desta dívida em cada recebimento (cliente e conta já bloqueados). */
    private boolean desfazerRecebimentos(ContaReceber c, String motivo) {
        var partes = alocacoes.pendentesDaConta(c.getId());
        for (AlocacaoRecebimento parte : partes) {
            devolver(recebimentos.findById(parte.getRecebimentoId()).orElseThrow(), List.of(parte), Map.of(c.getId(), c), motivo);
        }
        return !partes.isEmpty();
    }

    private long devolver(Recebimento r, List<AlocacaoRecebimento> partes, Map<Long, ContaReceber> contasPorId, String motivo) {
        BigDecimal valor = partes.stream().map(AlocacaoRecebimento::getValor).reduce(Moeda.ZERO, BigDecimal::add);
        Recebimento estorno = recebimentos.save(r.estorno(valor, motivo, usuario.id(), agora.dataHora()));
        for (AlocacaoRecebimento a : partes) {
            contasPorId.get(a.getContaReceberId()).devolver(a.getValor());
            alocacoes.save(a.estorno(estorno.getId()));
        }
        lancar(r.getClienteId(), "ESTORNO_PAGAMENTO", valor, null, estorno.getId(), "Estorno de pagamento: " + motivo);
        auditoria.registrar("RECEBIMENTO_ESTORNADO", "RECEBIMENTO", r.getId(), "valor " + valor);
        return estorno.getId();
    }

    @Transactional
    public long definirVencimento(long contaId, LocalDate vencimento) {
        ContaReceber c = contas.bloquear(List.of(contaId)).stream().findFirst().orElseThrow(() -> ApiException.naoEncontrado("Dívida"));
        if (!c.isAberta()) throw ApiException.regra("CONTA_NAO_ABERTA", "Só é possível combinar vencimento de dívidas em aberto.");
        Datas.exigirValida(vencimento);
        if (vencimento == null && c.isCrediario()) throw ApiException.regra("VENCIMENTO_OBRIGATORIO", "Parcelas do crediário precisam de vencimento.");
        LocalDate compra = jdbc.sql("SELECT DATE(data_venda) FROM venda WHERE id = ?").param(c.getVendaId()).query(LocalDate.class).single();
        if (vencimento != null && vencimento.isBefore(compra)) throw ApiException.regra("VENCIMENTO_INVALIDO", "O vencimento não pode ser anterior à data da venda.");
        LocalDate antes = c.getVencimento();
        c.definirVencimento(vencimento);
        auditoria.registrar("VENCIMENTO_ALTERADO", "CONTA_RECEBER", contaId, antes + " → " + vencimento);
        return c.getClienteId();
    }

    private void lancar(long clienteId, String tipo, BigDecimal valor, Long vendaId, Long recebimentoId, String descricao) {
        BigDecimal saldo = lancamentos.ultimoSaldo(clienteId).orElse(Moeda.ZERO).add(valor);
        lancamentos.save(new LancamentoCaderneta(clienteId, tipo, valor, saldo, vendaId, recebimentoId, descricao, usuario.id(), agora.dataHora()));
    }
}
