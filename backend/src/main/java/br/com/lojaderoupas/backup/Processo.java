package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Execução de programas externos com tempo limite e saída de erro resumida (sem segredos). */
final class Processo {

    record Resultado(int codigo, String saida, String erro) {
        boolean ok() { return codigo == 0; }
    }

    private Processo() {}

    static Resultado executar(List<String> comando, Duration limite, Path entrada, Path pastaTemporaria) {
        try {
            Files.createDirectories(pastaTemporaria);
            Path out = Files.createTempFile(pastaTemporaria, "saida", ".tmp");
            Path err = Files.createTempFile(pastaTemporaria, "erro", ".tmp");
            try {
                var pb = new ProcessBuilder(comando).redirectOutput(out.toFile()).redirectError(err.toFile());
                if (entrada != null) pb.redirectInput(entrada.toFile());
                Process p = pb.start();
                if (!p.waitFor(limite.toMillis(), TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly();
                    throw new BackupException("Tempo limite excedido ao executar " + Path.of(comando.getFirst()).getFileName() + ".");
                }
                return new Resultado(p.exitValue(), Files.readString(out, StandardCharsets.UTF_8), resumo(Files.readString(err, StandardCharsets.UTF_8)));
            } finally {
                Files.deleteIfExists(out);
                Files.deleteIfExists(err);
            }
        } catch (IOException e) {
            throw new BackupException("Não foi possível executar " + comando.getFirst() + ". Verifique se está instalado.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BackupException("Execução interrompida.");
        }
    }

    /** Últimas linhas da saída de erro, sem linhas que pareçam conter credenciais. */
    static String resumo(String erro) {
        var linhas = erro.lines().filter(l -> !l.isBlank())
            .map(l -> l.matches("(?i).*(token|secret|password|senha|authorization).*") ? "[linha omitida: possível credencial]" : l).toList();
        String t = String.join(" | ", linhas.subList(Math.max(0, linhas.size() - 4), linhas.size()));
        return t.length() > 600 ? t.substring(t.length() - 600) : t;
    }
}
