# Seguridad

Las evidencias y las respuestas del modelo se tratan como contenido no confiable.

## Contenido

- [Archivos](#archivos)
- [Enlaces sospechosos](#enlaces-sospechosos)
- [Contenido hostil y modelo](#contenido-hostil-y-modelo)
- [Navegador](#navegador)
- [Límites de ejecución](#límites-de-ejecución)
- [Privacidad](#privacidad)
- [Lo que no cubre](#lo-que-no-cubre)

## Archivos

- El tipo se reconoce por su **firma binaria** (PNG, JPEG, PDF o texto UTF-8). Se ignoran la extensión y el `Content-Type`.
- Límite de 8 MB por archivo y 20 000 caracteres por texto.
- El servidor genera el nombre (UUID) y guarda el archivo fuera de la carpeta pública.
- Protección contra *path traversal*: el nombre tiene un formato estricto y la ruta se normaliza.

## Enlaces sospechosos

- Nexo **nunca abre una conexión** hacia un enlace analizado. Lo revisa como texto y lo compara con fuentes locales.
- Los destinos internos (`localhost`, rangos privados, `169.254.169.254`) se marcan como riesgo alto y no se consultan.

## Contenido hostil y modelo

- Las herramientas reciben números de afirmación, nunca texto escrito por el modelo o por la evidencia.
- Las URL que el modelo dice ver, pero que no están en el texto, se descartan.
- Estados, riesgo, fuentes y veredicto los fijan reglas en Java.
- Si un resumen menciona dominios inventados, se descarta (`SummaryGuard`, `NarrativeGuard`).

## Navegador

- CSP en toda la aplicación, con `script-src 'self'` y sin `eval`.
- La vista previa de una evidencia se sirve con `Content-Security-Policy: sandbox` y `nosniff`.
- El contenido dinámico se escribe con `textContent`, nunca con `innerHTML`.

## Límites de ejecución

- Herramientas con 3 segundos como máximo; reintentos y rondas acotados.
- Tope de tokens en cada llamada al modelo.
- Los registros pasan por `LogSanitizer`.

## Privacidad

Gemma corre en local y ninguna evidencia se envía a proveedores externos.

## Lo que no cubre

- **No hay autenticación**, ni de usuarios ni entre agentes. Por eso los servicios escuchan solo en `127.0.0.1`. No lo expongas a internet así.
- Las evidencias se guardan sin cifrar en `data/`.

---

[Volver al README](../README.md)
