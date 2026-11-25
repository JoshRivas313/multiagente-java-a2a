#!/usr/bin/env python3
"""
Auditor alternativo para Rastro: otra implementacion, de otro lenguaje, del mismo contrato A2A + contracts/audit/v1.

No comparte codigo con Argos (Java/Quarkus): solo el protocolo A2A (Agent Card + JSON-RPC por SSE) y el JSON del contrato.
Es deliberadamente SIMPLE: sin modelo de lenguaje, sin ReAct y con una politica mas permisiva que la de Argos. Sirve para
demostrar que Argos se puede sustituir sin recompilar Rastro Core.

  python demo/auditor-alternativo/auditor_alternativo.py --puerto 8083
Solo usa la biblioteca estandar de Python 3.9+.
"""
import argparse
import json
import sys
import uuid
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

VERSION = "0.1.0"
POLICY = "simple/1"
IDENTITY = f"auditor-alternativo {VERSION} (python) · politica {POLICY}"
RISK_ORDER = ["UNKNOWN", "LOW", "MEDIUM", "HIGH"]


def now():
    return datetime.now(timezone.utc).isoformat()


def agent_card(port):
    url = f"http://127.0.0.1:{port}"
    return {
        "name": "Auditor alternativo (Python)",
        "description": "Implementacion alternativa del auditor: politica simple y sin modelo de lenguaje. Compatible con contracts/audit/v1.",
        "url": url, "version": VERSION, "protocolVersion": "0.3.0", "preferredTransport": "JSONRPC",
        "capabilities": {"streaming": True, "pushNotifications": False, "stateTransitionHistory": False},
        "defaultInputModes": ["application/json"], "defaultOutputModes": ["application/json"],
        "skills": [{
            "id": "audit-findings", "name": "Auditar hallazgos",
            "description": "Pide corroboracion solo para conclusiones de riesgo ALTO apoyadas en una unica categoria de fuente.",
            "tags": ["audit", "simple"],
            "examples": ["Contrato JSON: contracts/audit/v1 (audit-request / audit-response)"],
        }],
        "supportsAuthenticatedExtendedCard": False,
        "additionalInterfaces": [{"transport": "JSONRPC", "url": url}],
    }


def advisory_done(finding):
    return any(str(v.get("tool", "")).startswith("AdvisoryFeedTool") for v in finding.get("verifications") or [])


def audit(request):
    """Politica simple/1 sobre el contrato audit/v1. Devuelve un audit-response."""
    findings = request.get("findings") or []
    claims = request.get("claims") or []
    round_ = int(request.get("round") or 1)
    max_rounds = int(request.get("maxRounds") or 3)
    requests = []
    for f in findings:
        if f.get("claimType") in ("URL", "OFFICIAL_ASSERTION") and f.get("status") == "SUSPICIOUS" and f.get("risk") == "HIGH" and not advisory_done(f):
            claim = next((c for c in claims if c.get("claimId") == f.get("claimId")), None)
            if claim:
                requests.append({"claim": claim, "requestedSources": ["ADVISORY_FEED"],
                                 "reason": "Conclusion de riesgo ALTO apoyada en una sola categoria de fuente (politica simple/1)."})
    risk = "UNKNOWN"
    for f in findings:
        if RISK_ORDER.index(f.get("risk", "UNKNOWN")) > RISK_ORDER.index(risk):
            risk = f["risk"]
    verdict = ("INCONCLUSIVE" if round_ >= max_rounds else "NEEDS_MORE_EVIDENCE") if requests else "ACCEPTED"
    return {
        "caseId": request.get("caseId"), "round": round_, "verdict": verdict, "overallRisk": risk,
        "contradictions": [], "verificationRequests": requests,
        "assessment": f"Auditoria simple: {len(findings)} hallazgo(s), riesgo global {risk}, veredicto {verdict}.",
        "limitations": ["Auditor alternativo sin modelo de lenguaje: no detecta contradicciones entre evidencias.",
                        "Las fuentes son locales y controladas para la demostracion."],
        "auditor": IDENTITY,
    }


def sse(event_id, rpc_id, result):
    return f"data: {json.dumps({'jsonrpc': '2.0', 'id': rpc_id, 'result': result}, ensure_ascii=False)}\nid: {event_id}\n\n".encode("utf-8")


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"      # la respuesta SSE termina al cerrar la conexion
    port = 8083

    def log_message(self, fmt, *args):
        sys.stderr.write("[auditor-alternativo] " + (fmt % args) + "\n")

    def _json(self, status, body):
        raw = json.dumps(body, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        if self.path.startswith("/.well-known/agent-card.json") or self.path.startswith("/.well-known/agent.json"):
            return self._json(200, agent_card(self.port))
        self._json(404, {"error": "no encontrado"})

    def do_POST(self):
        raw = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        try:
            rpc = json.loads(raw)
            message = rpc["params"]["message"]
            text = next(p["text"] for p in message["parts"] if p.get("kind") == "text")
            request = json.loads(text)
        except Exception as e:  # noqa: BLE001 - se informa como error JSON-RPC
            return self._json(200, {"jsonrpc": "2.0", "id": None, "error": {"code": -32602, "message": f"Peticion invalida: {e}"}})
        if rpc.get("method") != "message/stream":
            return self._json(200, {"jsonrpc": "2.0", "id": rpc.get("id"), "error": {"code": -32601, "message": "Solo se admite message/stream"}})

        rpc_id, task_id, ctx = rpc.get("id"), str(uuid.uuid4()), str(uuid.uuid4())
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache")
        self.end_headers()
        status = lambda state, final=False: {"taskId": task_id, "contextId": ctx, "kind": "status-update", "final": final, "status": {"state": state, "timestamp": now()}}
        self.wfile.write(sse(0, rpc_id, status("submitted")))
        self.wfile.write(sse(1, rpc_id, status("working")))
        self.wfile.flush()
        try:
            result = audit(request)
            self.wfile.write(sse(2, rpc_id, {
                "taskId": task_id, "contextId": ctx, "kind": "artifact-update",
                "artifact": {"artifactId": "audit", "name": "audit.json", "parts": [{"kind": "text", "text": json.dumps(result, ensure_ascii=False)}],
                             "metadata": (message.get("metadata") or {})}}))
            self.wfile.write(sse(3, rpc_id, status("completed", True)))
        except Exception as e:  # noqa: BLE001
            self.wfile.write(sse(2, rpc_id, {**status("failed", True), "status": {"state": "failed", "timestamp": now(), "message": {
                "role": "agent", "kind": "message", "messageId": str(uuid.uuid4()), "parts": [{"kind": "text", "text": f"No se pudo auditar: {e}"}]}}}))
        self.wfile.flush()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--puerto", type=int, default=8083)
    args = ap.parse_args()
    Handler.port = args.puerto
    server = ThreadingHTTPServer(("127.0.0.1", args.puerto), Handler)
    print(f"Auditor alternativo escuchando en http://127.0.0.1:{args.puerto} ({IDENTITY})", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
