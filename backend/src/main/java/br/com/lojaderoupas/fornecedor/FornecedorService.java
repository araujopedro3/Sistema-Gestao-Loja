package br.com.lojaderoupas.fornecedor;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.HashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FornecedorService {

    public record FornecedorRequest(
        @NotBlank(message = "Informe o nome.") @Size(max = 160) String nome,
        @Size(max = 20, message = "Use até 20 caracteres.") String documento,
        @Size(max = 20, message = "Use até 20 caracteres.") String telefone,
        @Email(message = "E-mail inválido.") @Size(max = 160) String email,
        @Size(max = 1000, message = "Use até 1000 caracteres.") String observacoes,
        Boolean ativo) {}

    public record FornecedorResponse(long id, String nome, String documento, String telefone, String email, String observacoes, boolean ativo) {}

    private final FornecedorRepository fornecedores;
    private final Paginacao paginacao;
    private final AuditoriaService auditoria;
    private final Agora agora;

    FornecedorService(FornecedorRepository fornecedores, Paginacao paginacao, AuditoriaService auditoria, Agora agora) {
        this.fornecedores = fornecedores;
        this.paginacao = paginacao;
        this.auditoria = auditoria;
        this.agora = agora;
    }

    public Pagina<FornecedorResponse> listar(String busca, Boolean ativo, int pagina, int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("busca", Texto.contem(busca));
        p.put("ativo", ativo);
        return paginacao.buscar(FornecedorResponse.class, "f.id, f.nome, f.documento, f.telefone, f.email, f.observacoes, f.ativo",
            "FROM fornecedor f WHERE (:busca IS NULL OR f.nome LIKE :busca OR f.documento LIKE :busca) AND (:ativo IS NULL OR f.ativo = :ativo)",
            "f.nome, f.id", p, pagina, tamanho);
    }

    @Transactional
    public FornecedorResponse criar(FornecedorRequest r) {
        var f = new Fornecedor(agora.dataHora());
        aplicar(f, r);
        fornecedores.save(f);
        auditoria.registrar("FORNECEDOR_CRIADO", "FORNECEDOR", f.getId(), null);
        return resposta(f);
    }

    @Transactional
    public FornecedorResponse atualizar(long id, FornecedorRequest r) {
        Fornecedor f = buscar(id);
        aplicar(f, r);
        auditoria.registrar("FORNECEDOR_ATUALIZADO", "FORNECEDOR", id, null);
        return resposta(f);
    }

    public void exigirAtivo(long id) {
        if (!buscar(id).isAtivo()) throw ApiException.regra("FORNECEDOR_INATIVO", "O fornecedor selecionado está inativo.");
    }

    private Fornecedor buscar(long id) {
        return fornecedores.findById(id).orElseThrow(() -> ApiException.naoEncontrado("Fornecedor"));
    }

    private static void aplicar(Fornecedor f, FornecedorRequest r) {
        f.atualizar(r.nome().strip(), Texto.limpar(r.documento()), Texto.limpar(r.telefone()), Texto.limpar(r.email()),
            Texto.limpar(r.observacoes()), !Boolean.FALSE.equals(r.ativo()));
    }

    private static FornecedorResponse resposta(Fornecedor f) {
        return new FornecedorResponse(f.getId(), f.getNome(), f.getDocumento(), f.getTelefone(), f.getEmail(), f.getObservacoes(), f.isAtivo());
    }
}
