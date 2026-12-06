package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.financeiro.ContaPagarDtos.EditarConta;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.NovaConta;
import br.com.lojaderoupas.financeiro.ContaPagarDtos.NovoPagamento;
import br.com.lojaderoupas.fornecedor.FornecedorService;
import br.com.lojaderoupas.security.UsuarioAtual;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.Idempotencia;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ContaPagarService {

    private final ContaPagarRepository contas;
    private final PagamentoRepository pagamentos;
    private final FornecedorService fornecedores;
    private final Idempotencia idempotencia;
    private final AuditoriaService auditoria;
    private final UsuarioAtual usuario;
    private final Agora agora;

    ContaPagarService(ContaPagarRepository contas, PagamentoRepository pagamentos, FornecedorService fornecedores, Idempotencia idempotencia,
                      AuditoriaService auditoria, UsuarioAtual usuario, Agora agora) {
        this.contas = contas;
        this.pagamentos = pagamentos;
        this.fornecedores = fornecedores;
        this.idempotencia = idempotencia;
        this.auditoria = auditoria;
        this.usuario = usuario;
        this.agora = agora;
    }

    long criar(String chave, NovaConta r) {
        return idempotencia.executar(chave, "CONTA_PAGAR", r, () -> {
            if (r.fornecedorId() != null) fornecedores.exigirAtivo(r.fornecedorId());
            Datas.exigirValida(r.vencimento());
            Datas.exigirValida(r.competencia());
            BigDecimal valor = Moeda.de(r.valor());
            var c = new ContaPagar(valor, r.competencia() != null ? r.competencia() : agora.hoje(), usuario.id(), agora.dataHora());
            c.descrever(r.descricao().strip(), r.categoria(), r.fornecedorId(), r.vencimento(), Texto.limpar(r.observacao()));
            contas.save(c);
            auditoria.registrar("CONTA_PAGAR_CRIADA", "CONTA_PAGAR", c.getId(), "valor " + valor);
            if (r.pagamentoAVista() != null) {
                pagar(c, valor, r.pagamentoAVista().forma(), r.pagamentoAVista().dataHora(), null);
            }
            return c.getId();
        });
    }

    @Transactional
    public void editar(long id, EditarConta r) {
        ContaPagar c = bloquear(id);
        if (c.isCancelada()) throw naoAberta();
        if (r.fornecedorId() != null && !r.fornecedorId().equals(c.getFornecedorId())) fornecedores.exigirAtivo(r.fornecedorId());
        Datas.exigirValida(r.vencimento());
        var vencimento = c.getVencimento();
        c.descrever(r.descricao().strip(), r.categoria(), r.fornecedorId(), r.vencimento(), Texto.limpar(r.observacao()));
        auditoria.registrar("CONTA_PAGAR_ATUALIZADA", "CONTA_PAGAR", id, "vencimento " + vencimento + " → " + r.vencimento());
    }

    private record Operacao(long contaId, NovoPagamento dados) {}

    long pagar(String chave, long contaId, NovoPagamento r) {
        return idempotencia.executar(chave, "PAGAMENTO_CONTA", new Operacao(contaId, r),
            () -> pagar(bloquear(contaId), Moeda.de(r.valor()), r.forma(), r.dataHora(), Texto.limpar(r.observacao())));
    }

    private long pagar(ContaPagar c, BigDecimal valor, FormaDesembolso forma, LocalDateTime informada, String observacao) {
        if (!c.isAberta()) throw naoAberta();
        if (valor.compareTo(c.getSaldo()) > 0) {
            throw ApiException.regra("PAGAMENTO_EXCEDE_SALDO", "O valor é maior que o saldo da conta (R$ " + c.getSaldo().toPlainString().replace('.', ',') + ").");
        }
        c.pagar(valor);
        var p = pagamentos.save(PagamentoRealizado.novo(c.getId(), valor, forma, agora.informadaOuAgora(informada), observacao, usuario.id(), agora.dataHora()));
        auditoria.registrar("PAGAMENTO_REGISTRADO", "CONTA_PAGAR", c.getId(), "valor " + valor + " " + forma);
        return p.getId();
    }

    @Transactional
    public long estornar(long pagamentoId, String motivo) {
        PagamentoRealizado p = pagamentos.findById(pagamentoId).orElseThrow(() -> ApiException.naoEncontrado("Pagamento"));
        if (p.isEstorno()) throw ApiException.regra("ESTORNO_INVALIDO", "Um estorno não pode ser estornado.");
        ContaPagar c = bloquear(p.getContaPagarId());
        if (pagamentos.existsByEstornoDeId(pagamentoId)) throw ApiException.conflito("JA_ESTORNADO", "Este pagamento já foi estornado.");
        c.devolver(p.getValor());
        pagamentos.save(p.estorno(motivo.strip(), usuario.id(), agora.dataHora()));
        auditoria.registrar("PAGAMENTO_ESTORNADO", "CONTA_PAGAR", c.getId(), "valor " + p.getValor());
        return c.getId();
    }

    @Transactional
    public void cancelar(long id, String motivo) {
        ContaPagar c = bloquear(id);
        if (!c.isSemPagamentos() && !c.isCancelada()) {
            throw ApiException.regra("CONTA_COM_PAGAMENTO", "Esta conta já tem pagamentos. Estorne-os antes de cancelar.");
        }
        if (!c.isAberta()) throw naoAberta();
        c.cancelar(motivo.strip());
        auditoria.registrar("CONTA_PAGAR_CANCELADA", "CONTA_PAGAR", id, null);
    }

    private ContaPagar bloquear(long id) {
        return contas.bloquear(id).orElseThrow(() -> ApiException.naoEncontrado("Conta"));
    }

    private static ApiException naoAberta() {
        return ApiException.regra("CONTA_NAO_ABERTA", "Esta conta não está em aberto.");
    }
}
