// Pruebas de la consola JSON: solo eventos reales, filtro A2A, corte por upTo y JSON fiel al original.
import test from 'node:test';
import assert from 'node:assert/strict';
import { buildConsole, rawEvent } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/console.js';

let id = 0;
const ev = (type, agent, payload, message = null) => ({ id: ++id, type, agent, at: '2026-12-16T10:00:00Z', correlationId: 'i#r1', message, payload });

test('buildConsole: a2a filtra herramientas y hallazgos; all los incluye', () => {
  id = 0;
  const events = [ev('INVESTIGATION_STARTED', 'coordinator', null), ev('A2A_DELEGATION', 'coordinator', { taskId: 't1' }), ev('TOOL_CALL', 'investigator-agent', { tool: 'inspect_domain' }),
    ev('TASK_UPDATE', 'investigator-agent', { state: 'WORKING' }), ev('FINDING', 'investigator-agent', { status: 'REFUTED' })];
  assert.deepEqual(buildConsole(events, Infinity, 'a2a').map((l) => l.type), ['A2A_DELEGATION', 'TASK_UPDATE']);
  assert.equal(buildConsole(events, Infinity, 'all').length, 5);
});

test('buildConsole: respeta upTo y el JSON es el evento original sin inventar campos', () => {
  id = 0;
  const events = [ev('INVESTIGATION_STARTED', 'coordinator', null), ev('A2A_DELEGATION', 'coordinator', { taskId: 't1' }), ev('TASK_UPDATE', 'visual-agent', { state: 'COMPLETED' })];
  const lines = buildConsole(events, events[1].id, 'a2a');
  assert.equal(lines.length, 1);
  assert.deepEqual(JSON.parse(lines[0].json), rawEvent(events[1]));
  assert.equal(lines[0].brief, '{"taskId":"t1"}');
});

test('buildConsole: la linea corta se trunca pero el JSON completo no', () => {
  id = 0;
  const events = [ev('INVESTIGATION_STARTED', 'coordinator', null), ev('PARTIAL_RESULT', 'investigator-agent', { texto: 'x'.repeat(500) })];
  const [l] = buildConsole(events, Infinity, 'a2a', 60);
  assert.ok(l.brief.length <= 60 && l.brief.endsWith('…'));
  assert.ok(l.json.includes('x'.repeat(500)));
});
