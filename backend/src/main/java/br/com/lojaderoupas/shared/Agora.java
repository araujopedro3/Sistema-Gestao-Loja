package br.com.lojaderoupas.shared;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** Data e hora no fuso da loja. */
@Component
public class Agora {

    private final Clock relogio;

    Agora(Clock relogio) { this.relogio = relogio; }

    public LocalDateTime dataHora() { return LocalDateTime.now(relogio).truncatedTo(ChronoUnit.MICROS); }
    public LocalDate hoje() { return LocalDate.now(relogio); }

    /** Data informada pelo usuário (ou agora). Datas futuras são recusadas; tolera 1 min de diferença de relógio. */
    public LocalDateTime informadaOuAgora(LocalDateTime informada) {
        LocalDateTime agora = dataHora();
        if (informada == null) return agora;
        if (informada.getYear() > 2100 || informada.isAfter(agora.plusMinutes(1))) throw ApiException.regra("DATA_FUTURA", "A data não pode estar no futuro.");
        if (!Datas.valida(informada.toLocalDate())) throw ApiException.regra("DATA_INVALIDA", "Informe uma data válida.");
        return informada.truncatedTo(ChronoUnit.MICROS);
    }

    /** Até quanto tempo depois uma operação guardada no caixa sem conexão ainda é datada pelo momento do caixa. */
    public static final long DIAS_MAXIMOS_NA_FILA = 30;

    /**
     * Operação feita no caixa sem conexão e enviada depois pela fila: vale o momento em que foi feita no caixa
     * (instante com fuso, convertido para o fuso da loja). Envio imediato (até 2 min), relógio do caixa adiantado
     * ou momento com mais de 30 dias: vale o relógio do servidor, como sempre.
     */
    public LocalDateTime informadaOuDoCaixa(LocalDateTime informada, OffsetDateTime noCaixa) {
        if (informada != null) return informadaOuAgora(informada);
        return usaMomentoDoCaixa(null, noCaixa) ? doCaixa(noCaixa) : dataHora();
    }

    /** true quando a operação chegou atrasada pela fila e será datada pelo momento do caixa (para auditoria). */
    public boolean usaMomentoDoCaixa(LocalDateTime informada, OffsetDateTime noCaixa) {
        if (informada != null || noCaixa == null) return false;
        LocalDateTime caixa = doCaixa(noCaixa);
        LocalDateTime agora = dataHora();
        return caixa.isBefore(agora.minusMinutes(2)) && caixa.isAfter(agora.minusDays(DIAS_MAXIMOS_NA_FILA)) && Datas.valida(caixa.toLocalDate());
    }

    private LocalDateTime doCaixa(OffsetDateTime noCaixa) {
        return noCaixa.atZoneSameInstant(relogio.getZone()).toLocalDateTime().truncatedTo(ChronoUnit.MICROS);
    }
}
