package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.produto.ClassificacaoService.Classificacao;
import br.com.lojaderoupas.produto.ClassificacaoService.ClassificacaoRequest;
import br.com.lojaderoupas.produto.ClassificacaoService.Tipo;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class ClassificacaoController {

    private final ClassificacaoService service;

    ClassificacaoController(ClassificacaoService service) { this.service = service; }

    @GetMapping("/categorias")
    List<Classificacao> categorias() { return service.listar(Tipo.CATEGORIA); }

    @PostMapping("/categorias")
    @ResponseStatus(HttpStatus.CREATED)
    Classificacao criarCategoria(@Valid @RequestBody ClassificacaoRequest r) { return service.criar(Tipo.CATEGORIA, r); }

    @PutMapping("/categorias/{id}")
    Classificacao atualizarCategoria(@PathVariable long id, @Valid @RequestBody ClassificacaoRequest r) { return service.atualizar(Tipo.CATEGORIA, id, r); }

    @GetMapping("/marcas")
    List<Classificacao> marcas() { return service.listar(Tipo.MARCA); }

    @PostMapping("/marcas")
    @ResponseStatus(HttpStatus.CREATED)
    Classificacao criarMarca(@Valid @RequestBody ClassificacaoRequest r) { return service.criar(Tipo.MARCA, r); }

    @PutMapping("/marcas/{id}")
    Classificacao atualizarMarca(@PathVariable long id, @Valid @RequestBody ClassificacaoRequest r) { return service.atualizar(Tipo.MARCA, id, r); }
}
