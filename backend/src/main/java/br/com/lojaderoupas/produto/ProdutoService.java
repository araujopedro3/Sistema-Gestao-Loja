package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.estoque.EstoqueService;
import br.com.lojaderoupas.loja.LojaService;
import br.com.lojaderoupas.produto.ProdutoDtos.EditarProduto;
import br.com.lojaderoupas.produto.ProdutoDtos.EditarVariacao;
import br.com.lojaderoupas.produto.ProdutoDtos.NovaVariacao;
import br.com.lojaderoupas.produto.ProdutoDtos.NovoProduto;
import br.com.lojaderoupas.produto.ProdutoDtos.ProdutoResponse;
import br.com.lojaderoupas.produto.ProdutoDtos.VariacaoResponse;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.Idempotencia;
import br.com.lojaderoupas.shared.Moeda;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProdutoService {

    private final ProdutoRepository produtos;
    private final VariacaoRepository variacoes;
    private final ImagemService imagens;
    private final EstoqueService estoque;
    private final ClassificacaoService classificacoes;
    private final LojaService loja;
    private final Idempotencia idempotencia;
    private final AuditoriaService auditoria;
    private final Agora agora;

    ProdutoService(ProdutoRepository produtos, VariacaoRepository variacoes, ImagemService imagens, EstoqueService estoque,
                   ClassificacaoService classificacoes, LojaService loja, Idempotencia idempotencia, AuditoriaService auditoria, Agora agora) {
        this.produtos = produtos;
        this.variacoes = variacoes;
        this.imagens = imagens;
        this.estoque = estoque;
        this.classificacoes = classificacoes;
        this.loja = loja;
        this.idempotencia = idempotencia;
        this.auditoria = auditoria;
        this.agora = agora;
    }

    @Transactional(readOnly = true)
    public ProdutoResponse obter(long id) {
        return resposta(buscar(id));
    }

    public ProdutoResponse criar(String chave, NovoProduto r) {
        return obter(idempotencia.executar(chave, "PRODUTO", r, () -> criar(r)));
    }

    private long criar(NovoProduto r) {
        validarEstrutura(r);
        validarClassificacao(r.categoriaId(), r.marcaId());
        var p = new Produto(r.possuiVariacoes(), agora.dataHora());
        p.atualizar(r.nome().strip(), Texto.limpar(r.descricao()), r.categoriaId(), r.marcaId(), true, agora.dataHora());
        produtos.save(p);
        int n = 1;
        for (NovaVariacao nova : r.variacoes()) salvarNova(p, nova, n++);
        auditoria.registrar("PRODUTO_CRIADO", "PRODUTO", p.getId(), r.variacoes().size() + " variação(ões)");
        return p.getId();
    }

    @Transactional
    public ProdutoResponse atualizar(long id, EditarProduto r) {
        Produto p = buscar(id);
        validarClassificacao(r.categoriaId(), r.marcaId());
        p.atualizar(r.nome().strip(), Texto.limpar(r.descricao()), r.categoriaId(), r.marcaId(), r.ativo(), agora.dataHora());
        auditoria.registrar("PRODUTO_ATUALIZADO", "PRODUTO", id, "ativo=" + r.ativo());
        return resposta(p);
    }

    private record Adicao(long produtoId, NovaVariacao dados) {}

    public VariacaoResponse adicionarVariacao(String chave, long produtoId, NovaVariacao r) {
        long id = idempotencia.executar(chave, "VARIACAO", new Adicao(produtoId, r), () -> adicionarVariacao(produtoId, r));
        return VariacaoResponse.de(variacoes.findById(id).orElseThrow());
    }

    private long adicionarVariacao(long produtoId, NovaVariacao r) {
        Produto p = buscar(produtoId);
        if (!p.isPossuiVariacoes()) throw ApiException.regra("PRODUTO_SIMPLES", "Produto simples não aceita variações adicionais.");
        var existentes = variacoes.findByProdutoIdOrderById(produtoId);
        validarCombinacao(existentes, null, r.tamanho(), r.cor(), r.modelo());
        VariacaoProduto v = salvarNova(p, r, existentes.size() + 1);
        auditoria.registrar("VARIACAO_CRIADA", "VARIACAO", v.getId(), "SKU " + v.getSku());
        return v.getId();
    }

    @Transactional
    public VariacaoResponse atualizarVariacao(long id, EditarVariacao r) {
        // Bloqueia a linha: a atualização não pode sobrescrever um saldo alterado por venda simultânea.
        VariacaoProduto v = variacoes.bloquear(List.of(id)).stream().findFirst().orElseThrow(() -> ApiException.naoEncontrado("Variação"));
        String sku = r.sku().strip();
        if (variacoes.existsBySkuAndIdNot(sku, id)) throw skuDuplicado(sku);
        if (v.getProduto().isPossuiVariacoes()) {
            validarCombinacao(variacoes.findByProdutoIdOrderById(v.getProduto().getId()), id, r.tamanho(), r.cor(), r.modelo());
        } else if (temAtributo(r.tamanho(), r.cor(), r.modelo())) {
            throw ApiException.regra("PRODUTO_SIMPLES", "Produto simples não possui tamanho, cor ou modelo.");
        }
        String antes = v.getCusto() + "/" + v.getPrecoVenda();
        v.atualizar(sku, Texto.limparOuVazio(r.tamanho()), Texto.limparOuVazio(r.cor()), Texto.limparOuVazio(r.modelo()),
            Moeda.de(r.custo()), Moeda.de(r.precoVenda()), r.estoqueMinimo(), r.ativo());
        auditoria.registrar("VARIACAO_ATUALIZADA", "VARIACAO", id,
            "custo/preço " + antes + " → " + v.getCusto() + "/" + v.getPrecoVenda() + "; ativo=" + r.ativo());
        return VariacaoResponse.de(v);
    }

    private VariacaoProduto salvarNova(Produto p, NovaVariacao r, int sequencia) {
        String sku = Texto.limpar(r.sku());
        if (sku == null) sku = gerarSku(p.getId(), sequencia);
        else if (variacoes.existsBySku(sku)) throw skuDuplicado(sku);
        int minimo = r.estoqueMinimo() != null ? r.estoqueMinimo() : loja.obter().estoqueMinimoPadrao();
        var v = new VariacaoProduto(p, agora.dataHora());
        v.atualizar(sku, Texto.limparOuVazio(r.tamanho()), Texto.limparOuVazio(r.cor()), Texto.limparOuVazio(r.modelo()),
            Moeda.de(r.custo()), Moeda.de(r.precoVenda()), minimo, true);
        variacoes.saveAndFlush(v);
        if (r.estoqueInicial() != null && r.estoqueInicial() > 0) estoque.entradaInicial(v, r.estoqueInicial());
        return v;
    }

    private String gerarSku(long produtoId, int sequencia) {
        for (int n = sequencia; ; n++) {
            String sku = "P%05d-%02d".formatted(produtoId, n);
            if (!variacoes.existsBySku(sku)) return sku;
        }
    }

    private void validarEstrutura(NovoProduto r) {
        if (!r.possuiVariacoes()) {
            if (r.variacoes().size() != 1 || r.variacoes().stream().anyMatch(v -> temAtributo(v.tamanho(), v.cor(), v.modelo()))) {
                throw ApiException.regra("PRODUTO_SIMPLES", "Produto simples possui um único item, sem tamanho, cor ou modelo.");
            }
            return;
        }
        var vistas = new java.util.HashSet<String>();
        for (NovaVariacao v : r.variacoes()) {
            exigirAtributo(v.tamanho(), v.cor(), v.modelo());
            if (!vistas.add(combinacao(v.tamanho(), v.cor(), v.modelo()))) throw variacaoDuplicada();
        }
    }

    private static void validarCombinacao(List<VariacaoProduto> existentes, Long ignorarId, String tamanho, String cor, String modelo) {
        exigirAtributo(tamanho, cor, modelo);
        String c = combinacao(tamanho, cor, modelo);
        boolean repetida = existentes.stream().filter(v -> !Objects.equals(v.getId(), ignorarId))
            .anyMatch(v -> combinacao(v.getTamanho(), v.getCor(), v.getModelo()).equals(c));
        if (repetida) throw variacaoDuplicada();
    }

    private static void exigirAtributo(String tamanho, String cor, String modelo) {
        if (!temAtributo(tamanho, cor, modelo)) throw ApiException.regra("VARIACAO_SEM_ATRIBUTO", "Informe tamanho, cor ou modelo em cada variação.");
    }

    private static boolean temAtributo(String... atributos) {
        for (String a : atributos) if (Texto.limpar(a) != null) return true;
        return false;
    }

    private static String combinacao(String tamanho, String cor, String modelo) {
        // Mesmo critério do banco (utf8mb4_0900_ai_ci): ignora maiúsculas e acentos.
        String c = Texto.limparOuVazio(tamanho) + "|" + Texto.limparOuVazio(cor) + "|" + Texto.limparOuVazio(modelo);
        return Normalizer.normalize(c, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private void validarClassificacao(Long categoriaId, Long marcaId) {
        if (categoriaId != null) classificacoes.obter(ClassificacaoService.Tipo.CATEGORIA, categoriaId);
        if (marcaId != null) classificacoes.obter(ClassificacaoService.Tipo.MARCA, marcaId);
    }

    private static ApiException variacaoDuplicada() {
        return ApiException.regra("VARIACAO_DUPLICADA", "Já existe uma variação com o mesmo tamanho, cor e modelo.");
    }

    private static ApiException skuDuplicado(String sku) {
        return ApiException.conflito("SKU_DUPLICADO", "O SKU " + sku + " já está em uso.");
    }

    private Produto buscar(long id) {
        return produtos.findById(id).orElseThrow(() -> ApiException.naoEncontrado("Produto"));
    }

    private ProdutoResponse resposta(Produto p) {
        return new ProdutoResponse(p.getId(), p.getNome(), p.getDescricao(), p.getCategoriaId(), p.getMarcaId(), p.isPossuiVariacoes(), p.isAtivo(),
            variacoes.findByProdutoIdOrderById(p.getId()).stream().map(VariacaoResponse::de).toList(), imagens.listar(p.getId()));
    }
}
