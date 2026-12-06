package br.com.lojaderoupas.cliente;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Dinheiro;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClienteService {

    public record ClienteRequest(
        @NotBlank(message = "Informe o nome.") @Size(max = 160) String nome,
        @Size(max = 14, message = "CPF inválido.") String cpf,
        @Size(max = 20, message = "Use até 20 caracteres.") String telefone,
        @Email(message = "E-mail inválido.") @Size(max = 160) String email,
        @Size(max = 255, message = "Use até 255 caracteres.") String endereco,
        @Size(max = 1000, message = "Use até 1000 caracteres.") String observacoes,
        @Dinheiro BigDecimal limiteFiado,
        Boolean ativo) {}

    public record ClienteResumo(long id, String nome, String telefone, boolean ativo, BigDecimal saldoDevedor, BigDecimal limiteFiado, LocalDateTime ultimaCompra) {}

    public record ClienteDetalhe(long id, String nome, String cpf, String telefone, String email, String endereco, String observacoes, boolean ativo,
                                 BigDecimal limiteFiado, BigDecimal saldoDevedor, BigDecimal totalComprado, long quantidadeCompras, LocalDateTime ultimaCompra) {}

    private static final String SALDO = "(SELECT COALESCE(SUM(cr.saldo), 0) FROM conta_receber cr WHERE cr.cliente_id = c.id AND cr.status = 'ABERTA') AS saldo_devedor";
    private static final String ULTIMA = "(SELECT MAX(v.data_venda) FROM venda v WHERE v.cliente_id = c.id AND v.status = 'CONFIRMADA') AS ultima_compra";

    private final ClienteRepository clientes;
    private final JdbcClient jdbc;
    private final Paginacao paginacao;
    private final AuditoriaService auditoria;
    private final Agora agora;

    ClienteService(ClienteRepository clientes, JdbcClient jdbc, Paginacao paginacao, AuditoriaService auditoria, Agora agora) {
        this.clientes = clientes;
        this.jdbc = jdbc;
        this.paginacao = paginacao;
        this.auditoria = auditoria;
        this.agora = agora;
    }

    public Pagina<ClienteResumo> listar(String busca, Boolean ativo, int pagina, int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("busca", Texto.contem(busca));
        p.put("digitos", Texto.contemDigitos(busca));
        p.put("ativo", ativo);
        return paginacao.buscar(ClienteResumo.class, "c.id, c.nome, c.telefone, c.ativo, " + SALDO + ", c.limite_fiado, " + ULTIMA, """
            FROM cliente c WHERE (:busca IS NULL OR c.nome LIKE :busca
                OR (:digitos IS NOT NULL AND (c.cpf LIKE :digitos OR REGEXP_REPLACE(c.telefone, '[^0-9]', '') LIKE :digitos)))
              AND (:ativo IS NULL OR c.ativo = :ativo)""", "c.nome, c.id", p, pagina, tamanho);
    }

    public ClienteDetalhe obter(long id) {
        return jdbc.sql("SELECT c.id, c.nome, c.cpf, c.telefone, c.email, c.endereco, c.observacoes, c.ativo, c.limite_fiado, " + SALDO + ", " + ULTIMA + """
            , (SELECT COALESCE(SUM(v.total), 0) FROM venda v WHERE v.cliente_id = c.id AND v.status = 'CONFIRMADA') AS total_comprado,
            (SELECT COUNT(*) FROM venda v WHERE v.cliente_id = c.id AND v.status = 'CONFIRMADA') AS quantidade_compras
            FROM cliente c WHERE c.id = ?""").param(id).query(ClienteDetalhe.class).optional().orElseThrow(() -> ApiException.naoEncontrado("Cliente"));
    }

    @Transactional
    public long criar(ClienteRequest r) {
        var c = new Cliente(agora.dataHora());
        aplicar(c, r);
        clientes.save(c);
        auditoria.registrar("CLIENTE_CRIADO", "CLIENTE", c.getId(), null);
        return c.getId();
    }

    @Transactional
    public void atualizar(long id, ClienteRequest r) {
        Cliente c = clientes.findById(id).orElseThrow(() -> ApiException.naoEncontrado("Cliente"));
        aplicar(c, r);
        auditoria.registrar("CLIENTE_ATUALIZADO", "CLIENTE", id, "ativo=" + c.isAtivo() + " limite=" + (c.getLimiteFiado() == null ? "sem" : c.getLimiteFiado()));
    }

    /** Serializa as operações financeiras do cliente até o fim da transação. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Cliente bloquear(long id) {
        return clientes.bloquear(id).orElseThrow(() -> ApiException.naoEncontrado("Cliente"));
    }

    private void aplicar(Cliente c, ClienteRequest r) {
        String cpf = Texto.somenteDigitos(r.cpf());
        if (cpf.isEmpty()) {
            cpf = null;
        } else {
            if (!Cpf.valido(cpf)) throw ApiException.regra("CPF_INVALIDO", "O CPF informado não é válido.");
            boolean emUso = clientes.findByCpf(cpf).filter(o -> !o.getId().equals(c.getId())).isPresent();
            if (emUso) throw ApiException.conflito("CPF_DUPLICADO", "Já existe um cliente com este CPF.");
        }
        c.atualizar(r.nome().strip(), cpf, Texto.limpar(r.telefone()), Texto.limpar(r.email()), Texto.limpar(r.endereco()),
            Texto.limpar(r.observacoes()), r.limiteFiado() == null ? null : Moeda.de(r.limiteFiado()), !Boolean.FALSE.equals(r.ativo()));
    }
}
