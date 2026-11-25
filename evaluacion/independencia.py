#!/usr/bin/env python3
"""
Fase D: prueba de independencia de Argos (agente auditor A2A) frente a Rastro Core.

Escenarios sobre el caso R5 con fuentes basicas (el auditor pide corroboracion), SIN reiniciar ni recompilar Core:
  1. normal        Argos en linea
  2. caida         Argos detenido  -> resultado PARCIAL honesto
  3. reconexion    Argos de nuevo  -> auditoria completa
  4. sustitucion   un auditor alternativo en Python (otro lenguaje, sin codigo compartido) en el mismo puerto
  5. regreso       Argos de nuevo
Verifica ademas que el proceso de Core (PID, hora de inicio y hash del jar) es el mismo al empezar y al terminar.

  python evaluacion/independencia.py
"""
import hashlib
import json
import os
import subprocess
import sys
import time
import urllib.request
from datetime import datetime, timezone

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import run_cases as rc  # noqa: E402

ROOT = rc.ROOT
BASE = "http://localhost:8080"
ARGOS_JAR = os.path.join(ROOT, "agent-auditor", "target", "quarkus-app", "quarkus-run.jar")
CORE_JAR = os.path.join(ROOT, "app-core", "target", "quarkus-app", "quarkus-run.jar")
ALT = os.path.join(ROOT, "demo", "auditor-alternativo", "auditor_alternativo.py")
REF = "R5"
PARAMS = "fuentes=basicas"
alt_proc = None


def ps(command):
    out = subprocess.run(["powershell", "-NoProfile", "-Command", command], capture_output=True, text=True, encoding="utf-8")
    return out.stdout.strip()


def core_process():
    out = ps("$c=Get-NetTCPConnection -LocalPort 8080 -State Listen; $p=Get-Process -Id $c.OwningProcess; \"$($p.Id)|$($p.StartTime.ToString('o'))\"")
    sha = hashlib.sha256(open(CORE_JAR, "rb").read()).hexdigest()[:16]
    return {"pid_y_inicio": out, "sha256_jar": sha}


def card(port=8083):
    try:
        with urllib.request.urlopen(f"http://127.0.0.1:{port}/.well-known/agent-card.json", timeout=3) as r:
            return json.loads(r.read().decode("utf-8"))
    except Exception:  # noqa: BLE001
        return None


def stop_auditor():
    global alt_proc
    if alt_proc is not None:
        alt_proc.terminate()
        alt_proc.wait(timeout=10)
        alt_proc = None
    ps("$c=Get-NetTCPConnection -LocalPort 8083 -State Listen -ErrorAction SilentlyContinue; if ($c) { Stop-Process -Id $c.OwningProcess -Force }")
    for _ in range(20):
        if card() is None:
            return
        time.sleep(0.5)


def wait_card(timeout=90):
    t0 = time.time()
    while time.time() - t0 < timeout:
        c = card()
        if c:
            return round(time.time() - t0, 1), c
        time.sleep(0.5)
    raise RuntimeError("el auditor no respondio a tiempo")


def start_argos():
    """Lanza Argos como proceso independiente (sin heredar las tuberias de este script, que lo dejarian esperando)."""
    log = os.path.join(ROOT, "logs", "agent-auditor")
    subprocess.Popen(["java", "-jar", ARGOS_JAR], cwd=ROOT, stdin=subprocess.DEVNULL, stdout=open(log + ".out.log", "ab"), stderr=open(log + ".err.log", "ab"),
                     creationflags=0x08000000 | 0x00000008)    # CREATE_NO_WINDOW | DETACHED_PROCESS
    return wait_card()


def start_alt():
    global alt_proc
    alt_proc = subprocess.Popen([sys.executable, ALT, "--puerto", "8083"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return wait_card(15)


def run_scenario(name, notes):
    refs = {r["id"]: r for r in json.load(open(os.path.join(ROOT, "evaluacion", "referencias.json"), encoding="utf-8"))["casos"]}
    ref = refs[REF]
    _, case = rc.http(BASE, "POST", "/api/cases", {"title": f"[independencia] {name}", "description": "medicion"})
    cid = case["id"]
    rc.http(BASE, "POST", f"/api/cases/{cid}/evidences/text", {"text": ref["texto"]})
    t0 = time.time()
    started = datetime.now(timezone.utc)
    res = rc.run_team(BASE, cid, PARAMS)
    _, events = rc.http(BASE, "GET", f"/api/cases/{cid}/events/history")
    audited = [e for e in events if e["type"] == "AUDIT_COMPLETED"]
    errors = [e for e in events if e["type"] == "ERROR"]
    _, agents = rc.http(BASE, "GET", "/api/agents")
    auditor_status = next(a for a in agents if a["id"] == "auditor-agent")
    out = {
        "escenario": name, "estado": res.get("estado"), "veredicto": res.get("veredicto_auditoria"), "rondas": res.get("rondas"),
        "riesgo": res.get("riesgo"), "duracion_total_s": res.get("duracion_total_s"),
        "auditor_informado": (audited[-1]["payload"].get("auditor") if audited else None),
        "auditorias_completadas": len(audited), "eventos_de_error": len(errors),
        "primer_error": errors[0]["message"] if errors else None,
        "agente_auditor_segun_core": {"disponible": auditor_status["available"], "nombre": auditor_status["name"], "url": auditor_status["url"]},
        "limitaciones": res.get("limitaciones"), "evaluacion": res.get("evaluacion"), "notas": notes,
    }
    rc.http(BASE, "DELETE", f"/api/cases/{cid}")
    print(f"[{name}] {out['estado']} veredicto={out['veredicto']} rondas={out['rondas']} auditor={out['auditor_informado']} {out['duracion_total_s']} s", flush=True)
    return out


def main():
    inicio = core_process()
    print("Core al empezar:", inicio, flush=True)
    resultados = []
    cards = {}

    stop_auditor()
    t, c = start_argos()
    cards["argos"] = {"version": c["version"], "skills": [s["id"] for s in c["skills"]], "protocolo": c["protocolVersion"], "segundos_en_estar_listo": t}
    resultados.append(run_scenario("1 normal (Argos)", "Argos A2A en linea."))

    stop_auditor()
    resultados.append(run_scenario("2 caida (sin Argos)", "Argos detenido: Core reintenta y declara el resultado parcial."))

    t, c = start_argos()
    resultados.append(run_scenario("3 reconexion (Argos de nuevo)", f"Argos tardo {t} s en publicar su Agent Card; Core no se reinicio."))

    stop_auditor()
    t, c = start_alt()
    cards["alternativo"] = {"nombre": c["name"], "version": c["version"], "skills": [s["id"] for s in c["skills"]], "protocolo": c["protocolVersion"], "segundos_en_estar_listo": t}
    resultados.append(run_scenario("4 sustitucion (auditor alternativo en Python)", "Otro lenguaje, sin codigo compartido, mismo puerto y mismo contrato; Core sin recompilar."))

    stop_auditor()
    start_argos()
    resultados.append(run_scenario("5 regreso (Argos)", "Se restituye Argos."))

    fin = core_process()
    print("Core al terminar:", fin, flush=True)
    salida = {"generado": datetime.now(timezone.utc).isoformat(), "caso": REF, "params": PARAMS, "core_al_empezar": inicio, "core_al_terminar": fin,
              "core_sin_reiniciar_ni_recompilar": inicio == fin, "agent_cards": cards, "escenarios": resultados}
    os.makedirs(os.path.join(ROOT, "evaluacion", "resultados"), exist_ok=True)
    json.dump(salida, open(os.path.join(ROOT, "evaluacion", "resultados", "fase-d-independencia.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    print("Core sin reiniciar ni recompilar:", salida["core_sin_reiniciar_ni_recompilar"])


if __name__ == "__main__":
    main()
