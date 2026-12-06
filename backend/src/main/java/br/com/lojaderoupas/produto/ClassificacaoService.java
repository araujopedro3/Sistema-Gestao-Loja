package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categorias e marcas: cadastros idênticos (nome + situação). */
@Service
public class ClassificacaoService {

    public enum Tipo {
        CATEGORIA("categoria"), MARCA("marca");
        private final String tabela; // constante: nunca vem do usuário
        Tipo(String tabela) { this.tabela = tabela; }
    }

    public record Classificacao(long id, String nome, boolean ativo, long produtos) {}

    public record ClassificacaoRequest(@NotBlank(message = "Informe o nome.") @Size(max = 80, message = "Use até 80 caracteres.") String nome, Boolean ativo) {}

    private final JdbcClient jdbc;
    private final AuditoriaService auditoria;

    ClassificacaoService(JdbcClient jdbc, AuditoriaService auditoria) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
    }

    private static String select(Tipo t) {
        return "SELECT t.id, t.nome, t.ativo, (SELECT COUNT(*) FROM produto p WHERE p." + t.tabela + "_id = t.id) AS produtos FROM " + t.tabela + " t ";
    }

    public List<Classificacao> listar(Tipo t) {
        return jdbc.sql(select(t) + "ORDER BY t.nome").query(Classificacao.class).list();
    }

    public Classificacao obter(Tipo t, long id) {
        return jdbc.sql(select(t) + "WHERE t.id = ?").param(id).query(Classificacao.class).optional()
            .orElseThrow(() -> ApiException.naoEncontrado(t == Tipo.MARCA ? "Marca" : "Categoria"));
    }

    @Transactional
    public Classificacao criar(Tipo t, ClassificacaoRequest r) {
        var chave = new GeneratedKeyHolder();
        gravar(() -> jdbc.sql("INSERT INTO " + t.tabela + " (nome, ativo) VALUES (?, TRUE)").param(r.nome().strip()).update(chave, "id"));
        long id = chave.getKeyAs(java.math.BigInteger.class).longValue();
        auditoria.registrar(t + "_CRIADA", t.name(), id, null);
        return obter(t, id);
    }

    @Transactional
    public Classificacao atualizar(Tipo t, long id, ClassificacaoRequest r) {
        obter(t, id);
        gravar(() -> jdbc.sql("UPDATE " + t.tabela + " SET nome = ?, ativo = ? WHERE id = ?")
            .params(r.nome().strip(), !Boolean.FALSE.equals(r.ativo()), id).update());
        auditoria.registrar(t + "_ATUALIZADA", t.name(), id, null);
        return obter(t, id);
    }

    private static void gravar(Runnable acao) {
        try {
            acao.run();
        } catch (DuplicateKeyException e) {
            throw ApiException.conflito("NOME_DUPLICADO", "Já existe um cadastro com esse nome.");
        }
    }
}
