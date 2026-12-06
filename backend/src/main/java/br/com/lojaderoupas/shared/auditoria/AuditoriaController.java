package br.com.lojaderoupas.shared.auditoria;

import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.shared.Paginacao;
import br.com.lojaderoupas.shared.Texto;
import java.time.LocalDateTime;
import java.util.HashMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auditoria")
class AuditoriaController {

    record Item(long id, LocalDateTime dataHora, String usuario, String acao, String entidade, Long entidadeId, String detalhes, String ip) {}

    private final Paginacao paginacao;

    AuditoriaController(Paginacao paginacao) { this.paginacao = paginacao; }

    @GetMapping
    Pagina<Item> listar(@RequestParam(required = false) String acao, @RequestParam(defaultValue = "0") int pagina,
                        @RequestParam(defaultValue = "50") int tamanho) {
        var p = new HashMap<String, Object>();
        p.put("acao", Texto.limpar(acao));
        return paginacao.buscar(Item.class, "a.id, a.data_hora, u.nome AS usuario, a.acao, a.entidade, a.entidade_id, a.detalhes, a.ip",
            "FROM auditoria a LEFT JOIN usuario u ON u.id = a.usuario_id WHERE (:acao IS NULL OR a.acao = :acao)", "a.id DESC", p, pagina, tamanho);
    }
}
