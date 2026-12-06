package br.com.lojaderoupas.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nome com que o sistema se apresenta (tela de entrada, aba do navegador e aplicativo instalado).
 * Vem da instalação (LOJA_NOME) e não do cadastro da loja, porque aparece antes do login e nos atalhos do Windows.
 */
@RestController
class IdentidadeController {

    static final MediaType MANIFESTO = MediaType.parseMediaType("application/manifest+json");

    private final String nome;

    IdentidadeController(@Value("${app.loja.nome}") String nome) {
        this.nome = nome == null || nome.isBlank() ? "Loja de Roupas" : nome.strip();
    }

    @GetMapping("/api/identidade")
    Map<String, String> identidade() {
        return Map.of("nome", nome);
    }

    @GetMapping("/manifest.webmanifest")
    ResponseEntity<Map<String, Object>> manifesto() {
        var m = new LinkedHashMap<String, Object>();
        m.put("name", nome);
        m.put("short_name", nome);
        m.put("description", "Caixa e gestão da loja de roupas");
        m.put("lang", "pt-BR");
        m.put("start_url", "/vendas/nova");
        m.put("scope", "/");
        m.put("display", "standalone");
        m.put("background_color", "#F4F6FA");
        m.put("theme_color", "#1B2845");
        m.put("icons", List.of(
            Map.of("src", "/icone-192.png", "sizes", "192x192", "type", "image/png"),
            Map.of("src", "/icone-512.png", "sizes", "512x512", "type", "image/png"),
            Map.of("src", "/icone-512-maskable.png", "sizes", "512x512", "type", "image/png", "purpose", "maskable"),
            Map.of("src", "/icone.svg", "sizes", "any", "type", "image/svg+xml")));
        return ResponseEntity.ok().contentType(MANIFESTO).cacheControl(CacheControl.noCache()).body(m);
    }
}
