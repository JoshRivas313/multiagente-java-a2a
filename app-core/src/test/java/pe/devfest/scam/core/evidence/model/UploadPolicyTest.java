package pe.devfest.scam.core.evidence.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import pe.devfest.scam.core.common.model.DomainException;

class UploadPolicyTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};
    private static final byte[] PDF = "%PDF-1.7\n1 0 obj".getBytes(StandardCharsets.US_ASCII);

    @Test
    void detectsRealTypeFromMagicBytes() {
        assertThat(UploadPolicy.admit(PNG, 1024).kind()).isEqualTo(EvidenceKind.IMAGE);
        assertThat(UploadPolicy.admit(PNG, 1024).mimeType()).isEqualTo("image/png");
        assertThat(UploadPolicy.admit(JPEG, 1024).extension()).isEqualTo("jpg");
        assertThat(UploadPolicy.admit(PDF, 1024).kind()).isEqualTo(EvidenceKind.PDF);
        assertThat(UploadPolicy.admit("Hola, esto es texto".getBytes(StandardCharsets.UTF_8), 1024).kind()).isEqualTo(EvidenceKind.TEXT);
    }

    @Test
    void declaredNameOrTypeIsIrrelevant() {
        // Un ejecutable renombrado como .png no se admite: no tiene la firma de una imagen y contiene bytes nulos.
        byte[] exe = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0};
        assertThatThrownBy(() -> UploadPolicy.admit(exe, 1024)).isInstanceOf(DomainException.class).hasMessageContaining("no admitido");
    }

    @Test
    void rejectsBinaryGarbageAndEmptyFiles() {
        assertThatThrownBy(() -> UploadPolicy.admit(new byte[0], 1024)).isInstanceOf(DomainException.class).hasMessageContaining("vacio");
        assertThatThrownBy(() -> UploadPolicy.admit(new byte[] {1, 2, 3, 4, 5, 6}, 1024)).isInstanceOf(DomainException.class);
    }

    @Test
    void enforcesSizeLimit() {
        assertThatThrownBy(() -> UploadPolicy.admit(PNG, 8)).isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).httpStatus()).isEqualTo(413));
    }

    @Test
    void displayNameStripsPathsAndControlCharacters() {
        assertThat(UploadPolicy.displayName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(UploadPolicy.displayName("C:\\Users\\x\\captura.png")).isEqualTo("captura.png");
        assertThat(UploadPolicy.displayName("a\u0000b<script>.png")).doesNotContain("\u0000").doesNotContain("<");
        assertThat(UploadPolicy.displayName("..")).isEqualTo("evidencia");
        assertThat(UploadPolicy.displayName(null)).isEqualTo("evidencia");
        assertThat(UploadPolicy.displayName("x".repeat(500)).length()).isLessThanOrEqualTo(120);
    }
}
