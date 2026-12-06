package br.com.lojaderoupas.shared;

import org.springframework.http.HttpStatus;

/** Erro esperado, com código estável para o cliente e mensagem segura para exibição. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;

    public ApiException(HttpStatus status, String codigo, String mensagem) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
    }

    public static ApiException regra(String codigo, String mensagem) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, codigo, mensagem);
    }

    public static ApiException conflito(String codigo, String mensagem) {
        return new ApiException(HttpStatus.CONFLICT, codigo, mensagem);
    }

    public static ApiException naoEncontrado(String oQue) {
        return new ApiException(HttpStatus.NOT_FOUND, "NAO_ENCONTRADO", oQue + " não encontrado(a).");
    }

    public static ApiException requisicaoInvalida(String mensagem) {
        return new ApiException(HttpStatus.BAD_REQUEST, "REQUISICAO_INVALIDA", mensagem);
    }

    public HttpStatus getStatus() { return status; }
    public String getCodigo() { return codigo; }
}
