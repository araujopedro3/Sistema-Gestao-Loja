package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Backup completo: exporta, empacota, cifra, envia, confirma (hash + download + decifragem) e só então aplica a
 * retenção. Qualquer falha interrompe o processo, é registrada e nunca resulta em exclusão de cópias anteriores.
 */
public class ServicoBackup {

    static final String DIARIOS = "Diarios";
    static final String SEMANAIS = "Semanais";
    static final String MENSAIS = "Mensais";
    static final String ARQUIVOS = "Arquivos";
    private static final DateTimeFormatter CARIMBO = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    public record Resultado(boolean sucesso, String mensagem, String arquivo, List<String> pastas) {}

    private final ConfigBackup cfg;
    private final Clock relogio;
    private final Registro registro;
    private final Rclone rclone;
    private final MySql mysql;

    public ServicoBackup(ConfigBackup cfg, Clock relogio) {
        this.cfg = cfg;
        this.relogio = relogio.withZone(cfg.fuso());
        this.registro = new Registro(cfg, this.relogio);
        this.rclone = new Rclone(cfg, registro);
        this.mysql = new MySql(cfg);
    }

    public Resultado executar() {
        long inicio = System.currentTimeMillis();
        var resumo = new LinkedHashMap<String, Object>();
        resumo.put("inicio", registro.agora());
        String[] etapa = {"preparacao"};
        Path tmp = cfg.trabalho().resolve("execucao-" + registro.execucao);
        try (var trava = Trava.obter(cfg.trabalho())) {
            Files.createDirectories(tmp);
            Permissoes.restringir(tmp);
            ZonedDateTime agora = ZonedDateTime.now(relogio);
            String nome = "loja_" + CARIMBO.format(agora) + ".lbk";
            resumo.put("arquivo", nome);

            etapa[0] = "validacao";
            Chave chave = Chave.ler(cfg.chaveArquivo());
            var verificacoes = Verificacao.executar(cfg, rclone, mysql, true);
            registro.evento(etapa[0], true, Map.of("chave", chave.identificador(), "verificacoes", verificacoes.size()));
            for (String pasta : List.of(DIARIOS, SEMANAIS, MENSAIS, ARQUIVOS)) rclone.criarPasta(rclone.caminho(pasta));

            etapa[0] = "espaco-local";
            List<Path> fotos = listarArquivos();
            long bytesFotos = fotos.stream().mapToLong(ServicoBackup::tamanho).sum();
            long estimado = mysql.tamanhoEstimado();
            long livre = Files.getFileStore(tmp).getUsableSpace();
            long necessario = estimado * 3 + bytesFotos + cfg.minimoLivreLocalMb() * 1024 * 1024;
            if (livre < necessario) throw new BackupException("Espaço local insuficiente: livre %d MB, necessário %d MB.".formatted(livre >> 20, necessario >> 20));
            registro.evento(etapa[0], true, Map.of("livreMb", livre >> 20, "necessarioMb", necessario >> 20));

            etapa[0] = "exportacao";
            long t = System.currentTimeMillis();
            Path dump = tmp.resolve(Pacote.BANCO);
            mysql.exportar(dump);
            Map<String, Long> linhas = mysql.contagens(false, cfg.bancoNome());
            registro.evento(etapa[0], true, Map.of("bytes", Files.size(dump), "tabelas", linhas.size(), "ms", System.currentTimeMillis() - t));

            etapa[0] = "compactacao";
            var infos = fotos.stream().map(f -> new Pacote.ArquivoInfo(f.getFileName().toString(), tamanho(f), Pacote.sha256(f))).toList();
            var manifesto = new Pacote.Manifesto(1, "loja-roupas", agora.toOffsetDateTime().toString(), cfg.fuso().getId(), chave.identificador(),
                cfg.bancoNome(), mysql.versaoServidor(), mysql.versaoMysqldump(), Files.size(dump), Pacote.sha256(dump), linhas, infos);
            Path zip = tmp.resolve("pacote.zip");
            Pacote.criar(zip, dump, manifesto);
            Pacote.verificar(zip);
            Files.delete(dump);
            registro.evento(etapa[0], true, Map.of("bytes", Files.size(zip), "arquivos", infos.size()));

            etapa[0] = "criptografia";
            Path cifrado = tmp.resolve(nome);
            Cripto.cifrarArquivo(chave, zip, cifrado);
            Path conferencia = tmp.resolve("conferencia.zip");
            Cripto.decifrarArquivo(chave, cifrado, conferencia);
            if (!Pacote.sha256(conferencia).equals(Pacote.sha256(zip))) throw new BackupException("A decifragem de conferência não reproduziu o pacote.");
            Files.delete(conferencia);
            Files.delete(zip);
            long tamanho = Files.size(cifrado);
            resumo.put("bytes", tamanho);
            registro.evento(etapa[0], true, Map.of("algoritmo", "AES-256-GCM (STREAM)", "bytes", tamanho));

            etapa[0] = "espaco-externo";
            var remotos = rclone.listar(rclone.caminho(ARQUIVOS)).stream().collect(Collectors.toMap(Rclone.Arquivo::nome, Rclone.Arquivo::tamanho, (a, b) -> a));
            List<Path> novos = fotos.stream().filter(f -> !Long.valueOf(Cripto.tamanhoCifrado(tamanho(f))).equals(remotos.get(nomeCifrado(f)))).toList();
            long envio = tamanho + novos.stream().mapToLong(f -> Cripto.tamanhoCifrado(tamanho(f))).sum();
            var livreRemoto = rclone.espacoLivre();
            if (livreRemoto.isPresent() && livreRemoto.getAsLong() < envio * 2) {
                throw new BackupException("Espaço insuficiente no armazenamento externo: livre %d MB, necessário %d MB.".formatted(livreRemoto.getAsLong() >> 20, (envio * 2) >> 20));
            }
            registro.evento(etapa[0], true, Map.of("envioBytes", envio, "livreBytes", livreRemoto.isPresent() ? livreRemoto.getAsLong() : "desconhecido"));

            etapa[0] = "envio-arquivos";
            enviarArquivos(chave, novos, tmp.resolve("arquivos"), fotos);

            etapa[0] = "envio";
            t = System.currentTimeMillis();
            String parcial = rclone.caminho(DIARIOS, nome + Retencao.SUFIXO_PARCIAL);
            rclone.enviar(cifrado, parcial);
            String md5 = Pacote.md5(cifrado);
            if (!md5.equals(rclone.md5(rclone.caminho(DIARIOS), nome + Retencao.SUFIXO_PARCIAL))) throw new BackupException("O arquivo enviado não confere (hash diferente).");
            rclone.mover(parcial, rclone.caminho(DIARIOS, nome));
            if (!md5.equals(rclone.md5(rclone.caminho(DIARIOS), nome))) throw new BackupException("O arquivo no destino final não confere.");
            registro.evento(etapa[0], true, Map.of("destino", DIARIOS + "/" + nome, "md5", md5, "ms", System.currentTimeMillis() - t));

            etapa[0] = "verificacao";
            Path baixado = tmp.resolve("baixado.lbk");
            rclone.baixar(rclone.caminho(DIARIOS, nome), baixado);
            Path recuperado = tmp.resolve("recuperado.zip");
            Cripto.decifrarArquivo(chave, baixado, recuperado);
            Pacote.verificar(recuperado);
            Files.delete(baixado);
            Files.delete(recuperado);
            registro.evento(etapa[0], true, Map.of("recuperavel", true));

            etapa[0] = "promocao";
            var pastas = new ArrayList<>(List.of(DIARIOS));
            LocalDate hoje = agora.toLocalDate();
            if (Retencao.precisaSemanal(hoje, nomes(SEMANAIS))) pastas.add(promover(nome, md5, SEMANAIS));
            if (Retencao.precisaMensal(hoje, nomes(MENSAIS))) pastas.add(promover(nome, md5, MENSAIS));
            resumo.put("pastas", pastas);
            registro.evento(etapa[0], true, Map.of("pastas", pastas));

            // Retenção somente depois de confirmar que o novo backup está íntegro e recuperável.
            etapa[0] = "retencao";
            int apagados = reter(DIARIOS, cfg.manterDiarios()) + reter(SEMANAIS, cfg.manterSemanais()) + reter(MENSAIS, cfg.manterMensais());
            guardarCopiaLocal(cifrado, nome);
            registro.evento(etapa[0], true, Map.of("removidos", apagados));

            resumo.put("fim", registro.agora());
            resumo.put("duracaoSegundos", (System.currentTimeMillis() - inicio) / 1000);
            resumo.put("sucesso", true);
            registro.evento("concluido", true, resumo);
            boolean vinhaDeFalha = estadoAnteriorFalhou();
            registro.estado(resumo, true);
            if (vinhaDeFalha) registro.alertar("backup-normalizado", "Backup voltou a funcionar: " + nome);
            return new Resultado(true, "Backup concluído e confirmado no armazenamento externo.", nome, pastas);
        } catch (RuntimeException | IOException e) {
            String msg = e instanceof BackupException ? e.getMessage() : "Erro inesperado (" + e.getClass().getSimpleName() + "): " + e.getMessage();
            resumo.put("fim", registro.agora());
            resumo.put("duracaoSegundos", (System.currentTimeMillis() - inicio) / 1000);
            resumo.put("sucesso", false);
            resumo.put("etapaComFalha", etapa[0]);
            resumo.put("mensagem", msg);
            registro.evento(etapa[0], false, Map.of("erro", msg));
            registro.estado(resumo, false);
            registro.alertar("backup-falhou", "Backup falhou na etapa " + etapa[0] + ": " + msg);
            return new Resultado(false, msg, null, List.of());
        } finally {
            apagarPasta(tmp);
        }
    }

    /** Cópia cifrada só neste computador (ex.: antes de atualizar o sistema). Não substitui o backup externo. */
    public Path copiaLocal() {
        Path tmp = cfg.trabalho().resolve("local-" + registro.execucao);
        try (var trava = Trava.obter(cfg.trabalho())) {
            Files.createDirectories(tmp);
            Permissoes.restringir(tmp);
            Chave chave = Chave.ler(cfg.chaveArquivo());
            Path dump = tmp.resolve(Pacote.BANCO);
            mysql.exportar(dump);
            var manifesto = new Pacote.Manifesto(1, "loja-roupas", ZonedDateTime.now(relogio).toOffsetDateTime().toString(), cfg.fuso().getId(),
                chave.identificador(), cfg.bancoNome(), mysql.versaoServidor(), mysql.versaoMysqldump(), Files.size(dump), Pacote.sha256(dump),
                mysql.contagens(false, cfg.bancoNome()), List.of());
            Path zip = tmp.resolve("pacote.zip");
            Pacote.criar(zip, dump, manifesto);
            Pacote.verificar(zip);
            Path destino = cfg.trabalho().resolve("copias-locais").resolve("loja_" + CARIMBO.format(ZonedDateTime.now(relogio)) + "_local.lbk");
            Files.createDirectories(destino.getParent());
            Cripto.cifrarArquivo(chave, zip, destino);
            registro.evento("copia-local", true, Map.of("arquivo", destino.getFileName().toString(), "bytes", Files.size(destino)));
            return destino;
        } catch (IOException e) {
            throw new BackupException("Falha na cópia local.", e);
        } finally {
            apagarPasta(tmp);
        }
    }

    private String promover(String nome, String md5, String pasta) {
        rclone.copiarNoRemoto(rclone.caminho(DIARIOS, nome), rclone.caminho(pasta, nome));
        if (!md5.equals(rclone.md5(rclone.caminho(pasta), nome))) throw new BackupException("A cópia em " + pasta + " não confere.");
        return pasta;
    }

    private List<String> nomes(String pasta) { return rclone.listar(rclone.caminho(pasta)).stream().map(Rclone.Arquivo::nome).toList(); }

    private int reter(String pasta, int manter) {
        List<String> nomes = nomes(pasta);
        int n = 0;
        for (String velho : Retencao.excedentes(nomes, manter)) {
            rclone.apagar(rclone.caminho(pasta, velho));
            registro.evento("retencao-remocao", true, Map.of("pasta", pasta, "arquivo", velho));
            n++;
        }
        for (String incompleto : Retencao.incompletos(nomes)) {
            rclone.apagar(rclone.caminho(pasta, incompleto));
            registro.evento("backup-incompleto-removido", true, Map.of("pasta", pasta, "arquivo", incompleto));
            n++;
        }
        return n;
    }

    /** As fotos não mudam depois de gravadas: cada uma é cifrada e enviada uma única vez para Arquivos/. */
    private void enviarArquivos(Chave chave, List<Path> novos, Path pasta, List<Path> todos) throws IOException {
        if (!novos.isEmpty()) {
            Files.createDirectories(pasta);
            for (Path f : novos) Cripto.cifrarArquivo(chave, f, pasta.resolve(nomeCifrado(f)));
            rclone.enviarPasta(pasta, rclone.caminho(ARQUIVOS));
        }
        Map<String, Long> remotos = rclone.listar(rclone.caminho(ARQUIVOS)).stream().collect(Collectors.toMap(Rclone.Arquivo::nome, Rclone.Arquivo::tamanho, (a, b) -> a));
        List<String> faltando = todos.stream().filter(f -> !Long.valueOf(Cripto.tamanhoCifrado(tamanho(f))).equals(remotos.get(nomeCifrado(f))))
            .map(f -> f.getFileName().toString()).toList();
        if (!faltando.isEmpty()) throw new BackupException("Arquivos não confirmados no armazenamento externo: " + faltando.size());
        registro.evento("envio-arquivos", true, Map.of("novos", novos.size(), "total", todos.size()));
    }

    private void guardarCopiaLocal(Path cifrado, String nome) throws IOException {
        Path locais = cfg.trabalho().resolve("copias-locais");
        Files.createDirectories(locais);
        Files.move(cifrado, locais.resolve(nome), StandardCopyOption.REPLACE_EXISTING);
        try (Stream<Path> s = Files.list(locais)) {
            var nomes = s.map(p -> p.getFileName().toString()).toList();
            for (String velho : Retencao.excedentes(nomes, cfg.manterLocais())) Files.delete(locais.resolve(velho));
        }
    }

    private boolean estadoAnteriorFalhou() {
        try {
            var n = new com.fasterxml.jackson.databind.ObjectMapper().readTree(registro.estadoArquivo().toFile());
            return !n.path("ultimaExecucao").path("sucesso").asBoolean(true);
        } catch (IOException e) {
            return false;
        }
    }

    private List<Path> listarArquivos() throws IOException {
        if (cfg.arquivosDiretorio() == null) return List.of();
        if (!Files.isDirectory(cfg.arquivosDiretorio())) throw new BackupException("Pasta de arquivos não encontrada: " + cfg.arquivosDiretorio());
        try (Stream<Path> s = Files.list(cfg.arquivosDiretorio())) {
            return s.filter(Files::isRegularFile).filter(p -> !p.getFileName().toString().endsWith(".tmp"))
                .sorted(Comparator.comparing(Path::getFileName)).toList();
        }
    }

    static String nomeCifrado(Path f) { return f.getFileName() + ".lbk"; }

    private static long tamanho(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            throw new BackupException("Não foi possível ler " + p.getFileName() + ".", e);
        }
    }

    static void apagarPasta(Path pasta) {
        if (!Files.exists(pasta)) return;
        try (Stream<Path> s = Files.walk(pasta)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            System.err.println("Aviso: não foi possível limpar " + pasta);
        }
    }

    static <T> Map<String, T> porNome(List<T> itens, Function<T, String> nome) {
        return itens.stream().collect(Collectors.toMap(nome, Function.identity()));
    }
}
