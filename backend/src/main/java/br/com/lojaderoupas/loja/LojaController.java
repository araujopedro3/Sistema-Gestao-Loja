package br.com.lojaderoupas.loja;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/configuracoes/loja")
class LojaController {

    private final LojaService service;

    LojaController(LojaService service) { this.service = service; }

    @GetMapping
    LojaService.LojaResponse obter() { return service.obter(); }

    @PutMapping
    LojaService.LojaResponse atualizar(@Valid @RequestBody LojaService.LojaRequest r) { return service.atualizar(r); }
}
