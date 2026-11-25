#!/usr/bin/env python3
"""
Arnes de medicion de Rastro: ejecuta las evidencias de referencia (evaluacion/referencias.json) por la API REST real y registra,
por cada ejecucion, tiempo, inferencias, herramientas, hallazgos y cambios introducidos por la auditoria.

  python evaluacion/run_cases.py --modo team --casos R1,R3 --salida evaluacion/resultados/linea-base-team.json
  python evaluacion/run_cases.py --modo solo --salida evaluacion/resultados/linea-base-solo.json

Las inferencias se cuentan leyendo las lineas  POST "/api/chat"  que Ollama escribe en logs/ollama.out.log durante la ejecucion
(una linea por llamada al modelo). Limitacion: si otro cliente usa el mismo Ollama a la vez, el conteo se contamina.
No inventa nada: todo sale de la API, de los eventos persistidos y del log de Ollama.
"""
import argparse
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OLLAMA_LOG = os.path.join(ROOT, "logs", "ollama.out.log")
GIN = re.compile(r'\|\s*(\d{3})\s*\|\s*([\d.]+\s*(?:ms|s|m[\d.]*s?|µs))\s*\|.*POST\s+"/api/chat"')


def http(base, method, path, body=None, timeout=900):
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = urllib.request.Request(base + path, data=data, method=method, headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read().decode("utf-8")
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            return e.code, json.loads(raw)
        except ValueError:
            return e.code, {"message": raw[:300]}


def parse_duration(text):
    text = text.replace(" ", "")
    if text.endswith("µs"):
        return float(text[:-2]) / 1e6
    if text.endswith("ms"):
        return float(text[:-2]) / 1000
    m = re.fullmatch(r"(?:(\d+)m)?([\d.]+)s?", text)
    if not m:
        return 0.0
    return int(m.group(1) or 0) * 60 + float(m.group(2))


def log_offset():
    return os.path.getsize(OLLAMA_LOG) if os.path.exists(OLLAMA_LOG) else 0


def inferences_since(offset):
    """Llamadas a /api/chat registradas por Ollama desde `offset`: cantidad y tiempo total de inferencia."""
    if not os.path.exists(OLLAMA_LOG):
        return {"cantidad": None, "segundos": None, "nota": "no se encontro logs/ollama.out.log"}
    with open(OLLAMA_LOG, "rb") as f:
        f.seek(offset)
        text = f.read().decode("utf-8", "replace")
    calls = [parse_duration(m.group(2)) for m in (GIN.search(line) for line in text.splitlines()) if m]
    return {"cantidad": len(calls), "segundos": round(sum(calls), 1)}


def iso(s):
    return datetime.fromisoformat(s.replace("Z", "+00:00")) if s else None


def metrics_from(base, case_id, started_at):
    _, report = http(base, "GET", f"/api/cases/{case_id}/report")
    _, events = http(base, "GET", f"/api/cases/{case_id}/events/history")
    runs = [i for i in report.get("investigations", []) if iso(i["startedAt"]) >= started_at]
    inv = runs[-1] if runs else (report.get("latest") or {})
    inv_id = inv.get("id")
    own = [e for e in events if e.get("investigationId") == inv_id]
    tasks = [t for t in report.get("tasks", []) if t.get("investigationId") == inv_id]

    def secs(t):
        return (iso(t["updatedAt"]) - iso(t["createdAt"])).total_seconds()

    agent_s = {}
    for t in tasks:
        agent_s[t["agent"]] = round(agent_s.get(t["agent"], 0) + secs(t), 1)
    calls = [e for e in own if e["type"] == "TOOL_CALL" and e.get("payload")]
    blocked = [c for c in calls if (c["payload"].get("observation") or "").lower().startswith("accion repetida")]
    findings = [f for f in report.get("findings", []) if f.get("investigationId") == inv_id]
    by_status, by_risk, sources = {}, {}, set()
    for f in findings:
        by_status[f["status"]] = by_status.get(f["status"], 0) + 1
        by_risk[f["risk"]] = by_risk.get(f["risk"], 0) + 1
        sources.update(s["sourceId"] for s in f.get("sources", []))
    # Cambios que introduce una segunda ronda: hallazgos de la ronda >=2 cuyo estado o riesgo difiere del de la ronda previa.
    first, changed = {}, 0
    for e in sorted((e for e in own if e["type"] == "FINDING" and e.get("payload")), key=lambda x: x["id"]):
        p = e["payload"]
        prev = first.get(p["claimId"])
        if prev is None:
            first[p["claimId"]] = (p["status"], p["risk"], p.get("round", 1))
        elif (p["status"], p["risk"]) != prev[:2] and p.get("round", 1) > prev[2]:
            changed += 1
    return {
        "estado": inv.get("status"),
        "riesgo": inv.get("overallRisk"),
        "veredicto_auditoria": inv.get("verdict"),
        "rondas": inv.get("rounds"),
        "duracion_backend_s": round((iso(inv["finishedAt"]) - iso(inv["startedAt"])).total_seconds(), 1) if inv.get("finishedAt") else None,
        "segundos_por_agente": agent_s,
        "herramientas": {
            "total": len(calls),
            "propuestas_por_modelo": sum(1 for c in calls if c["payload"].get("origin") == "MODEL"),
            "completadas_por_java_guard": sum(1 for c in calls if c["payload"].get("origin") == "GUARD"),
            "repeticiones_evitadas": len(blocked),
        },
        "hallazgos": {"total": len(findings), "por_estado": by_status, "por_riesgo": by_risk, "sin_verificar": by_status.get("UNVERIFIABLE", 0)},
        "fuentes": sorted(sources),
        # Detectadas = eventos CONTRADICTION durante la ejecucion (una ronda posterior puede resolverlas, y entonces ya no figuran en la
        # auditoria final). Sin resolver = las que quedan en la auditoria final. Medir solo estas ultimas oculta las detecciones resueltas.
        "contradicciones": sum(1 for e in own if e["type"] == "CONTRADICTION"),
        "contradicciones_sin_resolver": len(inv.get("contradictions") or []),
        "solicitudes_de_auditoria": sum(1 for e in own if e["type"] == "REINVESTIGATION_REQUESTED"),
        "hallazgos_cambiados_por_segunda_ronda": changed,
        "errores": inv.get("errors") or [],
        "evaluacion": inv.get("assessment"),
        "limitaciones": inv.get("limitations") or [],
    }


def run_team(base, case_id, params):
    started = datetime.now(timezone.utc)
    t0 = time.time()
    status, body = http(base, "POST", f"/api/cases/{case_id}/investigations" + (f"?{params}" if params else ""))
    if status >= 300:
        return {"error_http": status, "detalle": body}
    deadline = t0 + 900
    finished = False
    while time.time() < deadline:
        time.sleep(2)
        _, rep = http(base, "GET", f"/api/cases/{case_id}/report")
        latest = rep.get("latest") or {}
        if latest and iso(latest["startedAt"]) >= started and latest.get("status") != "RUNNING" and not rep.get("running"):
            finished = True
            break
    wall = round(time.time() - t0, 1)
    out = metrics_from(base, case_id, started)
    out["duracion_total_s"] = wall
    if not finished:
        # La ejecucion no termino dentro del plazo: se marca explicitamente para que no se use como una medicion normal.
        out["timeout"] = True
        out["nota_timeout"] = "La ejecucion no termino en 900 s; excluir de los resumenes y repetir."
    return out


def run_solo(base, case_id):
    t0 = time.time()
    status, body = http(base, "POST", f"/api/cases/{case_id}/solo-analysis")
    wall = round(time.time() - t0, 1)
    if status >= 300:
        return {"error_http": status, "detalle": body, "duracion_total_s": wall}
    return {"estado": "COMPLETED", "riesgo": body["risk"], "resumen": body["summary"], "motivos": len(body.get("reasons") or []),
            "duracion_backend_s": round(body["durationMs"] / 1000, 1), "duracion_total_s": wall, "modelo": body.get("model"),
            "herramientas": {"total": 0}, "fuentes": [], "hallazgos": {"total": 0}}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://localhost:8080")
    ap.add_argument("--modo", choices=["team", "solo"], required=True)
    ap.add_argument("--casos", default="", help="ids separados por coma (por defecto, todos)")
    ap.add_argument("--params", default="", help="query adicional para POST /investigations, p. ej. auditoria=false")
    ap.add_argument("--etiqueta", default="", help="nombre de la configuracion medida")
    ap.add_argument("--salida", required=True)
    ap.add_argument("--conservar", action="store_true", help="no borra los casos creados")
    args = ap.parse_args()

    refs = json.load(open(os.path.join(ROOT, "evaluacion", "referencias.json"), encoding="utf-8"))["casos"]
    wanted = [c.strip() for c in args.casos.split(",") if c.strip()]
    results = []
    for ref in refs:
        if wanted and ref["id"] not in wanted:
            continue
        _, case = http(args.base, "POST", "/api/cases", {"title": f"[ref {ref['id']}] {ref['titulo']}", "description": "Caso de medicion automatica"})
        cid = case["id"]
        items = ref["evidencias"] if ref["tipo"] == "multi" else [ref]
        st = 201
        for item in items:
            if item["tipo"] == "demo":
                st, _ = http(args.base, "POST", f"/api/cases/{cid}/evidences/demo/{item['clave']}")
            else:
                st, _ = http(args.base, "POST", f"/api/cases/{cid}/evidences/text", {"text": item["texto"]})
            if st >= 300:
                break
        if st >= 300:
            results.append({"ref": ref["id"], "error": f"no se pudo adjuntar la evidencia (HTTP {st})"})
            continue
        print(f"[{ref['id']}] {args.modo} ...", flush=True)
        off = log_offset()
        data = run_team(args.base, cid, args.params) if args.modo == "team" else run_solo(args.base, cid)
        time.sleep(1.5)
        data["inferencias"] = inferences_since(off)
        data.update({"ref": ref["id"], "titulo": ref["titulo"], "esperado_por_construccion": ref["esperado"], "modo": args.modo, "etiqueta": args.etiqueta or args.modo})
        results.append(data)
        print(f"   -> {data.get('estado')} riesgo={data.get('riesgo')} {data.get('duracion_total_s')} s, inferencias={data['inferencias']['cantidad']}", flush=True)
        if not args.conservar:
            http(args.base, "DELETE", f"/api/cases/{cid}")
    os.makedirs(os.path.dirname(os.path.abspath(args.salida)), exist_ok=True)
    meta = {"generado": datetime.now(timezone.utc).isoformat(), "modo": args.modo, "etiqueta": args.etiqueta or args.modo, "params": args.params,
            "nota": "Medido sobre CPU con un unico Ollama; los tiempos varian entre ejecuciones y el conteo de inferencias lee logs/ollama.out.log."}
    json.dump({"meta": meta, "resultados": results}, open(args.salida, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    print("Guardado en", args.salida)


if __name__ == "__main__":
    sys.exit(main())
