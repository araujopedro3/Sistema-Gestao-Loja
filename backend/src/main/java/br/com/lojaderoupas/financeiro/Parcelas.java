package br.com.lojaderoupas.financeiro;

import br.com.lojaderoupas.shared.Moeda;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Crediário sem juros: divide o valor em parcelas mensais iguais; os centavos que sobram vão para a primeira parcela. */
public final class Parcelas {

    public static final int MAXIMO = 24;

    public record Parcela(int numero, LocalDate vencimento, BigDecimal valor) {}

    private Parcelas() {}

    public static List<Parcela> gerar(BigDecimal total, int quantidade, LocalDate primeiroVencimento) {
        if (quantidade < 1 || quantidade > MAXIMO) throw new IllegalArgumentException("Quantidade de parcelas inválida");
        BigDecimal valor = Moeda.de(total);
        if (valor.signum() <= 0) throw new IllegalArgumentException("Valor inválido");
        BigDecimal base = valor.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.DOWN);
        if (base.signum() == 0) throw new IllegalArgumentException("Valor menor que o número de parcelas");
        BigDecimal resto = valor.subtract(base.multiply(BigDecimal.valueOf(quantidade)));
        var parcelas = new ArrayList<Parcela>(quantidade);
        for (int i = 0; i < quantidade; i++) {
            // plusMonths a partir da 1ª data: 31/01 → 28/02 → 31/03 (não "encolhe" o dia nas seguintes).
            parcelas.add(new Parcela(i + 1, primeiroVencimento.plusMonths(i), i == 0 ? base.add(resto) : base));
        }
        return List.copyOf(parcelas);
    }
}
