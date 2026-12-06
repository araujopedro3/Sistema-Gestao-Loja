package br.com.lojaderoupas.shared;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Limites de datas aceitas pelo sistema; fora deles o banco ou o calendário corromperiam o valor. */
public final class Datas {

    private static final int ANO_MINIMO = 2000;
    private static final int ANO_MAXIMO = 2100;

    private Datas() {}

    public static boolean valida(LocalDate d) {
        return d.getYear() >= ANO_MINIMO && d.getYear() <= ANO_MAXIMO;
    }

    /** Data opcional de formulário. */
    public static LocalDate exigirValida(LocalDate d) {
        if (d != null && !valida(d)) throw ApiException.regra("DATA_INVALIDA", "Informe uma data válida.");
        return d;
    }

    /** Filtro "de": início do dia, ou null. */
    public static LocalDateTime inicioDoDia(LocalDate d) {
        return filtro(d) == null ? null : d.atStartOfDay();
    }

    /** Filtro "até": início do dia seguinte (limite exclusivo), ou null. */
    public static LocalDateTime fimDoDia(LocalDate d) {
        return filtro(d) == null ? null : d.plusDays(1).atStartOfDay();
    }

    public static LocalDate filtro(LocalDate d) {
        if (d != null && !valida(d)) throw ApiException.regra("PERIODO_INVALIDO", "Informe um período válido.");
        return d;
    }
}
