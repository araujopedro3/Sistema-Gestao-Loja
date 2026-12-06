package br.com.lojaderoupas.backup;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mostra ao administrador, no próprio sistema, o resultado do último backup externo (somente leitura). */
@RestController
class EstadoBackupController {

    static final long HORAS_PARA_ATRASO = 36;

    record EstadoBackup(boolean configurado, boolean alerta, String situacao, String mensagem, String ultimaExecucao,
                        String ultimoSucesso, String arquivo, Long horasDesdeUltimoSucesso) {}

    private final String arquivo;
    private final Clock relogio;
    private final ObjectMapper json = new ObjectMapper();

    EstadoBackupController(@Value("${app.backup.estado-arquivo:}") String arquivo, Clock relogio) {
        this.arquivo = arquivo;
        this.relogio = relogio;
    }

    @GetMapping("/api/backup/estado")
    EstadoBackup estado() {
        if (arquivo.isBlank()) return new EstadoBackup(false, false, "NAO_CONFIGURADO", "O backup externo não está configurado neste ambiente.", null, null, null, null);
        Path p = Path.of(arquivo);
        if (!Files.exists(p)) return new EstadoBackup(true, true, "SEM_BACKUP", "Nenhum backup foi concluído ainda.", null, null, null, null);
        try {
            JsonNode n = json.readTree(p.toFile());
            JsonNode ultima = n.path("ultimaExecucao");
            JsonNode sucesso = n.path("ultimoSucesso");
            String fimSucesso = sucesso.path("fim").asText(null);
            Long horas = fimSucesso == null ? null : Duration.between(OffsetDateTime.parse(fimSucesso), OffsetDateTime.now(relogio)).toHours();
            boolean falhou = !ultima.path("sucesso").asBoolean(false);
            String situacao = falhou ? "FALHA" : horas == null || horas > HORAS_PARA_ATRASO ? "ATRASADO" : "OK";
            String mensagem = switch (situacao) {
                case "FALHA" -> "O último backup falhou (" + ultima.path("etapaComFalha").asText("?") + "): " + ultima.path("mensagem").asText("");
                case "ATRASADO" -> "O último backup concluído tem mais de " + HORAS_PARA_ATRASO + " horas.";
                default -> "Backup em dia.";
            };
            return new EstadoBackup(true, !situacao.equals("OK"), situacao, mensagem, ultima.path("fim").asText(null), fimSucesso,
                sucesso.path("arquivo").asText(null), horas);
        } catch (IOException | DateTimeParseException e) {
            return new EstadoBackup(true, true, "ILEGIVEL", "Não foi possível ler o estado do backup.", null, null, null, null);
        }
    }
}
