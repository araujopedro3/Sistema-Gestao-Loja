package br.com.lojaderoupas.backup;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Registro estruturado (uma linha JSON por evento, por mês), estado da última execução (lido pelo sistema
 * para avisar o administrador) e alerta opcional por webhook. Nunca recebe senhas, tokens nem a chave.
 */
class Registro {

    private final Path pasta;
    private final Clock relogio;
    private final String alertaUrl;
    private final String alertaNome;
    private final ObjectMapper json = new ObjectMapper();
    final String execucao = UUID.randomUUID().toString().substring(0, 8);

    Registro(ConfigBackup cfg, Clock relogio) {
        this.pasta = cfg.registros();
        this.relogio = relogio;
        this.alertaUrl = cfg.alertaUrl();
        this.alertaNome = cfg.alertaNome();
    }

    String agora() { return OffsetDateTime.now(relogio).withNano(0).toString(); }

    Path estadoArquivo() { return pasta.resolve("estado.json"); }

    synchronized void evento(String etapa, boolean ok, Map<String, ?> detalhes) {
        ObjectNode n = json.createObjectNode();
        n.put("dataHora", agora()).put("execucao", execucao).put("etapa", etapa).put("resultado", ok ? "OK" : "FALHA");
        detalhes.forEach((k, v) -> n.putPOJO(k, v));
        try {
            Files.createDirectories(pasta);
            Files.writeString(pasta.resolve("backup-" + agora().substring(0, 7) + ".jsonl"), json.writeValueAsString(n) + "\n",
                StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("Aviso: não foi possível gravar o registro de backup: " + e.getMessage());
        }
        System.out.println(agora() + " [" + (ok ? "OK" : "FALHA") + "] " + etapa + (detalhes.isEmpty() ? "" : " " + detalhes));
    }

    /** Estado consultado pela tela do sistema. Escrita atômica: nunca fica pela metade. */
    synchronized void estado(Map<String, Object> ultimaExecucao, boolean sucesso) {
        try {
            Files.createDirectories(pasta);
            ObjectNode atual = Files.exists(estadoArquivo()) ? (ObjectNode) json.readTree(estadoArquivo().toFile()) : json.createObjectNode();
            atual.putPOJO("ultimaExecucao", ultimaExecucao);
            if (sucesso) atual.putPOJO("ultimoSucesso", ultimaExecucao);
            Path tmp = pasta.resolve("estado.json.tmp");
            json.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), atual);
            Files.move(tmp, estadoArquivo(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("Aviso: não foi possível gravar o estado do backup: " + e.getMessage());
        }
    }

    /** Alerta externo opcional (ex.: webhook de chat). Falha no alerta não altera o resultado do backup. */
    void alertar(String evento, String mensagem) {
        if (alertaUrl.isBlank()) return;
        try {
            var corpo = new LinkedHashMap<String, Object>();
            corpo.put("sistema", "loja-roupas");
            corpo.put("evento", evento);
            corpo.put("mensagem", mensagem);
            corpo.put("text", "[" + alertaNome + "] " + mensagem);
            corpo.put("dataHora", agora());
            var req = HttpRequest.newBuilder(URI.create(alertaUrl)).timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(corpo))).build();
            int status = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
            evento("alerta", status < 300, Map.of("evento", evento, "status", status));
        } catch (Exception e) {
            evento("alerta", false, Map.of("evento", evento, "erro", e.getClass().getSimpleName()));
        }
    }
}
