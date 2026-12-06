package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Configuração da ferramenta de backup: arquivo .properties (fora do repositório) + variáveis de ambiente
 * BACKUP_* (ex.: banco.senha -> BACKUP_BANCO_SENHA), que têm precedência. Senhas podem vir de arquivo (*.arquivo).
 */
public record ConfigBackup(
    String bancoHost, int bancoPorta, String bancoNome, String bancoUsuario, String bancoSenha,
    String adminUsuario, String adminSenha, Path mysqlBin,
    Path arquivosDiretorio, String rclone, Path rcloneConfig, String remoto, String remotoPasta,
    Path chaveArquivo, Path trabalho, Path registros,
    int manterDiarios, int manterSemanais, int manterMensais, int manterLocais,
    LocalTime hora, ZoneId fuso, long minimoLivreLocalMb, int tentativas, String alertaUrl, String alertaNome) {

    public static ConfigBackup carregar(Path arquivo, Map<String, String> ambiente) {
        Properties p = new Properties();
        if (arquivo != null) {
            try (Reader r = Files.newBufferedReader(arquivo, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                throw new BackupException("Não foi possível ler a configuração de backup em " + arquivo + ".", e);
            }
        }
        var l = new Leitor(p, ambiente);
        Path trabalho = l.caminho("trabalho.diretorio", "backup-trabalho");
        return new ConfigBackup(
            l.texto("banco.host", "127.0.0.1"), l.inteiro("banco.porta", 3306), l.texto("banco.nome", "loja_roupas"),
            l.obrigatorio("banco.usuario"), l.segredo("banco.senha"),
            l.texto("banco.admin.usuario", ""), l.segredo("banco.admin.senha"),
            l.caminhoOpcional("mysql.bin"), l.caminhoOpcional("arquivos.diretorio"),
            l.texto("rclone.executavel", "rclone"), l.caminhoOpcional("rclone.config"),
            l.texto("remoto", "google_backup"), l.texto("remoto.pasta", "BACKUPS/Sistema-Loja"),
            l.caminho("chave.arquivo", "chave-backup.txt"), trabalho, l.caminho("registros.diretorio", trabalho.resolve("registros").toString()),
            l.inteiro("retencao.diarios", 7), l.inteiro("retencao.semanais", 4), l.inteiro("retencao.mensais", 6), l.inteiro("retencao.locais", 7),
            LocalTime.parse(l.texto("agendamento.hora", "02:00")), ZoneId.of(l.texto("agendamento.fuso", "America/Sao_Paulo")),
            l.inteiro("espaco.minimo-livre-local-mb", 500), Math.max(1, l.inteiro("tentativas", 3)), l.texto("alerta.url", ""),
            l.texto("alerta.nome", "Loja de Roupas"));
    }

    /** Raiz remota: remoto:pasta (ex.: google_backup:BACKUPS/Sistema-Loja). */
    public String raizRemota() { return remoto + ":" + remotoPasta; }

    public boolean temAdmin() { return !adminUsuario.isBlank(); }

    /** Sem senhas, para registros e diagnóstico. */
    @Override
    public String toString() {
        return "ConfigBackup[banco=%s@%s:%d/%s, remoto=%s, chave=%s, trabalho=%s]".formatted(bancoUsuario, bancoHost, bancoPorta, bancoNome, raizRemota(), chaveArquivo, trabalho);
    }

    private record Leitor(Properties p, Map<String, String> ambiente) {
        String texto(String chave, String padrao) {
            String env = ambiente.get("BACKUP_" + chave.toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_'));
            String v = env != null ? env : p.getProperty(chave);
            return v == null || v.isBlank() ? padrao : v.strip();
        }

        String obrigatorio(String chave) {
            String v = texto(chave, "");
            if (v.isEmpty()) throw new BackupException("Configuração obrigatória ausente: " + chave);
            return v;
        }

        String segredo(String chave) {
            String arquivo = texto(chave + ".arquivo", "");
            if (arquivo.isEmpty()) return texto(chave, "");
            try {
                return Files.readString(Path.of(arquivo)).strip();
            } catch (IOException e) {
                throw new BackupException("Não foi possível ler o arquivo indicado em " + chave + ".arquivo.");
            }
        }

        int inteiro(String chave, int padrao) {
            try {
                return Integer.parseInt(texto(chave, String.valueOf(padrao)));
            } catch (NumberFormatException e) {
                throw new BackupException("Valor inválido em " + chave + ".");
            }
        }

        Path caminho(String chave, String padrao) { return Path.of(texto(chave, padrao)).toAbsolutePath(); }

        Path caminhoOpcional(String chave) {
            String v = texto(chave, "");
            return v.isEmpty() ? null : Path.of(v).toAbsolutePath();
        }
    }
}
