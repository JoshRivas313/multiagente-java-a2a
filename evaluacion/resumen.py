#!/usr/bin/env python3
"""Convierte uno o varios resultados de run_cases.py en tablas Markdown (sin interpretar ni calcular puntajes).

  python evaluacion/resumen.py evaluacion/resultados/linea-base-3-agentes.json evaluacion/resultados/linea-base-gemma-sola.json > evaluacion/linea-base.md
"""
import json
import statistics
import sys


def fmt(v, suf=""):
    return "—" if v is None else f"{v}{suf}"


def fila(r):
    h = r.get("herramientas") or {}
    hall = r.get("hallazgos") or {}
    inf = r.get("inferencias") or {}
    return [
        r["ref"], r.get("estado") or "ERROR", r.get("riesgo") or "—", fmt(r.get("duracion_total_s"), " s"),
        fmt(inf.get("cantidad")), fmt(inf.get("segundos"), " s"),
        f"{h.get('total', 0)} ({h.get('propuestas_por_modelo', 0)} Gemma / {h.get('completadas_por_java_guard', 0)} Java / {h.get('repeticiones_evitadas', 0)} evitadas)" if h.get("total") else "0",
        fmt(hall.get("total")), fmt(hall.get("sin_verificar")), ", ".join(r.get("fuentes") or []) or "ninguna",
        fmt(r.get("rondas")), r.get("veredicto_auditoria") or "—",
    ]


def tabla(data):
    meta, res = data["meta"], data["resultados"]
    out = [f"### {meta['etiqueta']}", "",
           "| Ref | Estado | Riesgo | Tiempo | Inferencias | Tiempo en el modelo | Herramientas | Hallazgos | Sin verificar | Fuentes | Rondas | Auditoría |",
           "|---|---|---|---|---|---|---|---|---|---|---|---|"]
    for r in res:
        out.append("| " + " | ".join(fila(r)) + " |")
    ok = [r for r in res if r.get("duracion_total_s")]
    if ok:
        t = [r["duracion_total_s"] for r in ok]
        inf = [r["inferencias"]["cantidad"] for r in ok if (r.get("inferencias") or {}).get("cantidad") is not None]
        modelo = [r["inferencias"]["segundos"] for r in ok if (r.get("inferencias") or {}).get("segundos") is not None]
        out += ["", f"Mediana de tiempo: **{statistics.median(t):.1f} s** (mín. {min(t):.1f}, máx. {max(t):.1f}). "
                f"Mediana de inferencias: **{statistics.median(inf):.0f}**." if inf else "",
                (f"Tiempo en el modelo: **{sum(modelo) / sum(t) * 100:.0f} %** del tiempo total (suma de las llamadas a Ollama sobre la suma de tiempos)." if modelo else "")]
    return "\n".join(out)


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")   # en Windows la consola usa cp1252 por defecto
    parts = ["# Medición de Rastro", "",
             "Generado con `evaluacion/run_cases.py` sobre las evidencias de `evaluacion/referencias.json` (escenarios sintéticos contra fuentes locales de demostración). "
             "Los tiempos son de una sola ejecución por caso, en CPU con un único Ollama; **no son estadísticamente concluyentes** y el conteo de inferencias lee `logs/ollama.out.log`.", ""]
    for path in sys.argv[1:]:
        parts += [tabla(json.load(open(path, encoding="utf-8"))), ""]
    print("\n".join(parts))


if __name__ == "__main__":
    main()
