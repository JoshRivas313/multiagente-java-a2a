package pe.devfest.scam.core.report.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.devfest.scam.core.report.dto.CaseReportResponse;
import pe.devfest.scam.core.report.dto.FindingDetailResponse;
import pe.devfest.scam.core.report.service.ReportService;

@RestController
@RequestMapping(path = "/api/cases/{caseId}", produces = MediaType.APPLICATION_JSON_VALUE)
public class ReportController {

    private final ReportService reports;

    @Autowired
    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/report")
    public CaseReportResponse report(@PathVariable("caseId") String caseId) {
        return CaseReportResponse.from(reports.build(caseId));
    }

    @GetMapping("/findings/{findingId}")
    public FindingDetailResponse finding(@PathVariable("caseId") String caseId, @PathVariable("findingId") String findingId) {
        return FindingDetailResponse.from(reports.finding(caseId, findingId));
    }
}
