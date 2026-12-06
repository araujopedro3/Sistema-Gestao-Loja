package br.com.lojaderoupas.backup;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Diagnóstico do ambiente: falha com mensagem clara na primeira verificação que não passar. */
final class Verificacao {

    record Item(String nome, String resultado) {}

    private Verificacao() {}

    static List<Item> executar(ConfigBackup cfg, Rclone rclone, MySql mysql, boolean exigirArquivos) {
        var itens = new ArrayList<Item>();
        if (!Files.isRegularFile(cfg.chaveArquivo())) throw new BackupException("Chave de backup não encontrada em " + cfg.chaveArquivo() + ". Gere com: gerar-chave");
        itens.add(new Item("chave", "identificador " + Chave.ler(cfg.chaveArquivo()).identificador()));
        itens.add(new Item("rclone", rclone.versao()));
        if (!rclone.remotoExiste()) throw new BackupException("O remote '" + cfg.remoto() + "' não existe na configuração do rclone. Configure com: rclone config");
        itens.add(new Item("remote", cfg.remoto() + " encontrado"));
        var livre = rclone.espacoLivre();
        itens.add(new Item("autenticacao", "válida" + (livre.isPresent() ? " (livre: " + (livre.getAsLong() >> 20) + " MB)" : "")));
        rclone.criarPasta(cfg.raizRemota());
        rclone.listar(cfg.raizRemota());
        itens.add(new Item("destino", cfg.raizRemota() + " acessível"));
        itens.add(new Item("mysqldump", mysql.versaoMysqldump()));
        itens.add(new Item("banco", "MySQL " + mysql.versaoServidor() + " (" + cfg.bancoNome() + ")"));
        if (exigirArquivos && cfg.arquivosDiretorio() != null && !Files.isDirectory(cfg.arquivosDiretorio())) {
            throw new BackupException("Pasta de arquivos não encontrada: " + cfg.arquivosDiretorio());
        }
        itens.add(new Item("arquivos", cfg.arquivosDiretorio() == null ? "não configurado" : cfg.arquivosDiretorio().toString()));
        return itens;
    }
}
