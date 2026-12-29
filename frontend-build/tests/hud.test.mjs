// Pruebas del HUD del caso. Ejecutar: npm test (node --test).
import test from 'node:test';
import assert from 'node:assert/strict';
import { deriveHud, durationSeconds, formatDuration } from '../../app-core/src/main/resources/META-INF/resources/assets/js/visual/hud.js';

let id = 0;
const ev = (type, agent, extra = {}) => ({ id: ++id, type, agent, message: type, correlationId: null, payload: extra.payload || null, at: extra.at || '2026-12-01T10:00:00Z' });
const step = (origin, success, tool = 'inspect_domain') => ev('TOOL_CALL', 'investigator-agent', { payload: { n: id, tool, target: '1', success, origin, durationMs: 1 } });

function run() {
  id = 0;
  return [
    ev('INVESTIGATION_STARTED', 'coordinator', { at: '2026-12-01T10:00:00Z' }),
    step('MODEL', true), step('MODEL', true, 'check_registry'), step('MODEL', false), step('GUARD', true, 'check_registry'), step('GUARD', true),
    ev('FINDING', 'investigator-agent', { payload: { claimId: 'a', risk: 'MEDIUM' } }),
    ev('FINDING', 'investigator-agent', { payload: { claimId: 'b', risk: 'HIGH' } }),
    ev('CONTRADICTION', 'auditor-agent', { payload: { round: 1 } }),
    ev('INVESTIGATION_COMPLETED', 'coordinator', { at: '2026-12-01T10:01:54Z', payload: { status: 'COMPLETED', risk: 'HIGH', verdict: 'ACCEPTED', rounds: 2 } }),
  ];
}

test('sin eventos: ceros y riesgo sin dato', () => {
  const h = deriveHud([]);
  assert.equal(h.steps, 0);
  assert.equal(h.risk, 'UNKNOWN');
  assert.equal(h.finished, false);
});

test('cuenta pasos por origen y los rechazados', () => {
  const h = deriveHud(run());
  assert.equal(h.steps, 5);
  assert.equal(h.model, 3);
  assert.equal(h.guard, 2);
  assert.equal(h.rejected, 1);
  assert.equal(h.executed, 4);
  assert.equal(h.findings, 2);
  assert.equal(h.contradictions, 1);
});

test('el riesgo en curso es el mayor de los hallazgos y el final viene del evento de cierre', () => {
  const all = run();
  assert.equal(deriveHud(all.slice(0, 7)).risk, 'MEDIUM');
  assert.equal(deriveHud(all.slice(0, 8)).risk, 'HIGH');
  const done = deriveHud(all);
  assert.equal(done.finished, true);
  assert.equal(done.verdict, 'ACCEPTED');
  assert.equal(formatDuration(durationSeconds(done)), '1 min 54 s');
});

test('upTo reconstruye el HUD hasta un evento (repeticion)', () => {
  const all = run();
  assert.equal(deriveHud(all, all[2].id).steps, 2);
  assert.equal(deriveHud(all, all[2].id).finished, false);
});

test('sin fechas no se inventa la duracion', () => {
  assert.equal(durationSeconds({ startedAt: null, endedAt: null }), null);
  assert.equal(formatDuration(null), '—');
});
