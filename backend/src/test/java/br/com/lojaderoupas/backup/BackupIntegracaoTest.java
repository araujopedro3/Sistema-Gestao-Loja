package br.com.lojaderoupas.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import br.com.lojaderoupas.ApiTestBase;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Backup e restauração de ponta a ponta com MySQL e rclone reais. O "armazenamento externo" é um remote rclone do
 * tipo local, criado só para o teste: NÃO usa o Google Drive nem a configuração do rclone do usuário.
 * Exige a variável RCLONE_EXE (ou rclone no PATH); sem ela, os testes são ignorados (não aprovados).
 */
class BackupIntegracaoTest extends ApiTestBase {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @TempDir Path dir;
    private Path remoto;
    private Map<String, String> base;
    private long variacao;
    private long cliente;

    private static String rclone() {
        String exe = System.getenv("RCLONE_EXE");
        if (exe != null && Files.isExecutable(Path.of(exe))) return exe;
        try {
            return new ProcessBuilder("rclone", "version").start().waitFor() == 0 ? "rclone" : null;
        } catch (Exception e) {
            return null;
        }
    }

    @BeforeEach
    void ambiente() throws Exception {
        String exe = rclone();
        assumeTrue(exe != null, "rclone não disponível: defina RCLONE_EXE");
        remoto = dir.resolve("remoto");
        Path conf = dir.resolve("rclone.conf");
        Files.writeString(conf, "[teste]\ntype = local\n");
        Path chave = dir.resolve("seguro/chave.txt");
        Chave.gerar().salvar(chave);
        base = new HashMap<>(Map.of(
            "BACKUP_BANCO_PORTA", "3307", "BACKUP_BANCO_NOME", "loja_roupas_test", "BACKUP_BANCO_USUARIO", "loja_app",
            "BACKUP_BANCO_SENHA", "dev_loja_password", "BACKUP_BANCO_ADMIN_USUARIO", "root",
            "BACKUP_MYSQL_BIN", "C:/Program Files/MySQL/MySQL Server 8.0/bin", "BACKUP_RCLONE_EXECUTAVEL", exe,
            "BACKUP_RCLONE_CONFIG", conf.toString(), "BACKUP_REMOTO", "teste"));
        base.putAll(Map.of("BACKUP_REMOTO_PASTA", remoto.toString().replace('\\', '/'), "BACKUP_CHAVE_ARQUIVO", chave.toString(),
            "BACKUP_TRABALHO_DIRETORIO", dir.resolve("trabalho").toString(), "BACKUP_ARQUIVOS_DIRETORIO", Path.of("target/uploads-teste").toAbsolutePath().toString(),
            "BACKUP_ESPACO_MINIMO_LIVRE_LOCAL_MB", "1"));

        variacao = produtoSimples("Vestido de festa", "80", "200", 5);
        cliente = postar("/api/clientes", "{\"nome\":\"Maria Sigilosa\",\"cpf\":\"529.982.247-25\"}").criado().id();
        vender(variacao, 1, cliente, pag("FIADO", "150") + "," + pag("PIX", "50")).criado();
        long produto = jdbc.queryForObject("SELECT produto_id FROM variacao_produto WHERE id=?", Long.class, variacao);
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB), "png", png);
        mvc.perform(multipart("/api/produtos/" + produto + "/imagens").file(new MockMultipartFile("arquivo", "f.png", "image/png", png.toByteArray()))
            .session(sessao).with(csrf()));
    }

    private ConfigBackup cfg(Map<String, String> extra) {
        var m = new HashMap<>(base);
        m.putAll(extra);
        return ConfigBackup.carregar(null, m);
    }

    private static Clock em(String dataHora) { return Clock.fixed(Instant.parse(dataHora), FUSO); }

    private List<String> nomes(String pasta) throws Exception {
        Path p = remoto.resolve(pasta);
        if (!Files.isDirectory(p)) return List.of();
        try (Stream<Path> s = Files.list(p)) {
            return s.map(x -> x.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void backupCompletoCifradoConfirmadoEPromovidoNoDomingoDia1() throws Exception {
        // 01/11/2026 é domingo e primeiro dia do mês: vai para Diarios, Semanais e Mensais.
        var r = new ServicoBackup(cfg(Map.of()), em("2026-11-01T05:00:00Z")).executar();
        assertThat(r.sucesso()).as(r.mensagem()).isTrue();
        assertThat(nomes("Diarios")).containsExactly("loja_20261101_020000.lbk");
        assertThat(nomes("Semanais")).containsExactly("loja_20261101_020000.lbk");
        assertThat(nomes("Mensais")).containsExactly("loja_20261101_020000.lbk");
        assertThat(nomes("Arquivos")).isNotEmpty().allMatch(n -> n.endsWith(".jpg.lbk"));

        byte[] conteudo = Files.readAllBytes(remoto.resolve("Diarios/loja_20261101_020000.lbk"));
        String bruto = new String(conteudo, StandardCharsets.ISO_8859_1);
        assertThat(bruto).as("nada legível no armazenamento externo").doesNotContain("Maria Sigilosa", "52998224725", "CREATE TABLE");

        var estado = new ObjectMapper().readTree(dir.resolve("trabalho/registros/estado.json").toFile());
        assertThat(estado.at("/ultimoSucesso/arquivo").asText()).isEqualTo("loja_20261101_020000.lbk");
        String log = Files.readString(Files.list(dir.resolve("trabalho/registros")).filter(p -> p.toString().endsWith(".jsonl")).findFirst().orElseThrow());
        assertThat(log).contains("\"exportacao\"", "\"compactacao\"", "\"criptografia\"", "\"envio\"", "\"verificacao\"", "\"concluido\"")
            .doesNotContain("dev_loja_password", Files.readString(dir.resolve("seguro/chave.txt")).strip().substring(21));
        assertThat(Files.list(dir.resolve("trabalho/tmp")).toList()).as("sem arquivos de senha temporários").isEmpty();
    }

    @Test
    void testeDeRestauracaoEmBancoTemporarioRecuperaDadosEFotos() {
        assertThat(new ServicoBackup(cfg(Map.of()), em("2026-11-03T05:00:00Z")).executar().sucesso()).isTrue();
        var rel = new ServicoRestauracao(cfg(Map.of()), em("2026-11-03T06:00:00Z")).testar("mais-recente");
        assertThat(rel.sucesso()).as(String.join("\n", rel.verificacoes())).isTrue();
        assertThat(rel.verificacoes()).anyMatch(v -> v.startsWith("arquivos recuperados e conferidos: ") && !v.endsWith(": 0"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name LIKE 'restauracao_teste_%'", Integer.class))
            .as("banco temporário descartado").isZero();
    }

    @Test
    void restauracaoRealEmServidorNovoExigeConfirmacaoEPreservaOEstadoAnterior() throws Exception {
        assertThat(new ServicoBackup(cfg(Map.of()), em("2026-11-03T05:00:00Z")).executar().sucesso()).isTrue();
        long vendas = jdbc.queryForObject("SELECT COUNT(*) FROM venda", Long.class);
        Path fotosNovas = dir.resolve("servidor-novo/fotos");
        jdbc.execute("DROP DATABASE IF EXISTS loja_roupas_restaurado_test");
        var novo = cfg(Map.of("BACKUP_BANCO_NOME", "loja_roupas_restaurado_test", "BACKUP_ARQUIVOS_DIRETORIO", fotosNovas.toString(),
            "BACKUP_TRABALHO_DIRETORIO", dir.resolve("servidor-novo/trabalho").toString()));
        try {
            // Banco vazio (servidor novo): não há o que confirmar.
            var r1 = new ServicoRestauracao(novo, em("2026-11-03T06:00:00Z")).restaurar("mais-recente", p -> { throw new AssertionError("não deveria perguntar"); });
            assertThat(r1.sucesso()).as(String.join("\n", r1.verificacoes())).isTrue();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM loja_roupas_restaurado_test.venda", Long.class)).isEqualTo(vendas);
            assertThat(jdbc.queryForObject("SELECT nome FROM loja_roupas_restaurado_test.cliente", String.class)).isEqualTo("Maria Sigilosa");
            try (Stream<Path> s = Files.list(fotosNovas)) {
                assertThat(s.count()).isPositive();
            }
            // Agora o banco tem dados: confirmação errada cancela sem alterar nada.
            jdbc.update("UPDATE loja_roupas_restaurado_test.cliente SET nome = 'Alterado depois'");
            var r2 = new ServicoRestauracao(novo, em("2026-11-03T07:00:00Z")).restaurar("mais-recente", p -> "loja_errada");
            assertThat(r2.sucesso()).isFalse();
            assertThat(jdbc.queryForObject("SELECT nome FROM loja_roupas_restaurado_test.cliente", String.class)).isEqualTo("Alterado depois");
            var r3 = new ServicoRestauracao(novo, em("2026-11-03T08:00:00Z")).restaurar("mais-recente", p -> "loja_roupas_restaurado_test");
            assertThat(r3.sucesso()).as(String.join("\n", r3.verificacoes())).isTrue();
            assertThat(jdbc.queryForObject("SELECT nome FROM loja_roupas_restaurado_test.cliente", String.class)).isEqualTo("Maria Sigilosa");
            assertThat(Files.list(dir.resolve("servidor-novo/trabalho/antes-de-restaurar")).toList()).as("estado anterior guardado cifrado").hasSize(1);
        } finally {
            jdbc.execute("DROP DATABASE IF EXISTS loja_roupas_restaurado_test");
        }
    }

    @Test
    void retencaoMantemOsMaisRecentesESemanaisEMensaisIndependentes() throws Exception {
        var c = cfg(Map.of("BACKUP_RETENCAO_DIARIOS", "2", "BACKUP_RETENCAO_SEMANAIS", "1"));
        for (String dia : List.of("2026-11-01", "2026-11-02", "2026-11-03", "2026-11-08", "2026-11-09")) {
            assertThat(new ServicoBackup(c, em(dia + "T05:00:00Z")).executar().sucesso()).isTrue();
        }
        assertThat(nomes("Diarios")).containsExactly("loja_20261108_020000.lbk", "loja_20261109_020000.lbk");
        assertThat(nomes("Semanais")).containsExactly("loja_20261108_020000.lbk");
        assertThat(nomes("Mensais")).containsExactly("loja_20261101_020000.lbk");
    }

    @Test
    void falhaDeConexaoNaoApagaNadaEAvisaOAdministrador() throws Exception {
        var alertas = new CopyOnWriteArrayList<String>();
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/alerta", t -> {
            alertas.add(new String(t.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            t.sendResponseHeaders(204, -1);
            t.close();
        });
        servidor.start();
        try {
            assertThat(new ServicoBackup(cfg(Map.of()), em("2026-11-03T05:00:00Z")).executar().sucesso()).isTrue();
            var quebrado = cfg(Map.of("BACKUP_REMOTO", "inexistente", "BACKUP_ALERTA_URL", "http://127.0.0.1:" + servidor.getAddress().getPort() + "/alerta"));
            var r = new ServicoBackup(quebrado, em("2026-11-04T05:00:00Z")).executar();
            assertThat(r.sucesso()).isFalse();
            assertThat(r.mensagem()).contains("inexistente");
            assertThat(nomes("Diarios")).containsExactly("loja_20261103_020000.lbk");
            var estado = new ObjectMapper().readTree(dir.resolve("trabalho/registros/estado.json").toFile());
            assertThat(estado.at("/ultimaExecucao/sucesso").asBoolean()).isFalse();
            assertThat(estado.at("/ultimoSucesso/arquivo").asText()).isEqualTo("loja_20261103_020000.lbk");
            assertThat(alertas).singleElement().asString().contains("backup-falhou");
            // Ao voltar a funcionar, avisa que normalizou.
            assertThat(new ServicoBackup(cfg(Map.of("BACKUP_ALERTA_URL", "http://127.0.0.1:" + servidor.getAddress().getPort() + "/alerta")),
                em("2026-11-04T06:00:00Z")).executar().sucesso()).isTrue();
            assertThat(alertas).hasSize(2).last().asString().contains("backup-normalizado");
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void faltaDeEspacoImpedeOBackupAntesDeEnviar() throws Exception {
        var r = new ServicoBackup(cfg(Map.of("BACKUP_ESPACO_MINIMO_LIVRE_LOCAL_MB", "999999999")), em("2026-11-03T05:00:00Z")).executar();
        assertThat(r.sucesso()).isFalse();
        assertThat(r.mensagem()).contains("Espaço local insuficiente");
        assertThat(nomes("Diarios")).isEmpty();
    }

    @Test
    void backupAdulteradoNoArmazenamentoERecusadoNaRestauracao() throws Exception {
        assertThat(new ServicoBackup(cfg(Map.of()), em("2026-11-03T05:00:00Z")).executar().sucesso()).isTrue();
        Path arq = remoto.resolve("Diarios/loja_20261103_020000.lbk");
        byte[] b = Files.readAllBytes(arq);
        b[b.length / 2] ^= 1;
        Files.write(arq, b);
        var rel = new ServicoRestauracao(cfg(Map.of()), em("2026-11-03T06:00:00Z")).testar("loja_20261103_020000.lbk");
        assertThat(rel.sucesso()).isFalse();
        assertThat(String.join(" ", rel.verificacoes())).contains("arquivo alterado");
    }

    @Test
    void chaveErradaNaoRestauraEUploadIncompletoERemovido() throws Exception {
        assertThat(new ServicoBackup(cfg(Map.of()), em("2026-11-03T05:00:00Z")).executar().sucesso()).isTrue();
        Files.writeString(remoto.resolve("Diarios/loja_20261103_030000.lbk.parcial"), "interrompido");
        assertThat(new ServicoBackup(cfg(Map.of()), em("2026-11-04T05:00:00Z")).executar().sucesso()).isTrue();
        assertThat(nomes("Diarios")).noneMatch(n -> n.endsWith(".parcial"));
        Path outra = dir.resolve("outra-chave.txt");
        Chave.gerar().salvar(outra);
        var rel = new ServicoRestauracao(cfg(Map.of("BACKUP_CHAVE_ARQUIVO", outra.toString())), em("2026-11-04T06:00:00Z")).testar("mais-recente");
        assertThat(rel.sucesso()).isFalse();
        assertThat(String.join(" ", rel.verificacoes())).contains("outra chave");
    }

    @Test
    void execucaoSimultaneaERecusada() throws Exception {
        var c = cfg(Map.of());
        try (var trava = Trava.obter(c.trabalho())) {
            var r = new ServicoBackup(c, em("2026-11-03T05:00:00Z")).executar();
            assertThat(r.sucesso()).isFalse();
            assertThat(r.mensagem()).contains("em andamento");
        }
        assertThat(nomes("Diarios")).isEmpty();
    }

    @Test
    void ferramentaDeLinhaDeComandoVerificaOAmbiente() throws Exception {
        Path props = dir.resolve("backup.properties");
        var linhas = new StringBuilder();
        base.forEach((k, v) -> linhas.append(k.substring(7).toLowerCase().replace('_', '.').replace("espaco.minimo.livre.local.mb", "espaco.minimo-livre-local-mb"))
            .append('=').append(v.replace("\\", "/")).append('\n'));
        Files.writeString(props, linhas);
        assertThat(FerramentaBackup.executar(new String[] {"verificar", "--config", props.toString()})).isZero();
        assertThat(FerramentaBackup.executar(new String[] {"comando-invalido", "--config", props.toString()})).isEqualTo(2);
    }
}
