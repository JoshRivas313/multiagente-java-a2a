// Voz de cada agente: variantes de frase por situacion. Es PRESENTACION: los datos (cifras, estados, tareas) llegan de eventos
// reales y cada variante los incluye tal cual; la variante se elige de forma determinista con el id del evento (mismo caso,
// mismas frases; en una repeticion no cambian). Nada de esto usa Gemma ni inventa informacion.

const hash = (n) => ((Number(n) || 0) * 2654435761) >>> 0;
export const pick = (variants, seed) => variants[hash(seed) % variants.length];

export const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;

export const VOICE = {
  coordinator: {
    start: () => ['Abro la investigación.', 'Arrancamos: equipo, a trabajar.'],
    toLumen: () => ['Lumen, lee la evidencia.', 'Lumen, te toca: mira esta evidencia.'],
    toNexo: (task) => [`Nexo, ${task}.`, `Nexo, te toca: ${task}.`],
    toNexoAgain: (r, task) => [`Se abre la ronda ${r}. Nexo, ${task}.`, `Ronda ${r}. Nexo, ${task}.`],
    toArgos: (task) => [`Argos, ${task}.`, `Argos, tu turno: ${task}.`],
    toArgosAgain: (task) => [`Argos, ${task} de nuevo.`, `Argos, otra vez: ${task}.`],
    done: () => ['Investigación completada.', 'Listo: investigación completada.'],
  },
  lumen: {
    done: (claims, urls) => {
      const body = `${plural(claims, 'afirmación', 'afirmaciones')}${urls ? ` y ${plural(urls, 'enlace', 'enlaces')}` : ''}`;
      return claims ? [`Extraje ${body}.`, `Listo. Vi ${body}.`, `Ya leí la evidencia: ${body}.`] : ['Terminé la extracción.', 'Ya leí la evidencia.'];
    },
  },
  nexo: {
    ack: (again) => (again ? ['Recibido. Verifico de nuevo.', 'Vuelvo a verificar lo que pide Argos.'] : ['Recibido. Empiezo a verificar.', 'Entendido. Voy a contrastar con mis fuentes.']),
    done: (parts) => (parts ? [`Terminé: ${parts}.`, `Listo, esto encontré: ${parts}.`] : ['Terminé mi tarea.', 'Listo, ya terminé.']),
  },
  argos: {
    ack: () => ['Recibido. Empiezo la auditoría.', 'Recibido. Voy a revisarlo con lupa.'],
    contradiction: (msg) => [`Hay una contradicción: ${msg}`, `Esto no cuadra: ${msg}`],
    needMore: () => ['Falta evidencia. No puedo aprobar todavía.', 'Así no lo apruebo: falta evidencia.'],
    request: (n) => (n ? [`Solicito verificar ${plural(n, 'afirmación adicional', 'afirmaciones adicionales')}.`, `Necesito que verifiquen ${plural(n, 'afirmación más', 'afirmaciones más')}.`] : ['Solicito una nueva verificación.', 'Necesito una nueva verificación.']),
    approved: (again, risk) => (again ? [`Ahora sí. Auditoría aprobada.${risk}`, `Con esto sí: aprobada.${risk}`] : [`Auditoría aprobada.${risk}`, `Todo en orden: aprobada.${risk}`]),
  },
};

/** Ejemplos de como habla cada agente (se muestran en su ficha; son las mismas plantillas que usa la conversacion). */
export const VOICE_SAMPLES = {
  'visual-agent': VOICE.lumen.done(4, 2).slice(0, 3),
  'investigator-agent': [...VOICE.nexo.ack(false), ...VOICE.nexo.done('2 sospechosas, 1 sin evidencia suficiente').slice(0, 1)],
  'auditor-agent': [VOICE.argos.contradiction('un dominio figura como oficial y también como reportado')[1], VOICE.argos.needMore()[1], VOICE.argos.approved(true, '')[0]],
};
