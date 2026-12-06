package br.com.lojaderoupas.venda;

import br.com.lojaderoupas.cliente.ClienteService;
import br.com.lojaderoupas.estoque.EstoqueService;
import br.com.lojaderoupas.financeiro.CadernetaService;
import br.com.lojaderoupas.financeiro.FormaPagamento;
import br.com.lojaderoupas.financeiro.Parcelas;
import br.com.lojaderoupas.produto.VariacaoProduto;
import br.com.lojaderoupas.security.UsuarioAtual;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Datas;
import br.com.lojaderoupas.shared.Idempotencia;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import br.com.lojaderoupas.venda.VendaDtos.NovaVenda;
import br.com.lojaderoupas.venda.VendaDtos.NovoItem;
import br.com.lojaderoupas.venda.VendaDtos.NovoPagamento;
import br.com.lojaderoupas.venda.VendaDtos.Parcelamento;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ordem de bloqueio em todas as operações: venda → cliente → variações (por id) → conta a receber. */
@Service
class VendaService {

    private final VendaRepository vendas;
    private final ItemVendaRepository itens;
    private final ClienteService clientes;
    private final EstoqueService estoque;
    private final CadernetaService caderneta;
    private final Idempotencia idempotencia;
    private final AuditoriaService auditoria;
    private final UsuarioAtual usuario;
    private final Agora agora;

    VendaService(VendaRepository vendas, ItemVendaRepository itens, ClienteService clientes, EstoqueService estoque, CadernetaService caderneta,
                 Idempotencia idempotencia, AuditoriaService auditoria, UsuarioAtual usuario, Agora agora) {
        this.vendas = vendas;
        this.itens = itens;
        this.clientes = clientes;
        this.estoque = estoque;
        this.caderneta = caderneta;
        this.idempotencia = idempotencia;
        this.auditoria = auditoria;
        this.usuario = usuario;
        this.agora = agora;
    }

    long confirmar(String chave, NovaVenda r) {
        return idempotencia.executar(chave, "VENDA", r, () -> confirmar(r));
    }

    private long confirmar(NovaVenda r) {
        LocalDateTime quando = agora.informadaOuDoCaixa(r.dataVenda(), r.registradoNoCaixaEm());
        boolean atrasada = agora.usaMomentoDoCaixa(r.dataVenda(), r.registradoNoCaixaEm());
        NovoPagamento credito = localizarCredito(r, quando);
        exigirItensDistintos(r.itens());

        if (r.clienteId() != null && !clientes.bloquear(r.clienteId()).isAtivo()) {
            throw ApiException.regra("CLIENTE_INATIVO", "O cliente selecionado está inativo.");
        }
        Map<Long, VariacaoProduto> variacoes = estoque.bloquear(r.itens().stream().map(NovoItem::variacaoId).toList()).stream()
            .collect(Collectors.toMap(VariacaoProduto::getId, Function.identity()));

        List<ItemVenda> novos = r.itens().stream().map(i -> criarItem(variacoes.get(i.variacaoId()), i, atrasada)).toList();
        BigDecimal subtotal = novos.stream().map(ItemVenda::getTotal).reduce(Moeda.ZERO, BigDecimal::add);
        BigDecimal custo = novos.stream().map(ItemVenda::custoTotal).reduce(Moeda.ZERO, BigDecimal::add);
        BigDecimal desconto = Moeda.de(r.desconto());
        if (desconto.compareTo(subtotal) > 0) throw ApiException.regra("DESCONTO_INVALIDO", "O desconto não pode ser maior que o valor da venda.");
        exigirPagamentoExato(r.pagamentos(), subtotal.subtract(desconto));
        BigDecimal entregue = validarEntregue(r);
        List<Parcelas.Parcela> parcelas = credito != null && credito.forma() == FormaPagamento.CREDIARIO ? gerarParcelas(credito, r.parcelamento()) : null;
        if (credito != null) exigirLimite(r.clienteId(), Moeda.de(credito.valor()));

        Venda venda = vendas.save(new Venda(r.clienteId(), usuario.id(), quando, subtotal, desconto, custo, entregue, Texto.limpar(r.observacao()), agora.dataHora()));
        for (ItemVenda item : novos) {
            item.vincular(venda.getId());
            itens.save(item);
            estoque.baixarPorVenda(variacoes.get(item.getVariacaoId()), item.getQuantidade(), item.getId(), venda.getId());
            if (item.isPrecoAlterado() && item.getPrecoUnitario().signum() == 0) {
                auditoria.registrar("BONIFICACAO_NA_VENDA", "VENDA", venda.getId(),
                    item.getProdutoNome() + ": " + item.getQuantidade() + " un. sem cobrar (tabela " + item.getPrecoTabela() + ")");
            } else if (item.isPrecoAlterado()) {
                auditoria.registrar("PRECO_ALTERADO_NA_VENDA", "VENDA", venda.getId(),
                    item.getProdutoNome() + ": tabela " + item.getPrecoTabela() + " -> cobrado " + item.getPrecoUnitario());
            }
        }
        for (NovoPagamento p : r.pagamentos()) {
            if (p.forma().isRecebimento()) caderneta.registrarRecebimentoDaVenda(venda.getId(), r.clienteId(), Moeda.de(p.valor()), p.forma(), quando);
        }
        if (parcelas != null) caderneta.registrarCrediario(r.clienteId(), venda.getId(), parcelas);
        else if (credito != null) caderneta.registrarDebito(r.clienteId(), venda.getId(), Moeda.de(credito.valor()), r.vencimentoFiado());
        auditoria.registrar("VENDA_CONFIRMADA", "VENDA", venda.getId(), "total " + venda.getTotal()
            + (atrasada ? "; feita no caixa sem conexão em " + quando + ", recebida em " + agora.dataHora() : ""));
        return venda.getId();
    }

    /** Com chave, repetir o envio (ex.: fila offline) devolve sucesso sem cancelar de novo. */
    long cancelar(String chave, long id, String motivo) {
        return idempotencia.executar(chave, "CANCELAMENTO_VENDA", new Cancelamento(id, motivo), () -> {
            cancelar(id, motivo);
            return id;
        });
    }

    private record Cancelamento(long vendaId, String motivo) {}

    @Transactional
    public void cancelar(long id, String motivo) {
        Venda venda = vendas.bloquear(id).orElseThrow(() -> ApiException.naoEncontrado("Venda"));
        if (venda.isCancelada()) throw ApiException.conflito("VENDA_JA_CANCELADA", "Esta venda já foi cancelada.");
        if (venda.getClienteId() != null) clientes.bloquear(venda.getClienteId());
        var linhas = itens.findByVendaIdOrderById(id);
        var variacoes = estoque.bloquear(linhas.stream().map(ItemVenda::getVariacaoId).toList()).stream()
            .collect(Collectors.toMap(VariacaoProduto::getId, Function.identity()));
        caderneta.cancelarDebito(id);
        caderneta.estornarRecebimentosDaVenda(id, "Cancelamento da venda nº " + id);
        for (ItemVenda i : linhas) estoque.estornarVenda(variacoes.get(i.getVariacaoId()), i.getQuantidade(), i.getId(), id);
        venda.cancelar(motivo.strip(), usuario.id(), agora.dataHora());
        auditoria.registrar("VENDA_CANCELADA", "VENDA", id, "total " + venda.getTotal());
    }

    /** Fiado ou crediário: no máximo um dos dois por venda, sempre com cliente. */
    private static NovoPagamento localizarCredito(NovaVenda r, LocalDateTime quando) {
        var creditos = r.pagamentos().stream().filter(p -> p.forma().isCredito()).toList();
        if (creditos.size() > 1) throw ApiException.regra("PAGAMENTO_REPETIDO", "Use fiado ou crediário uma única vez na venda.");
        NovoPagamento credito = creditos.isEmpty() ? null : creditos.getFirst();
        boolean fiado = credito != null && credito.forma() == FormaPagamento.FIADO;
        boolean crediario = credito != null && credito.forma() == FormaPagamento.CREDIARIO;
        if (!fiado && r.vencimentoFiado() != null) throw ApiException.regra("VENCIMENTO_INVALIDO", "O vencimento só se aplica a vendas fiado.");
        if (!crediario && r.parcelamento() != null) throw ApiException.regra("PARCELAMENTO_INVALIDO", "O parcelamento só se aplica a vendas parceladas.");
        if (credito == null) return null;
        if (r.clienteId() == null) {
            throw ApiException.regra("CLIENTE_OBRIGATORIO", fiado ? "Selecione o cliente para vender fiado." : "Selecione o cliente para vender parcelado.");
        }
        if (fiado) {
            Datas.exigirValida(r.vencimentoFiado());
            if (r.vencimentoFiado() != null && r.vencimentoFiado().isBefore(quando.toLocalDate())) {
                throw ApiException.regra("VENCIMENTO_INVALIDO", "O vencimento não pode ser anterior à data da venda.");
            }
        } else {
            if (r.parcelamento() == null) throw ApiException.regra("PARCELAMENTO_OBRIGATORIO", "Informe o número de parcelas e o primeiro vencimento.");
            Datas.exigirValida(r.parcelamento().primeiroVencimento());
            if (r.parcelamento().primeiroVencimento().isBefore(quando.toLocalDate())) {
                throw ApiException.regra("VENCIMENTO_INVALIDO", "O primeiro vencimento não pode ser anterior à data da venda.");
            }
            if (r.parcelamento().primeiroVencimento().isAfter(quando.toLocalDate().plusYears(1))) {
                throw ApiException.regra("VENCIMENTO_INVALIDO", "O primeiro vencimento deve ser em até 1 ano.");
            }
        }
        return credito;
    }

    private static List<Parcelas.Parcela> gerarParcelas(NovoPagamento credito, Parcelamento p) {
        BigDecimal valor = Moeda.de(credito.valor());
        if (valor.compareTo(BigDecimal.valueOf(p.quantidade(), 2)) < 0) {
            throw ApiException.regra("PARCELAMENTO_INVALIDO", "Cada parcela precisa ser de pelo menos R$ 0,01.");
        }
        return Parcelas.gerar(valor, p.quantidade(), p.primeiroVencimento());
    }

    /** Limite do cadastro do cliente: o que já deve + o novo fiado/crediário não pode ultrapassá-lo (cliente já bloqueado). */
    private void exigirLimite(long clienteId, BigDecimal novo) {
        BigDecimal limite = clientes.bloquear(clienteId).getLimiteFiado();
        if (limite == null) return;
        BigDecimal devendo = caderneta.saldoEmAberto(clienteId);
        if (devendo.add(novo).compareTo(limite) > 0) {
            BigDecimal disponivel = limite.subtract(devendo).max(Moeda.ZERO);
            throw ApiException.regra("LIMITE_FIADO_EXCEDIDO", "Limite de fiado do cliente: R$ " + br(limite) + ". Já deve R$ " + br(devendo)
                + "; disponível: R$ " + br(disponivel) + ".");
        }
    }

    /** O valor entregue só existe com pagamento em dinheiro e precisa cobrir essa parte. */
    private static BigDecimal validarEntregue(NovaVenda r) {
        if (r.valorEntregue() == null) return null;
        BigDecimal entregue = Moeda.de(r.valorEntregue());
        BigDecimal emDinheiro = r.pagamentos().stream().filter(p -> p.forma() == FormaPagamento.DINHEIRO).map(p -> Moeda.de(p.valor()))
            .reduce(Moeda.ZERO, BigDecimal::add);
        if (emDinheiro.signum() == 0) throw ApiException.regra("VALOR_ENTREGUE_INVALIDO", "O valor entregue só se aplica a pagamento em dinheiro.");
        if (entregue.compareTo(emDinheiro) < 0) {
            throw ApiException.regra("VALOR_ENTREGUE_INVALIDO", "O valor entregue (R$ " + br(entregue) + ") é menor que a parte em dinheiro (R$ " + br(emDinheiro) + ").");
        }
        if (entregue.subtract(emDinheiro).compareTo(TROCO_MAXIMO) > 0) {
            throw ApiException.regra("VALOR_ENTREGUE_INVALIDO", "Troco acima de R$ " + br(TROCO_MAXIMO) + ": confira o valor entregue.");
        }
        return entregue;
    }

    private static final BigDecimal TROCO_MAXIMO = new BigDecimal("2000.00");

    private static void exigirItensDistintos(List<NovoItem> itens) {
        var vistos = new HashMap<Long, Boolean>();
        for (NovoItem i : itens) {
            if (vistos.put(i.variacaoId(), true) != null) throw ApiException.regra("ITEM_REPETIDO", "O mesmo produto aparece mais de uma vez. Some as quantidades.");
        }
    }

    /** Venda atrasada (fila offline): vale o preço que o caixa viu e cobrou, mesmo que a tabela tenha mudado (registrado como alteração). */
    private static ItemVenda criarItem(VariacaoProduto v, NovoItem i, boolean atrasada) {
        if (!v.isVendavel()) throw ApiException.regra("PRODUTO_INATIVO", v.getProduto().getNome() + " está inativo e não pode ser vendido.");
        BigDecimal cobrado = i.isBonificacao() ? BigDecimal.ZERO : i.precoUnitario() != null ? i.precoUnitario() : atrasada ? i.precoVisto() : null;
        if (i.isBonificacao() && Moeda.de(i.desconto()).signum() > 0) {
            throw ApiException.regra("DESCONTO_INVALIDO", v.getProduto().getNome() + " é bonificação: não há desconto a dar.");
        }
        if (!i.isBonificacao() && cobrado != null && cobrado.signum() == 0 && v.getPrecoVenda().signum() > 0) {
            throw ApiException.regra("PRECO_ZERO", "Para dar " + v.getProduto().getNome() + " sem cobrar, marque Bonificação.");
        }
        var item = new ItemVenda(v, i.quantidade(), Moeda.de(i.desconto()), cobrado == null ? null : Moeda.de(cobrado));
        if (item.getTotal().signum() < 0) throw ApiException.regra("DESCONTO_INVALIDO", "O desconto de " + item.getProdutoNome() + " é maior que o valor do item.");
        return item;
    }

    private static void exigirPagamentoExato(List<NovoPagamento> pagamentos, BigDecimal total) {
        if (pagamentos.stream().map(NovoPagamento::forma).distinct().count() < pagamentos.size()) {
            throw ApiException.regra("PAGAMENTO_REPETIDO", "Use cada forma de pagamento uma única vez (some os valores).");
        }
        BigDecimal pago = pagamentos.stream().map(p -> Moeda.de(p.valor())).reduce(Moeda.ZERO, BigDecimal::add);
        if (pago.compareTo(total) != 0) {
            throw ApiException.regra("PAGAMENTO_DIVERGENTE", "A soma dos pagamentos (R$ " + br(pago) + ") deve ser igual ao total da venda (R$ " + br(total) + ").");
        }
    }

    private static String br(BigDecimal v) { return v.toPlainString().replace('.', ','); }
}
