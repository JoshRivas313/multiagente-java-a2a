package pe.devfest.scam.core.evidence.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.common.model.Ids;
import pe.devfest.scam.core.config.ScamConfig;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.EvidenceKind;
import pe.devfest.scam.core.evidence.model.ExtractionStatus;
import pe.devfest.scam.core.evidence.model.FileSignature;
import pe.devfest.scam.core.evidence.model.UploadPolicy;
import pe.devfest.scam.core.evidence.repository.EvidenceFileStore;
import pe.devfest.scam.core.evidence.repository.EvidenceRepository;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.evidence.service.PdfContentExtractor;

@ApplicationScoped
public class EvidenceServiceImpl implements EvidenceService {

    private final EvidenceRepository repository;
    private final EvidenceFileStore fileStore;
    private final PdfContentExtractor pdf;
    private final CaseFileService cases;
    private final ScamConfig config;
    private final Clock clock;

    /**
     * Regla de negocio por defecto: cada investigacion trabaja sobre una unica evidencia (la interfaz esta pensada asi).
     * Los experimentos con varias evidencias relacionadas la levantan con {@code evidence.max-per-case}.
     */
    private final int maxEvidencesPerCase;

    private void requireRoom(String caseId) {
        if (repository.findByCase(caseId).size() >= maxEvidencesPerCase) {
            throw DomainException.conflict("Cada investigación admite una sola evidencia. Elimina la actual para reemplazarla.");
        }
    }

    @Inject
    public EvidenceServiceImpl(EvidenceRepository repository, EvidenceFileStore fileStore, PdfContentExtractor pdf,
            CaseFileService cases, ScamConfig config, Clock clock,
            @org.eclipse.microprofile.config.inject.ConfigProperty(name = "evidence.max-per-case", defaultValue = "1") int maxEvidencesPerCase) {
        this.repository = repository;
        this.fileStore = fileStore;
        this.pdf = pdf;
        this.cases = cases;
        this.config = config;
        this.clock = clock;
        this.maxEvidencesPerCase = Math.max(1, maxEvidencesPerCase);
    }

    @Override
    public Evidence addFile(String caseId, String originalName, byte[] data) {
        cases.get(caseId);
        FileSignature.Detected type = UploadPolicy.admit(data, config.limits().maxFileBytes());
        requireRoom(caseId);
        String id = Ids.newId();
        String text = null;
        String storedName = id + "." + type.extension();
        switch (type.kind()) {
            case TEXT -> {
                text = new String(data, StandardCharsets.UTF_8);
                checkText(text);
                storedName = null;
            }
            case PDF -> {
                text = pdf.extract(data, false).text();
                if (text.length() > config.limits().maxTextChars()) {
                    text = text.substring(0, config.limits().maxTextChars());
                }
            }
            default -> {
            }
        }
        if (storedName != null) {
            fileStore.store(storedName, data);
        }
        Evidence e = new Evidence(id, caseId, type.kind(), UploadPolicy.displayName(originalName), storedName, type.mimeType(),
                data.length, sha256(data), text, null, ExtractionStatus.PENDING, clock.instant());
        repository.save(e);
        cases.touch(caseId);
        return e;
    }

    @Override
    public Evidence addText(String caseId, String text) {
        cases.get(caseId);
        if (text == null || text.isBlank()) {
            throw DomainException.invalid("Escribe o pega el texto del mensaje.");
        }
        checkText(text);
        requireRoom(caseId);
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        Evidence e = new Evidence(Ids.newId(), caseId, EvidenceKind.TEXT, "mensaje-pegado.txt", null, "text/plain", bytes.length,
                sha256(bytes), text, null, ExtractionStatus.PENDING, clock.instant());
        repository.save(e);
        cases.touch(caseId);
        return e;
    }

    @Override
    public List<Evidence> list(String caseId) {
        cases.get(caseId);
        return repository.findByCase(caseId);
    }

    @Override
    public Evidence get(String caseId, String evidenceId) {
        return repository.findById(evidenceId).filter(e -> e.caseId().equals(caseId))
                .orElseThrow(() -> DomainException.notFound("No existe la evidencia solicitada."));
    }

    @Override
    public byte[] readContent(Evidence e) {
        if (e.storedName() == null) {
            return e.textContent() == null ? new byte[0] : e.textContent().getBytes(StandardCharsets.UTF_8);
        }
        return fileStore.read(e.storedName());
    }

    @Override
    public Evidence saveExtraction(String evidenceId, ExtractionStatus status, String json) {
        Evidence e = repository.findById(evidenceId).orElseThrow(() -> DomainException.notFound("No existe la evidencia."));
        return repository.save(e.withExtraction(status, json));
    }

    @Override
    public AnalysisInput prepareAnalysis(Evidence e) {
        return switch (e.kind()) {
            case IMAGE -> new AnalysisInput(null, fileStore.read(e.storedName()), e.mimeType());
            case TEXT -> new AnalysisInput(e.textContent(), null, "text/plain");
            case PDF -> {
                if (e.textContent() != null && e.textContent().trim().length() >= 20) {
                    yield new AnalysisInput(e.textContent(), null, "text/plain");
                }
                byte[] png = pdf.extract(fileStore.read(e.storedName()), true).firstPagePng();
                if (png == null) {
                    throw DomainException.invalid("El PDF no contiene texto legible ni paginas renderizables.");
                }
                yield new AnalysisInput(null, png, "image/png");
            }
        };
    }

    private void checkText(String text) {
        if (text.length() > config.limits().maxTextChars()) {
            throw DomainException.tooLarge("El texto supera el limite de " + config.limits().maxTextChars() + " caracteres.");
        }
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void delete(String caseId, String evidenceId) {
        Evidence e = get(caseId, evidenceId);
        repository.deleteById(e.id());
        if (e.storedName() != null) {
            fileStore.delete(e.storedName());
        }
        cases.touch(caseId);
    }
}
