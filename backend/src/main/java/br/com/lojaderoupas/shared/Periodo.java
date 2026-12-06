package br.com.lojaderoupas.shared;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** Intervalo de datas fechado [de, ate]. */
public record Periodo(LocalDate de, LocalDate ate) {

    private static final long MAXIMO_DIAS = 366L * 5;

    public Periodo {
        Datas.filtro(de);
        Datas.filtro(ate);
        if (ate.isBefore(de)) throw ApiException.regra("PERIODO_INVALIDO", "A data inicial deve ser anterior à data final.");
        if (ChronoUnit.DAYS.between(de, ate) > MAXIMO_DIAS) throw ApiException.regra("PERIODO_INVALIDO", "O período máximo é de 5 anos.");
    }

    /** Sem datas informadas, usa o mês corrente até hoje. */
    public static Periodo ouMesAtual(LocalDate de, LocalDate ate, LocalDate hoje) {
        Datas.filtro(de);
        Datas.filtro(ate);
        LocalDate fim = ate != null ? ate : (de != null && de.isAfter(hoje) ? de : hoje);
        LocalDate inicio = de != null ? de : fim.withDayOfMonth(1);
        return new Periodo(inicio, fim);
    }

    public LocalDateTime inicio() { return de.atStartOfDay(); }
    public LocalDateTime fimExclusivo() { return ate.plusDays(1).atStartOfDay(); }
    public long dias() { return ChronoUnit.DAYS.between(de, ate) + 1; }
}
