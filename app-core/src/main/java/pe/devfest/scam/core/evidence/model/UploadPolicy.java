package pe.devfest.scam.core.evidence.model;

import pe.devfest.scam.core.common.model.DomainException;

/** Reglas de admision de archivos: tamano, tipo real y nombre visible saneado. */
public final class UploadPolicy {

    private UploadPolicy() {
    }

    public static FileSignature.Detected admit(byte[] data, long maxBytes) {
        if (data == null || data.length == 0) {
            throw DomainException.invalid("El archivo esta vacio.");
        }
        if (data.length > maxBytes) {
            throw DomainException.tooLarge("El archivo supera el limite de " + (maxBytes / (1024 * 1024)) + " MB.");
        }
        return FileSignature.detect(data).orElseThrow(() ->
                DomainException.unsupported("Tipo de archivo no admitido. Usa PNG, JPEG, PDF o texto plano."));
    }

    /** Nombre solo para mostrar: sin rutas, sin caracteres de control y de longitud acotada. */
    public static String displayName(String original) {
        if (original == null || original.isBlank()) {
            return "evidencia";
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}<>\"|?*]", "_").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) {
            return "evidencia";
        }
        return name.length() > 120 ? name.substring(name.length() - 120) : name;
    }
}
