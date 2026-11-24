package pe.devfest.scam.core.investigation.repository;

import java.util.List;

import pe.devfest.scam.core.investigation.model.AgentTask;

public interface AgentTaskRepository {

    AgentTask save(AgentTask task);

    List<AgentTask> findByCase(String caseId);

    void deleteByCase(String caseId);
}
