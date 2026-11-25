// Pruebas de la capa que traduce eventos reales a estado visual. Ejecutar: npm test (node --test).
import test from 'node:test';
import assert from 'node:assert/strict';
import { deriveVisualState, latestRunEvents, roundOf, severity } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/model.js';

let id = 0;
const ev = (type, agent, extra = {}) => ({ id: ++id, type, agent, message: extra.message || type, correlationId: extra.correlationId || null, payload: extra.payload || null, at: '2026-11-23T12:00:00Z' });

function fullRun() {
  id = 0;
  return [
    ev('INVESTIGATION_STARTED', 'coordinator'),
    ev('TASK_CREATED', 'visual-agent', { correlationId: 'i#extract-e1' }),
    ev('A2A_DELEGATION', 'visual-agent', { correlationId: 'i#extract-e1', message: 'Delegacion A2A a visual-agent: extraer texto' }),
    ev('TASK_UPDATE', 'visual-agent', { correlationId: 'i#extract-e1', payload: { state: 'WORKING' } }),
    ev('TASK_UPDATE', 'visual-agent', { correlationId: 'i#extract-e1', payload: { state: 'COMPLETED' } }),
    ev('PARTIAL_RESULT', 'visual-agent', { payload: { claims: 5, urls: ['https://x.example'], model: 'gemma4:e2b' } }),
    ev('TASK_CREATED', 'investigator-agent', { correlationId: 'i#r1-investigate' }),
    ev('A2A_DELEGATION', 'investigator-agent', { correlationId: 'i#r1-investigate', message: 'Delegacion A2A a investigator-agent: verificar 5 afirmacion(es) (ronda 1)' }),
    ev('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'WORKING' } }),
    ev('TOOL_CALL', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { n: 2, tool: 'check_registry', target: '1', observation: 'no figura', success: true, origin: 'MODEL', durationMs: 3 } }),
    ev('TOOL_CALL', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { n: 1, tool: 'inspect_domain', target: '1', observation: 'ok', success: true, origin: 'MODEL', durationMs: 2 } }),
    ev('FINDING', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { claimId: 'a', findingId: 'f1', status: 'SUSPICIOUS', risk: 'HIGH', subject: 'x.example', round: 1 } }),
    ev('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'COMPLETED' } }),
    ev('TASK_CREATED', 'auditor-agent', { correlationId: 'i#r1-audit' }),
    ev('A2A_DELEGATION', 'auditor-agent', { correlationId: 'i#r1-audit', message: 'Delegacion A2A a auditor-agent: auditar 5 hallazgo(s) (ronda 1)' }),
    ev('TASK_UPDATE', 'auditor-agent', { correlationId: 'i#r1-audit', payload: { state: 'WORKING' } }),
    ev('CONTRADICTION', 'auditor-agent', { correlationId: 'i#r1-audit', message: 'Contradiccion detectada: algo', payload: { id: 'k1', subject: 'x.example', round: 1 } }),
    ev('TASK_UPDATE', 'auditor-agent', { correlationId: 'i#r1-audit', payload: { state: 'COMPLETED' } }),
    ev('AUDIT_COMPLETED', 'auditor-agent', { correlationId: 'i#r1-audit', payload: { round: 1, verdict: 'NEEDS_MORE_EVIDENCE', risk: 'HIGH' } }),
    ev('REINVESTIGATION_REQUESTED', 'auditor-agent', { correlationId: 'i#r1', payload: { round: 1, requests: [{}] } }),
    ev('A2A_DELEGATION', 'investigator-agent', { correlationId: 'i#r2-investigate', message: 'Delegacion A2A a investigator-agent: verificar 1 afirmacion(es) (ronda 2)' }),
    ev('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r2-investigate', payload: { state: 'COMPLETED' } }),
    ev('INVESTIGATION_COMPLETED', 'coordinator', { payload: { status: 'COMPLETED', risk: 'HIGH', verdict: 'ACCEPTED', rounds: 2 } }),
  ];
}

test('sin eventos: etapa 1 y nada iniciado', () => {
  const s = deriveVisualState([]);
  assert.equal(s.realStage, 1);
  assert.equal(s.started, false);
  assert.equal(s.finished, false);
});

test('la conclusion (etapa 5) solo aparece con INVESTIGATION_COMPLETED', () => {
  const all = fullRun();
  const beforeEnd = all.slice(0, -1);
  assert.equal(deriveVisualState(beforeEnd).finished, false);
  assert.equal(deriveVisualState(beforeEnd).realStage, 3);
  assert.equal(deriveVisualState(all).realStage, 4);
  assert.equal(deriveVisualState(all).finalStatus, 'COMPLETED');
});

test('etapa real avanza de forma monotona con los eventos reales', () => {
  const all = fullRun();
  const stageAt = (n) => deriveVisualState(all.slice(0, n)).realStage;
  assert.equal(stageAt(1), 2);   // iniciada
  assert.equal(stageAt(8), 3);   // investigador delegado
  assert.equal(stageAt(15), 3);  // auditor delegado: sigue en la etapa A2A
  const seq = all.map((_, i) => stageAt(i + 1));
  assert.deepEqual(seq, [...seq].sort((a, b) => a - b));
});

test('el estado de cada agente sale de TASK_UPDATE (sin tiempos artificiales)', () => {
  const all = fullRun();
  let s = deriveVisualState(all.slice(0, 3));
  assert.equal(s.agents['visual-agent'].status, 'delegated');
  s = deriveVisualState(all.slice(0, 4));
  assert.equal(s.agents['visual-agent'].status, 'working');
  s = deriveVisualState(all.slice(0, 5));
  assert.equal(s.agents['visual-agent'].status, 'done');
  assert.equal(s.agents['investigator-agent'].status, 'idle');
});

test('la etapa que sigue el modo en vivo es la del agente activo', () => {
  const all = fullRun();
  assert.equal(deriveVisualState(all.slice(0, 4)).followStage, 2);
  assert.equal(deriveVisualState(all.slice(0, 9)).followStage, 3);
  assert.equal(deriveVisualState(all.slice(0, 16)).followStage, 3);
  assert.equal(deriveVisualState(all.slice(0, 21)).followStage, 3);  // segunda ronda: todo ocurre en la etapa A2A
  assert.equal(deriveVisualState(all).followStage, 4);
});

test('pasos ReAct desordenados se ordenan por n', () => {
  const s = deriveVisualState(fullRun().slice(0, 12));
  const calls = s.agents['investigator-agent'].calls;
  assert.deepEqual(calls.map((c) => c.n), [1, 2]);
  assert.equal(s.agents['investigator-agent'].lastAction.tool, 'check_registry');
});

test('rondas, contradicciones y solicitudes de nueva verificacion', () => {
  const s = deriveVisualState(fullRun());
  assert.deepEqual([...s.rounds.keys()], [1, 2]);
  assert.equal(s.rounds.get(1).requestedMore, true);
  assert.equal(s.rounds.get(1).verdict, 'NEEDS_MORE_EVIDENCE');
  assert.equal(s.rounds.get(2).investigator, 'done');
  assert.equal(s.contradictions.length, 1);
  assert.equal(s.requests[0].count, 1);
  assert.ok(s.edges.some((e) => e.kind === 'request' && e.from === 'auditor-agent' && e.to === 'investigator-agent'));
  assert.ok(s.edges.some((e) => e.kind === 'rework' && e.round === 2));
});

test('repetir animacion: reconstruir hasta un evento no cambia el resultado real', () => {
  const all = fullRun();
  const full = deriveVisualState(all);
  const replayed = deriveVisualState(all, all[10].id);
  assert.ok(replayed.runEventCount < full.runEventCount);
  assert.equal(deriveVisualState(all).runEventCount, full.runEventCount);
  assert.equal(full.finished, true);
});

test('orden de llegada no importa: se ordena por id', () => {
  const all = fullRun();
  const shuffled = [...all].reverse();
  assert.deepEqual(deriveVisualState(shuffled).realStage, deriveVisualState(all).realStage);
});

test('solo cuenta la ultima ejecucion (nueva evidencia tras terminar)', () => {
  const first = fullRun();
  const second = [ev('INVESTIGATION_STARTED', 'coordinator'), ev('TASK_CREATED', 'visual-agent', { correlationId: 'j#extract-e2' })];
  const s = deriveVisualState([...first, ...second]);
  assert.equal(s.finished, false);
  assert.equal(s.realStage, 2);
  assert.equal(latestRunEvents([...first, ...second]).length, 2);
});

test('utilidades', () => {
  assert.equal(roundOf({ correlationId: 'x#r3-audit' }), 3);
  assert.equal(roundOf({ payload: { round: 2 } }), 2);
  assert.ok(severity({ status: 'REFUTED', risk: 'HIGH' }) > severity({ status: 'CONFIRMED', risk: 'LOW' }));
  assert.equal(deriveVisualState([{ id: 1, type: 'HEARTBEAT' }]).started, false);
});

import { claimCategory, groupClaims, groupFindings } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/model.js';

test('claimCategory agrupa por la etiqueta real y no inventa tipos', () => {
  assert.deepEqual(claimCategory('Enlace: https://x.example'), { cat: 'url', text: 'https://x.example' });
  assert.equal(claimCategory('Pide credenciales').cat, 'credentials');
  assert.equal(claimCategory('Remitente: +51 9').cat, 'sender');
  assert.equal(claimCategory('algo raro').cat, 'other');
});

test('groupClaims ordena categorias y omite las vacias', () => {
  const g = groupClaims(['Remitente: a', 'Enlace: u1', 'Enlace: u2', 'Pide credenciales']);
  assert.deepEqual(g.map((x) => x.cat), ['url', 'credentials', 'sender']);
  assert.equal(g[0].items.length, 2);
});

const f = (claimType, subject, status, risk, explanation = 'e') => ({ id: `${claimType}-${subject}-${status}`, claimType, subject, claim: `c ${subject}`, status, risk, explanation });

test('groupFindings reune hallazgos redundantes del mismo dominio y toma el mas grave', () => {
  const g = groupFindings([
    f('URL', 'bad.com', 'SUSPICIOUS', 'HIGH'), f('OFFICIAL_ASSERTION', 'bad.com', 'REFUTED', 'HIGH', 'refutada'),
    f('URGENCY', 'URGENCY', 'SUSPICIOUS', 'MEDIUM'), f('CREDENTIAL_REQUEST', 'CREDENTIAL_REQUEST', 'SUSPICIOUS', 'MEDIUM'),
    f('ORGANIZATION', 'Banco', 'UNVERIFIABLE', 'UNKNOWN'),
  ]);
  assert.equal(g.length, 3);
  assert.equal(g[0].title, 'bad.com');
  assert.equal(g[0].items.length, 2);
  assert.equal(g[0].status, 'REFUTED');
  assert.equal(g[0].explanation, 'refutada');
  assert.ok(g.some((x) => x.key === 'pattern' && x.items.length === 2));
});

test('groupFindings no inventa grupos para completar espacios', () => {
  assert.equal(groupFindings([]).length, 0);
  assert.equal(groupFindings([f('URL', 'a.com', 'CONFIRMED', 'LOW')]).length, 1);
});


import { agentLine } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/narrative.js';
import { characterState, IDENTITY } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/agents.js';

test('narrativa: mensajes derivados de eventos reales, sin inventar', () => {
  const all = fullRun();
  assert.equal(agentLine(deriveVisualState(all.slice(0, 4)), 'visual-agent'), 'Lumen está analizando la evidencia');
  assert.match(agentLine(deriveVisualState(all.slice(0, 12)), 'investigator-agent'), /Nexo está consultando el registro oficial/);
  assert.equal(agentLine(deriveVisualState(all.slice(0, 6)), 'visual-agent'), 'Lumen completó la extracción: 5 afirmaciones, 1 enlace');
  assert.equal(IDENTITY['visual-agent'].name, 'LUMEN');
});




test('agente fallido o evento incompleto: estado generico sin inventar', () => {
  id = 0;
  const evs = [ev('INVESTIGATION_STARTED', 'coordinator'), ev('TASK_CREATED', 'investigator-agent', { correlationId: 'i#r1-investigate' }),
    ev('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'WORKING' } }), ev('TOOL_CALL', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { n: 1 } })];
  assert.equal(agentLine(deriveVisualState(evs), 'investigator-agent'), 'Nexo está consultando herramientas Java');
  evs.push(ev('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'FAILED' } }));
  const vs = deriveVisualState(evs);
  assert.equal(characterState(vs, 'investigator-agent'), 'error');
  assert.equal(agentLine(vs, 'investigator-agent'), 'Nexo no pudo completar su tarea');
});


import { VOICE, pick } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/voice.js';
import { buildDialogue } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/dialogue.js';

test('dialogo: frases derivadas de eventos reales (con la voz de cada agente), por etapa', () => {
  const d = buildDialogue(fullRun());
  const has = (who, stage, re) => d.some((l) => l.who === who && l.stage === stage && re.test(l.text));
  assert.ok(has('coordinator', 2, /Lumen/));
  assert.ok(has('visual-agent', 2, /5 afirmaciones y 1 enlace/));
  assert.ok(has('coordinator', 3, /Nexo, (te toca: )?verifica 5 afirmacion\(es\)/));
  assert.ok(has('investigator-agent', 3, /1 sospechosa/));
  assert.ok(has('auditor-agent', 4, /(contradicción|no cuadra): algo/i));
  assert.ok(has('auditor-agent', 4, /1 afirmación (adicional|más)/));
  assert.ok(has('coordinator', 4, /ronda 2.*Nexo, verifica 1 afirmacion\(es\)/i));
  assert.equal(new Set(d.map((l) => l.key)).size, d.length);
});

test('voz: las variantes son deterministas (mismo evento, misma frase) y hay mas de una', () => {
  assert.equal(pick(['a', 'b'], 7), pick(['a', 'b'], 7));
  assert.notEqual(pick(['a', 'b'], 1), pick(['a', 'b'], 2));
  const a = buildDialogue(fullRun()).map((l) => l.text);
  const b = buildDialogue(fullRun()).map((l) => l.text);
  assert.deepEqual(a, b);
  const o = { style: 'cercano', detail: 'breve', tone: 'voz', nm: (id) => id };
  assert.ok(VOICE.lumen.done(o, 4, 2).length >= 2 && VOICE.argos.approved({ ...o, detail: 'detallado' }, 2, '').length >= 2);
});

test('dialogo: no anticipa eventos futuros (reproduccion) y se adapta sin segunda ronda', () => {
  const all = fullRun();
  const early = buildDialogue(all, all[4].id);
  assert.ok(early.every((l) => !/contradicción|ronda 2|aprobada/i.test(l.text)));
  assert.equal(buildDialogue([]).length, 0);
  const noSecond = buildDialogue(all.slice(0, 18));
  assert.ok(!noSecond.some((l) => /Se abre la ronda/.test(l.text)));
});

import { edgeLabel, resultLine, keyFindings } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/narrative.js';

test('etapa 3: etiquetas de comunicacion, resultados por agente y hallazgos clave solo con datos reales', () => {
  const all = fullRun();
  assert.equal(edgeLabel({ kind: 'delegate' }), 'Delegación A2A');
  assert.equal(edgeLabel({ kind: 'rework' }), 'Delegación A2A');
  assert.equal(edgeLabel({ kind: 'reply' }), 'Resultado A2A');
  assert.equal(edgeLabel({ kind: 'request' }), 'Solicitud A2A');
  assert.equal(edgeLabel(null), '');
  const start = deriveVisualState(all.slice(0, 2));
  assert.equal(resultLine(start, 'visual-agent'), '');            // todavia no hay resultado: no se inventa
  assert.deepEqual(keyFindings(start), []);
  const mid = deriveVisualState(all.slice(0, 13));                // Nexo completo, 1 hallazgo sospechoso
  assert.equal(resultLine(mid, 'visual-agent'), 'Extrajo 5 afirmaciones');
  assert.equal(resultLine(mid, 'investigator-agent'), 'Verificó 1 afirmación');
  assert.deepEqual(keyFindings(mid).map((k) => k.title), ['1 sospechosa']);
  const req = deriveVisualState(all.slice(0, 20));
  const t = keyFindings(req).map((k) => k.title);
  assert.ok(t.includes('Falta evidencia'));
  assert.equal(resultLine(req, 'auditor-agent'), 'Pidió más evidencia');
});

test('dialogo incluye la hora real del evento', () => {
  const d = buildDialogue(fullRun());
  assert.ok(d.length > 0 && d.every((l) => l.at === '2026-11-23T12:00:00Z'));
});

test('la contradiccion principal aparece en los hallazgos clave de la etapa A2A', () => {
  const kf = keyFindings(deriveVisualState(fullRun().slice(0, 20)));
  assert.equal(kf[0].title, 'Contradicción');
  assert.equal(kf[0].tone, 'bad');
  assert.equal(keyFindings(deriveVisualState(fullRun().slice(0, 4))).some((k) => k.title === 'Contradicción'), false);
});

import { liveFindings, highestRisk } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/narrative.js';

test('ciclo de vida A2A y tiempos por tarea salen de los eventos', () => {
  const vs = deriveVisualState(fullRun());
  const inv = vs.agents['investigator-agent'];
  assert.ok(inv.startedAt && inv.doneAt);
  assert.deepEqual(inv.stateLog.map((x) => x.state), ['SUBMITTED', 'COMPLETED']);   // la ronda 2 reinicia el ciclo de la tarea
  const mid = deriveVisualState(fullRun().slice(0, 9));
  assert.deepEqual(mid.agents['investigator-agent'].stateLog.map((x) => x.state), ['SUBMITTED', 'WORKING']);
  assert.equal(mid.lastAt, '2026-11-23T12:00:00Z');
  assert.equal(deriveVisualState([]).lastAt, null);
});

test('pasos Java en la conversacion: reales, ordenados y agrupando repeticiones consecutivas', () => {
  const d = buildDialogue(fullRun());
  const tools = d.filter((l) => l.kind === 'tool');
  assert.deepEqual(tools.map((l) => l.label), ['check_registry(1)', 'inspect_domain(1)']);
  assert.equal(tools[0].origin, 'MODEL');
  id = 0;
  const rep = [ev('INVESTIGATION_STARTED', 'coordinator')];
  for (let n = 1; n <= 3; n += 1) rep.push(ev('TOOL_CALL', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { n, tool: 'check_registry', target: '2', observation: n < 3 ? 'repetida' : 'ok', success: true, origin: 'MODEL', durationMs: 2 } }));
  const g = buildDialogue(rep).filter((l) => l.kind === 'tool');
  assert.equal(g.length, 1);
  assert.equal(g[0].count, 3);
  assert.equal(g[0].durationMs, 6);
  assert.equal(g[0].text, 'ok');
});

test('hallazgos en vivo: llegan progresivamente, con fuentes de su version exacta y riesgo parcial', () => {
  const all = fullRun();
  assert.deepEqual(liveFindings(deriveVisualState(all.slice(0, 8))), []);
  assert.equal(highestRisk(deriveVisualState(all.slice(0, 8))), null);
  const vs = deriveVisualState(all.slice(0, 13));
  const history = [{ id: 'f1', claim: 'enlace x', sources: [{ name: 'CSIRT-DEMO (datos ficticios)' }, { name: 'Registro local (demo)' }] }];
  const lf = liveFindings(vs, history);
  assert.equal(lf.length, 1);
  assert.deepEqual(lf[0].sources, ['CSIRT-DEMO', 'Registro local']);
  assert.equal(lf[0].title, 'x.example');
  assert.equal(highestRisk(vs), 'HIGH');
});

test('Argos pide mas evidencia: estado de revision y frase con la cantidad real', () => {
  const req = deriveVisualState(fullRun().slice(0, 20));
  assert.equal(characterState(req, 'auditor-agent'), 'review');
  assert.equal(agentLine(req, 'auditor-agent'), 'Argos necesita verificar 1 afirmación adicional');
});

import { normalize, cleanName, DEFAULTS, OPTIONS, shortName, displayName } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/prefs.js';

test('preferencias: valores predeterminados, validacion y nombres', () => {
  assert.deepEqual(normalize('visual-agent', undefined), DEFAULTS['visual-agent']);
  assert.equal(normalize('auditor-agent', null).detail, 'detallado');
  const n = normalize('visual-agent', { name: '  Luna  ', style: 'tecnico', detail: 'hack', tone: 'reporte' });
  assert.deepEqual(n, { name: 'Luna', style: 'tecnico', detail: 'breve', tone: 'reporte' });   // lo invalido vuelve al predeterminado
  assert.equal(normalize('visual-agent', { name: '<script>' }).name, 'LUMEN');
  assert.equal(cleanName('x'.repeat(17)), null);
  assert.equal(cleanName('Mi agente-2'), 'Mi agente-2');
  assert.equal(normalize('otro', {}), null);
  assert.equal(shortName('visual-agent', { 'visual-agent': { name: 'LUNA' } }), 'Luna');
  assert.equal(displayName('investigator-agent'), 'NEXO');
  assert.ok(OPTIONS.style.profesional && OPTIONS.tone.reporte);
});

test('la personalidad cambia como se redacta, no los hechos: mismas cifras, mismos estados, mismas lineas', () => {
  const base = buildDialogue(fullRun());
  const prefs = {
    'visual-agent': normalize('visual-agent', { name: 'Luna', style: 'tecnico', detail: 'detallado', tone: 'reporte' }),
    'investigator-agent': normalize('investigator-agent', { style: 'profesional', tone: 'reporte' }),
    'auditor-agent': normalize('auditor-agent', { name: 'Centinela', style: 'tecnico', detail: 'breve' }),
  };
  const alt = buildDialogue(fullRun(), Infinity, prefs);
  assert.equal(alt.length, base.length);                                           // mismos eventos -> mismas lineas
  assert.deepEqual(alt.map((l) => [l.key, l.who, l.stage, l.round, l.tone]), base.map((l) => [l.key, l.who, l.stage, l.round, l.tone]));
  const lumen = alt.find((l) => l.who === 'visual-agent');
  assert.match(lumen.text, /Luna.*extracción completada \(5 afirmaciones, 1 URL\)/i);   // mismas cifras, otro registro y tono
  assert.ok(alt.some((l) => l.who === 'coordinator' && /Luna/.test(l.text)));                // el coordinador usa el nombre visible
  assert.ok(alt.some((l) => l.who === 'auditor-agent' && /^Centinela|contradicción detectada\.$/i.test(l.text) || /contradicción detectada\.$/i.test(l.text)));
  const tools = (d) => d.filter((l) => l.kind === 'tool').map((l) => `${l.label}|${l.text}|${l.origin}`);
  assert.deepEqual(tools(alt), tools(base));                                          // las observaciones reales no cambian
});

test('detalle detallado añade solo datos reales del evento (modelo, pasos Java, rondas)', () => {
  const det = buildDialogue(fullRun(), Infinity, { ...Object.fromEntries(Object.keys(DEFAULTS).map((k) => [k, DEFAULTS[k]])), 'visual-agent': { ...DEFAULTS['visual-agent'], detail: 'detallado' }, 'investigator-agent': { ...DEFAULTS['investigator-agent'], detail: 'detallado' } });
  assert.ok(det.some((l) => l.who === 'visual-agent' && /Modelo: gemma4:e2b\./.test(l.text)));
  assert.ok(det.some((l) => l.who === 'investigator-agent' && /\(2 pasos Java\)/.test(l.text)));
  assert.ok(!buildDialogue(fullRun()).some((l) => /Modelo:/.test(l.text)));
});

import { failedStage } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/model.js';

test('una ejecucion con error no se cuenta como completada: se identifica la etapa donde se detuvo', () => {
  assert.equal(failedStage(deriveVisualState(fullRun())), null);                          // ejecucion normal
  id = 0;
  const visualFail = [ev('INVESTIGATION_STARTED', 'coordinator'), ev('A2A_DELEGATION', 'visual-agent', { correlationId: 'i#extract-e1', message: 'Delegacion A2A a visual-agent: x' }),
    ev('ERROR', 'coordinator', { message: 'Error interno' }), ev('INVESTIGATION_COMPLETED', 'coordinator', { payload: { status: 'FAILED' } })];
  assert.equal(failedStage(deriveVisualState(visualFail)), 2);
  const invFail = [ev('INVESTIGATION_STARTED', 'coordinator'), ev('A2A_DELEGATION', 'investigator-agent', { correlationId: 'i#r1-investigate', message: 'Delegacion A2A a investigator-agent: y' }),
    ev('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'FAILED' } })];
  assert.equal(failedStage(deriveVisualState(invFail)), 3);
});

import { buildTraces, summarizeTraces } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/a2a.js';

test('inspector A2A: reconstruye ciclo de vida, herramientas y respuesta solo con datos reales', () => {
  const cor = 'inv1#r1-investigate';
  const task = { id: 't1', investigationId: 'inv1', agent: 'investigator-agent', kind: 'INVESTIGATION', round: 1, state: 'COMPLETED', correlationId: cor, a2aTaskId: 'a1', contextId: 'c1', summary: 'ok', error: null, createdAt: '2026-01-01T00:00:00.000Z', updatedAt: '2026-01-01T00:00:10.000Z' };
  const other = { ...task, id: 't2', investigationId: 'inv0', correlationId: 'inv0#x', createdAt: '2025-12-31T00:00:00.000Z' };
  const e = (id, type, at, payload, message = '') => ({ id, type, at: `2026-01-01T00:00:${at}.000Z`, correlationId: cor, agent: 'investigator-agent', payload, message });
  const events = [
    e(4, 'TASK_UPDATE', '03', { state: 'COMPLETED' }), e(1, 'A2A_DELEGATION', '00', { round: 1 }, 'Delegacion A2A a investigator-agent: verificar'),
    e(2, 'TASK_UPDATE', '01', { state: 'SUBMITTED' }), e(3, 'TOOL_CALL', '02', { n: 1, tool: 'inspect_domain', target: '1', observation: 'x', success: true, origin: 'MODEL', durationMs: 5 }),
    e(5, 'FINDING', '04', {}), { id: 6, type: 'HEARTBEAT', at: '2026-01-01T00:00:05.000Z' },
  ];
  const traces = buildTraces([task, other], events, 'inv1');
  assert.equal(traces.length, 1);
  const t = traces[0];
  assert.deepEqual(t.transitions.map((x) => [x.state, x.sincePrevMs]), [['SUBMITTED', 1000], ['COMPLETED', 2000]]);
  assert.equal(t.durationMs, 3000);
  assert.equal(t.steps.length, 1);
  assert.equal(t.findings, 1);
  assert.equal(t.usedReact, true);
  assert.equal(t.events.length, 5);                       // sin HEARTBEAT
  assert.equal(buildTraces([task, other], events).length, 2);   // sin filtro: todas las corridas
  assert.deepEqual(summarizeTraces(traces), { total: 1, completed: 1, failed: 0, steps: 1, totalMs: 3000 });
  assert.deepEqual(buildTraces([], []), []);              // sin datos no inventa nada
});

import { buildRuns, diffRuns } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/compare.js';

test('comparar ejecuciones: metricas y diferencias salen de datos reales', () => {
  const inv = (id, start, end, risk, rounds) => ({ id, status: 'COMPLETED', verdict: 'ACCEPTED', overallRisk: risk, rounds, startedAt: `2026-01-01T00:0${start}:00.000Z`, finishedAt: `2026-01-01T00:0${end}:00.000Z`, errors: [] });
  const fe = (id, invId, claimId, subject, status, round, agent = 'investigator-agent') => ({ id, investigationId: invId, type: 'FINDING', agent, payload: { claimId, subject, status, risk: 'HIGH', round } });
  const tc = (id, invId, agent, origin) => ({ id, investigationId: invId, type: 'TOOL_CALL', agent, payload: { n: 1, tool: 'x', origin } });
  const events = [
    fe(1, 'A', 'c1', 'dominio.com', 'UNVERIFIABLE', 1), fe(2, 'A', 'c1', 'dominio.com', 'SUSPICIOUS', 2), fe(3, 'A', 'c2', 'URGENCY', 'SUSPICIOUS', 1),
    tc(4, 'A', 'investigator-agent', 'MODEL'), tc(5, 'A', 'investigator-agent', 'GUARD'),
    fe(6, 'B', 'd1', 'dominio.com', 'SUSPICIOUS', 1), tc(7, 'B', 'investigator-agent', 'MODEL'),
  ];
  const runs = buildRuns([inv('B', 5, 6, 'MEDIUM', 1), inv('A', 1, 3, 'HIGH', 2)], [], events);
  assert.deepEqual(runs.map((r) => r.id), ['A', 'B']);                  // orden cronologico
  assert.equal(runs[0].durationMs, 120000);
  assert.equal(runs[0].steps, 2);
  assert.equal(runs[0].guard, 1);
  assert.equal(runs[0].findings.length, 2);                              // el hallazgo vigente es el de la ultima ronda
  assert.equal(runs[0].findings.find((f) => f.subject === 'dominio.com').status, 'SUSPICIOUS');
  const d = diffRuns(runs[0], runs[1]);
  assert.equal(d.sameRisk, false);
  assert.equal(d.durationDeltaMs, -60000);
  assert.equal(d.stepsDelta, -1);
  assert.equal(d.common.length, 1);
  assert.deepEqual(d.onlyA.map((f) => f.subject), ['URGENCY']);
  assert.deepEqual(buildRuns([], [], []), []);
  // la evidencia de cada corrida sale de la delegacion al agente visual; si difiere, no se afirma que sea la misma
  const dl = (id, invId, name) => ({ id, investigationId: invId, type: 'A2A_DELEGATION', agent: 'visual-agent', message: `Delegacion A2A a visual-agent: extraer texto de "${name}"` });
  const r2 = buildRuns([inv('A', 1, 3, 'HIGH', 2), inv('B', 5, 6, 'HIGH', 1)], [], [dl(1, 'A', 'uno.png'), dl(2, 'B', 'dos.png')]);
  assert.equal(r2[0].evidence, 'uno.png');
  assert.equal(diffRuns(r2[0], r2[1]).sameEvidence, false);
  assert.equal(buildRuns([inv('A', 1, 3, 'HIGH', 2)], [], [])[0].evidence, null);
});

import { teamContrast } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/compare.js';

test('contraste con una IA sola: el equipo se resume con fuentes y pasos reales de su ultima ejecucion', () => {
  const runs = [{ id: 'A', status: 'COMPLETED', risk: 'HIGH', verdict: 'ACCEPTED', durationMs: 5000, evidence: 'a.png', steps: 7, guard: 2, rounds: 2 },
    { id: 'B', status: 'COMPLETED', risk: 'MEDIUM', verdict: 'ACCEPTED', durationMs: 9000, evidence: 'b.png', steps: 11, guard: 3, rounds: 1 }];
  const findings = [{ investigationId: 'B', sources: [{ sourceId: 'REG' }, { sourceId: 'LEX' }] }, { investigationId: 'B', sources: [{ sourceId: 'REG' }] }, { investigationId: 'A', sources: [{ sourceId: 'OTHER' }] }];
  const t = teamContrast(runs, findings);
  assert.equal(t.risk, 'MEDIUM');
  assert.equal(t.findings, 2);
  assert.equal(t.sources, 2);                      // REG y LEX, sin repetir ni contar otras ejecuciones
  assert.equal(t.steps, 11);
  assert.equal(teamContrast([], []), null);        // sin ejecucion terminada no se inventa nada
  assert.equal(teamContrast([{ id: 'C', status: 'RUNNING', risk: null }], []), null);
});

import { stateInfo, isTerminal, controlOutcome, groupSteps, describeParams, purposeOf, replaySteps, replayView, replayDelay } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/a2a.js';

test('inspector A2A: los estados desconocidos o de fallo se muestran tal cual, sin asumir COMPLETED', () => {
  assert.equal(stateInfo('FAILED').tone, 'bad');
  assert.equal(stateInfo('CANCELLED').tone, 'warn');           // ortografia britanica normalizada
  assert.equal(stateInfo('ALGO_NUEVO').gloss, 'algo_nuevo');   // desconocido: no se inventa un significado
  assert.equal(isTerminal('FAILED'), true);
  assert.equal(isTerminal('WORKING'), false);
});

test('inspector A2A: el origen (quien propone) y el control Java (que paso) son conceptos distintos', () => {
  const repeated = { origin: 'MODEL', success: false, observation: 'Accion repetida: ya se ejecuto con el mismo objetivo; no se vuelve a ejecutar.' };
  const c = controlOutcome(repeated);
  assert.equal(c.key, 'blocked-repeat');                       // Java la evito...
  assert.equal(repeated.origin, 'MODEL');                      // ...y el origen sigue siendo MODEL (no se reetiqueta como GUARD)
  assert.equal(controlOutcome({ origin: 'MODEL', success: true, observation: 'ok' }).key, 'executed');
  assert.equal(controlOutcome({ origin: 'GUARD', success: true, observation: 'ok' }).key, 'java-completed');
  assert.equal(controlOutcome({ origin: 'GUARD', success: false, observation: 'x' }).key, 'java-failed');
  assert.equal(controlOutcome({ origin: 'MODEL', success: false, observation: 'timeout' }).key, 'rejected');
});

test('inspector A2A: las acciones repetidas se agrupan sin perder ninguna ejecucion ni cambiar el orden', () => {
  const s = (n, tool, target, success = true, origin = 'MODEL', observation = 'ok') => ({ n, tool, target, success, origin, observation });
  const steps = [s(1, 'inspect_domain', '1'), s(2, 'check_registry', '1'), s(3, 'check_registry', '1', false, 'MODEL', 'Accion repetida: ya se ejecuto'), s(4, 'check_registry', '2', true, 'GUARD')];
  const g = groupSteps(steps);
  assert.deepEqual(g.map((x) => `${x.tool}(${x.target}):${x.steps.length}`), ['inspect_domain(1):1', 'check_registry(1):2', 'check_registry(2):1']);
  assert.deepEqual(g[1].outcomes, { executed: 1, 'blocked-repeat': 1 });
  assert.equal(g.reduce((n, x) => n + x.steps.length, 0), steps.length);
});

test('inspector A2A: parametros y proposito salen solo de lo registrado', () => {
  const rows = describeParams({ claims: ['a', 'b', 'c', 'd'], requestedSources: [], round: 2, extra: { x: 1 } });
  assert.deepEqual(rows.map((r) => [r.label, r.value]), [['Afirmaciones a verificar', '4 (a, b, c…)'], ['Fuentes solicitadas', 'ninguna'], ['Ronda', '2'], ['extra', '1 campos']]);
  assert.deepEqual(describeParams(null), []);
  assert.equal(purposeOf({ delegation: { message: 'Delegacion A2A a investigator-agent: verificar 5 afirmacion(es) (ronda 1)' } }), 'Verificar 5 afirmacion(es) (ronda 1)');
  assert.equal(purposeOf({ delegation: null }), null);
});

test('inspector A2A: la reproduccion usa solo eventos reales, en orden, y no da por hecho lo que viene despues', () => {
  const ev = (id, type, at, payload = {}) => ({ id, type, at: `2026-01-01T00:00:${at}.000Z`, payload, message: type });
  const trace = { events: [ev(1, 'TASK_CREATED', '00'), ev(2, 'A2A_DELEGATION', '00'), ev(3, 'TASK_UPDATE', '01', { state: 'SUBMITTED' }), ev(4, 'TASK_UPDATE', '01', { state: 'WORKING' }),
    ev(5, 'TOOL_CALL', '05', { tool: 'x' }), ev(6, 'FINDING', '09'), ev(7, 'TASK_UPDATE', '10', { state: 'COMPLETED' })] };
  const steps = replaySteps(trace);
  assert.deepEqual(steps.map((s) => s.phase), ['delegate', 'state', 'state', 'tool', 'finding', 'state']);   // TASK_CREATED no se anima
  assert.equal(replayView(steps, 0).phase, 'ready');
  assert.equal(replayView(steps, 1).phase, 'delegating');
  assert.equal(replayView(steps, 1).state, null);                    // aun no hay estado: no se presume SUBMITTED
  assert.equal(replayView(steps, 2).phase, 'received');
  const mid = replayView(steps, 4);
  assert.equal(mid.phase, 'working');
  assert.equal(mid.tools, 1);
  assert.equal(mid.findings, 0);
  assert.equal(mid.returned, false);                                 // no representa el retorno como completado antes de tiempo
  const end = replayView(steps, 6);
  assert.equal(end.returned, true);
  assert.equal(end.phase, 'returning');
  assert.equal(end.done, true);
  assert.equal(replayDelay(steps[3], steps[4]), 1000);               // 4 s reales -> 1 s (proporcional y acotado)
  assert.equal(replayDelay(steps[1], steps[2], false), 450);         // casi simultaneos -> minimo
  assert.equal(replayDelay(steps[0], steps[1], true), 700);          // reduced motion: ritmo fijo
});

import { evidenceMatch, teamState, soloState, compareApproaches } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/compare.js';

test('laboratorio: comparabilidad de la evidencia entre ejecuciones (id, nombre, desconocido)', () => {
  assert.equal(evidenceMatch({ evidence: 'a.png', evidenceId: '1' }, { evidence: 'a.png', evidenceId: '1' }), 'same');
  assert.equal(evidenceMatch({ evidence: 'a.png', evidenceId: '1' }, { evidence: 'a.png', evidenceId: '2' }), 'same-name');   // cargadas por separado: no se confirma
  assert.equal(evidenceMatch({ evidence: 'a.png', evidenceId: '1' }, { evidence: 'b.png', evidenceId: '2' }), 'different');
  assert.equal(evidenceMatch({ evidence: 'a.png' }, { evidence: 'a.png' }), 'same-name');
  assert.equal(evidenceMatch({ evidence: null, evidenceId: null }, { evidence: 'a.png' }), 'unknown');
});

test('laboratorio: decisiones del modelo e intervenciones de Java salen de los pasos registrados', () => {
  const inv = { id: 'A', status: 'COMPLETED', verdict: 'ACCEPTED', overallRisk: 'HIGH', rounds: 1, startedAt: '2026-01-01T00:00:00.000Z', finishedAt: '2026-01-01T00:01:00.000Z', assessment: 'x', limitations: ['l1'] };
  const tc = (id, agent, origin, success, observation) => ({ id, investigationId: 'A', type: 'TOOL_CALL', agent, payload: { origin, success, observation } });
  const del = { id: 9, investigationId: 'A', type: 'A2A_DELEGATION', agent: 'visual-agent', message: 'Delegacion A2A a visual-agent: extraer "a.png"', payload: { evidenceId: 'E1' } };
  const [r] = buildRuns([inv], [], [del, tc(1, 'investigator-agent', 'MODEL', true, 'ok'), tc(2, 'investigator-agent', 'MODEL', false, 'Accion repetida: ya se ejecuto'), tc(3, 'investigator-agent', 'GUARD', true, 'ok')]);
  assert.equal(r.modelSteps, 2);
  assert.equal(r.guard, 1);
  assert.equal(r.blocked, 1);                       // la repeticion propuesta por Gemma y evitada por Java
  assert.equal(r.evidenceId, 'E1');
  assert.deepEqual(r.limitations, ['l1']);
});

test('laboratorio: estados del equipo y de Gemma sola (sin ejecutar, en curso, completado, error, datos insuficientes)', () => {
  const run = (status, id = 'A', at = '2026-01-01T00:00:00.000Z') => ({ id, status, risk: 'HIGH', verdict: 'ACCEPTED', durationMs: 5000, evidence: 'a.png', steps: 3, rounds: 1, startedAt: at, assessment: 'x', limitations: [], errors: [] });
  const finds = [{ investigationId: 'A', sources: [{ sourceId: 'REG' }, { sourceId: 'REG' }, { sourceId: 'LEX' }] }];
  assert.equal(teamState([], [], 'OPEN').state, 'none');
  assert.equal(teamState([run('COMPLETED')], finds, 'INVESTIGATING').state, 'running');
  assert.equal(teamState([run('RUNNING')], [], 'COMPLETED').state, 'running');
  assert.equal(teamState([run('FAILED')], [], 'FAILED').state, 'error');
  const ok = teamState([run('COMPLETED', 'A', '2026-01-01T00:00:00.000Z'), run('PARTIAL', 'B', '2026-01-02T00:00:00.000Z')], finds, 'PARTIAL');
  assert.equal(ok.state, 'partial');
  assert.equal(ok.run.id, 'B');                      // la ultima por fecha
  assert.equal(teamState([run('COMPLETED')], finds, 'COMPLETED').sources, 2);   // fuentes distintas, sin repetir
  assert.equal(soloState({ busy: true, solo: null, error: null, hasEvidence: true, caseRunning: false }), 'running');
  assert.equal(soloState({ busy: false, solo: {}, error: null, hasEvidence: true, caseRunning: true }), 'completed');
  assert.equal(soloState({ busy: false, solo: null, error: 'x', hasEvidence: true, caseRunning: false }), 'error');
  assert.equal(soloState({ busy: false, solo: null, error: null, hasEvidence: false, caseRunning: false }), 'insufficient');
  assert.equal(soloState({ busy: false, solo: null, error: null, hasEvidence: true, caseRunning: true }), 'blocked');
  assert.equal(soloState({ busy: false, solo: null, error: null, hasEvidence: true, caseRunning: false }), 'none');
});

test('laboratorio: la comparacion de enfoques no declara ganador y conserva el resultado indeterminado', () => {
  const team = { state: 'completed', risk: 'UNKNOWN', durationMs: 150000, evidence: 'a.png', sources: 3, steps: 28, findings: 5, verdict: 'ACCEPTED' };
  assert.equal(compareApproaches(null, { risk: 'LOW' }), null);
  assert.equal(compareApproaches({ state: 'running' }, { risk: 'LOW' }), null);
  const d = compareApproaches(team, { risk: 'LOW', durationMs: 9000, evidenceName: 'a.png' });
  assert.equal(d.riskMatch, false);                  // se conserva cada conclusion, incluida la indeterminada
  assert.equal(d.faster, 'solo');                    // se informa quien fue mas rapido, sin llamarlo "mejor"
  assert.equal(d.sameInput, 'same');
  assert.equal(d.rows.find((r) => r.key === 'sources').solo, 0);
  assert.equal(d.rows.find((r) => r.key === 'findings').solo, null);   // Gemma sola no produce hallazgos estructurados: no se inventa un numero
  assert.equal(Object.keys(d).includes('winner'), false);
  assert.equal(compareApproaches(team, { risk: 'UNKNOWN', durationMs: 150000, evidenceName: 'b.png' }).sameInput, 'different');
  assert.equal(compareApproaches({ ...team, risk: 'HIGH' }, { risk: 'HIGH', durationMs: 150000, evidenceName: 'a.png' }).faster, null);
});

test('llamadas internas de Core: se distinguen de las delegaciones A2A en el modelo y en el Inspector', () => {
  let n = 0;
  const e = (type, agent, extra = {}) => ({ id: ++n, type, agent, at: `2026-01-01T00:00:${String(n).padStart(2, '0')}.000Z`, ...extra });
  const events = [
    e('INVESTIGATION_STARTED', 'coordinator'),
    e('TASK_CREATED', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { transport: 'LOCAL', kind: 'INVESTIGATION', round: 1 } }),
    e('LOCAL_CALL', 'investigator-agent', { correlationId: 'i#r1-investigate', message: 'Llamada interna a investigator-agent: verificar 2 afirmacion(es) (ronda 1)', payload: { round: 1, transport: 'LOCAL' } }),
    e('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'WORKING', transport: 'LOCAL' } }),
    e('TASK_UPDATE', 'investigator-agent', { correlationId: 'i#r1-investigate', payload: { state: 'COMPLETED', transport: 'LOCAL' } }),
    e('TASK_CREATED', 'auditor-agent', { correlationId: 'i#r1-audit', payload: { transport: 'A2A', kind: 'AUDIT', round: 1 } }),
    e('A2A_DELEGATION', 'auditor-agent', { correlationId: 'i#r1-audit', message: 'Delegacion A2A a auditor-agent: auditar 3 hallazgo(s) (ronda 1)', payload: { round: 1, transport: 'A2A' } }),
    e('TASK_UPDATE', 'auditor-agent', { correlationId: 'i#r1-audit', payload: { state: 'COMPLETED', a2aTaskId: 'x', transport: 'A2A' } }),
  ];
  const vs = deriveVisualState(events);
  assert.equal(vs.agents['investigator-agent'].transport, 'LOCAL');
  assert.equal(vs.agents['investigator-agent'].task, 'verificar 2 afirmacion(es) (ronda 1)');     // sin el prefijo tecnico
  assert.equal(vs.agents['auditor-agent'].transport, 'A2A');
  assert.equal(vs.edges.find((x) => x.to === 'investigator-agent').transport, 'LOCAL');
  assert.equal(vs.edges.find((x) => x.to === 'auditor-agent').transport, 'A2A');
  assert.equal(edgeLabel(vs.edges.find((x) => x.to === 'investigator-agent')), 'Llamada interna');
  assert.equal(edgeLabel(vs.edges.find((x) => x.to === 'auditor-agent')), 'Delegación A2A');
  assert.equal(agentLine(vs, 'investigator-agent').includes('A2A'), false);                       // no se presenta como tarea A2A

  const mk = (id, agent, correlationId) => ({ id, investigationId: 'i', agent, kind: 'X', round: 1, state: 'COMPLETED', correlationId, a2aTaskId: null, contextId: null, createdAt: '2026-01-01T00:00:00.000Z', updatedAt: '2026-01-01T00:00:05.000Z' });
  const traces = buildTraces([mk('t1', 'investigator-agent', 'i#r1-investigate'), mk('t2', 'auditor-agent', 'i#r1-audit')], events, 'i');
  assert.deepEqual(traces.map((t) => t.transport), ['LOCAL', 'A2A']);
  assert.equal(traces[0].delegation.type, 'LOCAL_CALL');
  assert.equal(purposeOf(traces[0]), 'Verificar 2 afirmacion(es) (ronda 1)');
  // historico: un evento A2A_DELEGATION sin transporte registrado sigue siendo A2A
  const old = buildTraces([mk('t3', 'visual-agent', 'old')], [e('A2A_DELEGATION', 'visual-agent', { correlationId: 'old', message: 'Delegacion A2A a visual-agent: x', payload: {} })], 'i');
  assert.equal(old[0].transport, 'A2A');
});

import { configLabel } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/compare.js';

test('niveles de comparacion: cada ejecucion se etiqueta con la configuracion real con la que corrio', () => {
  const inv = (id, start) => ({ id, status: 'COMPLETED', verdict: 'ACCEPTED', overallRisk: 'HIGH', rounds: 1, startedAt: `2026-01-01T00:0${start}:00.000Z`, finishedAt: `2026-01-01T00:0${start}:30.000Z`, errors: [] });
  const started = (id, invId, payload) => ({ id, investigationId: invId, type: 'INVESTIGATION_STARTED', agent: 'coordinator', payload });
  const audited = (id, invId, auditor) => ({ id, investigationId: invId, type: 'AUDIT_COMPLETED', agent: 'auditor-agent', payload: { round: 1, verdict: 'ACCEPTED', risk: 'HIGH', ...(auditor ? { auditor } : {}) } });
  const runs = buildRuns([inv('A', 1), inv('B', 2), inv('C', 3), inv('D', 4)], [], [
    started(1, 'A', { audit: false, sources: 'TODAS' }),
    started(2, 'B', { audit: true, sources: 'TODAS' }), audited(3, 'B', 'argos 1.0.0 · audit-policy/2026.11'),
    started(4, 'C', { audit: true, sources: 'BASICAS' }),
    started(5, 'D', {}),                                              // ejecucion anterior a la evolucion: no registraba configuracion
  ]);
  assert.deepEqual(runs.map(configLabel), ['Investigador (sin auditor)', 'Investigador + Argos (A2A) · fuentes todas', 'Investigador + Argos (A2A) · fuentes básicas', 'Arquitectura original (agentes A2A)']);
  assert.equal(runs[1].auditor, 'argos 1.0.0 · audit-policy/2026.11');     // la identidad la informa el auditor, no se asume
  assert.equal(runs[0].auditor, null);
  assert.equal(diffRuns(runs[0], runs[1]).sameConfig, false);
  assert.equal(diffRuns(runs[1], runs[1]).sameConfig, true);
});

test('reauditoria: audita el expediente y la evidencia de la ejecucion anterior (no aparece con 0 hallazgos ni sin evidencia)', () => {
  const inv = (id, start) => ({ id, status: 'COMPLETED', verdict: id === 'A' ? null : 'ACCEPTED', overallRisk: 'HIGH', rounds: 1, startedAt: `2026-01-01T00:0${start}:00.000Z`, finishedAt: `2026-01-01T00:0${start}:30.000Z`, errors: [] });
  const finding = (id, invId, claimId, subject) => ({ id, investigationId: invId, type: 'FINDING', agent: 'investigator-agent', payload: { claimId, subject, status: 'SUSPICIOUS', risk: 'HIGH', round: 1 } });
  const events = [
    // ejecucion A: la extraccion fue una llamada INTERNA (LOCAL_CALL), no una delegacion A2A
    { id: 1, investigationId: 'A', type: 'LOCAL_CALL', agent: 'visual-agent', message: 'Llamada interna a visual-agent: extraer texto de "mensaje.txt"', payload: { evidenceId: 'E1', transport: 'LOCAL' } },
    finding(2, 'A', 'c1', 'dominio.com'), finding(3, 'A', 'c2', 'URGENCY'),
    // ejecucion B: solo audito el expediente existente
    { id: 4, investigationId: 'B', type: 'A2A_DELEGATION', agent: 'auditor-agent', message: 'Delegacion A2A a auditor-agent: auditar 2 hallazgo(s)', payload: {} },
    { id: 5, investigationId: 'B', type: 'AUDIT_COMPLETED', agent: 'auditor-agent', payload: { round: 1, verdict: 'ACCEPTED', risk: 'HIGH' } },
  ];
  const [a, b] = buildRuns([inv('A', 1), inv('B', 2)], [], events);
  assert.equal(a.evidence, 'mensaje.txt');                 // la evidencia se lee tambien de las llamadas internas
  assert.equal(a.reaudit, false);
  assert.equal(b.reaudit, true);
  assert.equal(b.evidence, 'mensaje.txt');                 // heredada de la ejecucion anterior
  assert.equal(b.evidenceInherited, true);
  assert.equal(b.findings.length, 2);                      // el expediente que audito, no 0
  assert.equal(b.findingsInherited, true);
  assert.equal(b.findingsRunId, 'A');
  assert.equal(diffRuns(a, b).evidence, 'same');
  assert.equal(diffRuns(a, b).common.length, 2);
  // las fuentes del equipo salen de los hallazgos del expediente auditado
  const t = teamState(buildRuns([inv('A', 1), inv('B', 2)], [], events), [{ investigationId: 'A', sources: [{ sourceId: 'REG' }] }], 'COMPLETED');
  assert.equal(t.findings, 1);
  assert.equal(t.sources, 1);
});

import { verifiedFacts } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/compare.js';

test('verifiedFacts: separa lo comprobado con fuente, lo no verificable y las senales por reglas locales', () => {
  const src = (sourceId, detail) => ({ sourceId, name: sourceId, detail });
  const f = (claimType, subject, status, sources, extra = {}) => ({ investigationId: 'A', claimType, subject, status, risk: 'HIGH', explanation: `exp ${subject}`, sources, ...extra });
  const findings = [
    f('URL', 'dominio.com', 'REFUTED', [src('LEXICAL_ANALYSIS', ''), src('OFFICIAL_REGISTRY', 'No figura'), src('ADVISORY_FEED', 'Alerta ADV-1 encontrada')]),
    f('URL', 'dominio.com', 'REFUTED', []),                                   // duplicado (otra evidencia): no se cuenta dos veces
    f('SENDER', '+51 999', 'SUSPICIOUS', [src('OFFICIAL_REGISTRY', 'No es remitente oficial')]),
    f('ORGANIZATION', 'Banco Andino', 'UNVERIFIABLE', []),
    f('URGENCY', 'URGENCY', 'SUSPICIOUS', [src('LOCAL_HEURISTICS', '')]),
    { ...f('URL', 'otra-ejecucion.com', 'REFUTED', []), investigationId: 'B' },    // de otra ejecucion: se ignora
  ];
  const r = verifiedFacts(findings, { id: 'A' });
  assert.deepEqual(r.checked.map((x) => `${x.subject}:${x.status}`), ['dominio.com:REFUTED', '+51 999:SUSPICIOUS']);
  assert.equal(r.checked[0].source, 'Boletín de alertas');                         // la fuente que mas pesa
  assert.equal(r.checked[0].sourceDetail, 'Alerta ADV-1 encontrada');
  assert.equal(r.checked[0].text, 'exp dominio.com');
  assert.deepEqual(r.unverified.map((x) => x.subject), ['Banco Andino']);
  assert.equal(r.signals, 1);                                                       // un patron del texto no es una verificacion externa
});

test('verifiedFacts: una reauditoria usa los hallazgos de la ejecucion anterior; sin ejecucion no inventa nada', () => {
  const findings = [{ investigationId: 'A', claimType: 'URL', subject: 'x.com', status: 'CONFIRMED', sources: [] }];
  assert.equal(verifiedFacts(findings, { id: 'B', findingsRunId: 'A' }).checked.length, 1);
  assert.deepEqual(verifiedFacts(findings, null), { checked: [], unverified: [], signals: 0 });
  assert.deepEqual(verifiedFacts(null, { id: 'A' }), { checked: [], unverified: [], signals: 0 });
});
