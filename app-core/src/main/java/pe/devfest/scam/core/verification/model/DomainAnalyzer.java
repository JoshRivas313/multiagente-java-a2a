package pe.devfest.scam.core.verification.model;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Analisis lexico puro de URLs/dominios (sin DNS, sin HTTP). */
public final class DomainAnalyzer {

    public enum Lookalike { NONE, EMBEDS_OFFICIAL_NAME, SIMILAR_SPELLING }

    private static final Set<String> MULTI_SUFFIX = Set.of(
            "com.pe", "org.pe", "gob.pe", "edu.pe", "net.pe", "co.uk", "com.ar", "com.mx", "com.br", "com.co", "com.ec");
    private static final Set<String> SHORTENERS = Set.of(
            "bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "rb.gy", "shorturl.at", "ow.ly");
    private static final Set<String> RISKY_TLDS = Set.of(
            "top", "xyz", "click", "icu", "live", "work", "support", "country", "gq", "tk", "ml", "cf", "ga", "zip", "mov");

    private DomainAnalyzer() {
    }

    public static HostAnalysis analyze(String input) {
        String raw = input == null ? "" : input.trim();
        boolean explicitHttp = raw.regionMatches(true, 0, "http://", 0, 7);
        String candidate = raw.contains("://") ? raw : "https://" + raw;
        String host;
        boolean userInfo = false;
        try {
            URI uri = URI.create(candidate);
            host = uri.getHost();
            userInfo = uri.getUserInfo() != null;
        } catch (IllegalArgumentException e) {
            host = null;
        }
        if (host == null || host.isBlank()) {
            return new HostAnalysis(raw, "", "", "", false, false, false, false, explicitHttp, userInfo, 0, false,
                    List.of("No se pudo interpretar un host valido"));
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        boolean ip = host.matches("\\d{1,3}(\\.\\d{1,3}){3}") || host.contains(":");
        String[] labels = host.split("\\.");
        String registrable = host;
        int depth = 0;
        if (!ip && labels.length >= 2) {
            String lastTwo = labels[labels.length - 2] + "." + labels[labels.length - 1];
            int take = MULTI_SUFFIX.contains(lastTwo) && labels.length >= 3 ? 3 : 2;
            StringBuilder sb = new StringBuilder();
            for (int i = labels.length - take; i < labels.length; i++) {
                sb.append(sb.length() == 0 ? "" : ".").append(labels[i]);
            }
            registrable = sb.toString();
            depth = labels.length - take;
        }
        String label = registrable.contains(".") && !ip ? registrable.substring(0, registrable.indexOf('.')) : registrable;
        String tld = labels[labels.length - 1];

        List<String> indicators = new ArrayList<>();
        boolean punycode = host.contains("xn--");
        boolean shortener = SHORTENERS.contains(registrable);
        boolean risky = RISKY_TLDS.contains(tld);
        boolean forbidden = isForbiddenTarget(host);
        if (ip) {
            indicators.add("El enlace usa una direccion IP en lugar de un dominio");
        }
        if (punycode) {
            indicators.add("El dominio usa codificacion punycode (posible suplantacion con caracteres parecidos)");
        }
        if (shortener) {
            indicators.add("Es un acortador de enlaces: oculta el destino real");
        }
        if (risky) {
            indicators.add("La extension ." + tld + " es frecuente en campanas de phishing");
        }
        if (explicitHttp) {
            indicators.add("El enlace no usa HTTPS");
        }
        if (userInfo) {
            indicators.add("El enlace contiene credenciales embebidas antes del @");
        }
        if (depth >= 3) {
            indicators.add("Tiene muchos subdominios (" + depth + ")");
        }
        if (forbidden) {
            indicators.add("Apunta a una direccion interna o reservada; nunca se consulta");
        }
        return new HostAnalysis(raw, host, registrable, label, ip, punycode, shortener, risky, explicitHttp, userInfo, depth, forbidden, indicators);
    }

    /** Proteccion SSRF: destinos locales, privados o de metadatos nunca se consultan. */
    public static boolean isForbiddenTarget(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.equals("localhost") || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal") || h.endsWith(".lan")) {
            return true;
        }
        if (h.equals("::1") || h.startsWith("[::1") || h.startsWith("fc") && h.contains(":") || h.startsWith("fe80")) {
            return true;
        }
        if (h.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            String[] p = h.split("\\.");
            int a = Integer.parseInt(p[0]);
            int b = Integer.parseInt(p[1]);
            return a == 10 || a == 127 || a == 0 || (a == 169 && b == 254) || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168) || (a == 100 && b >= 64 && b <= 127);
        }
        return false;
    }

    /** Compara el dominio con los oficiales: ¿lo imita sin serlo? */
    public static Lookalike lookalike(HostAnalysis host, Collection<String> officialRegistrables) {
        if (host.ipLiteral() || host.registrableLabel().isBlank()) {
            return Lookalike.NONE;
        }
        Lookalike result = Lookalike.NONE;
        for (String official : officialRegistrables) {
            if (official.equalsIgnoreCase(host.registrableDomain())) {
                return Lookalike.NONE;
            }
            String officialLabel = official.substring(0, official.indexOf('.'));
            if (host.registrableLabel().contains(officialLabel) || containsAsSubdomainLabel(host.host(), officialLabel)) {
                return Lookalike.EMBEDS_OFFICIAL_NAME;
            }
            if (officialLabel.length() >= 6 && levenshtein(host.registrableLabel(), officialLabel) <= 2) {
                result = Lookalike.SIMILAR_SPELLING;
            }
        }
        return result;
    }

    private static boolean containsAsSubdomainLabel(String host, String label) {
        for (String l : host.split("\\.")) {
            if (l.equals(label)) {
                return true;
            }
        }
        return false;
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
