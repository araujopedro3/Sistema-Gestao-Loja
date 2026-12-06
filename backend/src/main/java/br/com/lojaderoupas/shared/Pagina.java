package br.com.lojaderoupas.shared;

import java.util.List;

public record Pagina<T>(List<T> itens, long total, int pagina, int tamanho) {}
