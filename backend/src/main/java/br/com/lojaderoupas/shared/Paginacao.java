package br.com.lojaderoupas.shared;

import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Consultas paginadas de leitura. O SQL é sempre constante; valores entram como parâmetros. */
@Component
public class Paginacao {

    private static final int MAXIMO = 200;
    private final JdbcClient jdbc;

    Paginacao(JdbcClient jdbc) { this.jdbc = jdbc; }

    public <T> Pagina<T> buscar(Class<T> tipo, String colunas, String origem, String ordem, Map<String, ?> parametros, int pagina, int tamanho) {
        int p = Math.max(0, pagina);
        int t = Math.clamp(tamanho, 1, MAXIMO);
        long total = jdbc.sql("SELECT COUNT(*) " + origem).params(parametros).query(Long.class).single();
        var itens = jdbc.sql("SELECT " + colunas + " " + origem + " ORDER BY " + ordem + " LIMIT :_limite OFFSET :_salto")
            .params(parametros).param("_limite", t).param("_salto", (long) p * t).query(tipo).list();
        return new Pagina<>(itens, total, p, t);
    }
}
