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


import { narration, auditPhase, requestReason, agentLine } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/narrative.js';
import { characterState, IDENTITY } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/agents.js';

test('narrativa: mensajes derivados de eventos reales, sin inventar', () => {
  const all = fullRun();
  assert.equal(narration(deriveVisualState([])).text, 'Esperando una investigación');
  assert.equal(narration(deriveVisualState(all.slice(0, 4))).text, 'Lumen está analizando la evidencia');
  assert.match(narration(deriveVisualState(all.slice(0, 12))).text, /Nexo está consultando el registro oficial/);
  assert.equal(agentLine(deriveVisualState(all.slice(0, 6)), 'visual-agent'), 'Lumen completó la extracción: 5 afirmaciones, 1 enlace');
  assert.equal(IDENTITY['visual-agent'].name, 'LUMEN');
});

test('ciclo de auditoria: solicitud de nueva ronda y retorno', () => {
  const all = fullRun();
  const req = deriveVisualState(all.slice(0, 20));
  assert.equal(auditPhase(req).phase, 'request');
  assert.equal(characterState(req, 'auditor-agent'), 'review');
  assert.equal(narration(req).text, 'Argos necesita verificar 1 afirmación adicional');
  assert.equal(requestReason(req, 1), 'Argos pidió verificar 1 afirmación con evidencia insuficiente');
  const re = deriveVisualState(all.slice(0, 21));
  assert.equal(auditPhase(re).phase, 'rework');
  assert.match(narration(re).text, /nueva ronda de investigación/);
  assert.equal(auditPhase(deriveVisualState(all)).phase, 'done');
});

import { edgeText } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/narrative.js';

test('textos de comunicacion A2A siguen la ruta real por el coordinador', () => {
  const vs = deriveVisualState(fullRun());
  const e = (kind, from, to, round = 1) => ({ kind, from, to, round });
  assert.equal(edgeText(vs, e('delegate', 'coordinator', 'investigator-agent')), 'El coordinador asignó una investigación a Nexo');
  assert.equal(edgeText(vs, e('rework', 'coordinator', 'investigator-agent', 2)), 'El coordinador asignó una nueva investigación a Nexo');
  assert.equal(edgeText(vs, e('reply', 'investigator-agent', 'coordinator')), 'Nexo devolvió sus hallazgos');
  assert.equal(edgeText(vs, e('reply', 'visual-agent', 'coordinator')), 'Lumen extrajo 5 afirmaciones');
  assert.equal(edgeText(vs, e('request', 'auditor-agent', 'investigator-agent')), 'Argos solicita verificar 1 afirmación');
  assert.equal(edgeText(vs, null), '');
  assert.equal(edgeText(vs, { kind: 'otro', from: 'x', to: 'y' }), 'Tarea A2A');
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


import { buildDialogue } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/dialogue.js';

test('dialogo: frases derivadas de eventos reales, en orden y por etapa', () => {
  const all = fullRun();
  const d = buildDialogue(all);
  const texts = d.map((l) => `${l.who}|${l.stage}|${l.text}`);
  assert.ok(texts.includes('coordinator|2|Lumen, lee la evidencia.'));
  assert.ok(texts.includes('visual-agent|2|Extraje 5 afirmaciones y 1 enlace.'));
  assert.ok(texts.includes('coordinator|3|Nexo, verifica 5 afirmacion(es).'));
  assert.ok(texts.includes('investigator-agent|3|Terminé: 1 sospechosa.'));
  assert.ok(texts.some((t) => t.startsWith('auditor-agent|4|Hay una contradicción: algo')));
  assert.ok(texts.includes('auditor-agent|4|Solicito verificar 1 afirmación adicional.'));
  assert.ok(texts.includes('coordinator|4|Se abre la ronda 2. Nexo, verifica 1 afirmacion(es).'));
  assert.equal(new Set(d.map((l) => l.key)).size, d.length);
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
