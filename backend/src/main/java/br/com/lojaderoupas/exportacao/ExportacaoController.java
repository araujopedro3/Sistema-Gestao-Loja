package br.com.lojaderoupas.exportacao;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import com.fasterxml.jackson.core.JsonEncoding;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exportação de todos os dados em JSON, para conferência e arquivo pessoal.
 * Não substitui o backup cifrado: a recuperação oficial é a restauração do backup (docs/BACKUP.md).
 * Ficam de fora a senha do administrador, as chaves técnicas de idempotência e o IP do registro de atividades.
 *
 * Gravada em fluxo: cada linha lida do banco (cursor do MySQL) é escrita direto na resposta, sem montar o arquivo
 * na memória — com anos de dados, o modo anterior esgotava a memória e travava o sistema (auditoria, achado A1).
 */
@RestController
@RequestMapping("/api/exportacao")
class ExportacaoController {

    static final List<String> TABELAS = List.of("loja", "categoria", "marca", "fornecedor", "cliente", "produto", "variacao_produto", "imagem_produto",
        "venda", "item_venda", "movimentacao_estoque", "conta_receber", "recebimento", "alocacao_recebimento", "lancamento_caderneta",
        "conta_pagar", "pagamento_realizado");

    private static final Logger log = LoggerFactory.getLogger(ExportacaoController.class);

    /** Uma exportação por vez: duas simultâneas dobrariam a carga sem utilidade. */
    private static final AtomicBoolean EM_ANDAMENTO = new AtomicBoolean();

    private final JdbcTemplate cursor;
    private final ObjectMapper json;
    /** Sem flush a cada valor: com milhões de células, cada flush viraria um pacote de rede. */
    private final ObjectWriter valores;
    private final AuditoriaService auditoria;
    private final Agora agora;

    ExportacaoController(DataSource dataSource, ObjectMapper json, AuditoriaService auditoria, Agora agora) {
        this.cursor = new JdbcTemplate(dataSource);
        // MySQL Connector/J: fetch size MIN_VALUE = resultado em fluxo, linha a linha (não carrega a tabela na memória).
        this.cursor.setFetchSize(Integer.MIN_VALUE);
        this.json = json;
        this.valores = json.writer().without(SerializationFeature.FLUSH_AFTER_WRITE_VALUE);
        this.auditoria = auditoria;
        this.agora = agora;
    }

    /** REPEATABLE READ: todas as tabelas vêm do mesmo instante (instantâneo do InnoDB), coerentes entre si. */
    @GetMapping
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    void exportar(HttpServletResponse resposta) throws IOException {
        if (!EM_ANDAMENTO.compareAndSet(false, true)) {
            throw ApiException.conflito("EXPORTACAO_EM_ANDAMENTO", "Já existe uma exportação em andamento. Aguarde terminar.");
        }
        try {
            auditoria.registrar("DADOS_EXPORTADOS", "LOJA", null, null);
            String arquivo = "loja-dados-" + agora.dataHora().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".json";
            resposta.setContentType(MediaType.APPLICATION_JSON_VALUE);
            resposta.setCharacterEncoding("UTF-8");
            resposta.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + arquivo + "\"");
            try (JsonGenerator g = json.createGenerator(resposta.getOutputStream(), JsonEncoding.UTF8)) {
                g.writeStartObject();
                g.writeStringField("formato", "loja-roupas-exportacao");
                g.writeNumberField("versao", 1);
                g.writeStringField("geradoEm", agora.dataHora().toString());
                tabela(g, "usuario", "SELECT id, nome, email, ativo, ultimo_login_em, criado_em FROM usuario ORDER BY id");
                for (String t : TABELAS) tabela(g, t, "SELECT * FROM " + t + " ORDER BY id");
                // Registro de atividades sem o endereço de rede (IP).
                tabela(g, "auditoria", "SELECT id, data_hora, usuario_id, acao, entidade, entidade_id, detalhes FROM auditoria ORDER BY id");
                g.writeEndObject();
            }
        } catch (UncheckedIOException e) {
            // Cliente fechou a conexão no meio do download: nada a desfazer (a exportação só lê).
            log.warn("Exportação interrompida: {}", e.getCause().getClass().getSimpleName());
        } finally {
            EM_ANDAMENTO.set(false);
        }
    }

    /** SQL constante (nomes de tabela fixos no código), escrito linha a linha. */
    private void tabela(JsonGenerator g, String nome, String sql) throws IOException {
        g.writeArrayFieldStart(nome);
        cursor.query(sql, (ResultSet rs) -> {
            try {
                ResultSetMetaData m = rs.getMetaData();
                g.writeStartObject();
                for (int i = 1; i <= m.getColumnCount(); i++) {
                    g.writeFieldName(m.getColumnLabel(i));
                    valores.writeValue(g, JdbcUtils.getResultSetValue(rs, i));
                }
                g.writeEndObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        g.writeEndArray();
        g.flush();
    }
}
