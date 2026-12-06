package br.com.lojaderoupas.shared;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Executa uma operação no máximo uma vez por chave. A chave é gravada na mesma transação da operação:
 * se a operação falhar, a chave também é desfeita e pode ser reutilizada.
 */
@Component
public class Idempotencia {

    private static final int TENTATIVAS = 4;

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final Agora agora;

    Idempotencia(JdbcClient jdbc, PlatformTransactionManager tm, ObjectMapper json, Agora agora) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(tm);
        // 100 e 100.00 são o mesmo valor: a escrita do número não pode mudar a identidade da operação.
        this.json = json.copy().registerModule(new SimpleModule("valores-canonicos").addSerializer(BigDecimal.class, new StdSerializer<>(BigDecimal.class) {
            @Override
            public void serialize(BigDecimal v, JsonGenerator g, SerializerProvider p) throws IOException {
                g.writeString(v.stripTrailingZeros().toPlainString());
            }
        }));
        this.agora = agora;
    }

    private record Registro(String operacao, String hashDados, Long recursoId) {}

    private static class ChaveEmUso extends RuntimeException {}

    /** Devolve o id do recurso criado agora ou na execução anterior com a mesma chave e os mesmos dados. */
    public long executar(String chave, String operacao, Object dados, LongSupplier acao) {
        String k = validar(chave);
        String hash = hash(dados);
        for (int i = 1; ; i++) {
            var existente = jdbc.sql("SELECT operacao, hash_dados, recurso_id FROM operacao_idempotente WHERE chave = ?")
                .param(k).query(Registro.class).optional();
            if (existente.isPresent()) {
                var r = existente.get();
                if (!r.operacao().equals(operacao) || !r.hashDados().equals(hash)) {
                    throw ApiException.conflito("OPERACAO_DUPLICADA", "Esta operação já foi confirmada com outros dados. Atualize a tela e confira antes de repetir.");
                }
                return r.recursoId();
            }
            try {
                return tx.execute(s -> {
                    try {
                        jdbc.sql("INSERT INTO operacao_idempotente (chave, operacao, hash_dados, criado_em) VALUES (?, ?, ?, ?)")
                            .params(k, operacao, hash, agora.dataHora()).update();
                    } catch (DuplicateKeyException e) {
                        throw new ChaveEmUso();
                    }
                    long recurso = acao.getAsLong();
                    jdbc.sql("UPDATE operacao_idempotente SET recurso_id = ? WHERE chave = ?").params(recurso, k).update();
                    return recurso;
                });
            } catch (ChaveEmUso e) {
                if (i >= TENTATIVAS) throw ApiException.conflito("TENTE_NOVAMENTE", "A operação está em processamento. Tente novamente.");
            } catch (ConcurrencyFailureException e) {
                if (i >= TENTATIVAS) throw e;
            }
        }
    }

    private static String validar(String chave) {
        try {
            return UUID.fromString(chave).toString();
        } catch (IllegalArgumentException e) {
            throw ApiException.requisicaoInvalida("Cabeçalho Idempotency-Key inválido.");
        }
    }

    private String hash(Object dados) {
        try {
            byte[] bytes = json.writeValueAsString(dados).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
