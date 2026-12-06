package br.com.lojaderoupas.backup;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.lojaderoupas.ApiTestBase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class EstadoBackupApiTest extends ApiTestBase {

    private final Path arquivo = Path.of("target/backup-estado-teste.json");
    private final String agora = OffsetDateTime.now(ZoneId.of("America/Sao_Paulo")).withNano(0).toString();

    @AfterEach
    void limpar() throws Exception { Files.deleteIfExists(arquivo); }

    private void gravar(String json) throws Exception { Files.writeString(arquivo, json); }

    @Test
    void semNenhumBackupAvisaOAdministrador() {
        var e = get("/api/backup/estado").ok().corpo();
        assertThat(e.path("situacao").asText()).isEqualTo("SEM_BACKUP");
        assertThat(e.path("alerta").asBoolean()).isTrue();
    }

    @Test
    void backupRecenteEstaEmDia() throws Exception {
        gravar("{\"ultimaExecucao\":{\"sucesso\":true,\"fim\":\"%s\",\"arquivo\":\"a.lbk\"},\"ultimoSucesso\":{\"sucesso\":true,\"fim\":\"%s\",\"arquivo\":\"a.lbk\"}}".formatted(agora, agora));
        var e = get("/api/backup/estado").ok().corpo();
        assertThat(e.path("situacao").asText()).isEqualTo("OK");
        assertThat(e.path("alerta").asBoolean()).isFalse();
    }

    @Test
    void falhaEAtrasoGeramAlerta() throws Exception {
        String antigo = OffsetDateTime.now().minusDays(3).withNano(0).toString();
        gravar("{\"ultimaExecucao\":{\"sucesso\":false,\"fim\":\"%s\",\"etapaComFalha\":\"envio\",\"mensagem\":\"sem conexão\"},\"ultimoSucesso\":{\"fim\":\"%s\"}}".formatted(agora, antigo));
        var e = get("/api/backup/estado").ok().corpo();
        assertThat(e.path("situacao").asText()).isEqualTo("FALHA");
        assertThat(e.path("mensagem").asText()).contains("envio", "sem conexão");
        gravar("{\"ultimaExecucao\":{\"sucesso\":true,\"fim\":\"%s\"},\"ultimoSucesso\":{\"fim\":\"%s\"}}".formatted(antigo, antigo));
        assertThat(get("/api/backup/estado").ok().corpo().path("situacao").asText()).isEqualTo("ATRASADO");
        gravar("{quebrado");
        assertThat(get("/api/backup/estado").ok().corpo().path("situacao").asText()).isEqualTo("ILEGIVEL");
    }
}
