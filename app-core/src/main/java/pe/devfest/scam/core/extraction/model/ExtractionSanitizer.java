package pe.devfest.scam.core.extraction.model;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.ExtractedClaim;
import pe.devfest.scam.contracts.VisualResponse;

/**
 * Reglas de negocio puras: valida el borrador del modelo, descarta lo que no esta respaldado por el
 * texto observado y deriva afirmaciones objetivas de forma determinista.
 * El modelo propone; Java decide que se acepta.
 */
public final class ExtractionSanitizer {

    static final int MAX_TEXT = 4000;
    static final int MAX_ITEMS = 20;
    private static final Pattern URL_PATTERN = Pattern.compile("(?i)\\bhttps?://[^\\s\"'<>()\\[\\]]+");
    private static final Pattern URGENCY = Pattern.compile(
            "(?i)(suspendid|bloquead|\\b24\\s*horas|urgente|inmediat|ultimo aviso|último aviso|vence|caduca|cancelad)");
    private static final Pattern CREDENTIALS = Pattern.compile(
            "(?i)(\\bclave\\b|contraseña|contrasena|password|\\bpin\\b|\\bcvv\\b|token|datos personales|valide sus datos|ingrese sus datos|tarjeta)");
    private static final Pattern PAYMENT = Pattern.compile("(?i)(pague|transfiera|deposite|depósito|giro|pago inmediato)");
    private static final Pattern OFFICIAL = Pattern.compile("(?i)(oficial|autorizad|aprobad|verificad)");
    private static final Pattern SENDER_SHAPE = Pattern.compile("^[+0-9A-Za-z .\\-]{3,32}$");

    private ExtractionSanitizer() {
    }

    public static VisualResponse sanitize(String evidenceId, ModelDraft draft, String modelName) {
        List<String> notes = new ArrayList<>();
        String text = clean(draft.extractedText(), MAX_TEXT);

        Set<String> urls = new LinkedHashSet<>();
        for (String candidate : safe(draft.urls())) {
            String url = stripTrailingPunctuation(candidate == null ? "" : candidate.trim());
            if (!isHttpUrl(url)) {
                notes.add("URL descartada por formato invalido: " + abbreviate(url));
            } else if (!text.toLowerCase(Locale.ROOT).contains(url.toLowerCase(Locale.ROOT))) {
                notes.add("URL descartada por no aparecer en el texto observado: " + abbreviate(url));
            } else {
                urls.add(url);
            }
        }
        Matcher m = URL_PATTERN.matcher(text);
        while (m.find()) {
            String url = stripTrailingPunctuation(m.group());
            if (isHttpUrl(url)) {
                urls.add(url);
            }
        }

        List<String> senders = new ArrayList<>();
        for (String s : safe(draft.senders())) {
            String v = s == null ? "" : s.trim();
            if (!v.isEmpty() && SENDER_SHAPE.matcher(v).matches() && !senders.contains(v)) {
                senders.add(v);
            }
        }
        List<String> orgs = new ArrayList<>();
        for (String o : safe(draft.organizations())) {
            String v = clean(o, 80);
            if (!v.isEmpty() && !orgs.contains(v)) {
                orgs.add(v);
            }
        }

        // Las afirmaciones se derivan SOLO de campos validados y de reglas deterministas: lo que el modelo
        // declare como "claims" no se acepta tal cual (evita afirmaciones inventadas o duplicadas).
        Map<String, ExtractedClaim> claims = new LinkedHashMap<>();
        for (String url : urls) {
            put(claims, ClaimType.URL, url, "El mensaje contiene el enlace " + url, url);
        }
        for (String sender : senders) {
            put(claims, ClaimType.SENDER, sender, "El mensaje proviene de " + sender, sender);
        }
        for (String org : orgs) {
            put(claims, ClaimType.ORGANIZATION, org, "El mensaje dice provenir de " + org, org);
        }
        addPattern(claims, text, URGENCY, ClaimType.URGENCY, "El mensaje impone urgencia o una amenaza de suspension");
        addPattern(claims, text, CREDENTIALS, ClaimType.CREDENTIAL_REQUEST, "El mensaje solicita datos o credenciales");
        addPattern(claims, text, PAYMENT, ClaimType.PAYMENT_REQUEST, "El mensaje solicita un pago o transferencia");
        deriveOfficialAssertions(claims, text, urls);

        List<ExtractedClaim> numbered = new ArrayList<>();
        int i = 1;
        for (ExtractedClaim c : claims.values()) {
            if (i > 40) {
                break;
            }
            numbered.add(new ExtractedClaim("c" + i++, c.type(), c.value(), c.text(), c.quote()));
        }
        String note = notes.isEmpty() ? "Validado por reglas Java." : "Validado por reglas Java. " + String.join(" | ", notes);
        return new VisualResponse(evidenceId, text, limit(new ArrayList<>(urls)), limit(senders), limit(orgs), numbered, modelName, note);
    }

    /** Una afirmacion de oficialidad exige que la propia evidencia lo diga cerca de una URL. */
    private static void deriveOfficialAssertions(Map<String, ExtractedClaim> claims, String text, Set<String> urls) {
        for (String url : urls) {
            int at = text.toLowerCase(Locale.ROOT).indexOf(url.toLowerCase(Locale.ROOT));
            if (at < 0) {
                continue;
            }
            // Solo cuenta la ORACION que contiene el enlace (los puntos dentro de un dominio no cierran oraciones).
            int from = at;
            while (from > 0 && !isSentenceEnd(text, from - 1)) {
                from--;
            }
            int to = at + url.length();
            while (to < text.length() && !isSentenceEnd(text, to)) {
                to++;
            }
            String sentence = text.substring(from, Math.min(text.length(), to + 1)).trim();
            if (OFFICIAL.matcher(sentence).find()) {
                put(claims, ClaimType.OFFICIAL_ASSERTION, url,
                        "La evidencia afirma que " + url + " es un canal oficial", abbreviate(sentence.replaceAll("\\s+", " ")));
            }
        }
    }

    /** Fin de oracion: salto de linea, o [.!?] seguido de espacio o fin de texto. */
    private static boolean isSentenceEnd(String text, int i) {
        char c = text.charAt(i);
        if (c == '\n') {
            return true;
        }
        return (c == '.' || c == '!' || c == '?') && (i + 1 >= text.length() || Character.isWhitespace(text.charAt(i + 1)));
    }

    private static void addPattern(Map<String, ExtractedClaim> claims, String text, Pattern p, ClaimType type, String description) {
        Matcher m = p.matcher(text);
        if (m.find()) {
            int from = Math.max(0, m.start() - 40);
            int to = Math.min(text.length(), m.end() + 60);
            put(claims, type, null, description, text.substring(from, to).replaceAll("\\s+", " ").trim());
        }
    }

    private static void put(Map<String, ExtractedClaim> claims, ClaimType type, String value, String text, String quote) {
        String key = type + "|" + (value == null ? "" : value.toLowerCase(Locale.ROOT));
        claims.putIfAbsent(key, new ExtractedClaim(null, type, value, text, quote));
    }

    public static boolean isHttpUrl(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            return scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String stripTrailingPunctuation(String url) {
        String u = url;
        while (!u.isEmpty() && ".,;:!?".indexOf(u.charAt(u.length() - 1)) >= 0) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static String abbreviate(String s) {
        return s.length() > 80 ? s.substring(0, 77) + "..." : s;
    }

    private static <T> List<T> safe(List<T> l) {
        return l == null ? List.of() : l;
    }

    private static <T> List<T> limit(List<T> l) {
        return l.size() > MAX_ITEMS ? new ArrayList<>(l.subList(0, MAX_ITEMS)) : l;
    }
}
