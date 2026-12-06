package br.com.lojaderoupas.cliente;

import br.com.lojaderoupas.cliente.ClienteService.ClienteDetalhe;
import br.com.lojaderoupas.cliente.ClienteService.ClienteRequest;
import br.com.lojaderoupas.cliente.ClienteService.ClienteResumo;
import br.com.lojaderoupas.shared.Pagina;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clientes")
class ClienteController {

    private final ClienteService service;

    ClienteController(ClienteService service) { this.service = service; }

    @GetMapping
    Pagina<ClienteResumo> listar(@RequestParam(required = false) String busca, @RequestParam(required = false) Boolean ativo,
                                 @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        return service.listar(busca, ativo, pagina, tamanho);
    }

    @GetMapping("/{id}")
    ClienteDetalhe obter(@PathVariable long id) { return service.obter(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ClienteDetalhe criar(@Valid @RequestBody ClienteRequest r) { return service.obter(service.criar(r)); }

    @PutMapping("/{id}")
    ClienteDetalhe atualizar(@PathVariable long id, @Valid @RequestBody ClienteRequest r) {
        service.atualizar(id, r);
        return service.obter(id);
    }
}
