package pe.devfest.scam.core.evidence.repository.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.config.ScamConfig;

class FileSystemEvidenceFileStoreTest {

    @TempDir
    Path dir;

    private FileSystemEvidenceFileStore store() {
        ScamConfig config = new ScamConfig() {
            public Storage storage() { return () -> dir.toString(); }
            public Limits limits() { return null; }
            public Agents agents() { return null; }
            public Orchestration orchestration() { return null; }
        };
        return new FileSystemEvidenceFileStore(config);
    }

    @Test
    void storesAndReadsServerGeneratedNames() {
        var store = store();
        String name = UUID.randomUUID() + ".png";
        store.store(name, new byte[] {1, 2, 3});
        assertThat(store.read(name)).containsExactly(1, 2, 3);
        assertThat(dir.resolve(name)).exists();
    }

    @Test
    void rejectsPathTraversalAndForeignNames() {
        var store = store();
        for (String bad : new String[] {"../secret.png", "..\\secret.png", "a/b.png", "/etc/passwd", "evil.png", UUID.randomUUID() + ".exe",
                UUID.randomUUID() + ".png/../../x", ""}) {
            assertThatThrownBy(() -> store.store(bad, new byte[] {1})).as(bad).isInstanceOf(DomainException.class);
            assertThatThrownBy(() -> store.read(bad)).as(bad).isInstanceOf(DomainException.class);
        }
    }
}
