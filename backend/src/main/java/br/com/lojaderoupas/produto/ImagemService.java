package br.com.lojaderoupas.produto;

import br.com.lojaderoupas.produto.ProdutoDtos.ImagemResponse;
import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Fotos de produtos: decodifica, reduz e regrava como JPEG (descarta metadados e conteúdo estranho). */
@Service
class ImagemService {

    private static final Logger log = LoggerFactory.getLogger(ImagemService.class);
    private static final int LADO_MAXIMO = 1200;
    private static final long PIXELS_MAXIMOS = 25_000_000L;
    private static final int MAXIMO_POR_PRODUTO = 8;
    private static final Set<String> FORMATOS = Set.of("jpeg", "jpg", "png");
    private static final Pattern NOME = Pattern.compile("[0-9a-f-]{36}\\.jpg");

    private static final Semaphore DECODIFICACAO = new Semaphore(1);

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final AuditoriaService auditoria;
    private final Agora agora;
    private final Path pasta;

    ImagemService(JdbcClient jdbc, PlatformTransactionManager tm, AuditoriaService auditoria, Agora agora, @Value("${app.uploads.diretorio}") String diretorio) throws IOException {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(tm);
        this.auditoria = auditoria;
        this.agora = agora;
        this.pasta = Files.createDirectories(Path.of(diretorio)).toRealPath();
    }

    private record Linha(long id, String arquivo, boolean principal) {
        ImagemResponse resposta() { return new ImagemResponse(id, "/api/imagens/" + arquivo, principal); }
    }

    private List<Linha> linhas(long produtoId) {
        return jdbc.sql("SELECT id, arquivo, principal FROM imagem_produto WHERE produto_id = ? ORDER BY principal DESC, id")
            .param(produtoId).query(Linha.class).list();
    }

    List<ImagemResponse> listar(long produtoId) {
        return linhas(produtoId).stream().map(Linha::resposta).toList();
    }

    /** A decodificação (cara em memória) ocorre fora da transação e uma de cada vez. */
    public ImagemResponse adicionar(long produtoId, byte[] original) {
        byte[] jpeg;
        DECODIFICACAO.acquireUninterruptibly();
        try {
            jpeg = reprocessar(original);
        } finally {
            DECODIFICACAO.release();
        }
        return tx.execute(s -> gravar(produtoId, jpeg));
    }

    private ImagemResponse gravar(long produtoId, byte[] jpeg) {
        // Bloqueia o produto para que envios simultâneos não criem duas imagens principais.
        jdbc.sql("SELECT id FROM produto WHERE id = ? FOR UPDATE").param(produtoId).query(Long.class).optional()
            .orElseThrow(() -> ApiException.naoEncontrado("Produto"));
        var existentes = linhas(produtoId);
        if (existentes.size() >= MAXIMO_POR_PRODUTO) throw ApiException.regra("LIMITE_IMAGENS", "Cada produto pode ter até " + MAXIMO_POR_PRODUTO + " fotos.");
        String arquivo = UUID.randomUUID() + ".jpg";
        try {
            Files.write(pasta.resolve(arquivo), jpeg);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        aoTerminar(confirmada -> { if (!confirmada) apagar(arquivo); });
        jdbc.sql("INSERT INTO imagem_produto (produto_id, arquivo, principal, criado_em) VALUES (?, ?, ?, ?)")
            .params(produtoId, arquivo, existentes.isEmpty(), agora.dataHora()).update();
        auditoria.registrar("IMAGEM_ADICIONADA", "PRODUTO", produtoId, null);
        return linhas(produtoId).stream().filter(l -> l.arquivo().equals(arquivo)).findFirst().orElseThrow().resposta();
    }

    @Transactional
    public void definirPrincipal(long produtoId, long imagemId) {
        obter(produtoId, imagemId);
        jdbc.sql("UPDATE imagem_produto SET principal = (id = ?) WHERE produto_id = ?").params(imagemId, produtoId).update();
    }

    @Transactional
    public void excluir(long produtoId, long imagemId) {
        Linha l = obter(produtoId, imagemId);
        jdbc.sql("DELETE FROM imagem_produto WHERE id = ?").param(imagemId).update();
        if (l.principal()) {
            linhas(produtoId).stream().findFirst().ifPresent(outra -> definirPrincipal(produtoId, outra.id()));
        }
        auditoria.registrar("IMAGEM_REMOVIDA", "PRODUTO", produtoId, null);
        aoTerminar(confirmada -> { if (confirmada) apagar(l.arquivo()); });
    }

    Resource ler(String arquivo) {
        if (!NOME.matcher(arquivo).matches()) throw ApiException.naoEncontrado("Imagem");
        var r = new FileSystemResource(pasta.resolve(arquivo));
        if (!r.exists()) throw ApiException.naoEncontrado("Imagem");
        return r;
    }

    private Linha obter(long produtoId, long imagemId) {
        return linhas(produtoId).stream().filter(i -> i.id() == imagemId).findFirst().orElseThrow(() -> ApiException.naoEncontrado("Imagem"));
    }

    private void apagar(String arquivo) {
        try {
            Files.deleteIfExists(pasta.resolve(arquivo));
        } catch (IOException e) {
            log.warn("Não foi possível remover o arquivo de imagem {}", arquivo);
        }
    }

    private static void aoTerminar(java.util.function.Consumer<Boolean> acao) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) { acao.accept(status == STATUS_COMMITTED); }
        });
    }

    private static byte[] reprocessar(byte[] original) {
        try (var entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
            var leitores = ImageIO.getImageReaders(entrada);
            if (!leitores.hasNext()) throw imagemInvalida();
            var leitor = leitores.next();
            if (!FORMATOS.contains(leitor.getFormatName().toLowerCase(Locale.ROOT))) throw imagemInvalida();
            BufferedImage origem;
            try {
                leitor.setInput(entrada, true, true);
                if ((long) leitor.getWidth(0) * leitor.getHeight(0) > PIXELS_MAXIMOS) throw imagemInvalida();
                origem = leitor.read(0);
            } finally {
                leitor.dispose();
            }
            double escala = Math.min(1.0, (double) LADO_MAXIMO / Math.max(origem.getWidth(), origem.getHeight()));
            int l = Math.max(1, (int) Math.round(origem.getWidth() * escala));
            int a = Math.max(1, (int) Math.round(origem.getHeight() * escala));
            var destino = new BufferedImage(l, a, BufferedImage.TYPE_INT_RGB);
            var g = destino.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, l, a);
            g.drawImage(origem, 0, 0, l, a, null);
            g.dispose();
            var saida = new ByteArrayOutputStream();
            ImageIO.write(destino, "jpg", saida);
            return saida.toByteArray();
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw imagemInvalida();
        }
    }

    private static ApiException imagemInvalida() {
        return ApiException.regra("IMAGEM_INVALIDA", "Envie uma foto JPG ou PNG válida (até 25 megapixels).");
    }
}
