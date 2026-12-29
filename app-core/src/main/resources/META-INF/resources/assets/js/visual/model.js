// Capa de adaptacion: eventos REALES del backend (SSE / historial) -> estado visual de la investigacion.
// Es una funcion pura y repetible: la misma lista de eventos produce siempre el mismo estado, por eso sirve para
// (a) recuperar el estado al refrescar la pagina y (b) repetir solo la animacion hasta cualquier evento ya registrado.
// No inventa nada: cada campo sale de un evento persistido por el coordinador.

export const AGENT_IDS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
export const STAGES = [
  { n: 1, key: 'evidence', label: 'Evidencia' },
  { n: 2, key: 'visual', label: 'Extracción' },
  { n: 3, key: 'investigation', label: 'Investigación y auditoría' },
  { n: 4, key: 'result', label: 'Resultado' },
];

const FINAL = new Set(['COMPLETED', 'FAILED', 'CANCELED', 'REJECTED']);

export function roundOf(ev) {
  const m = /#r(\d+)-/.exec(ev.correlationId || '');
  if (m) return Number(m[1]);
  if (ev.payload && typeof ev.payload.round === 'number') return ev.payload.round;
  return null;
}

/** Eventos de la ULTIMA ejecucion (desde el ultimo INVESTIGATION_STARTED), ordenados por id y sin heartbeats. */
export function latestRunEvents(events) {
  const sorted = events.filter((e) => e && e.type !== 'HEARTBEAT').slice().sort((a, b) => (a.id ?? 0) - (b.id ?? 0));
  let start = -1;
  sorted.forEach((e, i) => { if (e.type === 'INVESTIGATION_STARTED') start = i; });
  return start < 0 ? sorted : sorted.slice(start);
}

function blankAgent() {
  return { status: 'idle', transport: null, a2aState: null, task: null, round: null, lastAction: null, calls: [], startedId: null, correlation: null, startedAt: null, doneAt: null, stateLog: [] };
}

/**
 * @param events todos los eventos conocidos (cualquier orden)
 * @param upTo   id de evento hasta el cual se reconstruye (repeticion de animacion); omitido = todos
 */
export function deriveVisualState(events, upTo = Infinity) {
  const run = latestRunEvents(events).filter((e) => (e.id ?? 0) <= upTo);
  const s = {
    started: false, finished: false, failed: false, finalStatus: null, finalVerdict: null,
    realStage: 1, activeAgent: null, followStage: 1,
    agents: Object.fromEntries(AGENT_IDS.map((id) => [id, blankAgent()])),
    rounds: new Map(),
    edges: [],
    findings: new Map(),
    contradictions: [],
    extraction: { done: false, claims: 0, urls: [], model: null },
    requests: [],
    errors: [],
    lastEventId: run.length ? run[run.length - 1].id : null,
    lastAt: run.length ? run[run.length - 1].at : null,
    runEventCount: run.length,
  };

  const round = (n) => {
    if (!s.rounds.has(n)) s.rounds.set(n, { n, investigator: 'idle', auditor: 'idle', verdict: null, risk: null, requestedMore: false });
    return s.rounds.get(n);
  };

  const begin = (a, e) => {
    if (!a.startedAt || a.correlation !== e.correlationId) { a.startedAt = e.at || null; a.doneAt = null; a.stateLog = [{ state: 'SUBMITTED', at: e.at || null }]; }
  };

  for (const e of run) {
    const a = s.agents[e.agent];
    const r = roundOf(e);
    switch (e.type) {
      case 'INVESTIGATION_STARTED':
        s.started = true;
        break;
      case 'TASK_CREATED':
        if (a) { begin(a, e); a.status = 'delegated'; a.correlation = e.correlationId; a.round = r; a.a2aState = 'SUBMITTED'; a.startedId = e.id; a.calls = []; a.transport = (e.payload && e.payload.transport) || 'A2A'; }
        break;
      case 'A2A_DELEGATION':
      case 'LOCAL_CALL':      // llamada interna de Core: mismo recorrido visual, pero NO es una delegacion A2A
        if (a) {
          begin(a, e);
          a.transport = e.type === 'LOCAL_CALL' ? 'LOCAL' : 'A2A';
          a.status = 'delegated'; a.task = e.message.replace(/^(Delegacion A2A|Llamada interna) a [\w-]+: /, ''); a.round = r; a.correlation = e.correlationId;
          s.edges.push({ id: e.id, kind: e.agent === 'investigator-agent' && r > 1 ? 'rework' : 'delegate', from: 'coordinator', to: e.agent, label: a.task, round: r, transport: a.transport });
          if (r != null && e.agent === 'investigator-agent') round(r).investigator = 'working';
          if (r != null && e.agent === 'auditor-agent') round(r).auditor = 'working';
        }
        break;
      case 'TASK_UPDATE': {
        const st = e.payload && e.payload.state;
        if (a && st) {
          a.a2aState = st;
          if (a.stateLog[a.stateLog.length - 1] && a.stateLog[a.stateLog.length - 1].state !== st) a.stateLog.push({ state: st, at: e.at || null });
          if (FINAL.has(st)) a.doneAt = e.at || null;
          if (st === 'WORKING') a.status = 'working';
          else if (st === 'COMPLETED') { a.status = 'done'; s.edges.push({ id: e.id, kind: 'reply', from: e.agent, to: 'coordinator', label: 'Resultado devuelto', round: r, transport: a.transport }); }
          else if (st === 'FAILED') { a.status = 'failed'; s.errors.push(e.message); }
          if (r != null && FINAL.has(st)) {
            if (e.agent === 'investigator-agent') round(r).investigator = st === 'COMPLETED' ? 'done' : 'failed';
            if (e.agent === 'auditor-agent') round(r).auditor = st === 'COMPLETED' ? 'done' : 'failed';
          }
        }
        break;
      }
      case 'TOOL_CALL':
        if (a && e.payload) {
          a.calls.push(e.payload);
          a.calls.sort((x, y) => x.n - y.n); // los pasos A2A pueden llegar desordenados
          a.lastAction = a.calls[a.calls.length - 1];
        }
        break;
      case 'PARTIAL_RESULT':
        if (e.agent === 'visual-agent') {
          s.extraction = { done: true, claims: (e.payload && e.payload.claims) || 0, urls: (e.payload && e.payload.urls) || [], model: e.payload && e.payload.model };
        }
        break;
      case 'FINDING':
        if (e.payload && e.payload.claimId) {
          s.findings.set(e.payload.claimId, { claimId: e.payload.claimId, findingId: e.payload.findingId, status: e.payload.status, risk: e.payload.risk,
            subject: e.payload.subject, message: e.message, round: e.payload.round ?? r });
        }
        break;
      case 'CONTRADICTION':
        s.contradictions.push({ id: e.payload && e.payload.id, subject: e.payload && e.payload.subject, message: e.message.replace(/^Contradicci[oó]n detectada: /, ''), round: r, eventId: e.id });
        break;
      case 'REINVESTIGATION_REQUESTED':
        if (r != null) round(r).requestedMore = true;
        s.requests.push({ round: r, count: e.payload && e.payload.requests ? e.payload.requests.length : 0, message: e.message, eventId: e.id });
        s.edges.push({ id: e.id, kind: 'request', from: 'auditor-agent', to: 'investigator-agent', label: 'Solicita más evidencia', round: r, transport: 'A2A' });
        break;
      case 'AUDIT_COMPLETED':
        if (r != null && e.payload) { round(r).verdict = e.payload.verdict; round(r).risk = e.payload.risk; }
        break;
      case 'ERROR':
        s.errors.push(e.message);
        break;
      case 'INVESTIGATION_COMPLETED':
        s.finished = true;
        s.finalStatus = e.payload && e.payload.status;
        s.finalVerdict = e.payload && e.payload.verdict;
        s.failed = s.finalStatus === 'FAILED';
        break;
      default:
        break;
    }
  }

  // Etapa real alcanzada (monotona) y etapa que sigue el modo "en vivo" (la del agente que esta actuando).
  const v = s.agents['visual-agent'];
  const i = s.agents['investigator-agent'];
  const au = s.agents['auditor-agent'];
  if (s.started) s.realStage = 2;
  if (i.status !== 'idle') s.realStage = 3;
  if (au.status !== 'idle') s.realStage = 3;      // la auditoria es parte de la colaboracion A2A (etapa 3)
  if (s.finished) s.realStage = 4;

  const active = AGENT_IDS.find((id) => s.agents[id].status === 'working' || s.agents[id].status === 'delegated');
  s.activeAgent = active || null;
  if (!s.started) s.followStage = 1;
  else if (s.finished) s.followStage = 4;
  else if (active === 'visual-agent' || (!active && v.status !== 'done')) s.followStage = 2;
  else if (active === 'investigator-agent') s.followStage = 3;
  else if (active === 'auditor-agent') s.followStage = 3;
  else s.followStage = s.realStage;
  return s;
}

/** Severidad para ordenar hallazgos principales (mas grave primero). */
export function severity(f) {
  const st = { REFUTED: 4, SUSPICIOUS: 3, UNVERIFIABLE: 2, CONFIRMED: 1 }[f.status] || 0;
  const rk = { HIGH: 3, MEDIUM: 2, LOW: 1, UNKNOWN: 0 }[f.risk] || 0;
  return rk * 10 + st;
}

// ---------------------------------------------------------------- agrupaciones puras (se prueban con node --test)

const CAT_ORDER = ['url', 'credentials', 'sender', 'organization', 'assertion', 'urgency', 'payment', 'other'];
export const CATEGORY_LABEL = {
  url: 'Enlaces', credentials: 'Solicitud de credenciales', sender: 'Remitentes', organization: 'Organizaciones',
  assertion: 'Afirma ser oficial', urgency: 'Presión / urgencia', payment: 'Solicitud de pago', other: 'Otros',
};

/** Categoria de una afirmacion a partir de la etiqueta que entrega el backend en el grafo (sin inventar tipos). */
export function claimCategory(label) {
  const l = (label || '').trim();
  if (/^Enlace:/i.test(l)) return { cat: 'url', text: l.replace(/^Enlace:\s*/i, '') };
  if (/^Remitente:/i.test(l)) return { cat: 'sender', text: l.replace(/^Remitente:\s*/i, '') };
  if (/^Organizaci[oó]n:/i.test(l)) return { cat: 'organization', text: l.replace(/^Organizaci[oó]n:\s*/i, '') };
  if (/^Afirma oficial:/i.test(l)) return { cat: 'assertion', text: l.replace(/^Afirma oficial:\s*/i, '') };
  if (/^Pide credenciales/i.test(l)) return { cat: 'credentials', text: 'Pide claves o datos personales' };
  if (/^Pide pago/i.test(l)) return { cat: 'payment', text: 'Pide un pago o transferencia' };
  if (/^Urgencia/i.test(l)) return { cat: 'urgency', text: 'Impone urgencia o amenaza' };
  return { cat: 'other', text: l };
}

/** Agrupa las afirmaciones extraidas por categoria, en un orden estable. Solo devuelve categorias con elementos. */
export function groupClaims(labels) {
  const map = new Map();
  for (const label of labels) {
    const { cat, text } = claimCategory(label);
    if (!map.has(cat)) map.set(cat, []);
    map.get(cat).push(text);
  }
  return CAT_ORDER.filter((c) => map.has(c)).map((c) => ({ cat: c, label: CATEGORY_LABEL[c], items: map.get(c) }));
}

const PATTERN_TYPES = new Set(['URGENCY', 'CREDENTIAL_REQUEST', 'PAYMENT_REQUEST']);

/**
 * Agrupa hallazgos redundantes (misma afirmacion/dominio). Cada grupo toma el estado mas grave de sus miembros y su
 * explicacion. No inventa nada: solo reorganiza los hallazgos vigentes que devuelve el backend.
 */
export function groupFindings(findings) {
  const groups = new Map();
  for (const f of findings) {
    let key;
    let title;
    if (f.claimType === 'URL' || f.claimType === 'OFFICIAL_ASSERTION') { key = `dom:${(f.subject || f.claim).toLowerCase()}`; title = f.subject || f.claim; }
    else if (f.claimType === 'SENDER') { key = `snd:${f.subject}`; title = `Remitente ${f.subject}`; }
    else if (f.claimType === 'ORGANIZATION') { key = `org:${f.subject}`; title = `Organización ${f.subject}`; }
    else if (PATTERN_TYPES.has(f.claimType)) { key = 'pattern'; title = 'Señales de presión del mensaje'; }
    else { key = `other:${f.claimType}`; title = f.claim; }
    if (!groups.has(key)) groups.set(key, { key, title, items: [] });
    groups.get(key).items.push(f);
  }
  return [...groups.values()].map((g) => {
    const top = g.items.slice().sort((a, b) => severity(b) - severity(a))[0];
    return { ...g, status: top.status, risk: top.risk, explanation: top.explanation, top };
  }).sort((a, b) => severity(b.top) - severity(a.top));
}

/**
 * Etapa de la demostracion donde se detuvo una ejecucion con error (o null si no hubo). Sale de los estados reales de los
 * agentes: un agente fallido, o el primero que no llego a completar su tarea cuando la investigacion termino en FAILED.
 */
export function failedStage(vs) {
  const a = vs.agents;
  const failed = Object.keys(a).find((id) => a[id].status === 'failed');
  if (!failed && !vs.failed) return null;
  if (failed === 'visual-agent') return 2;
  if (failed) return 3;
  return a['visual-agent'].status !== 'done' ? 2 : 3;
}
