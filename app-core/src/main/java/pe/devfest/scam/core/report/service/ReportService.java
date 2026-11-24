package pe.devfest.scam.core.report.service;

import java.util.List;

import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.investigation.model.Finding;
import pe.devfest.scam.core.report.model.CaseReport;

public interface ReportService {

    /** Detalle de un hallazgo: version consultada, historial de la misma afirmacion y su evidencia de origen. */
    record FindingDetail(Finding finding, List<Finding> versions, Evidence evidence) {
    }

    CaseReport build(String caseId);

    FindingDetail finding(String caseId, String findingId);
}
