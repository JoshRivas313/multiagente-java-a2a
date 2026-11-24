package pe.devfest.scam.core.evidence.model;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Detecta el tipo REAL del archivo por su contenido (magic bytes), ignorando extension y Content-Type declarados. */
public final class FileSignature {

    public record Detected(EvidenceKind kind, String mimeType, String extension) {
    }

    private FileSignature() {
    }

    public static Optional<Detected> detect(byte[] d) {
        if (d == null || d.length < 4) {
            return Optional.empty();
        }
        if (startsWith(d, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of(new Detected(EvidenceKind.IMAGE, "image/png", "png"));
        }
        if (startsWith(d, 0xFF, 0xD8, 0xFF)) {
            return Optional.of(new Detected(EvidenceKind.IMAGE, "image/jpeg", "jpg"));
        }
        if (startsWith(d, '%', 'P', 'D', 'F', '-')) {
            return Optional.of(new Detected(EvidenceKind.PDF, "application/pdf", "pdf"));
        }
        if (isPlainText(d)) {
            return Optional.of(new Detected(EvidenceKind.TEXT, "text/plain", "txt"));
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] d, int... sig) {
        if (d.length < sig.length) {
            return false;
        }
        for (int i = 0; i < sig.length; i++) {
            if ((d[i] & 0xFF) != sig[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isPlainText(byte[] d) {
        for (byte b : d) {
            // Texto legitimo: sin NUL ni otros caracteres de control (se admiten tab, salto de linea, retorno y form feed).
            if (b >= 0 && b < 0x20 && b != '\t' && b != '\n' && b != '\r' && b != 0x0C) {
                return false;
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(d));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }
}
