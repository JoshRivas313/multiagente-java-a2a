package pe.devfest.scam.core.report.dto;

import java.util.List;

import pe.devfest.scam.core.evidence.dto.EvidenceResponse;
import pe.devfest.scam.core.report.service.ReportService.FindingDetail;

public record FindingDetailResponse(FindingResponse finding, List<FindingResponse> versions, EvidenceResponse evidence) {

    public static FindingDetailResponse from(FindingDetail d) {
        return new FindingDetailResponse(FindingResponse.from(d.finding()), d.versions().stream().map(FindingResponse::from).toList(),
                d.evidence() == null ? null : EvidenceResponse.from(d.evidence()));
    }
}
