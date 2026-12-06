package br.com.lojaderoupas.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.CannotCreateTransactionException;

class TratadorDeErrosTest {

    private final TratadorDeErros tratador = new TratadorDeErros();

    @Test
    void bancoForaDoArViraIndisponivelParaAFilaTentarDeNovo() {
        for (Exception e : new Exception[] {
            new CannotCreateTransactionException("sem conexão"),
            new CannotGetJdbcConnectionException("sem conexão"),
            new QueryTimeoutException("demorou")}) {
            var r = tratador.bancoIndisponivel(e);
            assertThat(r.getStatusCode().value()).as(e.getClass().getSimpleName()).isEqualTo(503);
            assertThat(r.getBody().codigo()).isEqualTo("BANCO_INDISPONIVEL");
        }
    }

    @Test
    void travaConcorrenteContinuaSendoTenteNovamente() {
        var r = tratador.concorrencia(new CannotAcquireLockException("lock"));
        assertThat(r.getStatusCode().value()).isEqualTo(409);
    }
}
