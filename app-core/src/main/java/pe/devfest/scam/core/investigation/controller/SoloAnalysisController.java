package pe.devfest.scam.core.investigation.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.investigation.dto.SoloAnalysisResponse;
import pe.devfest.scam.core.investigation.service.SoloAnalysisService;

/**
 * "Una IA sola": contraste didactico con el equipo de agentes. No crea investigaciones, tareas A2A ni hallazgos, y no cambia el
 * estado del caso.
 */
@RestController
@RequestMapping(path = "/api/cases/{caseId}/solo-analysis", produces = MediaType.APPLICATION_JSON_VALUE)
public class SoloAnalysisController {

    private final SoloAnalysisService solo;

    @Autowired
    public SoloAnalysisController(SoloAnalysisService solo) {
        this.solo = solo;
    }

    /** Ejecuta el analisis (bloquea hasta que Gemma responde). */
    @PostMapping
    public SoloAnalysisResponse run(@PathVariable("caseId") String caseId) {
        return SoloAnalysisResponse.from(solo.run(caseId));
    }

    /** Ultimo analisis de esta sesion del servidor, o 204 si todavia no hay ninguno. */
    @GetMapping
    public ResponseEntity<SoloAnalysisResponse> last(@PathVariable("caseId") String caseId) {
        return solo.last(caseId).map(a -> ResponseEntity.ok(SoloAnalysisResponse.from(a))).orElseGet(() -> ResponseEntity.noContent().build());
    }
}
