#!/usr/bin/env python3
"""Convierte evaluacion/resultados/fase-d-independencia.json en Markdown.

  python evaluacion/resumen_independencia.py > evaluacion/fase-d.md
"""
import json
import os
import sys

P = os.path.join(os.path.dirname(os.path.abspath(__file__)), "resultados", "fase-d-independencia.json")


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    d = json.load(open(P, encoding="utf-8"))
    out = ["# Fase D: independencia de Argos", "",
           f"Caso `{d['caso']}` con `{d['params']}` (el auditor pide corroboración). Sin reiniciar ni recompilar Rastro Core durante los cinco escenarios.", "",
           "| Escenario | Estado | Veredicto | Rondas | Riesgo | Tiempo | Auditor informado | Auditor según Core | Errores registrados |", "|---|---|---|---|---|---|---|---|---|"]
    for e in d["escenarios"]:
        ag = e["agente_auditor_segun_core"]
        out.append(f"| {e['escenario']} | {e['estado']} | {e['veredicto'] or '—'} | {e['rondas']} | {e['riesgo']} | {e['duracion_total_s']} s | {e['auditor_informado'] or '—'} | "
                   f"{'disponible' if ag['disponible'] else 'no disponible'} ({ag['nombre']}) | {e['eventos_de_error']} |")
    out += ["", "## Agent Cards", ""]
    for k, c in d["agent_cards"].items():
        out.append(f"- **{k}**: {json.dumps(c, ensure_ascii=False)}")
    out += ["", "## Core", "", f"- Al empezar: `{d['core_al_empezar']['pid_y_inicio']}` · jar `{d['core_al_empezar']['sha256_jar']}`",
            f"- Al terminar: `{d['core_al_terminar']['pid_y_inicio']}` · jar `{d['core_al_terminar']['sha256_jar']}`",
            f"- **Mismo proceso y mismo jar (sin reiniciar ni recompilar): {'sí' if d['core_sin_reiniciar_ni_recompilar'] else 'NO'}**", "", "## Notas por escenario", ""]
    for e in d["escenarios"]:
        out.append(f"- **{e['escenario']}**: {e['notas']}" + (f" Primer error: «{e['primer_error']}»." if e.get("primer_error") else ""))
    print("\n".join(out))


if __name__ == "__main__":
    main()
