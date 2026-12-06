package br.com.lojaderoupas.config;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SaudeController {

    private final JdbcTemplate jdbc;

    SaudeController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/api/saude")
    ResponseEntity<Map<String, String>> saude() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok(Map.of("status", "ok"));
        } catch (RuntimeException e) {
            return ResponseEntity.status(503).body(Map.of("status", "indisponivel"));
        }
    }
}
