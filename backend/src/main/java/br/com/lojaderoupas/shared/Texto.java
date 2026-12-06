package br.com.lojaderoupas.shared;

public final class Texto {

    private Texto() {}

    /** Remove espaços das pontas; vazio vira null. */
    public static String limpar(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    public static String limparOuVazio(String s) {
        return s == null ? "" : s.strip();
    }

    public static String somenteDigitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    /** Padrão LIKE pelos dígitos de telefone/CPF; null quando a busca contém letras. */
    public static String contemDigitos(String s) {
        String d = somenteDigitos(s);
        return d.isEmpty() || s.codePoints().anyMatch(Character::isLetter) ? null : "%" + d + "%";
    }

    /** Padrão LIKE "contém", com curingas do usuário tratados como texto. Null = sem filtro. */
    public static String contem(String s) {
        String t = limpar(s);
        return t == null ? null : "%" + t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
