package pe.devfest.scam.core.verification.model;

import java.util.List;

/** Resultado del analisis lexico de un host. No implica ninguna consulta de red. */
public record HostAnalysis(
        String input,
        String host,
        String registrableDomain,
        String registrableLabel,
        boolean ipLiteral,
        boolean punycode,
        boolean shortener,
        boolean riskyTld,
        boolean insecureScheme,
        boolean userInfo,
        int subdomainDepth,
        boolean forbiddenTarget,
        List<String> indicators) {
}
