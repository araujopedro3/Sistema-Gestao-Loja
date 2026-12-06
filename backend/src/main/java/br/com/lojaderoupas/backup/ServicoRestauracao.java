package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Recuperação a partir do armazenamento externo, inclusive em um servidor novo (só precisa do rclone, da chave e do banco). */
public class ServicoRestauracao {

    public record Disponivel(String pasta, String nome, long bytes) {}

    public record Relatorio(boolean sucesso, String backup, List<String> verificacoes) {}

    /** Conferências de consistência das regras do sistema, executadas no banco restaurado. */
    static final Map<String, String> INVARIANTES = new LinkedHashMap<>();
    static {
        INVARIANTES.put("estoque = soma das movimentações", "SELECT COUNT(*) FROM variacao_produto v WHERE v.estoque_atual <> (SELECT COALESCE(SUM(m.quantidade),0) FROM movimentacao_estoque m WHERE m.variacao_id = v.id)");
        INVARIANTES.put("caderneta = soma das dívidas", "SELECT COUNT(*) FROM cliente c WHERE (SELECT COALESCE(SUM(l.valor),0) FROM lancamento_caderneta l WHERE l.cliente_id = c.id) <> (SELECT COALESCE(SUM(r.saldo),0) FROM conta_receber r WHERE r.cliente_id = c.id)");
        INVARIANTES.put("total da venda = recebido + fiado", "SELECT COUNT(*) FROM venda v WHERE v.status = 'CONFIRMADA' AND v.total <> (SELECT COALESCE(SUM(IF(r.natureza='ENTRADA', r.valor, -r.valor)),0) FROM recebimento r WHERE r.venda_id = v.id) + (SELECT COALESCE(SUM(cr.valor_original),0) FROM conta_receber cr WHERE cr.venda_id = v.id)");
        INVARIANTES.put("migrações aplicadas com sucesso", "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0");
    }

    private final ConfigBackup cfg;
    private final Registro registro;
    private final Rclone rclone;
    private final MySql mysql;

    public ServicoRestauracao(ConfigBackup cfg, Clock relogio) {
        this.cfg = cfg;
        this.registro = new Registro(cfg, relogio.withZone(cfg.fuso()));
        this.rclone = new Rclone(cfg, registro);
        this.mysql = new MySql(cfg);
    }

    public List<Disponivel> listar() {
        var lista = new ArrayList<Disponivel>();
        for (String pasta : List.of(ServicoBackup.DIARIOS, ServicoBackup.SEMANAIS, ServicoBackup.MENSAIS)) {
            for (var a : rclone.listar(rclone.caminho(pasta))) {
                if (Retencao.NOME.matcher(a.nome()).matches()) lista.add(new Disponivel(pasta, a.nome(), a.tamanho()));
            }
        }
        lista.sort(Comparator.comparing(Disponivel::nome).reversed().thenComparing(Disponivel::pasta));
        return lista;
    }

    private Disponivel localizar(String nome) {
        var todos = listar();
        if (todos.isEmpty()) throw new BackupException("Nenhum backup encontrado em " + cfg.raizRemota() + ".");
        if (nome == null || nome.equals("mais-recente")) return todos.getFirst();
        return todos.stream().filter(d -> d.nome().equals(nome)).findFirst()
            .orElseThrow(() -> new BackupException("Backup não encontrado: " + nome + ". Use o comando listar."));
    }

    private record Preparado(Disponivel origem, Pacote.Manifesto manifesto, Path dump, Path arquivos) {}

    /** Baixa, confere hash, decifra, valida o pacote e recupera as fotos. Nada no banco é alterado aqui. */
    private Preparado preparar(String nome, Path tmp, List<String> log) throws IOException {
        Chave chave = Chave.ler(cfg.chaveArquivo());
        Disponivel d;
        Path cifrado;
        Path local = nome == null ? null : Path.of(nome);
        if (local != null && nome.endsWith(".lbk") && Files.isRegularFile(local)) {
            d = new Disponivel("arquivo local", local.getFileName().toString(), Files.size(local));
            cifrado = tmp.resolve(d.nome());
            Files.copy(local, cifrado);
            log.add("arquivo local: " + local);
        } else {
            d = localizar(nome);
            cifrado = tmp.resolve(d.nome());
            rclone.baixar(rclone.caminho(d.pasta(), d.nome()), cifrado);
            if (!Pacote.md5(cifrado).equals(rclone.md5(rclone.caminho(d.pasta()), d.nome()))) throw new BackupException("O arquivo baixado não confere com o armazenado.");
            log.add("download conferido: " + d.pasta() + "/" + d.nome() + " (" + Files.size(cifrado) + " bytes)");
        }
        Path zip = tmp.resolve("pacote.zip");
        Cripto.decifrarArquivo(chave, cifrado, zip);
        log.add("decifragem e autenticação AES-256-GCM: ok");
        var m = Pacote.verificar(zip);
        log.add("pacote íntegro: banco " + m.bytesBanco() + " bytes, SHA-256 conferido; criado em " + m.criadoEm());
        Path dump = tmp.resolve(Pacote.BANCO);
        Pacote.extrairBanco(zip, dump);
        MySql.exigirCompleto(dump);

        Path arquivos = tmp.resolve("arquivos");
        Files.createDirectories(arquivos);
        // Fotos que já existem intactas neste computador não precisam ser baixadas.
        var faltando = new ArrayList<Pacote.ArquivoInfo>();
        for (var a : m.arquivos()) {
            Path existente = cfg.arquivosDiretorio() == null ? null : cfg.arquivosDiretorio().resolve(a.nome());
            if (existente != null && Files.isRegularFile(existente) && Pacote.sha256(existente).equals(a.sha256())) Files.copy(existente, arquivos.resolve(a.nome()));
            else faltando.add(a);
        }
        if (!faltando.isEmpty()) {
            Path lista = tmp.resolve("lista.txt");
            Files.write(lista, faltando.stream().map(a -> a.nome() + ".lbk").toList());
            Path cifrados = tmp.resolve("arquivos-cifrados");
            rclone.baixarPasta(rclone.caminho(ServicoBackup.ARQUIVOS), cifrados, lista);
            for (var a : faltando) {
                Path c = cifrados.resolve(a.nome() + ".lbk");
                if (!Files.exists(c)) throw new BackupException("Arquivo ausente no armazenamento externo: " + a.nome());
                Path destino = arquivos.resolve(a.nome());
                Cripto.decifrarArquivo(chave, c, destino);
                if (!Pacote.sha256(destino).equals(a.sha256())) throw new BackupException("Arquivo recuperado não confere: " + a.nome());
            }
        }
        log.add("arquivos recuperados e conferidos: " + m.arquivos().size() + " (baixados: " + faltando.size() + ")");
        return new Preparado(d, m, dump, arquivos);
    }

    /** Restaura em um banco TEMPORÁRIO, confere e descarta. Não toca nos dados da loja. */
    public Relatorio testar(String nome) {
        var log = new ArrayList<String>();
        Path tmp = cfg.trabalho().resolve("teste-restauracao-" + registro.execucao);
        String temp = "restauracao_teste_" + registro.execucao;
        try (var trava = Trava.obter(cfg.trabalho())) {
            Files.createDirectories(tmp);
            Permissoes.restringir(tmp);
            var p = preparar(nome, tmp, log);
            try {
                mysql.consultar(true, null, "CREATE DATABASE `" + temp + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
                mysql.importar(true, temp, p.dump());
                log.add("importação no banco temporário: ok");
                conferirBanco(true, temp, p.manifesto(), log);
            } finally {
                mysql.consultar(true, null, "DROP DATABASE IF EXISTS `" + temp + "`");
            }
            registro.evento("teste-restauracao", true, Map.of("backup", p.origem().nome(), "verificacoes", log.size()));
            return new Relatorio(true, p.origem().nome(), log);
        } catch (RuntimeException | IOException e) {
            String msg = e instanceof BackupException ? e.getMessage() : e.getClass().getSimpleName() + ": " + e.getMessage();
            log.add("FALHA: " + msg);
            registro.evento("teste-restauracao", false, Map.of("erro", msg));
            registro.alertar("teste-restauracao-falhou", "Teste de restauração falhou: " + msg);
            return new Relatorio(false, nome, log);
        } finally {
            ServicoBackup.apagarPasta(tmp);
        }
    }

    /**
     * Restauração real no banco configurado. Se o banco já tiver dados, exige que {@code confirmacao} devolva
     * exatamente o nome do banco e salva antes uma cópia cifrada do estado atual.
     */
    public Relatorio restaurar(String nome, Function<String, String> confirmacao) {
        var log = new ArrayList<String>();
        Path tmp = cfg.trabalho().resolve("restauracao-" + registro.execucao);
        String banco = cfg.bancoNome();
        if (!banco.matches("[A-Za-z0-9_]+")) throw new BackupException("Nome de banco inválido.");
        try (var trava = Trava.obter(cfg.trabalho())) {
            Files.createDirectories(tmp);
            Permissoes.restringir(tmp);
            var p = preparar(nome, tmp, log);
            String existentes = mysql.consultar(true, null, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = '" + banco + "'");
            if (!existentes.equals("0")) {
                String pergunta = "O banco '%s' em %s:%d tem %s tabela(s) que serão SUBSTITUÍDAS pelo backup %s (criado em %s). Digite o nome do banco para confirmar"
                    .formatted(banco, cfg.bancoHost(), cfg.bancoPorta(), existentes, p.origem().nome(), p.manifesto().criadoEm());
                if (!banco.equals(confirmacao.apply(pergunta))) throw new BackupException("Restauração cancelada: confirmação não informada.");
                Path seguranca = salvarEstadoAtual(tmp);
                log.add("estado anterior salvo (cifrado) em " + seguranca);
            }
            mysql.consultar(true, null, "DROP DATABASE IF EXISTS `" + banco + "`");
            mysql.consultar(true, null, "CREATE DATABASE `" + banco + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            mysql.importar(true, banco, p.dump());
            log.add("banco restaurado: " + banco);
            if (cfg.arquivosDiretorio() != null) {
                Files.createDirectories(cfg.arquivosDiretorio());
                int copiados = 0;
                try (var s = Files.list(p.arquivos())) {
                    for (Path f : s.toList()) {
                        Path destino = cfg.arquivosDiretorio().resolve(f.getFileName());
                        if (!Files.exists(destino) || !Pacote.sha256(destino).equals(Pacote.sha256(f))) {
                            Files.copy(f, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            copiados++;
                        }
                    }
                }
                log.add("arquivos restaurados em " + cfg.arquivosDiretorio() + ": " + copiados);
            }
            conferirBanco(true, banco, p.manifesto(), log);
            registro.evento("restauracao", true, Map.of("backup", p.origem().nome(), "banco", banco));
            return new Relatorio(true, p.origem().nome(), log);
        } catch (RuntimeException | IOException e) {
            String msg = e instanceof BackupException ? e.getMessage() : e.getClass().getSimpleName() + ": " + e.getMessage();
            log.add("FALHA: " + msg);
            registro.evento("restauracao", false, Map.of("erro", msg));
            return new Relatorio(false, nome, log);
        } finally {
            ServicoBackup.apagarPasta(tmp);
        }
    }

    private Path salvarEstadoAtual(Path tmp) throws IOException {
        Path dump = tmp.resolve("estado-atual.sql");
        mysql.exportar(dump);
        Path pasta = cfg.trabalho().resolve("antes-de-restaurar");
        Files.createDirectories(pasta);
        Path destino = pasta.resolve("loja_" + registro.agora().replaceAll("[^0-9]", "").substring(0, 14) + "_antes.sql.lbk");
        Cripto.cifrarArquivo(Chave.ler(cfg.chaveArquivo()), dump, destino);
        Files.delete(dump);
        return destino;
    }

    private void conferirBanco(boolean admin, String banco, Pacote.Manifesto m, List<String> log) {
        var restauradas = mysql.contagens(admin, banco);
        var faltando = m.linhasAproximadas().keySet().stream().filter(t -> !restauradas.containsKey(t)).toList();
        if (!faltando.isEmpty()) throw new BackupException("Tabelas ausentes após restaurar: " + faltando);
        log.add("tabelas restauradas: " + restauradas.size() + "; linhas: " + restauradas.values().stream().mapToLong(Long::longValue).sum());
        for (var inv : INVARIANTES.entrySet()) {
            String r = mysql.consultar(admin, banco, inv.getValue());
            if (!r.equals("0")) throw new BackupException("Inconsistência após restaurar (" + inv.getKey() + "): " + r);
            log.add("consistência: " + inv.getKey() + " ok");
        }
    }
}
