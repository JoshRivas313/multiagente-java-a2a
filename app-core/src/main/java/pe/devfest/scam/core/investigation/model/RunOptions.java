package pe.devfest.scam.core.investigation.model;

/**
 * Opciones de una ejecucion. {@code null} significa "usar el valor por defecto de la configuracion".
 *
 * @param audit   {@code false} ejecuta solo el investigador (sin auditor independiente)
 * @param sources fuentes autorizadas que se consultan desde la ronda 1: TODAS, o BASICAS (el boletin de alertas solo se consulta
 *                si el auditor lo solicita); BASICAS reproduce el comportamiento de la arquitectura original
 */
public record RunOptions(Boolean audit, Sources sources) {

    public enum Sources {
        TODAS, BASICAS
    }

    public static final RunOptions DEFAULT = new RunOptions(null, null);

    /** Interpreta los parametros de la API; un valor no reconocido lanza {@link IllegalArgumentException}. */
    public static RunOptions parse(String audit, String sources) {
        Boolean a = null;
        if (audit != null && !audit.isBlank()) {
            if (!audit.equalsIgnoreCase("true") && !audit.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException("El parametro auditoria debe ser true o false.");
            }
            a = Boolean.parseBoolean(audit);
        }
        return new RunOptions(a, parseSources(sources));
    }

    public static Sources parseSources(String sources) {
        if (sources == null || sources.isBlank()) {
            return null;
        }
        return switch (sources.trim().toLowerCase()) {
            case "todas" -> Sources.TODAS;
            case "basicas" -> Sources.BASICAS;
            default -> throw new IllegalArgumentException("El parametro fuentes debe ser todas o basicas.");
        };
    }

    public RunOptions resolved(boolean defaultAudit, Sources defaultSources) {
        return new RunOptions(audit == null ? defaultAudit : audit, sources == null ? defaultSources : sources);
    }
}
