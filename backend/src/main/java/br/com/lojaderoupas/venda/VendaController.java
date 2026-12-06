package br.com.lojaderoupas.venda;

import br.com.lojaderoupas.shared.MotivoRequest;
import br.com.lojaderoupas.shared.Pagina;
import br.com.lojaderoupas.venda.VendaDtos.NovaVenda;
import br.com.lojaderoupas.venda.VendaDtos.VendaDetalhe;
import br.com.lojaderoupas.venda.VendaDtos.VendaResumo;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vendas")
class VendaController {

    private final VendaService service;
    private final VendaConsultas consultas;

    VendaController(VendaService service, VendaConsultas consultas) {
        this.service = service;
        this.consultas = consultas;
    }

    @GetMapping
    Pagina<VendaResumo> listar(@RequestParam(required = false) LocalDate de, @RequestParam(required = false) LocalDate ate,
                               @RequestParam(required = false) String status, @RequestParam(required = false) Long clienteId,
                               @RequestParam(required = false) String busca,
                               @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        return consultas.listar(de, ate, status, clienteId, busca, pagina, tamanho);
    }

    @GetMapping("/{id}")
    VendaDetalhe obter(@PathVariable long id) { return consultas.obter(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    VendaDetalhe confirmar(@RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovaVenda r) {
        return consultas.obter(service.confirmar(chave, r));
    }

    @PostMapping("/{id}/cancelamento")
    VendaDetalhe cancelar(@PathVariable long id, @RequestHeader(value = "Idempotency-Key", required = false) String chave,
                          @Valid @RequestBody MotivoRequest r) {
        if (chave == null) service.cancelar(id, r.motivo());
        else service.cancelar(chave, id, r.motivo());
        return consultas.obter(id);
    }
}
