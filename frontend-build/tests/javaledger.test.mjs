// Pruebas del libro "Gemma propone, Java ejecuta". Ejecutar: npm test (node --test).
import test from 'node:test';
import assert from 'node:assert/strict';
import { buildLedger, buildTimeline, classifyStep, headline, summarizeLedger } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/javaledger.js';

let id = 0;
const tool = (agent, p, corr = 'i#r1-investigate') => ({ id: ++id, type: 'TOOL_CALL', agent, correlationId: corr, payload: { n: id, tool: 'inspect_domain', target: '1', observation: 'ok', success: true, durationMs: 5, origin: 'MODEL', ...p }, at: '2026-12-15T20:00:00Z' });
const other = (type) => ({ id: ++id, type, agent: 'coordinator', correlationId: null, payload: null });

test('classifyStep: quien decidio y que paso', () => {
  assert.equal(classifyStep({ origin: 'MODEL', success: true }), 'executed');
  assert.equal(classifyStep({ origin: 'GUARD', success: true }), 'completed');
  assert.equal(classifyStep({ origin: 'MODEL', success: false, observation: 'Accion repetida: ya se ejecuto con el mismo objetivo' }), 'rejected');
  assert.equal(classifyStep({ origin: 'MODEL', success: false, observation: 'fallo la consulta' }), 'failed');
});

test('buildLedger: solo TOOL_CALL de la ultima ejecucion, en orden, y respeta upTo', () => {
  id = 0;
  const events = [
    other('INVESTIGATION_STARTED'), tool('investigator-agent', {}),       // ejecucion vieja
    other('INVESTIGATION_STARTED'),
    tool('investigator-agent', { tool: 'check_registry' }),
    other('FINDING'),
    tool('investigator-agent', { observation: 'Accion repetida: ya se ejecuto', success: false }),
    tool('auditor-agent', { tool: 'check_source_coverage', origin: 'GUARD' }, 'i#r1-audit'),
  ];
  const rows = buildLedger(events);
  assert.deepEqual(rows.map((r) => r.kind), ['executed', 'rejected', 'completed']);
  assert.equal(rows[0].tool, 'check_registry');
  assert.equal(rows[2].round, 1);
  assert.equal(buildLedger(events, events[3].id).length, 1);                 // repeticion historica: solo hasta ese evento
});

test('summarizeLedger: lo que pidio Gemma excluye lo que Java completo por su cuenta', () => {
  id = 0;
  const rows = buildLedger([
    other('INVESTIGATION_STARTED'),
    tool('investigator-agent', {}), tool('investigator-agent', {}),
    tool('investigator-agent', { success: false, observation: 'Accion repetida' }),
    tool('auditor-agent', { origin: 'GUARD' }),
  ]);
  assert.deepEqual(summarizeLedger(rows), { proposed: 3, executed: 2, rejected: 1, failed: 0, completed: 1 });
});

test('buildLedger: sin eventos o con datos incompletos no inventa filas', () => {
  assert.deepEqual(buildLedger(null), []);
  assert.deepEqual(buildLedger([{ id: 1, type: 'TOOL_CALL', agent: 'x', payload: {} }]), []);
});

test('buildTimeline: mezcla pasos y mensajes A2A por orden de llegada; sin mensajes solo hay pasos', () => {
  id = 0;
  const events = [other('INVESTIGATION_STARTED'), { id: ++id, type: 'A2A_DELEGATION', agent: 'coordinator', correlationId: 'i#r1-investigate', payload: { taskId: 't1' } },
    tool('investigator-agent', {}), { id: ++id, type: 'TASK_UPDATE', agent: 'investigator-agent', correlationId: 'i#r1-investigate', payload: { state: 'COMPLETED' } }];
  assert.deepEqual(buildTimeline(events).map((i) => i.item + ':' + (i.type || i.kind)), ['msg:A2A_DELEGATION', 'step:TOOL_CALL'.replace('TOOL_CALL', 'executed'), 'msg:TASK_UPDATE'].map((x) => x));
  assert.deepEqual(buildTimeline(events, Infinity, false).map((i) => i.item), ['step']);
  assert.equal(summarizeLedger(buildTimeline(events).filter((i) => i.item === 'step')).executed, 1);
});

test('headline: cuenta quien hizo cada cosa, con singular, fallos y vacio', () => {
  assert.equal(headline({ proposed: 15, executed: 11, rejected: 4, failed: 0, completed: 13 }),
    'Gemma pidió 15 pasos: Java ejecutó 11 y frenó 4. Además completó 13 que Gemma no pidió.');
  assert.equal(headline({ proposed: 1, executed: 1, rejected: 0, failed: 0, completed: 0 }), 'Gemma pidió 1 paso: Java ejecutó 1.');
  assert.equal(headline({ proposed: 3, executed: 1, rejected: 1, failed: 1, completed: 0 }), 'Gemma pidió 3 pasos: Java ejecutó 1, frenó 1 y 1 falló.');
  assert.equal(headline({ proposed: 0, executed: 0, rejected: 0, failed: 0, completed: 0 }), 'Aún no hay pasos.');
});
