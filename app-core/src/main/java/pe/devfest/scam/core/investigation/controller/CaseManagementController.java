package pe.devfest.scam.core.investigation.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.investigation.service.CaseManagement;

/** Eliminacion de evidencias y de casos. No toca los endpoints existentes de lectura ni de investigacion. */
@RestController
@RequestMapping("/api/cases")
public class CaseManagementController {

    private final CaseManagement management;

    @Autowired
    public CaseManagementController(CaseManagement management) {
        this.management = management;
    }

    @DeleteMapping("/{caseId}/evidences/{evidenceId}")
    public ResponseEntity<Void> deleteEvidence(@PathVariable("caseId") String caseId, @PathVariable("evidenceId") String evidenceId) {
        management.deleteEvidence(caseId, evidenceId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{caseId}")
    public ResponseEntity<Void> deleteCase(@PathVariable("caseId") String caseId) {
        management.deleteCase(caseId);
        return ResponseEntity.noContent().build();
    }
}
