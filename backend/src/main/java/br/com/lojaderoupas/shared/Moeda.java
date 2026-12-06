package br.com.lojaderoupas.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Moeda {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private Moeda() {}

    /** Normaliza para 2 casas sem arredondar (a validação de entrada já limita as casas decimais). */
    public static BigDecimal de(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal arredondar(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_EVEN);
    }

    public static boolean positivo(BigDecimal v) { return v.signum() > 0; }
}
