package br.com.lojaderoupas.loja;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LojaService {

    public record LojaRequest(
        @NotBlank(message = "Informe o nome da loja.") @Size(max = 120) String nome,
        @Size(max = 20) String documento,
        @Size(max = 20) String telefone,
        @Email(message = "E-mail inválido.") @Size(max = 160) String email,
        @Size(max = 255) String endereco,
        @Min(value = 0, message = "Não pode ser negativo.") @Max(10000) int estoqueMinimoPadrao) {}

    public record LojaResponse(String nome, String documento, String telefone, String email, String endereco, int estoqueMinimoPadrao) {}

    private final LojaRepository lojas;
    private final AuditoriaService auditoria;
    private final Agora agora;

    LojaService(LojaRepository lojas, AuditoriaService auditoria, Agora agora) {
        this.lojas = lojas;
        this.auditoria = auditoria;
        this.agora = agora;
    }

    @Transactional(readOnly = true)
    public LojaResponse obter() {
        return resposta(lojas.findById(Loja.ID).orElseThrow());
    }

    @Transactional
    public LojaResponse atualizar(LojaRequest r) {
        Loja l = lojas.findById(Loja.ID).orElseThrow();
        l.atualizar(r.nome().strip(), Texto.limpar(r.documento()), Texto.limpar(r.telefone()), Texto.limpar(r.email()),
            Texto.limpar(r.endereco()), r.estoqueMinimoPadrao(), agora.dataHora());
        auditoria.registrar("LOJA_ATUALIZADA", "LOJA", Loja.ID, null);
        return resposta(l);
    }

    private static LojaResponse resposta(Loja l) {
        return new LojaResponse(l.getNome(), l.getDocumento(), l.getTelefone(), l.getEmail(), l.getEndereco(), l.getEstoqueMinimoPadrao());
    }
}
