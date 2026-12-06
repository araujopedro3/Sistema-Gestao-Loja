package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.produto.ProdutoDtos.EditarProduto;
import br.com.lojaderoupas.produto.ProdutoDtos.EditarVariacao;
import br.com.lojaderoupas.produto.ProdutoDtos.ImagemResponse;
import br.com.lojaderoupas.produto.ProdutoDtos.NovaVariacao;
import br.com.lojaderoupas.produto.ProdutoDtos.NovoProduto;
import br.com.lojaderoupas.produto.ProdutoDtos.ProdutoResponse;
import br.com.lojaderoupas.produto.ProdutoDtos.ProdutoResumo;
import br.com.lojaderoupas.produto.ProdutoDtos.VariacaoResponse;
import br.com.lojaderoupas.produto.ProdutoDtos.VariacaoVendavel;
import br.com.lojaderoupas.shared.Pagina;
import jakarta.validation.Valid;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
class ProdutoController {

    private final ProdutoService service;
    private final ProdutoConsultas consultas;
    private final ImagemService imagens;

    ProdutoController(ProdutoService service, ProdutoConsultas consultas, ImagemService imagens) {
        this.service = service;
        this.consultas = consultas;
        this.imagens = imagens;
    }

    @GetMapping("/produtos")
    Pagina<ProdutoResumo> listar(@RequestParam(required = false) String busca, @RequestParam(required = false) Long categoriaId,
                                 @RequestParam(required = false) Long marcaId, @RequestParam(required = false) Boolean ativo,
                                 @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamanho) {
        return consultas.listar(busca, categoriaId, marcaId, ativo, pagina, tamanho);
    }

    @GetMapping("/produtos/{id}")
    ProdutoResponse obter(@PathVariable long id) { return service.obter(id); }

    @PostMapping("/produtos")
    @ResponseStatus(HttpStatus.CREATED)
    ProdutoResponse criar(@RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovoProduto r) { return service.criar(chave, r); }

    @PutMapping("/produtos/{id}")
    ProdutoResponse atualizar(@PathVariable long id, @Valid @RequestBody EditarProduto r) { return service.atualizar(id, r); }

    @PostMapping("/produtos/{id}/variacoes")
    @ResponseStatus(HttpStatus.CREATED)
    VariacaoResponse adicionarVariacao(@PathVariable long id, @RequestHeader("Idempotency-Key") String chave, @Valid @RequestBody NovaVariacao r) {
        return service.adicionarVariacao(chave, id, r);
    }

    @PutMapping("/variacoes/{id}")
    VariacaoResponse atualizarVariacao(@PathVariable long id, @Valid @RequestBody EditarVariacao r) { return service.atualizarVariacao(id, r); }

    @GetMapping("/variacoes")
    List<VariacaoVendavel> vendaveis(@RequestParam(required = false) String busca) { return consultas.vendaveis(busca); }

    @PostMapping("/produtos/{id}/imagens")
    @ResponseStatus(HttpStatus.CREATED)
    ImagemResponse enviarImagem(@PathVariable long id, @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return imagens.adicionar(id, arquivo.getBytes());
    }

    @PutMapping("/produtos/{id}/imagens/{imagemId}/principal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void definirPrincipal(@PathVariable long id, @PathVariable long imagemId) { imagens.definirPrincipal(id, imagemId); }

    @DeleteMapping("/produtos/{id}/imagens/{imagemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirImagem(@PathVariable long id, @PathVariable long imagemId) { imagens.excluir(id, imagemId); }

    @GetMapping("/imagens/{arquivo}")
    ResponseEntity<Resource> baixarImagem(@PathVariable String arquivo) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate()).body(imagens.ler(arquivo));
    }
}
