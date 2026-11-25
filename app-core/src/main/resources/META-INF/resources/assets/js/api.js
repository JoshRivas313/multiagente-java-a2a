// Cliente de la API REST. Todo lo que se muestra en pantalla proviene de estas llamadas o del flujo SSE.

async function request(path, options = {}) {
  let response;
  try {
    response = await fetch(path, options);
  } catch (e) {
    throw new Error('No se pudo conectar con el servidor. Revisa que la aplicación esté en ejecución.');
  }
  if (!response.ok) {
    let message = `Error ${response.status}`;
    try {
      const body = await response.json();
      if (body && body.message) message = body.message;
    } catch (e) { /* respuesta sin JSON */ }
    throw new Error(message);
  }
  if (response.status === 204) return null;
  return response.json();
}

const json = (method, body) => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: body === undefined ? undefined : JSON.stringify(body),
});

export const api = {
  agents: () => request('/api/agents'),
  cases: () => request('/api/cases'),
  createCase: (title, description) => request('/api/cases', json('POST', { title, description })),
  caseReport: (id) => request(`/api/cases/${encodeURIComponent(id)}/report`),
  finding: (id, fid) => request(`/api/cases/${encodeURIComponent(id)}/findings/${encodeURIComponent(fid)}`),
  uploadFile: (id, file) => {
    const form = new FormData();
    form.append('file', file);
    return request(`/api/cases/${encodeURIComponent(id)}/evidences`, { method: 'POST', body: form });
  },
  deleteEvidence: (id, evidenceId) => request(`/api/cases/${encodeURIComponent(id)}/evidences/${encodeURIComponent(evidenceId)}`, { method: 'DELETE' }),
  deleteCase: (id) => request(`/api/cases/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  addText: (id, text) => request(`/api/cases/${encodeURIComponent(id)}/evidences/text`, json('POST', { text })),
  demoItems: (id) => request(`/api/cases/${encodeURIComponent(id)}/evidences/demo`),
  attachDemo: (id, key) => request(`/api/cases/${encodeURIComponent(id)}/evidences/demo/${encodeURIComponent(key)}`, { method: 'POST' }),
  // options.auditoria (false = solo el investigador) y options.fuentes ('todas' | 'basicas'); sin opciones usa los valores por defecto del servidor.
  startInvestigation: (id, options = {}) => {
    const q = new URLSearchParams();
    if (options.auditoria != null) q.set('auditoria', String(options.auditoria));
    if (options.fuentes) q.set('fuentes', options.fuentes);
    const qs = q.toString();
    return request(`/api/cases/${encodeURIComponent(id)}/investigations${qs ? `?${qs}` : ''}`, { method: 'POST' });
  },
  // "Una IA sola": POST ejecuta una llamada a Gemma (tarda); GET devuelve el ultimo resultado de esta sesion del servidor o null.
  soloAnalysis: (id) => request(`/api/cases/${encodeURIComponent(id)}/solo-analysis`),
  runSoloAnalysis: (id) => request(`/api/cases/${encodeURIComponent(id)}/solo-analysis`, { method: 'POST' }),
  history: (id) => request(`/api/cases/${encodeURIComponent(id)}/events/history`),
  eventsUrl: (id) => `/api/cases/${encodeURIComponent(id)}/events`,
};
