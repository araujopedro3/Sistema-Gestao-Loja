package br.com.lojaderoupas.fornecedor;

import br.com.lojaderoupas.fornecedor.FornecedorService.FornecedorRequest;
import br.com.lojaderoupas.fornecedor.FornecedorService.FornecedorResponse;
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
@RequestMapping("/api/fornecedores")
class FornecedorController {

    private final FornecedorService service;

    FornecedorController(FornecedorService service) { this.service = service; }

    @GetMapping
    Pagina<FornecedorResponse> listar(@RequestParam(required = false) String busca, @RequestParam(required = false) Boolean ativo,
                                      @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        return service.listar(busca, ativo, pagina, tamanho);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    FornecedorResponse criar(@Valid @RequestBody FornecedorRequest r) { return service.criar(r); }

    @PutMapping("/{id}")
    FornecedorResponse atualizar(@PathVariable long id, @Valid @RequestBody FornecedorRequest r) { return service.atualizar(id, r); }
}
