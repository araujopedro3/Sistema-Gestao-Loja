package br.com.lojaderoupas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class AutenticacaoApiTest extends ApiTestBase {

    private String hashOriginal;

    @AfterEach
    void restaurarSenha() {
        if (hashOriginal != null) jdbc.update("UPDATE usuario SET senha_hash = ?", hashOriginal);
    }

    private MockHttpServletRequestBuilder login(String email, String senha, String ip) {
        return post("/api/auth/login").with(csrf()).with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/me", "/api/produtos", "/api/variacoes", "/api/categorias", "/api/marcas", "/api/estoque",
        "/api/estoque/movimentacoes", "/api/clientes", "/api/fornecedores", "/api/vendas", "/api/caderneta", "/api/contas-pagar",
        "/api/recebimentos", "/api/fluxo-caixa", "/api/dashboard", "/api/relatorios/vendas", "/api/configuracoes/loja",
        "/api/auditoria", "/api/imagens/x.jpg", "/api/rota-inexistente"})
    void endpointsExigemAutenticacao(String url) throws Exception {
        mvc.perform(MockMvcRequestBuilders.get(url)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NAO_AUTENTICADO"));
    }

    @Test
    void nomeDaLojaEManifestoSaoPublicosEUsamONomeDaInstalacao() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/identidade")).andExpect(status().isOk())
            .andExpect(jsonPath("$.nome").value("Loja Teste")).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(MockMvcRequestBuilders.get("/manifest.webmanifest")).andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("application/manifest+json"))
            .andExpect(jsonPath("$.name").value("Loja Teste")).andExpect(jsonPath("$.short_name").value("Loja Teste"))
            .andExpect(jsonPath("$.start_url").value("/vendas/nova")).andExpect(jsonPath("$.icons.length()").value(4));
    }

    @Test
    void senhaErradaEUsuarioInexistenteRecebemAMesmaResposta() throws Exception {
        String a = mvc.perform(login(EMAIL, "errada", "10.0.0.1")).andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String b = mvc.perform(login("ninguem@x.com", "errada", "10.0.0.2")).andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(a).isEqualTo(b).contains("CREDENCIAIS_INVALIDAS");
    }

    @Test
    void loginDevolveUsuarioSemSenhaERenovaSessao() throws Exception {
        MockHttpSession anterior = new MockHttpSession();
        String idAnterior = anterior.getId();
        var r = mvc.perform(login(EMAIL, SENHA, "10.0.0.3").session(anterior)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL)).andReturn();
        assertThat(r.getResponse().getContentAsString()).doesNotContain("senha", "hash", "$2");
        assertThat(r.getRequest().getSession(false).getId()).isNotEqualTo(idAnterior);
    }

    @Test
    void senhaFicaArmazenadaComBcrypt() {
        assertThat(jdbc.queryForObject("SELECT senha_hash FROM usuario", String.class)).contains("$2").doesNotContain(SENHA);
    }

    @Test
    void bloqueiaAposTentativasSucessivas() throws Exception {
        for (int i = 0; i < 5; i++) mvc.perform(login(EMAIL, "errada", "10.0.0.9")).andExpect(status().isUnauthorized());
        mvc.perform(login(EMAIL, SENHA, "10.0.0.9")).andExpect(status().isTooManyRequests());
        mvc.perform(login(EMAIL, SENHA, "10.0.0.10")).andExpect(status().isOk());
    }

    @Test
    void escritaSemCsrfERecusada() throws Exception {
        mvc.perform(post("/api/categorias").session(sessao).contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"X\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(MockMvcRequestBuilders.put("/api/configuracoes/loja").session(sessao).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutEncerraSessao() throws Exception {
        mvc.perform(post("/api/auth/logout").session(sessao).with(csrf())).andExpect(status().isNoContent());
        assertThat(sessao.isInvalid()).isTrue();
    }

    @Test
    void trocaDeSenhaExigeSenhaAtualEEncerraOutrasSessoes() throws Exception {
        hashOriginal = jdbc.queryForObject("SELECT senha_hash FROM usuario", String.class);
        MockHttpSession outra = entrar(EMAIL, SENHA);
        postar("/api/auth/alterar-senha", "{\"senhaAtual\":\"errada\",\"novaSenha\":\"OutraSenha#22\"}").erro(422, "SENHA_INCORRETA");
        postar("/api/auth/alterar-senha", "{\"senhaAtual\":\"%s\",\"novaSenha\":\"curta\"}".formatted(SENHA)).erro(400, "VALIDACAO");
        postar("/api/auth/alterar-senha", "{\"senhaAtual\":\"%s\",\"novaSenha\":\"OutraSenha#22\"}".formatted(SENHA)).deve(204);
        mvc.perform(MockMvcRequestBuilders.get("/api/auth/me").session(outra)).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.get("/api/auth/me").session(sessao)).andExpect(status().isOk());
        entrar(EMAIL, "OutraSenha#22");
    }

    @Test
    void corpoInvalidoNaoVazaDetalhes() {
        var r = postar("/api/categorias", "{nao-e-json").erro(400, "REQUISICAO_INVALIDA");
        assertThat(r.corpo().toString()).doesNotContain("jackson", "Exception", "trace");
    }

    @Test
    void corpoGiganteERecusadoAntesDeProcessar() throws Exception {
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"a@x.com\",\"senha\":\"" + "x".repeat(300_000) + "\"}")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.codigo").value("REQUISICAO_INVALIDA"));
    }

    @Test
    void tentativasDeTrocaDeSenhaSaoLimitadasEAuditadas() {
        String errada = "{\"senhaAtual\":\"errada\",\"novaSenha\":\"OutraSenha#22\"}";
        for (int i = 0; i < 5; i++) postar("/api/auth/alterar-senha", errada).erro(422, "SENHA_INCORRETA");
        postar("/api/auth/alterar-senha", errada).erro(429, "MUITAS_TENTATIVAS");
        assertThat(get("/api/auditoria?acao=SENHA_RECUSADA").ok().corpo().path("total").asInt()).isEqualTo(5);
        jdbc.update("DELETE FROM auditoria");
    }

    @Test
    void trocaDeSenhaRenovaASessaoAtual() {
        hashOriginal = jdbc.queryForObject("SELECT senha_hash FROM usuario", String.class);
        String antes = sessao.getId();
        postar("/api/auth/alterar-senha", "{\"senhaAtual\":\"%s\",\"novaSenha\":\"OutraSenha#22\"}".formatted(SENHA)).deve(204);
        assertThat(sessao.getId()).isNotEqualTo(antes);
        get("/api/auth/me").ok();
    }

    @Test
    void cabecalhosDeSegurancaPresentes() throws Exception {
        var r = mvc.perform(MockMvcRequestBuilders.get("/api/auth/me").session(sessao)).andReturn().getResponse();
        assertThat(r.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(r.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(r.getHeader("Content-Security-Policy")).contains("default-src 'self'");
    }

    @Test
    void loginEAlteracoesSaoAuditados() {
        postar("/api/categorias", "{\"nome\":\"Vestidos\"}").criado();
        var itens = get("/api/auditoria").ok().corpo().path("itens");
        assertThat(itens.findValuesAsText("acao")).contains("LOGIN", "CATEGORIA_CRIADA");
    }
}
