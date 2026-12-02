package br.edu.pucgoias.app.util;

/** Formata números nacionais sem completar DDD, acrescentar dígitos ou reinterpretar números internacionais. */
public final class TelefoneBrasileiro {
    private TelefoneBrasileiro() { }

    public static String digitos(String value) {
        StringBuilder result = new StringBuilder();
        if (value != null) for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') result.append(c);
        }
        return result.toString();
    }

    public static boolean nacional(String value) {
        if (value == null) return true;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(c >= '0' && c <= '9') && c != '(' && c != ')' && c != '-' && !Character.isWhitespace(c)) return false;
        }
        return digitos(value).length() <= 11;
    }

    public static String formatar(String value) {
        if (value == null) return "";
        if (!nacional(value)) return value;
        String number = digitos(value);
        if (number.isEmpty()) return "";
        if (number.length() < 2) return "(" + number;
        String prefix = "(" + number.substring(0, 2) + ")";
        if (number.length() == 2) return prefix;
        String local = number.substring(2);
        int group = number.length() == 11 ? 5 : 4;
        return prefix + " " + (local.length() <= group ? local : local.substring(0, group) + "-" + local.substring(group));
    }

    /** Mantém a representação já salva se só a máscara mudou; números novos nacionais seguem como dígitos. */
    public static String paraSalvar(String value, String original) {
        String current = value == null ? "" : value.trim();
        String previous = original == null ? "" : original.trim();
        if (current.isEmpty()) return "";
        if (nacional(current) && nacional(previous) && digitos(current).equals(digitos(previous))) return previous;
        return nacional(current) ? digitos(current) : current;
    }

    static int contarAte(String value, int end) {
        int digits = 0;
        for (int i = 0; i < Math.min(Math.max(end, 0), value.length()); i++)
            if (value.charAt(i) >= '0' && value.charAt(i) <= '9') digits++;
        return digits;
    }

    static int posicao(String formatted, int digits) {
        if (digits <= 0) return 0;
        int seen = 0;
        for (int i = 0; i < formatted.length(); i++) {
            char c = formatted.charAt(i);
            if (c >= '0' && c <= '9' && ++seen == digits) return i + 1;
        }
        return formatted.length();
    }
}
