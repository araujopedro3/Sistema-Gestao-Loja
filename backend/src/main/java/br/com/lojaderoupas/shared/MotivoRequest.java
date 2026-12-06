package br.com.lojaderoupas.shared;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MotivoRequest(@NotBlank(message = "Informe o motivo.") @Size(max = 200, message = "Use até 200 caracteres.") String motivo) {}
