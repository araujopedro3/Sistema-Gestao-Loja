package br.com.lojaderoupas.financeiro;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ParcelasTest {

    private static BigDecimal soma(java.util.List<Parcelas.Parcela> p) {
        return p.stream().map(Parcelas.Parcela::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void divideEmPartesIguaisEOsCentavosVaoParaAPrimeira() {
        var p = Parcelas.gerar(new BigDecimal("100.00"), 3, LocalDate.of(2026, 12, 10));
        assertThat(p).extracting(Parcelas.Parcela::valor).containsExactly(new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33"));
        assertThat(soma(p)).isEqualByComparingTo("100.00");
        assertThat(p).extracting(Parcelas.Parcela::numero).containsExactly(1, 2, 3);
    }

    @Test
    void somaSempreIgualAoTotal() {
        for (int n = 1; n <= Parcelas.MAXIMO; n++) {
            for (String v : new String[] {"0.24", "1.00", "99.99", "1234.57", "10000.01"}) {
                if (new BigDecimal(v).compareTo(BigDecimal.valueOf(n, 2)) < 0) continue;
                assertThat(soma(Parcelas.gerar(new BigDecimal(v), n, LocalDate.of(2026, 1, 1)))).as("%s em %dx", v, n).isEqualByComparingTo(v);
            }
        }
    }

    @Test
    void vencimentosMensaisPreservamODiaQuandoPossivel() {
        var p = Parcelas.gerar(new BigDecimal("300.00"), 4, LocalDate.of(2027, 1, 31));
        assertThat(p).extracting(Parcelas.Parcela::vencimento)
            .containsExactly(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31), LocalDate.of(2027, 4, 30));
    }

    @Test
    void recusaQuantidadeOuValorInvalidos() {
        assertThatThrownBy(() -> Parcelas.gerar(new BigDecimal("10"), 0, LocalDate.now())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Parcelas.gerar(new BigDecimal("10"), 25, LocalDate.now())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Parcelas.gerar(new BigDecimal("0.02"), 3, LocalDate.now())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Parcelas.gerar(BigDecimal.ZERO, 1, LocalDate.now())).isInstanceOf(IllegalArgumentException.class);
    }
}
