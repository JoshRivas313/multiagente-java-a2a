# Interfaz

JavaScript sin framework, servido por Core, con Tailwind compilado en local.

## Contenido

- [Inicio](#inicio)
- [Recorrido de un caso](#recorrido-de-un-caso)
- [Inspector A2A](#inspector-a2a)
- [Comparar](#comparar)
- [Accesibilidad](#accesibilidad)
- [Código](#código)

## Inicio

Presenta a los tres agentes con su disponibilidad y muestra las investigaciones recientes con su riesgo.

![Inicio](capturas/inicio.png)

## Recorrido de un caso

| Etapa | Qué muestra |
|---|---|
| Evidencia | Carga de la captura, el PDF o el texto. Una sola por caso |
| Extracción | Lo que encontró Lumen, agrupado por categoría |
| Investigación y auditoría | Los agentes trabajando en vivo, sus herramientas y los hallazgos |
| Resultado | Riesgo, motivos, fuentes y qué hacer ahora |

Se puede volver a una etapa anterior sin afectar la ejecución y repetir la animación de los eventos ya registrados, sin llamar otra vez al modelo.

Los diálogos entre agentes son plantillas construidas con eventos reales. No los escribe Gemma.

![Resultado](capturas/investigacion.png)

## Inspector A2A

Muestra cada delegación: qué envió el coordinador, qué hizo el agente, cuánto tardó y qué devolvió. Distingue lo que propuso Gemma (`MODEL`) de lo que completó Java (`GUARD`) e incluye los identificadores y eventos originales.

![Inspector A2A](capturas/inspector-a2a.png)

## Comparar

1. **Equipo contra una IA sola:** la misma evidencia analizada por los tres agentes y por una única llamada a Gemma. Muestra las diferencias sin declarar un ganador.
2. **Entre ejecuciones:** compara dos investigaciones del mismo caso. Aparece cuando hay al menos dos terminadas.

## Accesibilidad

- Modo claro y oscuro, con la preferencia guardada.
- Foco visible, salto al contenido y objetivos de 44 px o más.
- Los estados usan icono y texto, no solo color.
- Respeta `prefers-reduced-motion`.

## Código

Los archivos están en `app-core/src/main/resources/META-INF/resources/assets/js`.

| Archivo | Responsabilidad |
|---|---|
| `api.js` | Cliente de la API |
| `visual/model.js` | Convierte eventos en el estado que se dibuja |
| `visual/components.js` | Componentes compartidos |
| `pages/stagepage.js`, `pages/stages.js` | Etapas del caso |
| `pages/a2apage.js` | Inspector A2A |
| `pages/comparepage.js` | Comparar |

El servidor no entrega coordenadas de la extracción, así que la imagen no resalta las zonas detectadas.

---

[Volver al README](../README.md)
