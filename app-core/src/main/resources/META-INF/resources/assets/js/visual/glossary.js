// Glosario de la etapa 3: los terminos tecnicos que ve el publico, explicados en una frase. Es texto fijo (no depende de eventos).
export const GLOSSARY = [
  { term: 'A2A (Agent2Agent)', text: 'Protocolo abierto de Google con el que agentes independientes se pasan tareas y resultados.' },
  { term: 'ReAct', text: 'Ciclo en el que un agente razona, usa una herramienta y mira el resultado antes de elegir el siguiente paso.' },
  { term: 'Gemma propone', text: 'El modelo solo elige qué herramienta quiere usar; no la ejecuta.' },
  { term: 'Java ejecuta, rechaza o completa', text: 'El servidor valida cada propuesta: la ejecuta, rechaza una acción repetida o completa una verificación obligatoria que el modelo no pidió.' },
  { term: 'Ronda', text: 'Cada vez que Argos pide más evidencia, Nexo vuelve a investigar: eso es una ronda nueva.' },
];

export const A2A_HINT = 'Mensaje A2A (Agent2Agent): protocolo abierto de Google con el que el coordinador y los agentes se pasan tareas y resultados.';
