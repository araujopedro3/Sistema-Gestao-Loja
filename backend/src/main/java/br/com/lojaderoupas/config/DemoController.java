package br.com.lojaderoupas.config;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Informa se o botão "dados de exemplo" pode aparecer. Ligado só no ambiente de desenvolvimento
 * (APP_DEMO_HABILITADO=true no scripts/iniciar-dev.ps1); desligado na instalação da loja e em produção.
 */
@RestController
class DemoController {

    private final boolean habilitado;

    DemoController(@Value("${app.demo.habilitado:false}") boolean habilitado, Environment ambiente) {
        if (habilitado && ambiente.matchesProfiles("prod", "loja")) {
            throw new IllegalStateException("APP_DEMO_HABILITADO não pode ser usado na instalação da loja nem em produção.");
        }
        this.habilitado = habilitado;
    }

    @GetMapping("/api/demo")
    Map<String, Boolean> estado() { return Map.of("habilitado", habilitado); }
}
