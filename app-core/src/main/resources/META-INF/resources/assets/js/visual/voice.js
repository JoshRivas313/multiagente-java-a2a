// Voz de cada agente: variantes de frase por situacion y por preferencias de presentacion (estilo, detalle, tono, nombre).
// Es PRESENTACION: los datos (cifras, estados, tareas) llegan de eventos reales y cada variante los incluye tal cual; la
// variante se elige de forma determinista con el id del evento (mismo caso y mismas preferencias, mismas frases; en una
// repeticion no cambian). Nada de esto usa Gemma ni cambia resultados: solo como se redacta lo que ya ocurrio.

const hash = (n) => ((Number(n) || 0) * 2654435761) >>> 0;
export const pick = (variants, seed) => variants[hash(seed) % variants.length];

export const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;

/**
 * Opciones de una frase: { style, detail, tone, nm }.  style: profesional | cercano | tecnico.  detail: breve | detallado.
 * tone: voz (el agente habla en primera persona) | reporte (narrador en tercera persona).  nm(id): nombre corto visible.
 * `byStyle(o, { voz: {cercano, profesional, tecnico}, reporte: {cercano, profesional, tecnico} })` elige la lista.
 */
const byStyle = (o, table) => {
  const t = table[o.tone === 'reporte' ? 'reporte' : 'voz'];
  return t[o.style] || t.cercano;
};

export const VOICE = {
  coordinator: {
    start: () => ['Abro la investigación.', 'Arrancamos: equipo, a trabajar.'],
    toLumen: (o) => [`${o.nm('visual-agent')}, lee la evidencia.`, `${o.nm('visual-agent')}, te toca: mira esta evidencia.`],
    toNexo: (o, task) => [`${o.nm('investigator-agent')}, ${task}.`, `${o.nm('investigator-agent')}, te toca: ${task}.`],
    toNexoAgain: (o, r, task) => [`Se abre la ronda ${r}. ${o.nm('investigator-agent')}, ${task}.`, `Ronda ${r}. ${o.nm('investigator-agent')}, ${task}.`],
    toArgos: (o, task) => [`${o.nm('auditor-agent')}, ${task}.`, `${o.nm('auditor-agent')}, tu turno: ${task}.`],
    toArgosAgain: (o, task) => [`${o.nm('auditor-agent')}, ${task} de nuevo.`, `${o.nm('auditor-agent')}, otra vez: ${task}.`],
    done: () => ['Investigación completada.', 'Listo: investigación completada.'],
  },
  lumen: {
    /** claims/urls: numeros reales (o 'N'/'M' en un ejemplo de formato). model: modelo que informo el evento, si lo hay. */
    done: (o, claims, urls, model) => {
      const N = o.nm('visual-agent');
      const body = `${plural(claims, 'afirmación', 'afirmaciones')}${urls ? ` y ${plural(urls, 'enlace', 'enlaces')}` : ''}`;
      const tec = `${plural(claims, 'afirmación', 'afirmaciones')}${urls ? `, ${urls} URL` : ''}`;
      const tail = o.detail === 'detallado' && model ? ` Modelo: ${model}.` : '';
      const none = claims === 0 || claims === undefined || claims === null;
      const list = none
        ? byStyle(o, { voz: { cercano: ['Terminé la extracción.', 'Ya leí la evidencia.'], profesional: ['Extracción completada.'], tecnico: ['Extracción completada.'] },
          reporte: { cercano: [`${N} terminó la extracción.`], profesional: [`${N} completó la extracción.`], tecnico: [`${N}: extracción completada.`] } })
        : byStyle(o, { voz: { cercano: [`Extraje ${body}.`, `Listo. Vi ${body}.`, `Ya leí la evidencia: ${body}.`], profesional: [`Extraje ${body}.`, `Identifiqué ${body}.`], tecnico: [`Extracción completada: ${tec}.`] },
          reporte: { cercano: [`${N} vio ${body}.`], profesional: [`${N} extrajo ${body}.`], tecnico: [`${N}: extracción completada (${tec}).`] } });
      return list.map((t) => t + tail);
    },
  },
  nexo: {
    ack: (o, again) => {
      const N = o.nm('investigator-agent');
      return byStyle(o, again
        ? { voz: { cercano: ['Recibido. Verifico de nuevo.', 'Vuelvo a verificar lo que pide ' + o.nm('auditor-agent') + '.'], profesional: ['Recibido. Reanudo la verificación.'], tecnico: ['ACK. Re-verificación en curso.'] },
          reporte: { cercano: [`${N} vuelve a verificar.`], profesional: [`${N} reanudó la verificación.`], tecnico: [`${N}: re-verificación en curso.`] } }
        : { voz: { cercano: ['Recibido. Empiezo a verificar.', 'Entendido. Voy a contrastar con mis fuentes.'], profesional: ['Recibido. Inicio la verificación.', 'Tarea recibida. Comienzo a contrastar fuentes.'], tecnico: ['ACK. Verificación en curso.'] },
          reporte: { cercano: [`${N} empezó a verificar.`], profesional: [`${N} inició la verificación.`], tecnico: [`${N}: verificación en curso.`] } });
    },
    /** parts: texto con los estados reales ('' si todavia no hay hallazgos). steps: pasos Java reales de la ronda. */
    done: (o, parts, steps) => {
      const N = o.nm('investigator-agent');
      const tail = o.detail === 'detallado' && steps ? ` (${plural(steps, 'paso Java', 'pasos Java')})` : '';
      const list = parts
        ? byStyle(o, { voz: { cercano: [`Terminé: ${parts}.`, `Listo, esto encontré: ${parts}.`], profesional: [`Verificación completada: ${parts}.`], tecnico: [`Hallazgos: ${parts}.`] },
          reporte: { cercano: [`${N} terminó: ${parts}.`], profesional: [`${N} completó la verificación: ${parts}.`], tecnico: [`${N}: hallazgos: ${parts}.`] } })
        : byStyle(o, { voz: { cercano: ['Terminé mi tarea.', 'Listo, ya terminé.'], profesional: ['Verificación completada.'], tecnico: ['Tarea completada.'] },
          reporte: { cercano: [`${N} terminó su tarea.`], profesional: [`${N} completó la verificación.`], tecnico: [`${N}: tarea completada.`] } });
      return list.map((t) => t + tail);
    },
  },
  argos: {
    ack: (o) => {
      const N = o.nm('auditor-agent');
      return byStyle(o, { voz: { cercano: ['Recibido. Empiezo la auditoría.', 'Recibido. Voy a revisarlo con lupa.'], profesional: ['Recibido. Inicio la auditoría.', 'Hallazgos recibidos. Comienzo la evaluación.'], tecnico: ['ACK. Auditoría en curso.'] },
        reporte: { cercano: [`${N} empezó a revisar.`], profesional: [`${N} inició la auditoría.`], tecnico: [`${N}: auditoría en curso.`] } });
    },
    /** msg: contradiccion registrada. Con detalle "breve" no se repite el texto (queda en Hallazgos clave). */
    contradiction: (o, msg) => {
      const N = o.nm('auditor-agent');
      const m = o.detail === 'detallado' && msg ? `: ${msg}` : '.';
      return byStyle(o, { voz: { cercano: [`Hay una contradicción${m}`, `Esto no cuadra${m}`], profesional: [`Detecto una contradicción${m}`], tecnico: [`Contradicción detectada${m}`] },
        reporte: { cercano: [`${N} encontró una contradicción${m}`], profesional: [`${N} detectó una contradicción${m}`], tecnico: [`${N}: contradicción detectada${m}`] } });
    },
    needMore: (o) => {
      const N = o.nm('auditor-agent');
      return byStyle(o, { voz: { cercano: ['Falta evidencia. No puedo aprobar todavía.', 'Así no lo apruebo: falta evidencia.'], profesional: ['La evidencia es insuficiente: no puedo aprobar.'], tecnico: ['Veredicto: evidencia insuficiente.'] },
        reporte: { cercano: [`${N} no puede aprobar todavía: falta evidencia.`], profesional: [`${N} considera insuficiente la evidencia.`], tecnico: [`${N}: veredicto: evidencia insuficiente.`] } });
    },
    request: (o, n) => {
      const N = o.nm('auditor-agent');
      const X = n ? plural(n, 'afirmación adicional', 'afirmaciones adicionales') : 'una nueva verificación';
      return byStyle(o, { voz: { cercano: n ? [`Solicito verificar ${X}.`, `Necesito que verifiquen ${plural(n, 'afirmación más', 'afirmaciones más')}.`] : ['Solicito una nueva verificación.', 'Necesito una nueva verificación.'], profesional: [`Solicito verificar ${X}.`], tecnico: [`Solicitud de verificación: ${n || 'nueva'}.`] },
        reporte: { cercano: [`${N} pide verificar ${X}.`], profesional: [`${N} solicita verificar ${X}.`], tecnico: [`${N}: solicitud de verificación (${n || 'nueva'}).`] } });
    },
    /** risk: texto ya formateado (' Riesgo alto.' o ''); round: ronda real en la que se aprobo. */
    approved: (o, round, risk) => {
      const N = o.nm('auditor-agent');
      const again = round > 1;
      const tail = o.detail === 'detallado' && again ? ` Tras ${round} rondas.` : '';
      return byStyle(o, { voz: { cercano: again ? [`Ahora sí. Auditoría aprobada.${risk}`, `Con esto sí: aprobada.${risk}`] : [`Auditoría aprobada.${risk}`, `Todo en orden: aprobada.${risk}`], profesional: [`Auditoría aprobada.${risk}`], tecnico: [`Veredicto: aprobada.${risk}`] },
        reporte: { cercano: [`${N} aprobó la auditoría.${risk}`], profesional: [`${N} aprobó la auditoría.${risk}`], tecnico: [`${N}: veredicto: aprobada.${risk}`] } }).map((t) => t + tail);
    },
  },
};
