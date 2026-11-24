// Preferencias de PRESENTACION de cada agente (nombre visible, estilo, detalle y tono). Se guardan en el navegador, por agente,
// con valores predeterminados y validacion. No tocan ids tecnicos, Agent Cards, prompts, herramientas ni decisiones: solo
// cambian como la interfaz redacta los eventos reales.

const KEY = 'rastro.agentPrefs.v1';

export const AGENT_IDS = ['visual-agent', 'investigator-agent', 'auditor-agent'];
export const DEFAULT_NAMES = { 'visual-agent': 'LUMEN', 'investigator-agent': 'NEXO', 'auditor-agent': 'ARGOS' };
export const OPTIONS = {
  style: { profesional: 'Profesional', cercano: 'Cercano', tecnico: 'Técnico' },
  detail: { breve: 'Breve', detallado: 'Detallado' },
  tone: { voz: 'Voz del agente (primera persona)', reporte: 'Reporte (tercera persona)' },
};
const BASE = { style: 'cercano', detail: 'breve', tone: 'voz' };
export const DEFAULTS = {
  'visual-agent': { name: DEFAULT_NAMES['visual-agent'], ...BASE },
  'investigator-agent': { name: DEFAULT_NAMES['investigator-agent'], ...BASE },
  'auditor-agent': { name: DEFAULT_NAMES['auditor-agent'], ...BASE, detail: 'detallado' },
};

const NAME_RE = /^[\p{L}\p{N}][\p{L}\p{N} _-]{0,15}$/u;

/** Valida un nombre visible: 1 a 16 caracteres (letras, numeros, espacio, guion). Devuelve null si no es valido. */
export function cleanName(raw) {
  const v = String(raw ?? '').replace(/\s+/g, ' ').trim();
  return NAME_RE.test(v) ? v : null;
}

/** Convierte cualquier valor guardado en preferencias validas; lo que no se reconoce vuelve al predeterminado. */
export function normalize(id, raw) {
  const d = DEFAULTS[id];
  if (!d) return null;
  const r = raw && typeof raw === 'object' ? raw : {};
  return {
    name: cleanName(r.name) || d.name,
    style: OPTIONS.style[r.style] ? r.style : d.style,
    detail: OPTIONS.detail[r.detail] ? r.detail : d.detail,
    tone: OPTIONS.tone[r.tone] ? r.tone : d.tone,
  };
}

let cache = null;

function read() {
  if (cache) return cache;
  let stored = {};
  try { stored = JSON.parse(localStorage.getItem(KEY) || '{}') || {}; } catch (e) { stored = {}; }
  cache = Object.fromEntries(AGENT_IDS.map((id) => [id, normalize(id, stored[id])]));
  return cache;
}

function write(all) {
  cache = all;
  try { localStorage.setItem(KEY, JSON.stringify(all)); } catch (e) { /* sin almacenamiento: queda solo en memoria */ }
}

export const getPrefs = (id) => ({ ...(read()[id] || normalize(id, null)) });
export const allPrefs = () => Object.fromEntries(AGENT_IDS.map((id) => [id, getPrefs(id)]));

export function savePrefs(id, partial) {
  const all = { ...read() };
  all[id] = normalize(id, { ...all[id], ...partial });
  write(all);
  return getPrefs(id);
}

export function resetPrefs(id) {
  const all = { ...read() };
  all[id] = normalize(id, null);
  write(all);
  return getPrefs(id);
}

export const isCustomized = (id) => JSON.stringify(getPrefs(id)) !== JSON.stringify(DEFAULTS[id]);

/** Nombre visible completo (p. ej. LUMEN) y su forma corta para frases (Lumen). */
export const displayName = (id, prefs) => ((prefs && prefs[id]) || getPrefs(id)).name;
export const shortName = (id, prefs) => {
  const n = displayName(id, prefs);
  return n.charAt(0).toUpperCase() + n.slice(1).toLowerCase();
};

/** Solo para pruebas: reinicia la cache en memoria. */
export const _resetCache = () => { cache = null; };
