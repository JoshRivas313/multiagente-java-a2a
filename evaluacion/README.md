# Evaluación de Rastro (línea base y comparaciones)

Herramientas para medir Rastro de forma repetible y sin interpretar de más.

| Archivo | Qué es |
|---|---|
| `referencias.json` | 8 evidencias de referencia (2 imágenes de la demo y 6 textos) escritas contra las fuentes locales. La columna `esperado` es la **intención con la que se escribió cada caso**, no una verdad independiente: no sirve para calcular exactitud. |
| `run_cases.py` | Arnés: ejecuta los casos por la API REST real y registra tiempo, inferencias, herramientas, hallazgos y cambios de la auditoría. Inferencias = líneas `POST "/api/chat"` de `logs/ollama.out.log` durante la ejecución. |
| `resumen.py` | Convierte los resultados en tablas Markdown. |
| `resultados/*.json` | Resultados crudos de cada medición. |
| `linea-base.md` | Tablas de la línea base. |

```powershell
python evaluacion/run_cases.py --modo team --etiqueta "mi configuracion" --salida evaluacion/resultados/mi.json
python evaluacion/run_cases.py --modo solo --salida evaluacion/resultados/solo.json
python evaluacion/resumen.py evaluacion/resultados/mi.json > evaluacion/mi.md
```

## Línea base de la arquitectura original (etiqueta `arquitectura-3-agentes`)

Coordinador + 3 agentes A2A (Lumen, Nexo, Argos). Una ejecución por caso, CPU, un solo Ollama. Detalle en [`linea-base.md`](linea-base.md).

**Hechos medidos**

- Equipo: mediana **73 s** (34,6–148,6 s) y **15 inferencias**. Gemma sola: mediana **12,8 s** y **1 inferencia**.
- **El 93 %** del tiempo del equipo se va en llamadas al modelo (suma de latencias de Ollama sobre tiempo total). Las herramientas Java tardan milisegundos.
- **5 de 8 casos necesitaron una segunda ronda** (R1, R2, R4, R5, R6): justo los que tienen un enlace que el registro oficial no cubre. El boletín de alertas solo se consulta en la ronda 2 (`ClaimInvestigationService`: `round > 1` o solicitado por el auditor) y `AuditPolicy.verificationRequests` lo exige para conclusiones de una sola categoría de fuente. Los 3 casos de una ronda (R3, R7, R8) no tienen enlace sin cubrir.
- La auditoría terminó `ACCEPTED` en **8 de 8**.
- Entre 1 y 3 pasos de cada ejecución fueron repeticiones del modelo evitadas por Java, y entre 1 y 9 los completó Java (`GUARD`).

**Observaciones (no son medidas de exactitud)**

- R6 (dominio que ninguna fuente cubre): el equipo concluyó `UNKNOWN` y declaró que no pudo verificar; Gemma sola dijo `MEDIUM`.
- R5, R7 y R8: Gemma sola dijo `HIGH`; el equipo `MEDIUM`.
- R3 (mensaje legítimo de Banco Andino): el equipo confirmó enlace y remitente, pero terminó en `MEDIUM` porque el mensaje "solicitaba información sensible". La evaluación sugiere que la extracción interpretó como solicitud de claves la frase "nunca te pedirá tu clave" (hipótesis: no se revisó la extracción). Gemma sola también dijo `MEDIUM`.

**Límites**

- Una sola ejecución por caso: los tiempos varían entre ejecuciones y no hay estadística.
- Gemma sola se midió después del equipo con las mismas imágenes: Ollama puede reutilizar el procesamiento de la imagen, lo que favorece a la que corre segunda.
- Si otro cliente usa el mismo Ollama durante la medición, el conteo de inferencias se contamina.
- Las fuentes son datos ficticios de demostración (2 organizaciones y 2 alertas).
