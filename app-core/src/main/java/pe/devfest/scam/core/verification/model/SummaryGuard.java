package pe.devfest.scam.core.verification.model;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Impide que el texto redactado por el modelo introduzca enlaces o dominios que no vienen de las herramientas. */
public final class SummaryGuard {

    private static final Pattern URL_OR_DOMAIN = Pattern.compile("(?i)\\b(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)\\b");

    private SummaryGuard() {
    }

    public static boolean acceptable(String text, String facts) {
        if (text == null || text.isBlank() || text.length() > 900) {
            return false;
        }
        String allowed = facts.toLowerCase(Locale.ROOT);
        Matcher m = URL_OR_DOMAIN.matcher(text);
        while (m.find()) {
            String host = m.group(1).toLowerCase(Locale.ROOT);
            if (!allowed.contains(host)) {
                return false;
            }
        }
        return true;
    }
}
