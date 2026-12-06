package br.com.lojaderoupas.estoque;

import br.com.lojaderoupas.estoque.EstoqueDtos.NovaMovimentacao;
import br.com.lojaderoupas.fornecedor.FornecedorService;
import br.com.lojaderoupas.produto.VariacaoProduto;
import br.com.lojaderoupas.produto.VariacaoRepository;
import br.com.lojaderoupas.security.UsuarioAtual;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Idempotencia;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Único ponto que altera saldo de estoque: todo saldo novo nasce de uma movimentação registrada. */
@Service
public class EstoqueService {

    private final VariacaoRepository variacoes;
    private final MovimentacaoRepository movimentacoes;
    private final FornecedorService fornecedores;
    private final Idempotencia idempotencia;
    private final AuditoriaService auditoria;
    private final UsuarioAtual usuario;
    private final Agora agora;

    EstoqueService(VariacaoRepository variacoes, MovimentacaoRepository movimentacoes, FornecedorService fornecedores, Idempotencia idempotencia,
                   AuditoriaService auditoria, UsuarioAtual usuario, Agora agora) {
        this.variacoes = variacoes;
        this.movimentacoes = movimentacoes;
        this.fornecedores = fornecedores;
        this.idempotencia = idempotencia;
        this.auditoria = auditoria;
        this.usuario = usuario;
        this.agora = agora;
    }

    /** Bloqueia as variações (em ordem de id) até o fim da transação. Falha se alguma não existir. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<VariacaoProduto> bloquear(List<Long> ids) {
        var encontradas = variacoes.bloquear(ids);
        if (encontradas.size() != ids.stream().distinct().count()) throw ApiException.naoEncontrado("Produto");
        return encontradas;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void baixarPorVenda(VariacaoProduto v, int quantidade, long itemVendaId, long vendaId) {
        registrar(v, TipoMovimentacao.VENDA, -quantidade, "Venda nº " + vendaId, null, itemVendaId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void estornarVenda(VariacaoProduto v, int quantidade, long itemVendaId, long vendaId) {
        registrar(v, TipoMovimentacao.CANCELAMENTO_VENDA, quantidade, "Cancelamento da venda nº " + vendaId, null, itemVendaId, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void entradaInicial(VariacaoProduto v, int quantidade) {
        registrar(v, TipoMovimentacao.ENTRADA, quantidade, "Estoque inicial", v.getCusto(), null, null);
    }

    public long movimentar(String chave, NovaMovimentacao r) {
        return idempotencia.executar(chave, "MOVIMENTACAO_ESTOQUE", r, () -> movimentar(r));
    }

    private long movimentar(NovaMovimentacao r) {
        VariacaoProduto v = bloquear(List.of(r.variacaoId())).getFirst();
        int delta = switch (r.tipo()) {
            case ENTRADA -> exigirPositiva(r.quantidade());
            case SAIDA -> -exigirPositiva(r.quantidade());
            case AJUSTE -> calcularAjuste(v, r);
            default -> throw ApiException.regra("TIPO_INVALIDO", "Movimentações de venda são geradas apenas pelas vendas.");
        };
        boolean entrada = r.tipo() == TipoMovimentacao.ENTRADA;
        Long fornecedor = entrada ? r.fornecedorId() : null;
        if (fornecedor != null) fornecedores.exigirAtivo(fornecedor);
        BigDecimal custo = entrada && r.custoUnitario() != null ? Moeda.de(r.custoUnitario()) : null;
        if (custo != null && Boolean.TRUE.equals(r.atualizarCusto())) v.definirCusto(custo);
        long id = registrar(v, r.tipo(), delta, r.motivo().strip(), custo, null, fornecedor).getId();
        auditoria.registrar("ESTOQUE_" + r.tipo(), "VARIACAO", v.getId(), "quantidade " + delta + ", saldo " + v.getEstoqueAtual());
        return id;
    }

    private static int exigirPositiva(int quantidade) {
        if (quantidade <= 0) throw ApiException.regra("QUANTIDADE_INVALIDA", "A quantidade deve ser maior que zero.");
        return quantidade;
    }

    private static int calcularAjuste(VariacaoProduto v, NovaMovimentacao r) {
        if (r.saldoVisto() != null && r.saldoVisto() != v.getEstoqueAtual()) {
            throw ApiException.conflito("SALDO_DESATUALIZADO", "O saldo mudou para " + v.getEstoqueAtual() + " desde que a tela foi aberta. Confira e repita o ajuste.");
        }
        int delta = r.quantidade() - v.getEstoqueAtual();
        if (delta == 0) throw ApiException.regra("AJUSTE_SEM_DIFERENCA", "O saldo contado é igual ao saldo atual.");
        return delta;
    }

    private MovimentacaoEstoque registrar(VariacaoProduto v, TipoMovimentacao tipo, int delta, String motivo, BigDecimal custo, Long itemVendaId, Long fornecedorId) {
        int antes = v.getEstoqueAtual();
        int depois = Math.addExact(antes, delta);
        if (depois < 0) {
            String nome = v.getProduto().getNome() + (v.getDescricao().isEmpty() ? "" : " (" + v.getDescricao() + ")");
            throw ApiException.regra("ESTOQUE_INSUFICIENTE", "Estoque insuficiente de " + nome + ": disponível " + antes + ", solicitado " + -delta + ".");
        }
        v.definirEstoque(depois);
        return movimentacoes.save(new MovimentacaoEstoque(v.getId(), tipo, delta, antes, depois, custo, motivo, itemVendaId, fornecedorId, usuario.id(), agora.dataHora()));
    }
}
