#!/usr/bin/env python3
"""Fase E: compara Gemma sola, el investigador y el investigador + Argos con las MISMAS evidencias y herramientas.

  python evaluacion/comparacion.py > evaluacion/comparacion-fase-e.md

Solo calcula diferencias a partir de los resultados medidos; no pondera, no puntua y no declara ganadores.
"""
import json
import os
import statistics
import sys

R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "resultados")
CONFIGS = [
    ("G", "fase-e-gemma-sola.json", "Gemma sola"),
    ("N2", "fase-e-investigador.json", "Investigador con herramientas (sin auditor)"),
    ("N3", "fase-e-investigador-argos.json", "Investigador + Argos por A2A"),
    ("N3b", "fase-e-investigador-argos-basicas.json", "Investigador + Argos por A2A, fuentes básicas (compuerta de corroboración)"),
]


def load(f):
    p = os.path.join(R, f)
    return {r["ref"]: r for r in json.load(open(p, encoding="utf-8"))["resultados"]} if os.path.exists(p) else {}


REPETICIONES = {"N3": "fase-e-investigador-argos-r1-repeticion.json"}
LIMITE_ANOMALO_S = 900     # ninguna ejecucion normal se acerca a este tiempo; el limite de la propia herramienta de medicion es el mismo


def fmt(v, suf=""):
    return "—" if v is None else f"{v}{suf}"


def estados(r):
    return ", ".join(f"{k} {v}" for k, v in sorted(((r.get("hallazgos") or {}).get("por_estado") or {}).items())) or "—"


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    data = {k: load(f) for k, f, _ in CONFIGS}
    anomalas = []
    # Una ejecucion anomala (no terminada, o de duracion absurda) se documenta aparte y se sustituye por su repeticion si existe.
    for k, rep_file in REPETICIONES.items():
        for ref, rep in load(rep_file).items():
            orig = data[k].get(ref)
            if orig and (orig.get("timeout") or orig.get("estado") == "RUNNING" or (orig.get("duracion_total_s") or 0) > LIMITE_ANOMALO_S):
                anomalas.append((k, ref, orig, rep))
                data[k][ref] = {**rep, "repeticion": True}
    names = {k: n for k, _, n in CONFIGS}
    refs = sorted({ref for d in data.values() for ref in d}, key=lambda x: int(x[1:]))
    out = ["# Comparación de tres niveles (Fase E)", "",
           "Mismas evidencias y mismas herramientas de investigación en todas las configuraciones; la única diferencia entre N2 y N3 es la auditoría externa por A2A. "
           "Una ejecución por caso, CPU, un único Ollama: los tiempos no son estadísticamente concluyentes. Las evidencias son escenarios sintéticos (`referencias.json`) y "
           "la etiqueta esperada es la intención con la que se escribieron, **no** una verdad independiente: aquí no se calcula exactitud.", ""]

    out += ["## Resultado por caso", "", "| Ref | Esperado (por construcción) | " + " | ".join(f"{k}: riesgo · tiempo · inferencias" for k, _, _ in CONFIGS) + " |",
            "|---|---|" + "---|" * len(CONFIGS)]
    for ref in refs:
        esperado = next((d[ref].get("esperado_por_construccion") for d in data.values() if ref in d), "—")
        cells = []
        for k, _, _ in CONFIGS:
            r = data[k].get(ref)
            cells.append("—" if not r else f"{r.get('riesgo') or '—'} · {fmt(r.get('duracion_total_s'), ' s')} · {fmt((r.get('inferencias') or {}).get('cantidad'))}")
        out.append(f"| {ref} | {esperado} | " + " | ".join(cells) + " |")

    out += ["", "## Totales", "", "| Configuración | Casos | Mediana de tiempo | Suma de tiempos | Mediana de inferencias | Suma de inferencias |", "|---|---|---|---|---|---|"]
    for k, _, n in CONFIGS:
        rs = [r for r in data[k].values() if r.get("duracion_total_s")]
        if not rs:
            continue
        t = [r["duracion_total_s"] for r in rs]
        inf = [r["inferencias"]["cantidad"] for r in rs if (r.get("inferencias") or {}).get("cantidad") is not None]
        out.append(f"| {k} · {n} | {len(rs)} | {statistics.median(t):.1f} s | {sum(t):.0f} s | {statistics.median(inf):.0f} | {sum(inf)} |")

    out += ["", "## Qué añade la auditoría (N3 frente a N2, mismas fuentes)", "",
            "| Ref | Δ tiempo | Δ inferencias | Rondas N2 → N3 | Veredicto de Argos | Contradicciones sin resolver al final | Solicitudes de verificación | ¿Cambió el riesgo? | ¿Cambiaron los hallazgos por estado? |", "|---|---|---|---|---|---|---|---|---|"]
    cambios_riesgo = cambios_hall = solicitudes = contradicciones = 0
    for ref in refs:
        a, b = data["N2"].get(ref), data["N3"].get(ref)
        if not a or not b:
            continue
        dt = round(b["duracion_total_s"] - a["duracion_total_s"], 1)
        di = (b["inferencias"]["cantidad"] or 0) - (a["inferencias"]["cantidad"] or 0)
        riesgo = a.get("riesgo") != b.get("riesgo")
        hall = (a["hallazgos"].get("por_estado") or {}) != (b["hallazgos"].get("por_estado") or {})
        cambios_riesgo += riesgo
        cambios_hall += hall
        solicitudes += b.get("solicitudes_de_auditoria") or 0
        contradicciones += b.get("contradicciones") or 0
        out.append(f"| {ref} | {dt:+} s | {di:+} | {a.get('rondas')} → {b.get('rondas')} | {b.get('veredicto_auditoria') or '—'} | {b.get('contradicciones')} | {b.get('solicitudes_de_auditoria')} | "
                   f"{'sí: ' + str(a.get('riesgo')) + ' → ' + str(b.get('riesgo')) if riesgo else 'no'} | {'sí' if hall else 'no'} |")
    out += ["", f"En los casos comparados: la auditoría cambió el riesgo en **{cambios_riesgo}**, cambió la distribución de hallazgos en **{cambios_hall}**, "
            f"dejó **{contradicciones}** contradicción(es) sin resolver y pidió **{solicitudes}** verificación(es) adicional(es) (con todas las fuentes en la ronda 1)."]

    out += ["", "## Con la compuerta de corroboración (N3b: el boletín solo si Argos lo pide)", "",
            "| Ref | Rondas | Veredicto | Solicitudes de Argos | Hallazgos cambiados por la 2.ª ronda | Riesgo N3b | Riesgo N3 (todas las fuentes) |", "|---|---|---|---|---|---|---|"]
    for ref in refs:
        b, a = data["N3b"].get(ref), data["N3"].get(ref)
        if not b:
            continue
        out.append(f"| {ref} | {b.get('rondas')} | {b.get('veredicto_auditoria') or '—'} | {b.get('solicitudes_de_auditoria')} | {b.get('hallazgos_cambiados_por_segunda_ronda')} | {b.get('riesgo')} | {a.get('riesgo') if a else '—'} |")

    out += ["", "## Contradicciones detectadas (recuento con el arnés corregido)", "",
            "Se cuentan los eventos `CONTRADICTION` de cada ejecución; una ronda posterior puede resolverlas, y entonces ya no figuran en la auditoría final. "
            "Una versión anterior de este informe contaba solo las finales y concluyó erróneamente que nunca se detectaban.", "",
            "| Ref | Fuentes básicas (compuerta): detectadas | rondas | Todas las fuentes: detectadas | rondas |", "|---|---|---|---|---|"]
    rb, rt = load("fase-e-recuento-basicas.json"), load("fase-e-recuento-todas.json")
    for ref in refs:
        b, t = rb.get(ref), rt.get(ref)
        if b or t:
            out.append(f"| {ref} | {fmt((b or {}).get('contradicciones'))} | {fmt((b or {}).get('rondas'))} | {fmt((t or {}).get('contradicciones'))} | {fmt((t or {}).get('rondas'))} |")
    out += ["", f"Con fuentes básicas se detectaron **{sum((r.get('contradicciones') or 0) for r in rb.values())}** contradicción(es) en {sum(1 for r in rb.values() if r.get('contradicciones'))} caso(s); "
            f"con todas las fuentes, **{sum((r.get('contradicciones') or 0) for r in rt.values())}**: Nexo ya refutó la afirmación en la ronda 1 y no queda nada pendiente que contradecir. "
            "Una ejecución por caso: los tiempos de estas tandas no sustituyen a los de las tablas anteriores."]

    out += ["", "## Gemma sola frente al investigador (N2)", "", "| Ref | Gemma sola | Investigador | Hallazgos del investigador | Sin verificar | Fuentes |", "|---|---|---|---|---|---|"]
    for ref in refs:
        g, n = data["G"].get(ref), data["N2"].get(ref)
        if not g or not n:
            continue
        out.append(f"| {ref} | {g.get('riesgo')} ({fmt(g.get('duracion_total_s'), ' s')}) | {n.get('riesgo')} ({fmt(n.get('duracion_total_s'), ' s')}) | {estados(n)} | "
                   f"{(n.get('hallazgos') or {}).get('sin_verificar')} | {', '.join(n.get('fuentes') or []) or 'ninguna'} |")
    if anomalas:
        out += ["", "## Ejecuciones anómalas (excluidas de los totales y repetidas)", ""]
        for k, ref, orig, rep in anomalas:
            fichero = next(f for kk, f, _ in CONFIGS if kk == k)
            out.append(f"- **{k} · {ref}**: la ejecución original quedó en estado `{orig.get('estado')}` tras **{orig.get('duracion_total_s')} s** con {orig['inferencias']['cantidad']} inferencias. "
                       f"Ollama registró **una única llamada a `/api/chat` de 1 h 24 min** (generación degenerada sin límite de tokens que el tiempo de espera no cortó). "
                       f"Tras acotar los tokens de salida (`agent.model.max-tokens=400`, `agent.extraction.max-tokens=2048`) se repitió: {rep.get('estado')}, riesgo {rep.get('riesgo')}, "
                       f"{rep.get('duracion_total_s')} s, {rep['inferencias']['cantidad']} inferencias. La tabla usa la repetición; el resultado original sigue en `{fichero}`.")
    print("\n".join(out))


if __name__ == "__main__":
    main()
