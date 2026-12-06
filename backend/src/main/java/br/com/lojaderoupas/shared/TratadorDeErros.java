package br.com.lojaderoupas.shared;

import java.util.LinkedHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
class TratadorDeErros {

    private static final Logger log = LoggerFactory.getLogger(TratadorDeErros.class);

    private static ResponseEntity<Erro> resposta(HttpStatusCode status, String codigo, String mensagem) {
        return ResponseEntity.status(status).body(new Erro(status.value(), codigo, mensagem));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Erro> api(ApiException e) {
        return resposta(e.getStatus(), e.getCodigo(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Erro> validacao(MethodArgumentNotValidException e) {
        var campos = new LinkedHashMap<String, String>();
        e.getFieldErrors().forEach(f -> campos.putIfAbsent(f.getField(), f.getDefaultMessage()));
        e.getGlobalErrors().forEach(g -> campos.putIfAbsent("_geral", g.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new Erro(400, "VALIDACAO", "Confira os campos destacados.", campos));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        ServletRequestBindingException.class, HandlerMethodValidationException.class, MultipartException.class})
    ResponseEntity<Erro> requisicaoInvalida(Exception e) {
        if (e instanceof MaxUploadSizeExceededException) {
            return resposta(HttpStatus.PAYLOAD_TOO_LARGE, "ARQUIVO_GRANDE", "O arquivo excede o tamanho máximo de 8 MB.");
        }
        return resposta(HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA", "Requisição inválida ou mal formatada.");
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<Erro> concorrencia(ConcurrencyFailureException e) {
        log.warn("Conflito de concorrência: {}", e.getClass().getSimpleName());
        return resposta(HttpStatus.CONFLICT, "TENTE_NOVAMENTE", "O registro está sendo alterado por outra operação. Tente novamente.");
    }

    /**
     * Banco de dados fora do ar ou sem resposta: 503 (indisponível), não 500. A fila offline do caixa trata 503 como
     * "tentar de novo depois" e mantém a venda guardada, em vez de marcá-la como recusada (auditoria, achado M3).
     */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class,
        TransientDataAccessResourceException.class, QueryTimeoutException.class})
    ResponseEntity<Erro> bancoIndisponivel(Exception e) {
        log.error("Banco de dados indisponível: {}", e.getClass().getSimpleName());
        return resposta(HttpStatus.SERVICE_UNAVAILABLE, "BANCO_INDISPONIVEL",
            "O banco de dados não está respondendo. Se estiver no caixa, a venda fica guardada e é enviada quando ele voltar.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Erro> integridade(DataIntegrityViolationException e) {
        // A mensagem do driver pode conter dados pessoais (ex.: CPF); registra apenas o tipo.
        log.warn("Violação de integridade: {}", e.getClass().getSimpleName());
        return resposta(HttpStatus.CONFLICT, "CONFLITO", "A operação conflita com dados já cadastrados.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Erro> inesperado(Exception e) {
        if (e instanceof ErrorResponse er && er.getStatusCode().is4xxClientError()) {
            var s = er.getStatusCode();
            return switch (s.value()) {
                case 404 -> resposta(s, "NAO_ENCONTRADO", "Recurso não encontrado.");
                case 405 -> resposta(s, "METODO_NAO_PERMITIDO", "Operação não permitida para este recurso.");
                default -> resposta(s, "REQUISICAO_INVALIDA", "Requisição inválida.");
            };
        }
        log.error("Erro inesperado", e);
        return resposta(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO", "Ocorreu um erro inesperado. Tente novamente.");
    }
}
