package br.com.lojaderoupas.backup;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ferramenta de linha de comando (sem iniciar o sistema web). Exemplo:
 * java -cp loja-roupas.jar -Dloader.main=br.com.lojaderoupas.backup.FerramentaBackup org.springframework.boot.loader.launch.PropertiesLauncher verificar --config backup.properties
 */
public final class FerramentaBackup {

    private static final String AJUDA = """
        Uso: <comando> [--config arquivo.properties]   (ou variável BACKUP_CONFIG)
          gerar-chave            cria a chave de criptografia (não substitui uma existente)
          mostrar-chave          exibe a chave para guardar a cópia de segurança (não registrada em log)
          verificar              confere chave, rclone, remote, autenticação, destino, mysqldump e banco
          executar               faz o backup completo agora
          copia-local            cópia cifrada só neste computador (ex.: antes de atualizar)
          listar                 lista os backups no armazenamento externo
          testar-restauracao [--backup NOME|mais-recente|arquivo.lbk]   restaura em banco temporário e confere
          restaurar --backup NOME|mais-recente [--confirmar NOME_DO_BANCO]   restauração real (destrutiva)
          agendador              mantém o processo rodando e executa todo dia no horário configurado
        """;

    private FerramentaBackup() {}

    public static void main(String[] args) {
        System.exit(executar(args));
    }

    static int executar(String[] args) {
        if (args.length == 0 || args[0].equals("ajuda")) {
            System.out.println(AJUDA);
            return args.length == 0 ? 2 : 0;
        }
        try {
            String comando = args[0];
            String configArg = opcao(args, "--config");
            Path config = configArg != null ? Path.of(configArg) : System.getenv("BACKUP_CONFIG") != null ? Path.of(System.getenv("BACKUP_CONFIG")) : null;
            var cfg = ConfigBackup.carregar(config, System.getenv());
            Clock relogio = Clock.system(cfg.fuso());
            return switch (comando) {
                case "gerar-chave" -> {
                    Chave.gerar().salvar(cfg.chaveArquivo());
                    System.out.println("Chave criada em " + cfg.chaveArquivo() + " (identificador " + Chave.ler(cfg.chaveArquivo()).identificador() + ").");
                    System.out.println("AGORA guarde uma cópia em local seguro, separado dos backups: execute 'mostrar-chave'. Sem ela os backups não podem ser lidos.");
                    yield 0;
                }
                case "mostrar-chave" -> {
                    var c = Chave.ler(cfg.chaveArquivo());
                    System.out.println("Identificador: " + c.identificador());
                    System.out.println(c.texto());
                    System.out.println("Guarde este texto em um gerenciador de senhas ou impresso em local seguro. Não envie por chat ou e-mail.");
                    yield 0;
                }
                case "verificar" -> {
                    var reg = new Registro(cfg, relogio);
                    for (var i : Verificacao.executar(cfg, new Rclone(cfg, reg), new MySql(cfg), true)) System.out.println("OK  " + i.nome() + ": " + i.resultado());
                    yield 0;
                }
                case "executar" -> {
                    var r = new ServicoBackup(cfg, relogio).executar();
                    System.out.println((r.sucesso() ? "SUCESSO: " : "FALHA: ") + r.mensagem());
                    yield r.sucesso() ? 0 : 1;
                }
                case "copia-local" -> {
                    System.out.println("Cópia local criada: " + new ServicoBackup(cfg, relogio).copiaLocal());
                    yield 0;
                }
                case "listar" -> {
                    for (var d : new ServicoRestauracao(cfg, relogio).listar()) System.out.printf("%-9s %s  %,d bytes%n", d.pasta(), d.nome(), d.bytes());
                    yield 0;
                }
                case "testar-restauracao" -> imprimir(new ServicoRestauracao(cfg, relogio).testar(opcao(args, "--backup")));
                case "restaurar" -> {
                    String nome = opcao(args, "--backup");
                    if (nome == null) throw new BackupException("Informe --backup NOME (ou mais-recente). Veja os disponíveis com: listar");
                    String confirmado = opcao(args, "--confirmar");
                    yield imprimir(new ServicoRestauracao(cfg, relogio).restaurar(nome, pergunta -> {
                        System.out.println(pergunta + ":");
                        if (confirmado != null) return confirmado;
                        try {
                            return new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
                        } catch (Exception e) {
                            return null;
                        }
                    }));
                }
                case "agendador" -> agendador(cfg, relogio);
                default -> {
                    System.out.println("Comando desconhecido: " + comando + "\n" + AJUDA);
                    yield 2;
                }
            };
        } catch (BackupException e) {
            System.err.println("ERRO: " + e.getMessage());
            return e.getMessage().contains("em andamento") ? 3 : 1;
        }
    }

    private static int imprimir(ServicoRestauracao.Relatorio r) {
        r.verificacoes().forEach(v -> System.out.println("  - " + v));
        System.out.println((r.sucesso() ? "SUCESSO: " : "FALHA: ") + "backup " + r.backup());
        return r.sucesso() ? 0 : 1;
    }

    /** Para ambientes sem cron (ex.: contêiner): executa no horário e recupera execuções perdidas. */
    private static int agendador(ConfigBackup cfg, Clock relogio) {
        System.out.println("Agendador iniciado: todos os dias às " + cfg.hora() + " (" + cfg.fuso() + ").");
        ZonedDateTime ultima = null;
        while (true) {
            ZonedDateTime agora = ZonedDateTime.now(relogio);
            ZonedDateTime horarioHoje = agora.with(cfg.hora());
            boolean devido = !agora.isBefore(horarioHoje) && (ultima == null || ultima.isBefore(horarioHoje));
            if (devido) {
                var r = new ServicoBackup(cfg, relogio).executar();
                // Em caso de falha, tenta de novo em 1 hora; em caso de sucesso, só no próximo horário.
                ultima = r.sucesso() ? agora : agora.minusDays(1);
                if (!r.sucesso()) dormir(Duration.ofHours(1));
            }
            dormir(Duration.ofMinutes(1));
        }
    }

    private static String opcao(String[] args, String nome) {
        List<String> l = new ArrayList<>(List.of(args));
        int i = l.indexOf(nome);
        return i >= 0 && i + 1 < l.size() ? l.get(i + 1) : null;
    }

    private static void dormir(Duration d) {
        try {
            Thread.sleep(d.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
