package br.com.lojaderoupas.shared;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Erro(int status, String codigo, String mensagem, Map<String, String> campos) {
    public Erro(int status, String codigo, String mensagem) { this(status, codigo, mensagem, null); }
}
