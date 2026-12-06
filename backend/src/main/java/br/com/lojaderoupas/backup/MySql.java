package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exportação e importação com as ferramentas oficiais do MySQL (mysqldump e mysql). */
class MySql {

    private final ConfigBackup cfg;

    MySql(ConfigBackup cfg) { this.cfg = cfg; }

    private String programa(String nome) {
        if (cfg.mysqlBin() == null) return nome;
        Path exe = cfg.mysqlBin().resolve(nome + (System.getProperty("os.name").startsWith("Windows") ? ".exe" : ""));
        return exe.toString();
    }

    /** A senha vai num arquivo de opções temporário e restrito: nunca na linha de comando nem em logs. */
    private <T> T comOpcoes(boolean admin, java.util.function.Function<Path, T> acao) {
        String usuario = admin ? cfg.adminUsuario() : cfg.bancoUsuario();
        String senha = admin ? cfg.adminSenha() : cfg.bancoSenha();
        if (admin && !cfg.temAdmin()) throw new BackupException("Esta operação exige banco.admin.usuario configurado.");
        Path opcoes;
        try {
            opcoes = Permissoes.arquivoPrivado(cfg.trabalho().resolve("tmp"), "mysql", "[client]\nhost=%s\nport=%d\nuser=%s\npassword=\"%s\"\n"
                .formatted(cfg.bancoHost(), cfg.bancoPorta(), usuario, senha.replace("\\", "\\\\").replace("\"", "\\\"")));
        } catch (IOException e) {
            throw new BackupException("Não foi possível preparar a conexão com o banco.", e);
        }
        try {
            return acao.apply(opcoes);
        } finally {
            try { Files.deleteIfExists(opcoes); } catch (IOException ignorado) { /* arquivo temporário */ }
        }
    }

    String consultar(boolean admin, String banco, String sql) {
        return comOpcoes(admin, o -> {
            var cmd = new ArrayList<>(List.of(programa("mysql"), "--defaults-extra-file=" + o, "--default-character-set=utf8mb4", "-N", "-B", "-e", sql));
            if (banco != null) cmd.add(banco);
            var r = Processo.executar(cmd, Duration.ofMinutes(10), null, cfg.trabalho().resolve("tmp"));
            if (!r.ok()) throw new BackupException("Comando no banco falhou: " + r.erro());
            return r.saida().strip();
        });
    }

    String versaoServidor() { return consultar(false, null, "SELECT VERSION()"); }

    String versaoMysqldump() {
        var r = Processo.executar(List.of(programa("mysqldump"), "--version"), Duration.ofSeconds(30), null, cfg.trabalho().resolve("tmp"));
        if (!r.ok()) throw new BackupException("mysqldump não encontrado. Instale o cliente MySQL 8 ou configure mysql.bin.");
        return r.saida().strip();
    }

    long tamanhoEstimado() {
        String v = consultar(false, null, "SELECT COALESCE(SUM(data_length + index_length), 0) FROM information_schema.tables WHERE table_schema = '%s'".formatted(cfg.bancoNome()));
        return Long.parseLong(v);
    }

    Map<String, Long> contagens(boolean admin, String banco) {
        var m = new LinkedHashMap<String, Long>();
        String tabelas = consultar(admin, null, "SELECT table_name FROM information_schema.tables WHERE table_schema = '%s' AND table_type = 'BASE TABLE' ORDER BY 1".formatted(banco));
        for (String t : tabelas.lines().filter(s -> !s.isBlank()).toList()) {
            if (!t.matches("[A-Za-z0-9_]+")) continue;
            m.put(t, Long.parseLong(consultar(admin, banco, "SELECT COUNT(*) FROM `" + t + "`")));
        }
        return m;
    }

    /**
     * Instantâneo consistente de tabelas InnoDB (--single-transaction) sem bloquear as vendas; inclui rotinas,
     * gatilhos, eventos, views e dados binários; UTF-8 completo. Sem --databases, para restaurar em banco de outro nome.
     */
    void exportar(Path destino) {
        comOpcoes(false, o -> {
            var cmd = List.of(programa("mysqldump"), "--defaults-extra-file=" + o, "--single-transaction", "--quick", "--routines", "--triggers",
                "--events", "--hex-blob", "--default-character-set=utf8mb4", "--no-tablespaces", "--set-gtid-purged=OFF",
                "--result-file=" + destino, cfg.bancoNome());
            var r = Processo.executar(cmd, Duration.ofHours(2), null, cfg.trabalho().resolve("tmp"));
            if (!r.ok()) throw new BackupException("mysqldump falhou: " + r.erro());
            return null;
        });
        exigirCompleto(destino);
    }

    /** O mysqldump só escreve a linha final quando termina sem erro. */
    static void exigirCompleto(Path dump) {
        try (var f = new RandomAccessFile(dump.toFile(), "r")) {
            long n = Math.min(200, f.length());
            byte[] fim = new byte[(int) n];
            f.seek(f.length() - n);
            f.readFully(fim);
            if (!new String(fim, StandardCharsets.UTF_8).contains("-- Dump completed")) throw new BackupException("Exportação do banco incompleta.");
        } catch (IOException e) {
            throw new BackupException("Não foi possível ler a exportação do banco.", e);
        }
    }

    void importar(boolean admin, String banco, Path dump) {
        comOpcoes(admin, o -> {
            var cmd = List.of(programa("mysql"), "--defaults-extra-file=" + o, "--default-character-set=utf8mb4", banco);
            var r = Processo.executar(cmd, Duration.ofHours(2), dump, cfg.trabalho().resolve("tmp"));
            if (!r.ok()) throw new BackupException("Importação no banco falhou: " + r.erro());
            return null;
        });
    }
}
