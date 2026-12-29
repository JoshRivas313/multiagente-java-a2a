package pe.devfest.scam.core.evidence.controller;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.dto.AddTextRequest;
import pe.devfest.scam.core.evidence.dto.EvidenceResponse;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.model.EvidenceKind;
import pe.devfest.scam.core.evidence.service.EvidenceService;

@RestController
@RequestMapping("/api/cases/{caseId}/evidences")
public class EvidenceController {

    private final EvidenceService evidence;

    @Autowired
    public EvidenceController(EvidenceService evidence) {
        this.evidence = evidence;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public List<EvidenceResponse> list(@PathVariable("caseId") String caseId) {
        return evidence.list(caseId).stream().map(EvidenceResponse::from).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EvidenceResponse> upload(@PathVariable("caseId") String caseId,
            @RequestParam(name = "file", required = false) MultipartFile file) {
        if (file == null) {
            throw DomainException.invalid("Adjunta un archivo en el campo \"file\".");
        }
        try {
            Evidence e = evidence.addFile(caseId, file.getOriginalFilename(), file.getBytes());
            return created(e);
        } catch (IOException ex) {
            throw DomainException.invalid("No se pudo leer el archivo recibido.");
        }
    }

    @PostMapping(path = "/text", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EvidenceResponse> addText(@PathVariable("caseId") String caseId, @RequestBody(required = false) AddTextRequest request) {
        Evidence e = evidence.addText(caseId, request == null ? null : request.text());
        return created(e);
    }

    @GetMapping(path = "/{evidenceId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public EvidenceResponse get(@PathVariable("caseId") String caseId, @PathVariable("evidenceId") String evidenceId) {
        return EvidenceResponse.from(evidence.get(caseId, evidenceId));
    }

    private static ResponseEntity<EvidenceResponse> created(Evidence e) {
        return ResponseEntity.created(URI.create("/api/cases/" + e.caseId() + "/evidences/" + e.id())).body(EvidenceResponse.from(e));
    }

    /** Vista previa: se sirve con el tipo detectado por el servidor y bloqueada para ejecucion en el navegador. */
    @GetMapping("/{evidenceId}/content")
    public ResponseEntity<byte[]> content(@PathVariable("caseId") String caseId, @PathVariable("evidenceId") String evidenceId) {
        Evidence e = evidence.get(caseId, evidenceId);
        byte[] data = evidence.readContent(e);
        String type = e.kind() == EvidenceKind.TEXT ? "text/plain; charset=utf-8" : e.mimeType();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(type))
                .header("Content-Disposition", "inline; filename=\"evidencia." + (e.kind() == EvidenceKind.PDF ? "pdf" : e.kind() == EvidenceKind.TEXT ? "txt" : "img") + "\"")
                .header("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self'")
                .header("Cache-Control", "private, max-age=300")
                .body(data);
    }
}
