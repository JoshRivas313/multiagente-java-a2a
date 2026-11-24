package pe.devfest.scam.auditor.model;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rechaza narrativas del modelo que citen dominios o enlaces ausentes de los hechos auditados. */
public final class NarrativeGuard {

    private static final Pattern URL_OR_DOMAIN = Pattern.compile("(?i)\\b(?:https?://)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)\\b");

    private NarrativeGuard() {
    }

    public static boolean acceptable(String text, String facts) {
        if (text == null || text.isBlank() || text.length() > 1200) {
            return false;
        }
        String allowed = facts.toLowerCase(Locale.ROOT);
        Matcher m = URL_OR_DOMAIN.matcher(text);
        while (m.find()) {
            if (!allowed.contains(m.group(1).toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }
}
