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

## Lectura de las fases B a E (hechos medidos; sin puntajes ni ganador)

Mismas 10 evidencias sintéticas, una ejecución por caso. Informes: [`fase-b.md`](fase-b.md), [`fase-d.md`](fase-d.md), [`comparacion-fase-e.md`](comparacion-fase-e.md).

**Fase B: integrar Lumen y Nexo en Core.** Con el comportamiento original (`fuentes=basicas`), Core reproduce la arquitectura original en los 8 casos
medidos: mismo riesgo, mismos hallazgos por estado, mismas rondas y el mismo número de inferencias. La mediana de tiempo no cambió (73,25 s → 73,45 s):
**fusionar servicios no reduce la latencia**; el costo está en las inferencias.

**Fase D: independencia.** Con Core sin reiniciar ni recompilar (mismo PID, hora de inicio y hash de jar): la caída de Argos produce un resultado `PARTIAL`
honesto; al volver, la auditoría se completa; y un auditor alternativo en Python (sin código compartido) lo sustituye en el mismo puerto.

**Fase E: tres niveles con las mismas evidencias y herramientas.**

| Nivel | Mediana de tiempo | Mediana de inferencias |
|---|---|---|
| Gemma sola | 11,5 s | 1 |
| Investigador con herramientas (sin auditor) | 46,9 s | 8 |
| Investigador + Argos por A2A (todas las fuentes) | 69,5 s | 11 |
| Investigador + Argos (fuentes básicas, compuerta de corroboración) | 67,0 s | 15 |

- **Lo que Argos añadió con todas las fuentes en la ronda 1:** en los 10 casos no cambió el riesgo ni los hallazgos, no detectó contradicciones y no pidió verificaciones; aprobó (`ACCEPTED`) los 10. Su aporte observable fue el veredicto, la valoración y su identidad/versión. Costo: unas 3 inferencias más por caso (mediana ≈ +16 s; los casos con diferencia negativa reflejan variabilidad entre ejecuciones, no un ahorro).
- **Con la compuerta de corroboración** (el boletín solo si Argos lo pide), Argos pidió una verificación adicional en 6 de 10 casos (segunda ronda) y el riesgo final fue **el mismo** que consultando todas las fuentes desde el principio en los 10 casos, con más inferencias. La compuerta alcanza la misma conclusión por un camino más caro.
- **Contradicciones (R9 investigado):** con **todas las fuentes** Argos no detecta ninguna, y es lo correcto: Nexo consulta el boletín en la ronda 1, la afirmación «este dominio es oficial» llega ya `REFUTED` y no queda nada pendiente que contradecir (`AuditPolicy.detectContradictions` solo trata afirmaciones aún sin resolver; prueba `contradictionIsResolvedOnceTheAssertionItselfIsRefuted`). Con **`fuentes=basicas`** Argos **sí** detectó la contradicción en **2 de 10 casos (R2 y R9)**: pidió verificar la afirmación y la ronda 2 la resolvió (el caso queda con `resolved: true`). Una primera lectura de este informe decía que nunca se activaba: era un error de medición del arnés, que contaba solo las contradicciones que quedaban en la auditoría **final** (vacía cuando la ronda 2 ya las resolvió) en lugar de los eventos `CONTRADICTION`. Corregido en `run_cases.py` y recontado en `resultados/fase-e-recuento-basicas.json` y `fase-e-recuento-todas.json` (una ejecución por caso, así que tiempos e inferencias de esas tandas varían respecto de las originales). Limitación para explicar en la charla: la contradicción aparece cuando el investigador entrega una afirmación aún sin corroborar; si el investigador ya tiene la segunda fuente, Argos no tiene nada que corregir. La detección también funciona en el e2e (`scripts/e2e-demo.ps1`).
- **Gemma sola frente al investigador:** en los dos mensajes legítimos (R3, R10) Gemma sola dijo `LOW` y el investigador `MEDIUM` (la extracción interpretó una solicitud de datos sensibles; no se revisó); en R6 (dominio que ninguna fuente cubre) Gemma sola dijo `MEDIUM` y el investigador declaró `UNKNOWN` con 2 afirmaciones sin verificar; en R5, R7 y R8 Gemma sola dijo `HIGH` y el investigador `MEDIUM`. Las etiquetas esperadas son de construcción: no se calcula exactitud. Lo que el investigador aporta y Gemma sola no es **trazabilidad**: fuentes consultadas, hallazgo por afirmación y lo que no pudo verificar.

**Incidente de fiabilidad.** En una ejecución, una única llamada a Gemma duró **1 h 24 min** (generación degenerada sin límite de tokens; el tiempo de espera no la cortó) y dejó la investigación en `RUNNING`. Se acotaron los tokens de salida (`agent.model.max-tokens`, `agent.extraction.max-tokens`), se documentó la ejecución y se repitió. Una prueba A2A de Argos (`AuditorAgentA2ATest`) falló una vez de forma intermitente ("Stream cancelled") y pasó 3 de 3 al repetirla.

**Límites.** Una ejecución por caso, escenarios sintéticos contra fuentes locales ficticias (2 organizaciones, 2 alertas), un único Ollama en CPU. No demuestra que el equipo sea más o menos preciso que Gemma sola.

## Rama `equipo-a2a`: vuelta al equipo de tres agentes independientes

La variante integrada (Fase B) dio los mismos resultados que la original, así que mantener a Lumen y Nexo como servicios no cuesta
precisión ni latencia, y es lo que promete la charla («un equipo de agentes»). `equipo-a2a` restaura `agent-visual` y
`agent-investigator` como servicios A2A (el código es el de la etiqueta `arquitectura-3-agentes`, con el tope de tokens de Gemma
portado) y conserva lo posterior: contrato propio de Argos, opciones `auditoria`/`fuentes`, Comparar y este arnés.

**Validación (una ejecución por caso, `fuentes=basicas`, mismas condiciones que la línea base):** `resultados/equipo-a2a-basicas.json`.

| Caso | Línea base original | Equipo A2A actual |
|---|---|---|
| R3 | MEDIUM · 1 ronda · ACCEPTED · 51,0 s · 10 inferencias | MEDIUM · 1 ronda · ACCEPTED · 47,0 s · 9 inferencias |
| R5 | MEDIUM · 2 rondas · ACCEPTED · 75,5 s · 15 inferencias | MEDIUM · 2 rondas · ACCEPTED · 75,5 s · 15 inferencias |

Mismo riesgo, mismos hallazgos por estado y mismas rondas en los dos casos; las diferencias de tiempo e inferencias (una inferencia
en R3) están dentro de la variabilidad entre ejecuciones. Solo se repitieron 2 de los 8 casos de la línea base: no es una
revalidación completa. Pruebas: 10 (contratos) + 23 (Lumen) + 53 (Nexo) + 45 (Argos) + 74 (Core), y el e2e real (`scripts/e2e-demo.ps1`,
27 comprobaciones) contra los tres servicios.

## Rama `equipo-spring-ai`: los tres agentes en Spring Boot + Spring AI

Lumen, Nexo y Argos se migraron de Quarkus + LangChain4j a **Spring Boot 4.1.1 + Spring AI 2.0.1** (Core también se migró a Spring Boot 4.1.1; ver más abajo). Solo cambiaron los
adaptadores de Gemma, la inyección y el arranque; reglas, herramientas, `ReactLoop` y contratos no se tocaron, y las pruebas de lógica son las mismas
(45 + 23 + 53 en los agentes). Validación (una ejecución por caso, `fuentes=basicas`): `resultados/equipo-spring-ai-basicas.json`.

| Caso | Línea base original (Quarkus) | Equipo en Spring AI |
|---|---|---|
| R3 | MEDIUM · 1 ronda · ACCEPTED · 51,0 s · 10 inferencias | MEDIUM · 1 ronda · ACCEPTED · 43,0 s · 9 inferencias |
| R5 | MEDIUM · 2 rondas · ACCEPTED · 75,5 s · 15 inferencias | MEDIUM · 2 rondas · ACCEPTED · 63,1 s · 15 inferencias |

Mismo riesgo, mismos hallazgos por estado y mismas rondas. Las diferencias de tiempo están dentro de la variabilidad entre ejecuciones (una sola
ejecución por caso; no es una comparación de rendimiento entre frameworks). El e2e real (`scripts/e2e-demo.ps1`, 27 comprobaciones) pasa contra los
tres agentes Spring. Solo se repitieron 2 de los 8 casos de la línea base.

### Core también en Spring Boot (todo el sistema en una sola pila)

Core se migró de Quarkus a Spring Boot 4.1.1 (controladores Spring MVC, SSE con `SseEmitter`, SQLite con Hikari de una conexión + Flyway + Hibernate). Se comparó
llamada por llamada contra el Core anterior (18 llamadas: códigos, forma del JSON, cabeceras y primer elemento del SSE): 14 idénticas y 4 con diferencias cosméticas
(un espacio en `Content-Type`, `Cache-Control` en estáticos, tipo de `/` y detalle del estado de los agentes mientras estos arrancaban). Resultados en `resultados/equipo-todo-spring-basicas.json`
(una ejecución por caso, `fuentes=basicas`):

| Caso | Línea base original (Quarkus) | Todo en Spring Boot |
|---|---|---|
| R3 | MEDIUM · 1 ronda · ACCEPTED · 51,0 s · 10 inferencias | MEDIUM · 1 ronda · ACCEPTED · 42,9 s · 9 inferencias |
| R5 | MEDIUM · 2 rondas · ACCEPTED · 75,5 s · 15 inferencias | MEDIUM · 2 rondas · ACCEPTED · 63,1 s · 15 inferencias |

Mismo riesgo, mismos hallazgos por estado y mismas rondas. El e2e real pasa (27 comprobaciones) y se comprobó en el navegador que la interfaz recibe los eventos en vivo por SSE
sin recargar. Pruebas: 10 (contratos) + 23 (Lumen) + 53 (Nexo) + 45 (Argos) + **74 (Core)**.

**Corrección.** Versiones anteriores de este documento y de mis informes decían 140 pruebas en Core (y 271 en total): era un error mío, porque `surefire-reports` conservaba informes de
clases de prueba ya borradas. Las pruebas reales de Core son 74 en las dos ramas.
