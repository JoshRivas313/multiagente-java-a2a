package pe.devfest.scam.core.evidence.controller;

import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.evidence.dto.EvidenceResponse;
import pe.devfest.scam.core.evidence.service.DemoEvidenceCatalog;

@RestController
@RequestMapping(path = "/api/cases/{caseId}/evidences/demo", produces = MediaType.APPLICATION_JSON_VALUE)
public class DemoEvidenceController {

    private final DemoEvidenceCatalog catalog;

    @Autowired
    public DemoEvidenceController(DemoEvidenceCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<DemoEvidenceCatalog.DemoItem> items(@PathVariable("caseId") String caseId) {
        return catalog.items();
    }

    @PostMapping("/{key}")
    public ResponseEntity<EvidenceResponse> attach(@PathVariable("caseId") String caseId, @PathVariable("key") String key) {
        EvidenceResponse response = EvidenceResponse.from(catalog.attach(caseId, key));
        return ResponseEntity.created(URI.create("/api/cases/" + caseId + "/evidences/" + response.id())).body(response);
    }
}
