package pe.devfest.scam.core.verification.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import pe.devfest.scam.contracts.ClaimType;
import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.contracts.VerificationStatus;
import pe.devfest.scam.core.verification.model.DomainAnalyzer.Lookalike;

/**
 * Reglas deterministas que convierten resultados de herramientas en una conclusion.
 * Principios: solo una fuente autorizada puede CONFIRMAR u REFUTAR; los indicadores lexicales
 * solo pueden producir SUSPICIOUS; sin fuente se declara UNVERIFIABLE.
 */
public final class FindingPolicy {

    private FindingPolicy() {
    }

    public static Verdict url(HostAnalysis host, Optional<OrganizationRecord> officialOwner, Lookalike lookalike,
            Optional<AdvisoryEntry> advisory, boolean advisoryConsulted) {
        List<String> limits = new ArrayList<>();
        if (officialOwner.isPresent()) {
            return new Verdict(VerificationStatus.CONFIRMED, RiskLevel.LOW,
                    "El dominio " + host.registrableDomain() + " figura en el registro de canales oficiales de "
                            + officialOwner.get().name() + ". Que el dominio sea oficial no prueba que el mensaje que lo contiene lo sea.",
                    List.of("El registro es una fuente local de demostracion y puede estar incompleto."));
        }
        if (host.forbiddenTarget()) {
            return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.HIGH,
                    "El enlace apunta a una direccion interna o reservada (" + host.host() + "). Por seguridad no se consulta.",
                    List.of("No se realizo ninguna conexion al destino."));
        }
        if (advisory.isPresent()) {
            AdvisoryEntry a = advisory.get();
            limits.add("La alerta proviene de un boletin local de demostracion.");
            return new Verdict(VerificationStatus.REFUTED, RiskLevel.HIGH,
                    "La fuente " + a.publisher() + " reporta el dominio " + host.registrableDomain() + " (" + a.id() + "): "
                            + a.summary() + ". La legitimidad del enlace queda refutada por una fuente independiente.",
                    limits);
        }
        String why = host.indicators().isEmpty() ? "" : " Indicadores: " + String.join("; ", host.indicators()) + ".";
        if (lookalike != Lookalike.NONE) {
            limits.add("El dominio no figura en ninguna alerta consultada; la sospecha se basa en el parecido con un canal oficial.");
            if (!advisoryConsulted) {
                limits.add("Solo se uso una categoria de fuente (registro + analisis lexico); falta corroboracion independiente.");
            }
            String how = lookalike == Lookalike.EMBEDS_OFFICIAL_NAME
                    ? "incorpora el nombre de un canal oficial sin ser ese dominio"
                    : "se escribe de forma casi identica a un dominio oficial";
            return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.HIGH,
                    "El dominio " + host.registrableDomain() + " no figura como oficial y " + how + "." + why, limits);
        }
        if (host.ipLiteral() || host.punycode()) {
            limits.add("No existe una fuente que confirme o descarte el destino.");
            return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.HIGH,
                    "El enlace presenta tecnicas habituales de ocultamiento." + why, limits);
        }
        if (host.shortener() || host.riskyTld() || host.insecureScheme() || host.userInfo()) {
            limits.add("Los indicadores son heuristicos y no prueban fraude por si solos.");
            return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.MEDIUM,
                    "El enlace presenta senales de cautela." + why, limits);
        }
        return new Verdict(VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN,
                "El dominio " + host.registrableDomain() + " no figura en el registro oficial ni en las alertas consultadas; "
                        + "no se puede afirmar que sea legitimo ni fraudulento.",
                List.of("Ninguna fuente autorizada cubre este dominio."));
    }

    public static Verdict sender(String sender, List<OrganizationRecord> claimedOrganizations, boolean matchesOfficial) {
        if (claimedOrganizations.isEmpty()) {
            return new Verdict(VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN,
                    "No hay una organizacion conocida con la cual contrastar el remitente " + sender + ".",
                    List.of("El registro local no cubre a la organizacion citada."));
        }
        String names = String.join(", ", claimedOrganizations.stream().map(OrganizationRecord::name).toList());
        if (matchesOfficial) {
            return new Verdict(VerificationStatus.CONFIRMED, RiskLevel.LOW,
                    "El remitente " + sender + " figura entre los canales oficiales de " + names + ".",
                    List.of("Los remitentes de SMS pueden falsificarse; el registro solo indica que el identificador es oficial."));
        }
        return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.MEDIUM,
                "El remitente " + sender + " no coincide con ningun canal oficial registrado de " + names + ".",
                List.of("Que no figure en el registro no demuestra fraude: el registro local puede estar incompleto."));
    }

    public static Verdict officialAssertion(HostAnalysis asserted, Optional<OrganizationRecord> officialOwner,
            Optional<AdvisoryEntry> advisory, boolean sameDomainSource, boolean advisoryConsulted) {
        if (officialOwner.isPresent()) {
            return new Verdict(VerificationStatus.CONFIRMED, RiskLevel.LOW,
                    "El registro de canales oficiales respalda que " + asserted.registrableDomain() + " pertenece a "
                            + officialOwner.get().name() + ".", List.of("El registro es una fuente local de demostracion."));
        }
        String circular = sameDomainSource
                ? " Ademas, el comunicado se aloja en el mismo dominio que afirma ser oficial, por lo que no es una fuente independiente."
                : "";
        if (advisory.isPresent()) {
            AdvisoryEntry a = advisory.get();
            return new Verdict(VerificationStatus.REFUTED, RiskLevel.HIGH,
                    "La afirmacion de que " + asserted.registrableDomain() + " es oficial queda refutada: " + a.publisher() + " (" + a.id()
                            + ") lo reporta como " + a.summary() + ". El dominio tampoco figura en el registro oficial." + circular,
                    List.of("La alerta proviene de un boletin local de demostracion."));
        }
        List<String> limits = new ArrayList<>(List.of("Que el dominio no figure en el registro no basta para refutar la afirmacion."));
        if (!advisoryConsulted) {
            limits.add("Falta una segunda fuente independiente para corroborar.");
        }
        return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.HIGH,
                "La evidencia afirma que " + asserted.registrableDomain() + " es oficial, pero el dominio no figura en el registro de canales oficiales."
                        + circular, limits);
    }

    public static Verdict pattern(ClaimType type) {
        String what = switch (type) {
            case URGENCY -> "Imponer urgencia o amenazar con suspender la cuenta es una tactica de presion habitual en el phishing.";
            case CREDENTIAL_REQUEST -> "Solicitar claves o datos por mensaje es contrario a las practicas habituales de las entidades financieras.";
            case PAYMENT_REQUEST -> "Pedir pagos o transferencias por mensaje es una senal tipica de estafa.";
            default -> "Patron de conducta observado.";
        };
        return new Verdict(VerificationStatus.SUSPICIOUS, RiskLevel.MEDIUM, what,
                List.of("Es un indicador de comportamiento, no una prueba: mensajes legitimos tambien pueden ser urgentes."));
    }

    public static Verdict unsupported(ClaimType type) {
        return new Verdict(VerificationStatus.UNVERIFIABLE, RiskLevel.UNKNOWN,
                "No hay una herramienta ni fuente autorizada para verificar afirmaciones de tipo " + type + ".",
                List.of("Afirmacion fuera del alcance de las fuentes disponibles."));
    }
}
