package br.com.lojaderoupas.security;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limita tentativas por par (rede de origem + e-mail), com um teto mais alto por rede.
 * A tentativa é contada antes da verificação da senha, para que requisições paralelas não furem o limite.
 * Em memória: o MVP roda em instância única.
 */
@Component
class LimitadorDeLogin {

    static final int MAXIMO_DE_CHAVES = 10_000;
    private static final int MULTIPLO_POR_REDE = 6;

    private record Janela(int tentativas, Instant expira) {}

    private final Map<String, Janela> janelas = new HashMap<>();
    private final Clock relogio;
    private final int maximo;
    private final Duration prazo;

    LimitadorDeLogin(Clock relogio, @Value("${app.login.max-tentativas}") int maximo, @Value("${app.login.bloqueio-minutos}") int minutos) {
        this.relogio = relogio;
        this.maximo = maximo;
        this.prazo = Duration.ofMinutes(minutos);
    }

    synchronized boolean permitir(String origem, String email) {
        String rede = rede(origem);
        Instant agora = relogio.instant();
        if (janelas.size() > MAXIMO_DE_CHAVES - 2) janelas.values().removeIf(j -> agora.isAfter(j.expira()));
        // Sob ataque distribuído, origens novas dividem um limite comum em vez de crescer a memória.
        if (janelas.size() > MAXIMO_DE_CHAVES - 2 && !janelas.containsKey(rede)) rede = "excedente";
        String par = rede + "|" + email;
        if (tentativas(par, agora) >= maximo || tentativas(rede, agora) >= maximo * MULTIPLO_POR_REDE) return false;
        contar(par, agora);
        contar(rede, agora);
        return true;
    }

    synchronized void teveSucesso(String origem, String email) {
        String rede = rede(origem);
        janelas.remove(rede + "|" + email);
        janelas.computeIfPresent(rede, (k, j) -> j.tentativas() <= 1 ? null : new Janela(j.tentativas() - 1, j.expira()));
    }

    synchronized int tamanho() { return janelas.size(); }

    private int tentativas(String chave, Instant agora) {
        Janela j = janelas.get(chave);
        return j == null || agora.isAfter(j.expira()) ? 0 : j.tentativas();
    }

    private void contar(String chave, Instant agora) {
        janelas.put(chave, new Janela(tentativas(chave, agora) + 1, agora.plus(prazo)));
    }

    /** IPv6: agrupa por /64, pois um único cliente controla todos os endereços da rede. */
    private static String rede(String origem) {
        if (origem == null || !origem.contains(":")) return String.valueOf(origem);
        try {
            if (InetAddress.getByName(origem) instanceof Inet6Address a) return HexFormat.of().formatHex(Arrays.copyOf(a.getAddress(), 8));
        } catch (UnknownHostException e) {
            // não é um endereço literal: usa o texto como está
        }
        return origem;
    }
}
