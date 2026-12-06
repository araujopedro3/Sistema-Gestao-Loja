package br.com.lojaderoupas.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LimitadorDeLoginTest {

    private Instant agora = Instant.parse("2026-01-01T10:00:00Z");
    private final Clock relogio = new Clock() {
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return agora; }
    };
    private final LimitadorDeLogin limitador = new LimitadorDeLogin(relogio, 5, 15);

    private void gastar(String ip, String email, int n) { for (int i = 0; i < n; i++) limitador.permitir(ip, email); }

    @Test
    void bloqueiaOParOrigemEmailAposOLimite() {
        gastar("10.0.0.1", "a@x.com", 5);
        assertThat(limitador.permitir("10.0.0.1", "a@x.com")).isFalse();
        assertThat(limitador.permitir("10.0.0.1", "outro@x.com")).as("outro e-mail na mesma rede não é bloqueado").isTrue();
        assertThat(limitador.permitir("10.0.0.2", "a@x.com")).as("mesmo e-mail em outra rede não é bloqueado").isTrue();
    }

    @Test
    void liberaDepoisDoPrazo() {
        gastar("10.0.0.1", "a@x.com", 6);
        agora = agora.plus(Duration.ofMinutes(16));
        assertThat(limitador.permitir("10.0.0.1", "a@x.com")).isTrue();
    }

    @Test
    void sucessoZeraOContadorDoPar() {
        gastar("10.0.0.1", "a@x.com", 4);
        limitador.teveSucesso("10.0.0.1", "a@x.com");
        gastar("10.0.0.1", "a@x.com", 4);
        assertThat(limitador.permitir("10.0.0.1", "a@x.com")).isTrue();
    }

    @Test
    void temTetoPorOrigemParaVariosEmails() {
        IntStream.range(0, 30).forEach(i -> limitador.permitir("10.0.0.1", "u" + i + "@x.com"));
        assertThat(limitador.permitir("10.0.0.1", "novo@x.com")).isFalse();
    }

    @Test
    void enderecosDaMesmaRedeIpv6CompartilhamOLimite() {
        IntStream.range(0, 5).forEach(i -> limitador.permitir("2001:db8:1:2::" + i, "a@x.com"));
        assertThat(limitador.permitir("2001:db8:1:2:ffff::9", "a@x.com")).isFalse();
        assertThat(limitador.permitir("2001:db8:1:3::1", "a@x.com")).isTrue();
    }

    @Test
    void memoriaLimitadaMesmoComMuitasOrigens() {
        IntStream.range(0, 40_000).forEach(i -> limitador.permitir("10." + (i >> 16) + "." + (i >> 8 & 255) + "." + (i & 255), "a@x.com"));
        assertThat(limitador.tamanho()).isLessThanOrEqualTo(LimitadorDeLogin.MAXIMO_DE_CHAVES + 2);
    }
}
