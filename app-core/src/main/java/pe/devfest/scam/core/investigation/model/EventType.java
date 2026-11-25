package pe.devfest.scam.core.investigation.model;

public enum EventType {
    INVESTIGATION_STARTED,
    TASK_CREATED,
    AGENT_STARTED,
    A2A_DELEGATION,
    /** Llamada INTERNA a una capacidad de Rastro Core (no es una delegacion A2A). */
    LOCAL_CALL,
    /** Paso ReAct real de un agente: herramienta Java ejecutada y observacion registrada. */
    TOOL_CALL,
    TASK_UPDATE,
    PARTIAL_RESULT,
    FINDING,
    CONTRADICTION,
    REINVESTIGATION_REQUESTED,
    AUDIT_COMPLETED,
    ERROR,
    INVESTIGATION_COMPLETED
}
