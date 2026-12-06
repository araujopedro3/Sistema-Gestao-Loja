package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class ProdutoApiTest extends ApiTestBase {

    private static final String CAMISETA = """
        {"nome":"Camiseta básica","possuiVariacoes":true,"variacoes":[
          {"sku":"CAM-P-PR","tamanho":"P","cor":"Preta","custo":20.00,"precoVenda":59.90,"estoqueMinimo":1,"estoqueInicial":3},
          {"sku":"CAM-M-PR","tamanho":"M","cor":"Preta","custo":20.00,"precoVenda":59.90,"estoqueMinimo":1,"estoqueInicial":5}]}""";

    @Test
    void criaProdutoComVariacoesDeEstoqueIndependente() {
        var p = postar("/api/produtos", CAMISETA).criado().corpo();
        assertThat(p.path("variacoes")).hasSize(2);
        long pp = p.at("/variacoes/0/id").asLong();
        long m = p.at("/variacoes/1/id").asLong();
        vender(pp, 2, null, pag("PIX", "119.80")).criado();
        assertThat(estoqueDe(pp)).isEqualTo(1);
        assertThat(estoqueDe(m)).isEqualTo(5);
        conferirInvariantes();
    }

    @Test
    void estoqueInicialGeraMovimentacaoDeEntrada() {
        long v = produtoSimples("Cinto", "10", "30", 4);
        var mov = get("/api/estoque/movimentacoes?variacaoId=" + v).ok().corpo().path("itens");
        assertThat(mov).hasSize(1);
        assertThat(mov.at("/0/tipo").asText()).isEqualTo("ENTRADA");
        assertThat(mov.at("/0/quantidade").asInt()).isEqualTo(4);
        assertThat(mov.at("/0/motivo").asText()).isNotBlank();
    }

    @Test
    void geraSkuQuandoNaoInformado() {
        var p = postar("/api/produtos", "{\"nome\":\"Boné\",\"possuiVariacoes\":false,\"variacoes\":[{\"custo\":10,\"precoVenda\":40}]}").criado().corpo();
        assertThat(p.at("/variacoes/0/sku").asText()).isNotBlank();
    }

    @Test
    void recusaSkuDuplicado() {
        postar("/api/produtos", CAMISETA).criado();
        postar("/api/produtos", """
            {"nome":"Outra","possuiVariacoes":false,"variacoes":[{"sku":"cam-p-pr","custo":1,"precoVenda":2}]}""").erro(409, "SKU_DUPLICADO");
    }

    @Test
    void recusaCombinacaoDeVariacaoDuplicada() {
        postar("/api/produtos", """
            {"nome":"X","possuiVariacoes":true,"variacoes":[
             {"tamanho":"P","cor":"Azul","custo":1,"precoVenda":2},{"tamanho":" p ","cor":"AZUL","custo":1,"precoVenda":2}]}""")
            .erro(422, "VARIACAO_DUPLICADA");
        assertThat(contar("produto")).isZero();
    }

    @Test
    void produtoSimplesTemExatamenteUmaVariacaoSemAtributos() {
        postar("/api/produtos", """
            {"nome":"X","possuiVariacoes":false,"variacoes":[{"custo":1,"precoVenda":2},{"custo":1,"precoVenda":2}]}""").erro(422, "PRODUTO_SIMPLES");
        postar("/api/produtos", """
            {"nome":"X","possuiVariacoes":false,"variacoes":[{"tamanho":"M","custo":1,"precoVenda":2}]}""").erro(422, "PRODUTO_SIMPLES");
    }

    @Test
    void variacaoDeProdutoComVariacoesExigeAlgumAtributo() {
        postar("/api/produtos", """
            {"nome":"X","possuiVariacoes":true,"variacoes":[{"custo":1,"precoVenda":2}]}""").erro(422, "VARIACAO_SEM_ATRIBUTO");
    }

    @Test
    void validaCamposObrigatoriosEValores() {
        var campos = postar("/api/produtos", """
            {"nome":" ","possuiVariacoes":false,"variacoes":[{"custo":-1,"precoVenda":10.999}]}""").erro(400, "VALIDACAO").corpo().path("campos");
        assertThat(campos.has("nome")).isTrue();
        assertThat(campos.has("variacoes[0].custo")).isTrue();
        assertThat(campos.has("variacoes[0].precoVenda")).isTrue();
    }

    @Test
    void adicionaEEditaVariacaoSemAlterarEstoque() {
        long id = postar("/api/produtos", CAMISETA).criado().id();
        long v = postar("/api/produtos/" + id + "/variacoes", """
            {"sku":"CAM-G-PR","tamanho":"G","cor":"Preta","custo":21,"precoVenda":64.90,"estoqueInicial":2}""").criado().id();
        put("/api/variacoes/" + v, """
            {"sku":"CAM-G-PR","tamanho":"G","cor":"Preta","custo":22,"precoVenda":69.90,"estoqueMinimo":4,"ativo":true}""").ok();
        var salvo = get("/api/produtos/" + id).ok().corpo().at("/variacoes/2");
        valor(salvo.path("precoVenda"), "69.90");
        assertThat(salvo.path("estoqueAtual").asInt()).isEqualTo(2);
        postar("/api/produtos/" + id + "/variacoes", """
            {"tamanho":"g","cor":"preta","custo":21,"precoVenda":64.90}""").erro(422, "VARIACAO_DUPLICADA");
    }

    @Test
    void variacaoInativaNaoPodeSerVendida() {
        long v = produtoSimples("Meia", "2", "10", 5);
        String sku = jdbc.queryForObject("SELECT sku FROM variacao_produto WHERE id=?", String.class, v);
        put("/api/variacoes/" + v, "{\"sku\":\"%s\",\"custo\":2,\"precoVenda\":10,\"estoqueMinimo\":1,\"ativo\":false}".formatted(sku)).ok();
        vender(v, 1, null, pag("PIX", "10")).erro(422, "PRODUTO_INATIVO");
        assertThat(estoqueDe(v)).isEqualTo(5);
    }

    @Test
    void buscaPorNomeSkuCategoriaEMarca() {
        long cat = postar("/api/categorias", "{\"nome\":\"Camisetas\"}").criado().id();
        long marca = postar("/api/marcas", "{\"nome\":\"Hering\"}").criado().id();
        postar("/api/produtos", CAMISETA.replace("\"possuiVariacoes\"", "\"categoriaId\":%d,\"marcaId\":%d,\"possuiVariacoes\"".formatted(cat, marca))).criado();
        produtoSimples("Cinto", "10", "30", 4);
        assertThat(get("/api/produtos?busca=camis").ok().corpo().path("itens")).hasSize(1);
        assertThat(get("/api/produtos?busca=CAM-M").ok().corpo().path("itens")).hasSize(1);
        assertThat(get("/api/produtos?categoriaId=" + cat).ok().corpo().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/produtos?marcaId=" + marca).ok().corpo().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/produtos").ok().corpo().path("total").asInt()).isEqualTo(2);
        assertThat(get("/api/variacoes?busca=camiseta").ok().corpo()).hasSize(2);
        assertThat(get("/api/produtos?busca=_____").ok().corpo().path("total").asInt()).as("curinga é literal").isZero();
    }

    @Test
    void listaMostraValorEmMercadoriaELucroAoVenderTudo() {
        postar("/api/produtos", CAMISETA).criado(); // 3 + 5 peças, custo 20,00, preço 59,90
        var p = get("/api/produtos?busca=Camiseta").ok().corpo().at("/itens/0");
        valor(p.path("valorEstoque"), "160.00");
        valor(p.path("lucroPotencial"), "319.20");
    }

    @Test
    void categoriaDuplicadaERecusada() {
        postar("/api/categorias", "{\"nome\":\"Calças\"}").criado();
        postar("/api/categorias", "{\"nome\":\"calças\"}").erro(409, "NOME_DUPLICADO");
    }

    @Test
    void armazenaImagemReprocessadaERecusaArquivoFalso() throws Exception {
        produtoSimples("Cinto", "10", "30", 4);
        long id = jdbc.queryForObject("SELECT id FROM produto", Long.class);
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1600, 800, BufferedImage.TYPE_INT_ARGB), "png", out);
        var r = mvc.perform(multipart("/api/produtos/" + id + "/imagens").file(new MockMultipartFile("arquivo", "../../x.png", "image/png", out.toByteArray()))
                .session(sessao).with(csrf())).andExpect(status().isCreated()).andReturn();
        var img = json.readTree(r.getResponse().getContentAsString());
        assertThat(img.path("principal").asBoolean()).isTrue();
        String url = img.path("url").asText();
        var baixada = mvc.perform(MockMvcRequestBuilders.get(url).session(sessao)).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(baixada.getContentType()).isEqualTo("image/jpeg");
        assertThat(ImageIO.read(new ByteArrayInputStream(baixada.getContentAsByteArray())).getWidth()).isLessThanOrEqualTo(1200);
        mvc.perform(multipart("/api/produtos/" + id + "/imagens")
                .file(new MockMultipartFile("arquivo", "x.png", "image/png", "<script>alert(1)</script>".getBytes()))
                .session(sessao).with(csrf())).andExpect(status().isUnprocessableEntity());
        chamar(HttpMethod.DELETE, "/api/produtos/" + id + "/imagens/" + img.path("id").asLong(), null, null).deve(204);
        mvc.perform(MockMvcRequestBuilders.get(url).session(sessao)).andExpect(status().isNotFound());
    }
}
