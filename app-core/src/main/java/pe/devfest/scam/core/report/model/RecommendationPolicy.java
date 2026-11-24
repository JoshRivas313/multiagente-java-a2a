package pe.devfest.scam.core.report.model;

import java.util.ArrayList;
import java.util.List;

import pe.devfest.scam.contracts.AuditVerdict;
import pe.devfest.scam.contracts.RiskLevel;

/** Recomendaciones deterministas segun el riesgo; nunca afirman fraude categorico. */
public final class RecommendationPolicy {

    private RecommendationPolicy() {
    }

    public static List<String> recommend(RiskLevel risk, AuditVerdict verdict, boolean partial) {
        List<String> out = new ArrayList<>();
        switch (risk) {
            case HIGH -> {
                out.add("Trata el mensaje como potencialmente fraudulento: no abras sus enlaces ni respondas.");
                out.add("No compartas claves, PIN, codigos de verificacion ni datos de tarjeta.");
                out.add("Si tienes dudas sobre tu cuenta, contacta a la entidad por un canal oficial que busques tu mismo (aplicacion o numero impreso en tu tarjeta).");
                out.add("Reporta el mensaje a tu entidad y bloquea al remitente.");
            }
            case MEDIUM -> {
                out.add("Trata el mensaje con cautela: no ingreses datos hasta verificarlo por un canal oficial.");
                out.add("Busca la web o la aplicacion de la entidad por tu cuenta en lugar de usar el enlace recibido.");
            }
            case LOW -> out.add("Las fuentes consultadas no muestran senales de riesgo, pero verifica siempre por canales oficiales antes de compartir datos.");
            default -> out.add("No hay informacion suficiente: no actues sobre el mensaje hasta verificarlo por un canal oficial.");
        }
        if (verdict == AuditVerdict.INCONCLUSIVE) {
            out.add("La conclusion no es definitiva: incorpora mas evidencia (por ejemplo, capturas del remitente o del enlace completo) para reforzarla.");
        }
        if (partial) {
            out.add("El resultado es parcial porque un agente no estuvo disponible; vuelve a investigar cuando se restablezca.");
        }
        return out;
    }
}
