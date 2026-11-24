package pe.devfest.scam.core.common.model;

/** Evita inyeccion de saltos de linea y filtra datos sensibles de lo que se escribe en logs. */
public final class LogSanitizer {

    private LogSanitizer() {
    }

    public static String safe(String value) {
        if (value == null) {
            return "";
        }
        String s = value.replaceAll("[\\p{Cntrl}]", " ").trim();
        s = s.replaceAll("(?i)(password|clave|token|pin|cvv)\\s*[:=]\\s*\\S+", "$1=***");
        return s.length() > 120 ? s.substring(0, 117) + "..." : s;
    }
}
