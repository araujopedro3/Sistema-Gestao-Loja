package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.financeiro.CadernetaDtos.Devedor;
import br.com.lojaderoupas.financeiro.CadernetaDtos.Extrato;
import br.com.lojaderoupas.financeiro.CadernetaDtos.NovoRecebimento;
import br.com.lojaderoupas.financeiro.CadernetaDtos.NovoVencimento;
import br.com.lojaderoupas.financeiro.CadernetaDtos.ReciboResponse;
import br.com.lojaderoupas.shared.MotivoRequest;
import br.com.lojaderoupas.shared.Pagina;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/caderneta")
class CadernetaController {

    private final CadernetaService service;
    private final CadernetaConsultas consultas;

    CadernetaController(CadernetaService service, CadernetaConsultas consultas) {
        this.service = service;
        this.consultas = consultas;
    }

    @GetMapping
    Pagina<Devedor> listar(@RequestParam(required = false) String busca, @RequestParam(defaultValue = "false") boolean todos,
                           @RequestParam(defaultValue = "false") boolean somenteVencidos,
                           @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        return consultas.listar(busca, todos, somenteVencidos, pagina, tamanho);
    }

    @GetMapping("/clientes/{id}")
    Extrato extrato(@PathVariable long id) { return consultas.extrato(id); }

    @PostMapping("/clientes/{id}/recebimentos")
    @ResponseStatus(HttpStatus.CREATED)
    ReciboResponse receber(@PathVariable long id, @RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovoRecebimento r) {
        return consultas.recibo(service.receber(chave, id, r));
    }

    @PostMapping("/recebimentos/{id}/estorno")
    ReciboResponse estornar(@PathVariable long id, @Valid @RequestBody MotivoRequest r) { return consultas.recibo(service.estornar(id, r.motivo())); }

    @PostMapping("/contas/{id}/nao-recebido")
    Extrato marcarNaoRecebido(@PathVariable long id) { return consultas.extrato(service.marcarNaoRecebido(id)); }

    @PutMapping("/contas/{id}/vencimento")
    Extrato definirVencimento(@PathVariable long id, @RequestBody NovoVencimento r) {
        return consultas.extrato(service.definirVencimento(id, r.vencimento()));
    }
}
