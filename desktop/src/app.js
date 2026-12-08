// Pauta para PC — mesmas páginas e blocos do app Android, sincronizado
// pelo mesmo banco do Firebase (users/{uid}/pages/{pageId}).
import { initializeApp } from 'firebase/app';
import {
  initializeAuth, indexedDBLocalPersistence, browserLocalPersistence, onAuthStateChanged,
  signInWithEmailAndPassword, createUserWithEmailAndPassword, sendPasswordResetEmail, signOut,
} from 'firebase/auth';
import {
  initializeFirestore, persistentLocalCache, getFirestore, collection, doc, onSnapshot, writeBatch, setDoc,
} from 'firebase/firestore';
import { createElement, icons } from 'lucide';
import katex from 'katex';
import 'katex/dist/katex.min.css';
import '@fontsource-variable/lexend';
import '@fontsource-variable/plus-jakarta-sans';
import '@fontsource-variable/montserrat';

const firebaseConfig = {
  apiKey: 'AIzaSyCQm3FvrgLyaBgX2dgUN9MFy2p3x4tLvzc',
  authDomain: 'pauta-notas-db0d3.firebaseapp.com',
  projectId: 'pauta-notas-db0d3',
  storageBucket: 'pauta-notas-db0d3.firebasestorage.app',
  messagingSenderId: '301839473324',
  appId: '1:301839473324:web:277795480da7495d089d09',
};

// ====================================================================
// Ícones (Lucide)
// ====================================================================
const pascal = (n) => n.split('-').map((s) => s.charAt(0).toUpperCase() + s.slice(1)).join('');
const iconCache = {};
// nomes que mudaram entre versões do Lucide
const ALIASES = {
  'indent-increase': ['list-indent-increase', 'indent'], 'indent-decrease': ['list-indent-decrease', 'outdent'],
  'square-check': ['check-square', 'square-check-big'], house: ['home'], ellipsis: ['more-horizontal'], radical: ['square-radical', 'sigma'],
  'grip-vertical': ['grip'], baseline: ['type'], 'move-vertical': ['arrow-up-down'], 'smile-plus': ['smile'], 'cloud-off': ['cloud'],
  files: ['file-text'], 'chevrons-up-down': ['chevron-down'], 'redo-2': ['redo'], table: ['grid-3x3', 'sheet'],
  'arrow-up-to-line': ['arrow-up'], 'arrow-down-to-line': ['arrow-down'], 'arrow-left-to-line': ['arrow-left'], 'arrow-right-to-line': ['arrow-right'], 'clipboard-copy': ['copy'], 'undo-2': ['undo'], pipette: ['palette'],
};
function iconNode(name) {
  const n = icons[pascal(name)];
  if (n) return n;
  for (const a of ALIASES[name] || []) if (icons[pascal(a)]) return icons[pascal(a)];
  return null;
}
function hasIcon(name) { return !!icons[pascal(name)]; }
function ic(name, size = 16, color = '') {
  const key = name + '|' + size + '|' + color;
  if (iconCache[key]) return iconCache[key];
  const node = iconNode(name) || icons.Circle;
  let html = '';
  try {
    const el = createElement(node);
    el.setAttribute('width', size); el.setAttribute('height', size);
    el.setAttribute('class', 'ic');
    if (color) el.setAttribute('style', 'color:' + color);
    html = el.outerHTML;
  } catch (e) { html = '<span class="ic"></span>'; }
  iconCache[key] = html;
  return html;
}
const ICON_SET = ['file-text', 'file', 'notebook', 'notebook-pen', 'book', 'book-open', 'bookmark', 'library', 'graduation-cap', 'pencil',
  'pen-line', 'highlighter', 'clipboard-list', 'list-checks', 'list-todo', 'square-check', 'check-circle', 'calendar', 'calendar-days', 'clock',
  'alarm-clock', 'timer', 'target', 'flag', 'star', 'heart', 'flame', 'zap', 'lightbulb', 'brain', 'rocket', 'trophy', 'medal', 'award',
  'briefcase', 'building-2', 'store', 'shopping-cart', 'wallet', 'banknote', 'coins', 'receipt', 'chart-line', 'chart-bar', 'chart-pie',
  'calculator', 'sigma', 'pi', 'percent', 'wrench', 'hammer', 'drill', 'cog', 'settings', 'plug', 'cpu', 'monitor', 'smartphone', 'code',
  'terminal', 'database', 'cloud', 'house', 'car', 'shield', 'shield-check', 'siren', 'scale', 'gavel', 'landmark', 'map', 'map-pin',
  'globe', 'compass', 'plane', 'music', 'headphones', 'gamepad-2', 'film', 'camera', 'image', 'palette', 'brush', 'coffee', 'utensils',
  'dumbbell', 'activity', 'leaf', 'sun', 'moon', 'cloud-sun', 'users', 'user', 'message-circle', 'mail', 'phone', 'bell', 'key', 'lock',
  'folder', 'archive', 'inbox', 'tag', 'gift', 'package', 'truck', 'hand', 'smile', 'sparkles', 'circle-help', 'info', 'triangle-alert'];

// ====================================================================
// Constantes
// ====================================================================
const TYPES = {
  TEXT: ['Texto', 'Escreva algo ou digite / para comandos', 'type', 'texto paragrafo'],
  H1: ['Título 1', 'Título 1', 'heading-1', 'titulo 1 h1 cabecalho'],
  H2: ['Título 2', 'Título 2', 'heading-2', 'titulo 2 h2 cabecalho'],
  H3: ['Título 3', 'Título 3', 'heading-3', 'titulo 3 h3 cabecalho'],
  TODO: ['Lista de tarefas', 'Tarefa', 'square-check', 'tarefa todo checkbox'],
  BULLET: ['Lista com marcadores', 'Lista', 'list', 'lista marcadores bullet'],
  NUMBERED: ['Lista numerada', 'Lista', 'list-ordered', 'lista numerada numeros'],
  TOGGLE: ['Lista alternante', 'Alternar', 'chevron-right', 'alternar toggle'],
  PAGE: ['Página', '', 'file-text', 'pagina subpagina page'],
  QUOTE: ['Citação', 'Citação', 'quote', 'citacao quote'],
  CALLOUT: ['Destaque', 'Escreva um destaque', 'lightbulb', 'destaque callout aviso'],
  CODE: ['Código', 'Código', 'code', 'codigo code'],
  MATH: ['Equação em bloco', 'Equação', 'sigma', 'equacao formula math latex katex bloco'],
  TABLE: ['Tabela', '', 'table', 'tabela table planilha grade'],
  IMAGE: ['Imagem', '', 'image', 'imagem foto figura picture link'],
  VIDEO: ['Vídeo', '', 'youtube', 'video youtube filme assistir link'],
  DIVIDER: ['Divisor', '', 'minus', 'divisor linha separador'],
};
const TYPE_ORDER = ['TEXT', 'H1', 'H2', 'H3', 'TODO', 'BULLET', 'NUMBERED', 'TOGGLE', 'PAGE', 'TABLE', 'IMAGE', 'VIDEO', 'QUOTE', 'CALLOUT', 'CODE', 'MATH', 'DIVIDER'];
const SLASH_EXTRA = [['INLINE_MATH', 'Equação na linha', 'radical', 'equacao inline linha formula math latex']];
const KEEPS = new Set(['BULLET', 'NUMBERED', 'TODO', 'TOGGLE']);
const hasText = (t) => t !== 'DIVIDER' && t !== 'PAGE' && t !== 'MATH' && t !== 'TABLE' && t !== 'IMAGE' && t !== 'VIDEO';
const isMedia = (t) => t === 'IMAGE' || t === 'VIDEO';
// ---- links de imagem e vídeo ----
const YT_RE = /(?:youtube\.com\/(?:watch\?(?:[^#\s]*&)?v=|embed\/|shorts\/|live\/|v\/)|youtu\.be\/|youtube-nocookie\.com\/embed\/)([A-Za-z0-9_-]{11})/;
const ytId = (u) => (u.match(YT_RE) || [])[1] || null;
const isImgUrl = (u) => /^(https?:\/\/\S+\.(png|jpe?g|gif|webp|svg|bmp|avif)(\?\S*)?|data:image\/\S+)$/i.test(u);
const isVidFile = (u) => /^https?:\/\/\S+\.(mp4|webm|m4v|mov)(\?\S*)?$/i.test(u);
function ytStart(u) {
  const t = (u.match(/[?&#](?:t|start)=([0-9hms]+)/) || [])[1]; if (!t) return 0;
  if (/^\d+$/.test(t)) return +t;
  let n = 0; t.replace(/(\d+)([hms])/g, (_, a, k) => { n += +a * (k === 'h' ? 3600 : k === 'm' ? 60 : 1); }); return n;
}
function mediaFromText(raw) {
  const t = (raw || '').trim();
  if (!t || (/\s/.test(t) && !t.startsWith('!['))) return null;
  const mi = t.match(/^!\[[^\]]*\]\((\S+?)(?:\s+"[^"]*")?\)$/); if (mi) return { type: 'IMAGE', text: mi[1] };
  if (!/^(https?:|data:image)/.test(t)) return null;
  if (ytId(t) || isVidFile(t)) return { type: 'VIDEO', text: t };
  if (isImgUrl(t)) return { type: 'IMAGE', text: t };
  return null;
}
const emptyRows = (r = 3, c = 3) => Array.from({ length: r }, () => Array.from({ length: c }, () => ''));
const OBJ = '\uFFFC'; // caractere que representa uma equação na linha

const HL = [
  ['Amarelo', '#FFE45C'], ['Verde', '#9BE7A0'], ['Azul', '#8FD3FF'], ['Rosa', '#FFA3D1'],
  ['Laranja', '#FFC078'], ['Roxo', '#D0B3FF'], ['Vermelho', '#FF9C9C'], ['Cinza', '#D9D9D6'],
];
// nome, cor do texto, fundo claro, fundo escuro (mesma ordem das cores de texto do Android)
const NAMED = [
  ['gray', 'Cinza', '#9B9A97', '#F1F1EF', '#2F2F2F'], ['brown', 'Marrom', '#8C6A5A', '#F4EEEE', '#4A3228'],
  ['orange', 'Laranja', '#D9730D', '#FBECDD', '#5C3B23'], ['yellow', 'Amarelo', '#CB9B00', '#FBF3DB', '#564328'],
  ['green', 'Verde', '#0F7B6C', '#EDF3EC', '#243D30'], ['blue', 'Azul', '#2E7BD6', '#E7F3F8', '#143A4E'],
  ['purple', 'Roxo', '#8A5BD1', '#F6F3F9', '#3C2D49'], ['pink', 'Rosa', '#C4317F', '#FAF1F5', '#4E2C3C'],
  ['red', 'Vermelho', '#E03E3E', '#FDEBEC', '#522E2A'],
];
const COVERS = [
  'linear-gradient(135deg,#FFD86F,#FC6262)', 'linear-gradient(135deg,#7F7FD5,#86A8E7,#91EAE4)',
  'linear-gradient(135deg,#11998E,#38EF7D)', 'linear-gradient(135deg,#FC5C7D,#6A82FB)',
  'linear-gradient(135deg,#232526,#414345)', 'linear-gradient(135deg,#F7F3E9,#E2D1C3)',
  'linear-gradient(135deg,#1E3C72,#2A5298)', 'linear-gradient(135deg,#FFB75E,#ED8F03)',
  'linear-gradient(135deg,#DA4453,#89216B)', 'linear-gradient(135deg,#A8E063,#56AB2F)',
];
const APP_FONTS = [
  ['Lexend', '"Lexend Variable", "Segoe UI", sans-serif'],
  ['Plus Jakarta Sans', '"Plus Jakarta Sans Variable", "Segoe UI", sans-serif'],
  ['Montserrat', '"Montserrat Variable", "Segoe UI", sans-serif'],
  ['Sistema (Segoe UI)', '"Segoe UI", Roboto, Arial, sans-serif'],
];
const PAGE_FONTS = [['Padrão', ''], ['Serifa', 'Georgia, "Times New Roman", serif'], ['Mono', 'Consolas, "Cascadia Code", Menlo, monospace']];

const uid = () => (crypto.randomUUID ? crypto.randomUUID() : 'id' + Date.now() + Math.random().toString(16).slice(2));
const now = () => Date.now();
const $ = (s, r = document) => r.querySelector(s);
const esc = (s) => String(s ?? '').replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const norm = (s) => (s || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const isHex = (s) => /^#[0-9a-f]{6}$/i.test(s || '');

// ====================================================================
// Estado
// ====================================================================
const prefs = JSON.parse(localStorage.getItem('pauta.prefs') || '{}');
const S = {
  pages: {},
  view: prefs.lastPage ? { page: prefs.lastPage } : { home: true },
  expanded: prefs.expanded || {},
  marker: false,
  eraser: false,
  recents: prefs.recents || [],
  user: null,
  sync: '',
  slash: null,
  focusAfter: null,
  sel: new Set(), // blocos selecionados
  selAnchor: null,
};
if (!prefs.palette) prefs.palette = [];
if (prefs.markerColor == null) prefs.markerColor = 0;
function savePrefs() {
  prefs.expanded = S.expanded; prefs.recents = S.recents; prefs.lastPage = S.view.page || null;
  localStorage.setItem('pauta.prefs', JSON.stringify(prefs));
}
function setPref(k, v) { prefs[k] = v; savePrefs(); }

function newBlock(o = {}) {
  return { id: uid(), type: 'TEXT', text: '', checked: false, collapsed: false, indent: 0, pageId: null, emoji: '', marks: [], bg: '', color: '', ...o };
}
function newPage(o = {}) {
  const t = now();
  return { id: uid(), parentId: null, title: '', icon: '', cover: -1, coverUrl: '', coverY: 50, font: 0, favorite: false, trashed: false, createdAt: t, updatedAt: t, blocks: [newBlock()], ...o };
}
function fixPage(p) {
  p.blocks = (p.blocks || []).map((b) => {
    const nb = newBlock(b);
    nb.text = nb.text || ''; nb.bg = nb.bg || ''; nb.color = nb.color || ''; nb.emoji = nb.emoji || '';
    nb.marks = (nb.marks || []).filter((m) => m && m.e > m.s && m.s >= 0 && m.e <= nb.text.length);
    if (nb.type === 'TABLE') {
      nb.rows = Array.isArray(nb.rows) && nb.rows.length ? nb.rows.map((r) => (Array.isArray(r) ? r : []).map((c) => String(c ?? ''))) : emptyRows();
      const w = Math.max(1, ...nb.rows.map((r) => r.length));
      nb.rows.forEach((r) => { while (r.length < w) r.push(''); });
      nb.header = nb.header !== false;
    }
    return nb;
  });
  if (!p.blocks.length) p.blocks = [newBlock()];
  const np = { ...newPage(), ...p, blocks: p.blocks };
  np.coverUrl = np.coverUrl || ''; np.coverY = np.coverY ?? 50; np.icon = np.icon || '';
  return np;
}
function loadLocal() {
  try { JSON.parse(localStorage.getItem('pauta.pages') || '[]').forEach((p) => { S.pages[p.id] = fixPage(p); }); } catch (e) { console.error(e); }
  if (!Object.keys(S.pages).length) createWelcome();
}
let saveTimer = null;
function scheduleSave() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => { localStorage.setItem('pauta.pages', JSON.stringify(Object.values(S.pages))); pushChanges(); }, 500);
}
function touch(p) { p.updatedAt = now(); scheduleSave(); recordChange(p); }

// ---------- desfazer / refazer (histórico por página) ----------
const H = {};
const snapOf = (p) => JSON.stringify({ title: p.title, icon: p.icon, cover: p.cover, coverUrl: p.coverUrl, coverY: p.coverY, font: p.font, blocks: p.blocks });
function hist(p) { if (!H[p.id]) H[p.id] = { undo: [], redo: [], base: snapOf(p), focus: null, timer: null }; return H[p.id]; }
function caretInfo() {
  const ae = document.activeElement; const bl = ae && ae.closest && ae.closest('.block');
  if (bl && ae.classList.contains('text')) return [bl.dataset.id, caretOf(bl.dataset.id)];
  return null;
}
function recordChange(p) {
  const h = hist(p);
  if (!h.timer) h.focus = caretInfo();
  clearTimeout(h.timer);
  h.timer = setTimeout(() => commitHist(p), 700);
}
function commitHist(p) {
  const h = hist(p); clearTimeout(h.timer); h.timer = null;
  const cur = snapOf(p);
  if (cur === h.base) return;
  h.undo.push({ state: h.base, focus: h.focus });
  if (h.undo.length > 300) h.undo.shift();
  h.redo = []; h.base = cur; h.focus = null;
  updateUndoButtons();
}
function resetHist(id) { delete H[id]; }
function restoreSnap(p, state, focus) {
  Object.assign(p, JSON.parse(state));
  p.updatedAt = now(); scheduleSave();
  S.sel.clear();
  if (focus && p.blocks.some((b) => b.id === focus[0] && hasText(b.type))) S.focusAfter = focus;
  renderAll();
}
function undo() {
  const p = P(); if (!p || S.view.home) return;
  const h = hist(p); commitHist(p);
  const e = h.undo.pop();
  if (!e) { toast('Nada para desfazer'); return; }
  h.redo.push({ state: h.base, focus: caretInfo() });
  h.base = e.state;
  restoreSnap(p, e.state, e.focus);
  updateUndoButtons();
}
function redo() {
  const p = P(); if (!p || S.view.home) return;
  const h = hist(p); commitHist(p);
  const e = h.redo.pop();
  if (!e) { toast('Nada para refazer'); return; }
  h.undo.push({ state: h.base, focus: caretInfo() });
  h.base = e.state;
  restoreSnap(p, e.state, e.focus);
  updateUndoButtons();
}
function updateUndoButtons() {
  const p = P(); const h = p && H[p.id];
  const u = document.querySelector('[data-undo]'); const r = document.querySelector('[data-redo]');
  if (u) u.classList.toggle('off', !(h && (h.undo.length || h.timer)));
  if (r) r.classList.toggle('off', !(h && h.redo.length));
}
document.addEventListener('keydown', (e) => {
  const ctrl = e.ctrlKey || e.metaKey; if (!ctrl || e.altKey) return;
  const k = e.key.toLowerCase();
  if (k !== 'z' && k !== 'y') return;
  const ae = document.activeElement;
  if (ae && /INPUT|TEXTAREA/.test(ae.tagName)) return; // campos de busca e fórmulas usam o desfazer normal
  if (!P() || S.view.home || !$('#overlay').hidden) return;
  e.preventDefault(); e.stopPropagation();
  if (k === 'y' || (k === 'z' && e.shiftKey)) redo(); else undo();
}, true);
window.addEventListener('beforeunload', () => { localStorage.setItem('pauta.pages', JSON.stringify(Object.values(S.pages))); pushChanges(); });

function createWelcome() {
  const marked = 'Experimente: ative o marca-texto e passe o mouse sobre esta frase.';
  const hs = marked.indexOf('passe o mouse');
  const eq = 'A área do círculo é ' + OBJ + ' e a fórmula de Bhaskara está abaixo.';
  const p = newPage({
    title: 'Bem-vindo ao Pauta', icon: 'i:hand|#D9730D', cover: 0,
    blocks: [
      newBlock({ text: 'Tudo aqui é feito de blocos. Clique em qualquer linha para escrever.' }),
      newBlock({ type: 'H2', text: 'Primeiros passos' }),
      newBlock({ type: 'TODO', text: 'Digite / para ver todos os tipos de bloco' }),
      newBlock({ type: 'TODO', text: 'Use #, -, [] e > no começo da linha como atalhos' }),
      newBlock({ type: 'TODO', text: 'Cole um texto em Markdown: títulos, listas e negrito já entram formatados' }),
      newBlock({ type: 'TODO', text: 'Arraste o ícone ⋮⋮ à esquerda de um bloco para mudar a ordem' }),
      newBlock({ type: 'H2', text: 'Marca-texto' }),
      newBlock({ type: 'CALLOUT', emoji: 'i:highlighter|#CB9B00', bg: 'yellow', text: 'Clique em "Marca-texto" no topo, escolha a cor e arraste o mouse sobre as palavras. Clique numa marcação para apagá-la.' }),
      newBlock({ text: marked, marks: [{ t: 'HIGHLIGHT', s: hs, e: hs + 13, c: 0 }] }),
      newBlock({ type: 'H2', text: 'Equações' }),
      newBlock({ text: eq, marks: [{ t: 'MATH', s: eq.indexOf(OBJ), e: eq.indexOf(OBJ) + 1, c: 0, v: 'A = \\pi r^2' }] }),
      newBlock({ type: 'MATH', text: 'x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}' }),
      newBlock(),
    ],
  });
  p.updatedAt = p.createdAt;
  S.pages[p.id] = p;
  setPref('welcomeId', p.id);
}

// ====================================================================
// Cores
// ====================================================================
const dark = () => document.body.classList.contains('dark');
const namedIdx = (v) => NAMED.findIndex((n) => n[0] === v);
function textColorOf(v) { if (!v) return ''; if (isHex(v)) return v; const i = namedIdx(v); return i >= 0 ? NAMED[i][2] : ''; }
function bgColorOf(v) {
  if (!v) return '';
  if (isHex(v)) return dark() ? v + '55' : v;
  const i = namedIdx(v); return i >= 0 ? NAMED[i][dark() ? 4 : 3] : '';
}
function hlColorOf(m) {
  const c = m.h && isHex(m.h) ? m.h : (HL[m.c] || HL[0])[1];
  return dark() ? c + '6B' : c;
}
function markColorOf(m) { return m.h && isHex(m.h) ? m.h : (NAMED[m.c] || NAMED[0])[2]; }
function currentMarker() { return prefs.markerHex ? { c: 0, h: prefs.markerHex } : { c: prefs.markerColor || 0 }; }
function currentMarkerCss() { const m = currentMarker(); return m.h || HL[m.c][1]; }

// ====================================================================
// Marcações (mesma lógica do Android)
// ====================================================================
const markKey = (m) => m.t === 'MATH' ? 'MATH:' + Math.random() : m.t + ':' + (m.c || 0) + ':' + (m.h || '');
const M = {
  adjust(old, nw, marks) {
    if (!marks.length || old === nw) return marks;
    const min = Math.min(old.length, nw.length);
    let p = 0;
    while (p < min && old[p] === nw[p]) p++;
    let so = old.length; let sn = nw.length;
    while (so > p && sn > p && old[so - 1] === nw[sn - 1]) { so--; sn--; }
    const d = sn - so;
    const map = (x, st) => {
      if (x < p) return x;
      if (x > so) return x + d;
      if (p === so) return st ? x + d : x;
      if (x === so) return x + d;
      if (x === p) return x;
      return st ? sn : p;
    };
    return marks.map((m) => ({ ...m, s: map(m.s, true), e: map(m.e, false) }))
      .filter((m) => m.e > m.s && (m.t !== 'MATH' || nw.slice(m.s, m.e) === OBJ));
  },
  clamp(marks, len) {
    return marks.map((m) => ({ ...m, s: Math.max(0, Math.min(m.s, len)), e: Math.max(0, Math.min(m.e, len)) })).filter((m) => m.e > m.s);
  },
  normalize(marks) {
    const groups = {};
    marks.filter((m) => m.e > m.s).forEach((m) => { (groups[markKey(m)] ||= []).push(m); });
    const out = [];
    Object.values(groups).forEach((list) => {
      list.sort((a, b) => a.s - b.s);
      let cur = { ...list[0] };
      for (const m of list.slice(1)) { if (m.s <= cur.e) cur.e = Math.max(cur.e, m.e); else { out.push(cur); cur = { ...m }; } }
      out.push(cur);
    });
    return out;
  },
  remove(marks, s, e, match) {
    const out = [];
    for (const m of marks) {
      if (!match(m) || m.e <= s || m.s >= e) { out.push(m); continue; }
      if (m.s < s) out.push({ ...m, e: s });
      if (m.e > e) out.push({ ...m, s: e });
    }
    return out;
  },
  covers(marks, t, s, e) {
    let pos = s;
    for (const m of marks.filter((x) => x.t === t).sort((a, b) => a.s - b.s)) {
      if (m.s > pos) break;
      if (m.e > pos) pos = m.e;
      if (pos >= e) return true;
    }
    return pos >= e;
  },
  toggle(marks, t, s, e) {
    if (e <= s) return marks;
    const without = M.remove(marks, s, e, (m) => m.t === t);
    return M.covers(marks, t, s, e) ? without : M.normalize([...without, { t, s, e, c: 0 }]);
  },
  paint(marks, t, s, e, color) { // color: null apaga; {c} ou {h}
    if (e <= s) return marks;
    const base = M.remove(marks, s, e, (m) => m.t === t);
    if (!color) return base;
    const m = { t, s, e, c: color.c || 0 }; if (color.h) m.h = color.h;
    return M.normalize([...base, m]);
  },
  slice(marks, s, e) { return marks.map((m) => ({ ...m, s: Math.max(m.s, s) - s, e: Math.min(m.e, e) - s })).filter((m) => m.e > m.s); },
  shift(marks, by) { return marks.map((m) => ({ ...m, s: m.s + by, e: m.e + by })); },
};

// ====================================================================
// Equações (KaTeX)
// ====================================================================
const texCache = new Map();
function tex(src, display) {
  const key = (display ? 'D' : 'I') + src;
  if (texCache.has(key)) return texCache.get(key);
  let html;
  try { html = katex.renderToString(src || '\\square', { displayMode: display, throwOnError: false, output: 'html', strict: 'ignore' }); } catch (e) { html = `<span class="tex-err">${esc(src)}</span>`; }
  if (texCache.size > 500) texCache.clear();
  texCache.set(key, html);
  return html;
}

/** HTML do texto com as marcações (e a prévia do marca-texto). */
function styledHTML(text, marks, preview, previewColor) {
  if (!text) return '';
  const len = text.length;
  const cuts = new Set([0, len]);
  marks.forEach((m) => { cuts.add(Math.max(0, Math.min(m.s, len))); cuts.add(Math.max(0, Math.min(m.e, len))); });
  if (preview) { cuts.add(preview[0]); cuts.add(preview[1]); }
  for (let i = 0; i < len; i++) if (text[i] === OBJ) { cuts.add(i); cuts.add(i + 1); }
  const pts = [...cuts].sort((a, b) => a - b);
  let html = '';
  for (let i = 0; i < pts.length - 1; i++) {
    const a = pts[i]; const b = pts[i + 1];
    if (b <= a) continue;
    const raw = text.slice(a, b);
    const on = marks.filter((m) => m.s <= a && m.e >= b);
    const math = on.find((m) => m.t === 'MATH');
    let seg;
    if (raw === OBJ) seg = `<span class="mk-math" contenteditable="false" data-pos="${a}">${tex(math ? math.v || '' : '', false)}</span>`;
    else seg = esc(raw);
    const st = []; const deco = []; let cls = '';
    on.forEach((m) => {
      if (m.t === 'BOLD') st.push('font-weight:700');
      if (m.t === 'ITALIC') st.push('font-style:italic');
      if (m.t === 'UNDERLINE') deco.push('underline');
      if (m.t === 'STRIKE') deco.push('line-through');
      if (m.t === 'CODE') cls = 'mk-code';
      if (m.t === 'HIGHLIGHT') st.push('background:' + hlColorOf(m));
      if (m.t === 'COLOR') st.push('color:' + markColorOf(m));
    });
    if (preview && a >= preview[0] && b <= preview[1]) st.push('background:' + previewColor);
    if (deco.length) st.push('text-decoration:' + deco.join(' '));
    html += st.length || cls ? `<span${cls ? ` class="${cls}"` : ''}${st.length ? ` style="${st.join(';')}"` : ''}>${seg}</span>` : seg;
  }
  return html;
}

// ====================================================================
// Páginas
// ====================================================================
const P = () => S.pages[S.view.page];
const childrenOf = (pid) => Object.values(S.pages).filter((p) => p.parentId === pid && !p.trashed).sort((a, b) => a.createdAt - b.createdAt);
const titleOf = (p) => (p && p.title.trim()) || 'Sem título';
function iconHTML(icon, size = 18, fallback = 'file-text') {
  const v = icon || '';
  if (v.startsWith('i:')) { const [name, color] = v.slice(2).split('|'); return ic(name, size, isHex(color) ? color : ''); }
  if (/^(https?:|data:image)/.test(v)) return `<img class="pic" src="${esc(v)}" style="width:${size}px;height:${size}px" alt="" draggable="false">`;
  if (v) return `<span class="emo-legacy" style="font-size:${Math.round(size * 0.92)}px">${esc(v)}</span>`;
  return fallback ? ic(fallback, size, 'var(--faint)') : '';
}
const pageIcon = (p, size = 18) => iconHTML(p && p.icon, size);
function crumbs(id) { const out = []; let cur = S.pages[id]; let g = 0; while (cur && g++ < 50) { out.unshift(cur); cur = S.pages[cur.parentId]; } return out; }
function subtree(id) {
  const out = []; const q = [id];
  while (q.length) { const c = q.shift(); if (out.includes(c)) continue; out.push(c); Object.values(S.pages).filter((p) => p.parentId === c).forEach((p) => q.push(p.id)); }
  return out;
}
function openPage(id) {
  if (!S.pages[id]) return;
  S.view = { page: id }; S.sel.clear();
  S.recents = [id, ...S.recents.filter((x) => x !== id)].slice(0, 12);
  let cur = S.pages[S.pages[id].parentId];
  while (cur) { S.expanded[cur.id] = true; cur = S.pages[cur.parentId]; }
  S.marker = false; savePrefs(); renderAll(); $('#scroller').scrollTop = 0;
}
function goHome() { S.view = { home: true }; S.marker = false; S.sel.clear(); savePrefs(); renderAll(); }
function createPage(parentId, open = true, link = true) {
  const p = newPage({ parentId });
  S.pages[p.id] = p;
  if (parentId && link && S.pages[parentId]) {
    const par = S.pages[parentId]; const last = par.blocks[par.blocks.length - 1];
    const lb = newBlock({ type: 'PAGE', pageId: p.id });
    if (last && last.type === 'TEXT' && !last.text) par.blocks.splice(par.blocks.length - 1, 0, lb); else par.blocks.push(lb);
    touch(par);
  }
  touch(p);
  if (open) { openPage(p.id); setTimeout(() => focusTitle(), 30); }
  return p.id;
}
function trashPage(id) {
  const ids = subtree(id);
  ids.forEach((pid) => { const p = S.pages[pid]; if (p) { p.trashed = true; p.favorite = false; touch(p); } });
  if (S.view.page && ids.includes(S.view.page)) { const par = S.pages[S.pages[id]?.parentId]; if (par && !par.trashed) openPage(par.id); else goHome(); } else renderAll();
  toast('Movido para a lixeira');
}
function restorePage(id) {
  const p = S.pages[id]; if (!p) return;
  const gone = p.parentId && (!S.pages[p.parentId] || S.pages[p.parentId].trashed);
  subtree(id).forEach((pid) => { const x = S.pages[pid]; if (x) { x.trashed = false; touch(x); } });
  if (gone) { p.parentId = null; touch(p); }
  renderAll();
}
function deleteForever(id) {
  const ids = subtree(id);
  ids.forEach((x) => { delete S.pages[x]; pendingDeletes.add(x); });
  Object.values(S.pages).forEach((p) => {
    if (p.blocks.some((b) => b.type === 'PAGE' && ids.includes(b.pageId))) {
      p.blocks = p.blocks.filter((b) => !(b.type === 'PAGE' && ids.includes(b.pageId)));
      if (!p.blocks.length) p.blocks = [newBlock()];
      touch(p);
    }
  });
  S.recents = S.recents.filter((x) => !ids.includes(x));
  setPref('pendingDeletes', [...pendingDeletes]); scheduleSave(); renderAll();
}
function duplicatePage(id) {
  const p = S.pages[id]; if (!p) return;
  const c = JSON.parse(JSON.stringify(p));
  c.id = uid(); c.title = p.title.trim() ? p.title + ' (cópia)' : 'Cópia'; c.favorite = false; c.createdAt = c.updatedAt = now();
  c.blocks = c.blocks.filter((b) => b.type !== 'PAGE').map((b) => ({ ...b, id: uid() }));
  if (!c.blocks.length) c.blocks = [newBlock()];
  S.pages[c.id] = c; touch(c); openPage(c.id);
}
function toggleFav(id) { const p = S.pages[id]; p.favorite = !p.favorite; touch(p); renderAll(); }

// ====================================================================
// Blocos
// ====================================================================
const blk = (id) => P()?.blocks.find((b) => b.id === id);
const bIndex = (id) => P().blocks.findIndex((b) => b.id === id);
function setText(b, text) {
  if (b.text === text) return;
  b.marks = M.clamp(M.adjust(b.text, text, b.marks), text.length);
  b.text = text;
}
function insertAfter(afterId, nb, focusIt = true) {
  const p = P(); const i = afterId ? bIndex(afterId) : p.blocks.length - 1;
  p.blocks.splice(i < 0 ? p.blocks.length : i + 1, 0, nb);
  touch(p);
  if (focusIt && hasText(nb.type)) S.focusAfter = [nb.id, 0];
  renderPage();
}
function splitAt(id, s, e) {
  const p = P(); const b = blk(id); if (!b) return;
  const merged = b.text.slice(0, s) + b.text.slice(e);
  const adj = M.adjust(b.text, merged, b.marks);
  const before = merged.slice(0, s); const after = merged.slice(s);
  if (KEEPS.has(b.type) && !before && !after) {
    if (b.indent > 0) b.indent--; else b.type = 'TEXT';
    touch(p); S.focusAfter = [b.id, 0]; renderPage(); return;
  }
  const childIndent = b.type === 'TOGGLE' && !b.collapsed && !after ? b.indent + 1 : b.indent;
  const nb = newBlock({ type: childIndent > b.indent ? 'TEXT' : (KEEPS.has(b.type) ? b.type : 'TEXT'), text: after, marks: M.slice(adj, s, merged.length), indent: childIndent });
  if (s === 0 && before === '' && after) { nb.type = b.type; nb.bg = b.bg; nb.color = b.color; }
  b.text = before; b.marks = M.slice(adj, 0, s);
  insertAfter(b.id, nb);
}
function backspaceAtStart(id) {
  const p = P(); const i = bIndex(id); const b = p.blocks[i];
  if (b.type !== 'TEXT') { b.type = 'TEXT'; touch(p); S.focusAfter = [id, 0]; renderPage(); return; }
  if (b.indent > 0) { b.indent--; touch(p); S.focusAfter = [id, 0]; renderPage(); return; }
  if (i === 0) return;
  const prev = p.blocks[i - 1];
  if (prev.type === 'DIVIDER' || prev.type === 'PAGE') { p.blocks.splice(i - 1, 1); touch(p); S.focusAfter = [id, 0]; renderPage(); return; }
  if (prev.type === 'MATH') { S.sel = new Set([prev.id]); renderPage(); return; }
  const at = prev.text.length;
  prev.marks = M.normalize([...prev.marks, ...M.shift(b.marks, at)]);
  prev.text += b.text; p.blocks.splice(i, 1);
  touch(p); S.focusAfter = [prev.id, at]; renderPage();
}
function mergeNext(id) {
  const p = P(); const i = bIndex(id); const b = p.blocks[i]; const nx = p.blocks[i + 1];
  if (!nx) return;
  if (!hasText(nx.type)) { if (nx.type === 'DIVIDER') { p.blocks.splice(i + 1, 1); touch(p); renderPage(); } return; }
  const at = b.text.length;
  b.marks = M.normalize([...b.marks, ...M.shift(nx.marks, at)]);
  b.text += nx.text; p.blocks.splice(i + 1, 1);
  touch(p); S.focusAfter = [id, at]; renderPage();
}
function deleteBlocks(ids) {
  const p = P(); let first = -1;
  ids.forEach((id) => {
    const i = bIndex(id); if (i < 0) return;
    const b = p.blocks[i];
    if (b.type === 'PAGE' && b.pageId && S.pages[b.pageId] && !S.pages[b.pageId].trashed) {
      subtree(b.pageId).forEach((pid) => { const x = S.pages[pid]; if (x) { x.trashed = true; x.favorite = false; touch(x); } });
    }
    if (first < 0 || i < first) first = i;
    p.blocks.splice(i, 1);
  });
  if (!p.blocks.length) p.blocks.push(newBlock());
  S.sel.clear();
  const t = p.blocks[Math.max(0, first - 1)];
  if (t && hasText(t.type)) S.focusAfter = [t.id, t.text.length];
  touch(p); renderAll();
}
function deleteBlock(id) { deleteBlocks([id]); }
/** Bloco + filhos (os blocos seguintes com recuo maior). */
function withChildren(id) {
  const bl = P().blocks; const i = bl.findIndex((b) => b.id === id); if (i < 0) return [];
  const out = [bl[i].id]; const ind = bl[i].indent;
  for (let k = i + 1; k < bl.length && bl[k].indent > ind; k++) out.push(bl[k].id);
  return out;
}
function orderedIds(ids) { const set = new Set(ids); return P().blocks.filter((b) => set.has(b.id)).map((b) => b.id); }
/** Move um grupo de blocos para antes de beforeId (null = fim). */
function moveGroup(ids, beforeId) {
  const p = P(); const set = new Set(ids);
  if (beforeId && set.has(beforeId)) return;
  const moving = p.blocks.filter((b) => set.has(b.id));
  if (!moving.length) return;
  const rest = p.blocks.filter((b) => !set.has(b.id));
  let at = beforeId ? rest.findIndex((b) => b.id === beforeId) : rest.length;
  if (at < 0) at = rest.length;
  const prev = rest[at - 1];
  const maxInd = prev ? prev.indent + 1 : 0;
  const d = Math.min(moving[0].indent, maxInd) - moving[0].indent;
  moving.forEach((b) => { b.indent = Math.max(0, b.indent + d); });
  rest.splice(at, 0, ...moving);
  p.blocks = rest; touch(p);
}
function moveBlock(id, dir) {
  const ids = S.sel.size && S.sel.has(id) ? orderedIds([...S.sel]) : withChildren(id);
  const bl = P().blocks; const set = new Set(ids);
  const first = bl.findIndex((b) => set.has(b.id)); const last = bl.length - 1 - [...bl].reverse().findIndex((b) => set.has(b.id));
  if (dir < 0) {
    let k = first - 1; if (k < 0) return;
    while (k > 0 && bl[k].indent > bl[first].indent) k--;
    moveGroup(ids, bl[k].id);
  } else {
    let k = last + 1; if (k >= bl.length) return;
    const ind = bl[k].indent; k++;
    while (k < bl.length && bl[k].indent > ind) k++;
    moveGroup(ids, k < bl.length ? bl[k].id : null);
  }
  if (!S.sel.size) S.focusAfter = [id, caretOf(id)];
  renderPage();
}
function indentBlocks(ids, d) {
  const p = P();
  orderedIds(ids).forEach((id) => {
    const i = bIndex(id); const b = p.blocks[i];
    const max = i === 0 ? 0 : p.blocks[i - 1].indent + 1;
    b.indent = Math.max(0, Math.min(b.indent + d, max, 8));
  });
  touch(p);
}
function indentBlock(id, d) { indentBlocks([id], d); S.focusAfter = [id, caretOf(id)]; renderPage(); }
function convert(id, type) {
  const p = P(); const b = blk(id); if (!b) return;
  if (type === 'INLINE_MATH') { insertInlineMath(id); return; }
  if (type === 'DIVIDER') { b.type = 'DIVIDER'; b.text = ''; b.marks = []; insertAfter(id, newBlock()); return; }
  if (type === 'PAGE') {
    const cid = createPage(p.id, false, false);
    if (b.text.trim()) S.pages[cid].title = b.text.replace(new RegExp(OBJ, 'g'), '');
    b.type = 'PAGE'; b.pageId = cid; b.text = ''; b.marks = [];
    touch(p); openPage(cid); setTimeout(() => focusTitle(), 30); return;
  }
  if (isMedia(type)) {
    const guess = mediaFromText(b.text.replace(new RegExp(OBJ, 'g'), ''));
    b.type = type; b.text = guess ? guess.text : ''; b.marks = []; delete b.rows;
    touch(p); renderPage();
    if (!b.text) setTimeout(() => { const el = document.querySelector(`.block[data-id="${id}"] .media-empty`); if (el) mediaPicker(id, el.getBoundingClientRect()); }, 30);
    return;
  }
  if (isMedia(b.type)) { b.text = ''; b.marks = []; }
  if (type === 'TABLE') {
    const first = b.text.replace(new RegExp(OBJ, 'g'), '');
    b.type = 'TABLE'; b.rows = emptyRows(); b.rows[0][0] = first; b.header = true; b.text = ''; b.marks = [];
    touch(p); S.focusCell = [id, 0, first ? 1 : 0]; renderPage(); return;
  }
  if (b.type === 'TABLE') { b.text = (b.rows || []).map((r) => r.join(' ')).join(' ').trim(); b.marks = []; delete b.rows; }
  if (type === 'MATH') {
    const src = b.marks.find((m) => m.t === 'MATH')?.v || b.text.replace(new RegExp(OBJ, 'g'), '');
    b.type = 'MATH'; b.text = src; b.marks = [];
    touch(p); renderPage(); setTimeout(() => openEquationBlock(id), 30); return;
  }
  if (b.type === 'MATH' && hasText(type)) {
    const src = b.text; b.text = src ? OBJ : ''; b.marks = src ? [{ t: 'MATH', s: 0, e: 1, c: 0, v: src }] : [];
  }
  b.type = type; touch(p); S.focusAfter = [id, b.text.length]; renderPage();
}
function insertTypeAfter(afterId, type) {
  const ind = afterId && blk(afterId) ? blk(afterId).indent : 0;
  if (type === 'MATH') { const nb = newBlock({ type: 'MATH', indent: ind }); insertAfter(afterId, nb, false); setTimeout(() => openEquationBlock(nb.id), 30); return; }
  if (isMedia(type)) {
    const nb = newBlock({ type, indent: ind }); insertAfter(afterId, nb, false);
    setTimeout(() => { const el = document.querySelector(`.block[data-id="${nb.id}"] .media-empty`); if (el) mediaPicker(nb.id, el.getBoundingClientRect()); }, 40);
    return;
  }
  if (type === 'TABLE') { const nb = newBlock({ type: 'TABLE', indent: ind, rows: emptyRows(), header: true }); S.focusCell = [nb.id, 0, 0]; insertAfter(afterId, nb, false); return; }
  if (type === 'INLINE_MATH') { const nb = newBlock({ indent: ind }); insertAfter(afterId, nb); setTimeout(() => insertInlineMath(nb.id), 30); return; }
  const nb = newBlock({ type: type === 'PAGE' || type === 'DIVIDER' ? 'TEXT' : type, indent: ind });
  insertAfter(afterId, nb, type !== 'PAGE' && type !== 'DIVIDER');
  if (type === 'PAGE' || type === 'DIVIDER') convert(nb.id, type);
}
function duplicateBlocks(ids) {
  const p = P(); const ord = orderedIds(ids);
  const lastIdx = bIndex(ord[ord.length - 1]);
  const copies = ord.map((id) => ({ ...JSON.parse(JSON.stringify(blk(id))), id: uid() })).filter((b) => b.type !== 'PAGE');
  p.blocks.splice(lastIdx + 1, 0, ...copies);
  S.sel = new Set(copies.map((b) => b.id));
  touch(p); renderPage();
}

// ====================================================================
// Texto e cursor (equações na linha contam como 1 caractere)
// ====================================================================
function textEl(id) { return document.querySelector(`.block[data-id="${id}"] .text`); }
function readText(el) {
  let s = '';
  const walk = (n) => {
    for (const c of n.childNodes) {
      if (c.nodeType === 3) s += c.data;
      else if (c.nodeType === 1) {
        if (c.classList.contains('mk-math')) s += OBJ;
        else if (c.tagName === 'BR') { if (c.nextSibling || c.parentNode !== el) s += ''; }
        else walk(c);
      }
    }
  };
  walk(el);
  return s.replace(/\u00A0/g, ' ');
}
function offsetIn(el, node, off) {
  let count = 0; let done = false;
  const walk = (n) => {
    for (let i = 0; i < n.childNodes.length && !done; i++) {
      if (n === node && i === off) { done = true; return; }
      const c = n.childNodes[i];
      if (c === node && c.nodeType === 3) { count += off; done = true; return; }
      if (c.nodeType === 3) count += c.data.length;
      else if (c.nodeType === 1) {
        if (c.classList.contains('mk-math')) { count += 1; if (c === node || c.contains(node)) { done = true; return; } } else if (c.tagName !== 'BR') walk(c);
      }
    }
    if (n === node) done = true;
  };
  walk(el);
  return count;
}
function pointAt(el, off) {
  let left = off; let res = null;
  const walk = (n) => {
    for (let i = 0; i < n.childNodes.length && !res; i++) {
      const c = n.childNodes[i];
      if (c.nodeType === 3) { if (left <= c.data.length) { res = [c, left]; return; } left -= c.data.length; }
      else if (c.nodeType === 1) {
        if (c.classList.contains('mk-math')) { if (left === 0) { res = [n, i]; return; } left -= 1; if (left === 0 && i === n.childNodes.length - 1) { res = [n, i + 1]; return; } }
        else if (c.tagName !== 'BR') walk(c);
      }
    }
  };
  walk(el);
  return res || [el, el.childNodes.length];
}
function selIn(el) {
  const sel = getSelection();
  if (!sel.rangeCount || !el.contains(sel.anchorNode)) return null;
  const r = sel.getRangeAt(0);
  const a = offsetIn(el, r.startContainer, r.startOffset); const b = offsetIn(el, r.endContainer, r.endOffset);
  return [Math.min(a, b), Math.max(a, b)];
}
function caretOf(id) { const el = textEl(id); const s = el && selIn(el); return s ? s[0] : 0; }
function setSel(el, s, e = s) {
  const r = document.createRange();
  const [a, ao] = pointAt(el, s); const [b, bo] = pointAt(el, e);
  try { r.setStart(a, ao); r.setEnd(b, bo); } catch (err) { r.selectNodeContents(el); r.collapse(false); }
  const sel = getSelection(); sel.removeAllRanges(); sel.addRange(r);
}
function focusBlock(id, off) {
  const el = textEl(id); if (!el) return;
  el.focus({ preventScroll: true });
  setSel(el, Math.min(off, readText(el).length));
  const r = el.getBoundingClientRect(); const sc = $('#scroller').getBoundingClientRect();
  if (r.top < sc.top + 40 || r.bottom > sc.bottom - 40) el.scrollIntoView({ block: 'center' });
}
function focusTitle() { const t = $('.title'); if (t) { t.focus(); const r = document.createRange(); r.selectNodeContents(t); r.collapse(false); const s = getSelection(); s.removeAllRanges(); s.addRange(r); } }

// ====================================================================
// Renderização
// ====================================================================
function renderAll() { renderSidebar(); renderTop(); renderPage(); renderMarkerBar(); }

function treeRow(p, depth, opts = {}) {
  const kids = childrenOf(p.id); const open = !!S.expanded[p.id];
  const row = document.createElement('div');
  row.className = 'tree-row' + (S.view.page === p.id ? ' sel' : '');
  row.style.paddingLeft = (6 + depth * 14) + 'px';
  row.innerHTML = `<span class="arrow">${opts.flat ? '' : ic(open ? 'chevron-down' : 'chevron-right', 14)}</span><span class="ico">${pageIcon(p, 17)}</span><span class="t">${esc(titleOf(p))}</span>` +
    `<button class="act more" title="Opções">${ic('ellipsis', 15)}</button>${opts.flat ? '' : `<button class="act add" title="Adicionar subpágina">${ic('plus', 15)}</button>`}`;
  row.onclick = () => openPage(p.id);
  const ar = row.querySelector('.arrow');
  if (!opts.flat) {
    if (!kids.length) ar.style.opacity = '.35';
    ar.onclick = (e) => { e.stopPropagation(); S.expanded[p.id] = !open; savePrefs(); renderSidebar(); };
    row.querySelector('.add').onclick = (e) => { e.stopPropagation(); S.expanded[p.id] = true; createPage(p.id); };
  }
  row.querySelector('.more').onclick = (e) => { e.stopPropagation(); pageMenu(p.id, e.currentTarget.getBoundingClientRect()); };
  row.oncontextmenu = (e) => { e.preventDefault(); pageMenu(p.id, { left: e.clientX, bottom: e.clientY, top: e.clientY }); };
  return row;
}
function avatarHTML(size = 24) {
  const letter = (S.user?.email || prefs.ws || 'P').trim().charAt(0).toUpperCase();
  return `<span class="avatar" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.48)}px">${esc(letter)}</span>`;
}
function renderSidebar() {
  const sb = $('#sidebar'); sb.innerHTML = '';
  const ws = prefs.ws || 'Meu espaço';
  const head = document.createElement('div'); head.className = 'ws'; head.title = 'Perfil e configurações';
  head.innerHTML = `${avatarHTML(24)}<span class="name">${esc(ws)}</span>${ic('chevrons-up-down', 14, 'var(--faint)')}`;
  head.onclick = (e) => profileMenu(e.currentTarget.getBoundingClientRect());
  sb.appendChild(head);
  const nav = (icon, label, fn, extra = '') => { const d = document.createElement('div'); d.className = 'nav'; d.innerHTML = `${ic(icon, 17)}<span>${label}</span>${extra}`; d.onclick = fn; sb.appendChild(d); return d; };
  nav('search', 'Buscar', openSearch, '<span class="kbd">Ctrl K</span>');
  nav('house', 'Início', goHome);
  nav('settings', 'Ajustes', openSettings);
  const sc = document.createElement('div'); sc.className = 'side-scroll'; sb.appendChild(sc);
  const favs = Object.values(S.pages).filter((p) => p.favorite && !p.trashed).sort((a, b) => titleOf(a).localeCompare(titleOf(b)));
  if (favs.length) { sc.insertAdjacentHTML('beforeend', '<div class="sec"><span>Favoritos</span></div>'); favs.forEach((p) => sc.appendChild(treeRow(p, 0, { flat: true }))); }
  const sec = document.createElement('div'); sec.className = 'sec';
  sec.innerHTML = `<span>Particular</span><button title="Nova página">${ic('plus', 14)}</button>`;
  sec.querySelector('button').onclick = () => createPage(null);
  sc.appendChild(sec);
  const walk = (pid, d) => childrenOf(pid).forEach((p) => { sc.appendChild(treeRow(p, d)); if (S.expanded[p.id]) walk(p.id, d + 1); });
  walk(null, 0);
  const np = document.createElement('div'); np.className = 'nav'; np.innerHTML = `${ic('plus', 17)}<span>Nova página</span>`; np.onclick = () => createPage(null); sc.appendChild(np);
  const tr = document.createElement('div'); tr.className = 'nav'; tr.style.marginTop = '10px'; tr.innerHTML = `${ic('trash-2', 17)}<span>Lixeira</span>`; tr.onclick = openTrash; sc.appendChild(tr);
  const foot = document.createElement('div'); foot.className = 'side-foot';
  if (S.user) {
    const ok = /Sincronizado/.test(S.sync); const warn = /Sem internet|Erro/.test(S.sync);
    foot.innerHTML = `${ic(ok ? 'cloud' : warn ? 'cloud-off' : 'refresh-cw', 14, ok ? '#0f7b6c' : warn ? '#d9730d' : '')}<span>${esc(S.sync || 'Conectado')}</span>`;
  } else {
    foot.innerHTML = `${ic('hard-drive', 14)}<span>Só neste computador</span>${auth ? '<button class="lbtn sm">Entrar</button>' : ''}`;
    const b = foot.querySelector('button'); if (b) b.onclick = showLogin;
  }
  sb.appendChild(foot);
}

function renderTop() {
  const tb = $('#topbar'); tb.innerHTML = '';
  const c = document.createElement('div'); c.className = 'crumbs'; tb.appendChild(c);
  if (S.view.home || !P()) { c.innerHTML = `<a>${ic('house', 15)} Início</a>`; return; }
  crumbs(P().id).forEach((p, i, arr) => {
    const a = document.createElement('a'); a.innerHTML = `${pageIcon(p, 15)}<span>${esc(titleOf(p))}</span>`; a.onclick = () => openPage(p.id); c.appendChild(a);
    if (i < arr.length - 1) c.insertAdjacentHTML('beforeend', '<span class="slash">/</span>');
  });
  const ub = document.createElement('button'); ub.className = 'tbtn icon'; ub.dataset.undo = '1'; ub.title = 'Desfazer (Ctrl+Z)'; ub.innerHTML = ic('undo-2', 17); ub.onclick = undo; tb.appendChild(ub);
  const rb = document.createElement('button'); rb.className = 'tbtn icon'; rb.dataset.redo = '1'; rb.title = 'Refazer (Ctrl+Y)'; rb.innerHTML = ic('redo-2', 17); rb.onclick = redo; tb.appendChild(rb);
  setTimeout(updateUndoButtons, 0);
  const mk = document.createElement('button');
  mk.className = 'tbtn' + (S.marker ? ' on' : '');
  mk.innerHTML = `${ic('highlighter', 16)}<span class="sw" style="background:${currentMarkerCss()}"></span>Marca-texto`;
  mk.title = 'Marca-texto (Ctrl+Shift+M)'; mk.onclick = toggleMarker; tb.appendChild(mk);
  const st = document.createElement('button'); st.className = 'tbtn'; st.title = 'Favorito';
  st.innerHTML = P().favorite ? ic('star', 17, '#f2b600') : ic('star', 17);
  if (P().favorite) st.querySelector('svg').setAttribute('fill', '#f2b600');
  st.onclick = () => toggleFav(P().id); tb.appendChild(st);
  const more = document.createElement('button'); more.className = 'tbtn'; more.innerHTML = ic('ellipsis', 18);
  more.onclick = (e) => pageMoreMenu(e.currentTarget.getBoundingClientRect()); tb.appendChild(more);
  const prof = document.createElement('button'); prof.className = 'tbtn'; prof.title = 'Perfil'; prof.innerHTML = avatarHTML(24);
  prof.onclick = (e) => profileMenu(e.currentTarget.getBoundingClientRect(), true); tb.appendChild(prof);
}

function computeVisible(blocks) {
  const out = []; let hide = null;
  for (const b of blocks) {
    if (hide !== null) { if (b.indent > hide) continue; hide = null; }
    out.push(b);
    if (b.type === 'TOGGLE' && b.collapsed) hide = b.indent;
  }
  return out;
}
function numbers(vis) {
  const n = {}; const c = new Array(12).fill(0);
  vis.forEach((b) => {
    const i = Math.min(b.indent, 11);
    for (let j = i + 1; j < 12; j++) c[j] = 0;
    if (b.type === 'NUMBERED') { c[i]++; n[b.id] = c[i]; } else c[i] = 0;
  });
  return n;
}

let preview = {};
function previewColor() { return S.eraser ? (dark() ? '#191919' : '#ffffff') : (dark() ? currentMarkerCss() + '6B' : currentMarkerCss()); }
function blockHTMLInner(b) {
  const h = styledHTML(b.text, b.marks, preview[b.id], previewColor());
  return b.text.endsWith('\n') ? h + '<br>' : h;
}

function renderBlock(b, num) {
  const d = document.createElement('div');
  d.className = `block t-${b.type}` + (b.type === 'TODO' && b.checked ? ' done' : '') + (b.type !== 'TEXT' ? ' ph' : '') + (S.sel.has(b.id) ? ' selected' : '') + (b.bg ? ' has-bg' : '');
  d.dataset.id = b.id;
  d.style.marginLeft = (b.indent * 26) + 'px';
  if (b.bg) d.style.background = bgColorOf(b.bg);
  const font = PAGE_FONTS[P().font] ? PAGE_FONTS[P().font][1] : '';
  let pre = '';
  if (b.type === 'BULLET') pre = `<span class="pre bul">${['•', '◦', '▪'][b.indent % 3]}</span>`;
  if (b.type === 'NUMBERED') pre = `<span class="pre num">${num}.</span>`;
  if (b.type === 'TODO') pre = `<span class="pre"><span class="check">${b.checked ? ic('check', 12, '#fff') : ''}</span></span>`;
  if (b.type === 'TOGGLE') pre = `<span class="pre"><span class="tog ${b.collapsed ? '' : 'open'}">${ic('chevron-right', 16)}</span></span>`;
  if (b.type === 'CALLOUT') pre = `<span class="pre emo">${iconHTML(b.emoji || 'i:lightbulb', 20, 'lightbulb')}</span>`;
  const gut = `<span class="gut"><button class="g-add" title="Clique para inserir abaixo">${ic('plus', 16)}</button><button class="g-grip" title="Arraste para mover • clique para o menu">${ic('grip-vertical', 16)}</button></span>`;
  if (b.type === 'DIVIDER') d.innerHTML = gut + '<div class="divider"></div>';
  else if (b.type === 'PAGE') {
    const t = S.pages[b.pageId];
    d.innerHTML = gut + `<div class="pagelink ${!t || t.trashed ? 'gone' : ''}">${pageIcon(t, 18)} <span class="t">${esc(titleOf(t))}${!t || t.trashed ? ' (na lixeira)' : ''}</span></div>`;
    d.querySelector('.pagelink').onclick = () => { if (!S.marker && t && !t.trashed) openPage(t.id); };
  } else if (b.type === 'TABLE') {
    d.innerHTML = gut;
    d.appendChild(renderTable(b));
  } else if (isMedia(b.type)) {
    d.innerHTML = gut;
    d.appendChild(renderMedia(b));
  } else if (b.type === 'MATH') {
    d.innerHTML = gut + `<div class="eq ${b.text ? '' : 'empty'}">${b.text ? tex(b.text, true) : `${ic('sigma', 18)} Adicionar uma equação`}</div>`;
    d.querySelector('.eq').onclick = () => { if (!S.marker) openEquationBlock(b.id); };
  } else {
    d.innerHTML = gut + pre + `<div class="text" spellcheck="true" data-ph="${esc(TYPES[b.type][1])}"></div>`;
    const el = d.querySelector('.text');
    if (font && b.type !== 'CODE') el.style.fontFamily = font;
    if (b.color) el.style.color = textColorOf(b.color);
    el.innerHTML = blockHTMLInner(b);
    el.contentEditable = S.marker ? 'false' : 'true';
    wireText(el, b.id);
  }
  const chk = d.querySelector('.check');
  if (chk) chk.onclick = () => { if (S.marker) return; b.checked = !b.checked; touch(P()); renderPage(); };
  const tog = d.querySelector('.tog');
  if (tog) tog.onclick = () => { if (S.marker) return; b.collapsed = !b.collapsed; touch(P()); renderPage(); };
  const emo = d.querySelector('.emo');
  if (emo) emo.onclick = (e) => { if (!S.marker) iconPicker(e.currentTarget.getBoundingClientRect(), (x) => { b.emoji = x || 'i:lightbulb'; touch(P()); renderPage(); }, { allowRemove: false }); };
  d.querySelector('.g-add').onclick = () => { insertTypeAfter(b.id, 'TEXT'); };
  d.querySelector('.g-grip').addEventListener('pointerdown', (e) => gripDown(e, b.id));
  return d;
}

// ====================================================================
// Imagens e vídeos
// ====================================================================
function renderMedia(b) {
  const w = document.createElement('div'); w.className = 'media-wrap';
  const url = (b.text || '').trim();
  if (!url) {
    w.innerHTML = `<button class="media-empty">${ic(b.type === 'IMAGE' ? 'image' : 'youtube', 20)}<span>${b.type === 'IMAGE' ? 'Adicionar uma imagem (link ou arquivo)' : 'Incorporar um vídeo do YouTube (cole o link)'}</span></button>`;
    w.querySelector('button').onclick = (e) => { if (!S.marker) mediaPicker(b.id, e.currentTarget.getBoundingClientRect()); };
    return w;
  }
  const tools = (extra) => `<div class="media-tools">${extra}<button data-m="edit" title="Trocar link">${ic('link', 15)}</button></div>`;
  if (b.type === 'IMAGE') {
    w.innerHTML = `<figure class="media img"><img src="${esc(url)}" alt="" draggable="false" referrerpolicy="no-referrer">` +
      tools(`<button data-m="full" title="Ver em tamanho grande">${ic('maximize-2', 15)}</button>`) + '</figure>';
    const im = w.querySelector('img');
    im.onerror = () => { w.querySelector('figure').classList.add('broken'); im.replaceWith(Object.assign(document.createElement('div'), { className: 'media-err', textContent: 'Não foi possível carregar a imagem. Confira o link.' })); };
    im.ondblclick = () => imageLightbox(url);
  } else {
    const id = ytId(url);
    if (id) {
      const st = ytStart(url);
      const src = `https://www.youtube-nocookie.com/embed/${id}?rel=0&modestbranding=1&playsinline=1${st ? '&start=' + st : ''}`;
      w.innerHTML = `<div class="media vid"><div class="ratio"><iframe src="${src}" title="Vídeo do YouTube" frameborder="0" referrerpolicy="strict-origin-when-cross-origin" ` +
        `allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share; fullscreen" allowfullscreen></iframe></div>` +
        tools(`<button data-m="win" title="Abrir em uma janela do Pauta">${ic('picture-in-picture-2', 15)}</button>`) + '</div>';
    } else if (isVidFile(url)) {
      w.innerHTML = `<div class="media vid"><video src="${esc(url)}" controls preload="metadata"></video>${tools('')}</div>`;
    } else {
      w.innerHTML = `<div class="media vid"><div class="media-err">Esse link não é de um vídeo do YouTube. ${esc(url)}</div>${tools('')}</div>`;
    }
  }
  w.querySelectorAll('[data-m]').forEach((bt) => {
    bt.onclick = (e) => {
      const a = bt.dataset.m;
      if (a === 'edit') { if (!S.marker) mediaPicker(b.id, e.currentTarget.getBoundingClientRect()); }
      if (a === 'full') imageLightbox(url);
      if (a === 'win') { const id = ytId(url); window.open(`https://www.youtube.com/watch?v=${id}${ytStart(url) ? '&t=' + ytStart(url) + 's' : ''}`, '_blank'); }
    };
  });
  return w;
}
function setMedia(id, url) {
  const b = blk(id); if (!b) return;
  const m = mediaFromText(url);
  if (m) b.type = m.type;
  b.text = m ? m.text : url.trim(); b.marks = [];
  touch(P()); renderPage();
}
function mediaPicker(id, rect) {
  const b = blk(id); if (!b) return;
  const isImg = b.type === 'IMAGE';
  let tab = 'link';
  const draw = () => popup((isImg ? tabsHTML([['link', 'Link'], ['upload', 'Enviar imagem']], tab) : '<div class="lbl">Link do vídeo</div>') + '<div class="tabbody"></div>', rect, (m) => {
    m.querySelectorAll('[data-tab]').forEach((t) => { t.onclick = () => { tab = t.dataset.tab; draw(); }; });
    const body = m.querySelector('.tabbody');
    if (tab === 'link') {
      body.innerHTML = `<input class="field" placeholder="${isImg ? 'Cole o link da imagem (https://…)' : 'Cole o link do YouTube (https://youtu.be/…)'}" value="${esc(b.text && !b.text.startsWith('data:') ? b.text : '')}">` +
        `<button class="primary" style="margin-top:8px;width:100%">${isImg ? 'Aplicar imagem' : 'Incorporar vídeo'}</button>` +
        `<div class="sub" style="margin-top:6px">${isImg ? 'PNG, JPG, GIF, WEBP ou SVG da internet.' : 'Funciona com links do YouTube (vídeo, Shorts ou ao vivo) e arquivos .mp4.'}</div>`;
      const inp = body.querySelector('input');
      const go = () => {
        const v = inp.value.trim();
        if (!/^(https?:|data:image)/.test(v)) { toast('Cole um link começando com https://'); return; }
        if (!isImg && !ytId(v) && !isVidFile(v)) { toast('Esse link não parece ser de um vídeo do YouTube'); return; }
        closePopup(); setMedia(id, v);
      };
      body.querySelector('button').onclick = go; inp.onkeydown = (e) => { if (e.key === 'Enter') go(); };
      setTimeout(() => { inp.focus(); inp.select(); }, 0);
    } else {
      body.innerHTML = `<button class="lbtn" style="width:100%;height:60px">${ic('upload', 18)} Escolher imagem do computador</button><div class="sub" style="margin-top:6px">A imagem é comprimida e vai junto com a página. Para fotos grandes, prefira um link.</div>`;
      body.querySelector('button').onclick = () => chooseFile(async (f) => { try { const d = await imageFileToDataURL(f, 1400, 1400, false); closePopup(); setMedia(id, d); } catch (e) { toast('Não foi possível ler a imagem'); } });
    }
  }, { wide: true });
  draw();
}
function imageLightbox(url) {
  modal(`<div class="lightbox"><img src="${esc(url)}" alt=""></div>`, (m) => { m.classList.add('lb'); m.onclick = () => closeModal(); });
}

// ====================================================================
// Tabelas
// ====================================================================
function renderTable(b) {
  const wrap = document.createElement('div'); wrap.className = 'tbl-wrap';
  const rows = b.rows; const cols = rows[0].length;
  wrap.innerHTML = `<div class="tbl-scroll"><table class="tbl ${b.header ? 'hdr' : ''}"><tbody>${rows.map((r, ri) => `<tr>${r.map((c, ci) =>
    `<td><div class="cell" contenteditable="${S.marker ? 'false' : 'true'}" spellcheck="true" data-r="${ri}" data-c="${ci}">${esc(c)}</div></td>`).join('')}</tr>`).join('')}</tbody></table>` +
    `<button class="tbl-add col" title="Adicionar coluna">${ic('plus', 14)}</button></div>` +
    `<button class="tbl-add row" title="Adicionar linha">${ic('plus', 14)}</button>`;
  const p = P();
  const focusCell = (r, c) => { S.focusCell = [b.id, r, c]; renderPage(); };
  wrap.querySelector('.tbl-add.col').onclick = () => { rows.forEach((r) => r.push('')); touch(p); focusCell(0, cols); };
  wrap.querySelector('.tbl-add.row').onclick = () => { rows.push(Array.from({ length: cols }, () => '')); touch(p); focusCell(rows.length - 1, 0); };
  wrap.querySelectorAll('.cell').forEach((cell) => {
    const r = +cell.dataset.r; const c = +cell.dataset.c;
    cell.addEventListener('input', () => { rows[r][c] = readText(cell).replace(/\n/g, ' '); touch(p); });
    cell.addEventListener('focus', () => { if (S.sel.size) { S.sel.clear(); refreshSelectionClasses(); } });
    cell.addEventListener('keydown', (e) => {
      const last = r === rows.length - 1 && c === cols - 1;
      if (e.key === 'Tab') {
        e.preventDefault();
        if (e.shiftKey) { if (c > 0) focusCellEl(b.id, r, c - 1); else if (r > 0) focusCellEl(b.id, r - 1, cols - 1); return; }
        if (last) { rows.push(Array.from({ length: cols }, () => '')); touch(p); focusCell(r + 1, 0); } else if (c < cols - 1) focusCellEl(b.id, r, c + 1); else focusCellEl(b.id, r + 1, 0);
        return;
      }
      if (e.key === 'Enter') {
        e.preventDefault();
        if (e.ctrlKey || e.metaKey) { const i = bIndex(b.id); const nb = newBlock({ indent: b.indent }); p.blocks.splice(i + 1, 0, nb); touch(p); S.focusAfter = [nb.id, 0]; renderPage(); return; }
        if (r === rows.length - 1) { rows.push(Array.from({ length: cols }, () => '')); touch(p); focusCell(r + 1, c); } else focusCellEl(b.id, r + 1, c);
        return;
      }
      if (e.key === 'ArrowUp' && r > 0) { e.preventDefault(); focusCellEl(b.id, r - 1, c); return; }
      if (e.key === 'ArrowDown' && r < rows.length - 1) { e.preventDefault(); focusCellEl(b.id, r + 1, c); return; }
      if (e.key === 'Escape') { e.preventDefault(); e.stopPropagation(); cell.blur(); S.sel = new Set([b.id]); refreshSelectionClasses(); }
    });
    cell.addEventListener('paste', (e) => {
      e.preventDefault();
      const txt = (e.clipboardData.getData('text/plain') || '').replace(/\r/g, '').replace(/\n$/, '');
      if (!txt.includes('\t') && !txt.includes('\n')) { document.execCommand('insertText', false, txt); return; }
      // colar várias células (do Excel / Planilhas Google)
      const grid = txt.split('\n').map((l) => l.split('\t'));
      grid.forEach((line, i) => line.forEach((v, j) => {
        while (rows.length <= r + i) rows.push(Array.from({ length: rows[0].length }, () => ''));
        while (rows[0].length <= c + j) rows.forEach((row) => row.push(''));
        rows[r + i][c + j] = v.trim();
      }));
      touch(p); focusCell(r, c);
    });
    cell.addEventListener('contextmenu', (e) => { e.preventDefault(); tableMenu(b.id, r, c, { left: e.clientX, top: e.clientY, bottom: e.clientY }); });
  });
  return wrap;
}
function focusCellEl(id, r, c) {
  const el = document.querySelector(`.block[data-id="${id}"] .cell[data-r="${r}"][data-c="${c}"]`);
  if (!el) return;
  el.focus(); const rg = document.createRange(); rg.selectNodeContents(el); rg.collapse(false); const s = getSelection(); s.removeAllRanges(); s.addRange(rg);
}
function tableMenu(id, r, c, rect) {
  const b = blk(id); if (!b) return; const rows = b.rows; const p = P();
  const done = (fr = r, fc = c) => { touch(p); S.focusCell = [id, Math.max(0, Math.min(fr, rows.length - 1)), Math.max(0, Math.min(fc, rows[0].length - 1))]; renderPage(); };
  popup('<div class="lbl">Tabela</div>' +
    mi('ra', 'arrow-up-to-line', 'Inserir linha acima') + mi('rb', 'arrow-down-to-line', 'Inserir linha abaixo') +
    mi('cl', 'arrow-left-to-line', 'Inserir coluna à esquerda') + mi('cr', 'arrow-right-to-line', 'Inserir coluna à direita') +
    mi('hd', 'heading', b.header ? 'Primeira linha comum' : 'Primeira linha como cabeçalho') + '<div class="sep"></div>' +
    mi('dr', 'trash-2', 'Excluir linha', '', 'danger') + mi('dc', 'trash-2', 'Excluir coluna', '', 'danger') + mi('dt', 'trash-2', 'Excluir tabela', '', 'danger'), rect, (m) => items(m, {
    ra: () => { rows.splice(r, 0, rows[0].map(() => '')); done(r, c); },
    rb: () => { rows.splice(r + 1, 0, rows[0].map(() => '')); done(r + 1, c); },
    cl: () => { rows.forEach((row) => row.splice(c, 0, '')); done(r, c); },
    cr: () => { rows.forEach((row) => row.splice(c + 1, 0, '')); done(r, c + 1); },
    hd: () => { b.header = !b.header; done(); },
    dr: () => { if (rows.length > 1) { rows.splice(r, 1); done(r - 1, c); } else deleteBlock(id); },
    dc: () => { if (rows[0].length > 1) { rows.forEach((row) => row.splice(c, 1)); done(r, c - 1); } else deleteBlock(id); },
    dt: () => deleteBlock(id),
  }));
}

function coverStyle(p) {
  if (p.coverUrl) {
    if (isHex(p.coverUrl)) return `background:${p.coverUrl}`;
    return `background-image:url("${p.coverUrl.replace(/"/g, '%22')}");background-size:cover;background-position:center ${p.coverY ?? 50}%`;
  }
  return 'background:' + COVERS[((p.cover % COVERS.length) + COVERS.length) % COVERS.length];
}
const hasCover = (p) => !!p.coverUrl || p.cover >= 0;

function renderHome(pg) {
  const h = document.createElement('div'); h.className = 'home';
  const hr = new Date().getHours();
  h.innerHTML = `<h1>${hr < 12 ? 'Bom dia' : hr < 18 ? 'Boa tarde' : 'Boa noite'}</h1>`;
  const sec = (title, icon, list) => {
    if (!list.length) return;
    h.insertAdjacentHTML('beforeend', `<h3>${ic(icon, 14)} ${title}</h3>`);
    const cards = document.createElement('div'); cards.className = 'cards';
    list.forEach((p) => {
      const c = document.createElement('div'); c.className = 'card';
      c.innerHTML = `<div class="cv" style="${hasCover(p) ? coverStyle(p) : ''}"></div><div class="ci">${pageIcon(p, 26)}</div><div class="ct">${esc(titleOf(p))}</div>`;
      c.onclick = () => openPage(p.id); cards.appendChild(c);
    });
    h.appendChild(cards);
  };
  sec('Visitados recentemente', 'clock', S.recents.map((id) => S.pages[id]).filter((p) => p && !p.trashed));
  sec('Favoritos', 'star', Object.values(S.pages).filter((p) => p.favorite && !p.trashed));
  sec('Todas as páginas', 'files', childrenOf(null));
  const b = document.createElement('button'); b.className = 'lbtn'; b.style.marginTop = '24px'; b.innerHTML = `${ic('plus', 15)} Nova página`;
  b.onclick = () => createPage(null); h.appendChild(b);
  pg.appendChild(h);
}

function renderPage() {
  const sc = $('#scroller'); const keep = sc.scrollTop;
  const pg = $('#page'); pg.innerHTML = '';
  document.body.classList.toggle('marker-mode', S.marker);
  const p = P();
  if (S.view.home || !p || p.trashed) { if (!S.view.home) S.view = { home: true }; renderHome(pg); return; }
  hist(p); // guarda o estado inicial para o desfazer
  if (hasCover(p)) {
    const cv = document.createElement('div'); cv.className = 'cover'; cv.setAttribute('style', coverStyle(p));
    cv.innerHTML = `<div class="cover-btns"><button data-ch>${ic('image', 14)} Trocar capa</button>${p.coverUrl && !isHex(p.coverUrl) ? `<button data-rp>${ic('move-vertical', 14)} Reposicionar</button>` : ''}</div>`;
    cv.querySelector('[data-ch]').onclick = (e) => { e.stopPropagation(); coverPicker(e.currentTarget.getBoundingClientRect()); };
    const rp = cv.querySelector('[data-rp]'); if (rp) rp.onclick = (e) => { e.stopPropagation(); repositionCover(cv, p); };
    pg.appendChild(cv);
  }
  const docEl = document.createElement('div'); docEl.className = 'doc' + (hasCover(p) ? ' has-cover' : '');
  if (p.icon) {
    const ic2 = document.createElement('div'); ic2.className = 'page-icon'; ic2.innerHTML = pageIcon(p, 72);
    ic2.onclick = (e) => iconPicker(e.currentTarget.getBoundingClientRect(), (x) => { p.icon = x; touch(p); renderAll(); }, { allowRemove: true });
    docEl.appendChild(ic2);
  } else docEl.insertAdjacentHTML('beforeend', '<div class="no-icon-top"></div>');
  const hb = document.createElement('div'); hb.className = 'head-btns';
  if (!p.icon) { const b = document.createElement('button'); b.innerHTML = `${ic('smile-plus', 15)} Adicionar ícone`; b.onclick = (e) => iconPicker(e.currentTarget.getBoundingClientRect(), (x) => { p.icon = x; touch(p); renderAll(); }, { allowRemove: true }); hb.appendChild(b); }
  if (!hasCover(p)) { const b = document.createElement('button'); b.innerHTML = `${ic('image', 15)} Adicionar capa`; b.onclick = (e) => coverPicker(e.currentTarget.getBoundingClientRect()); hb.appendChild(b); }
  docEl.appendChild(hb);
  const t = document.createElement('div'); t.className = 'title'; t.textContent = p.title;
  t.contentEditable = S.marker ? 'false' : 'true';
  if (PAGE_FONTS[p.font]?.[1]) t.style.fontFamily = PAGE_FONTS[p.font][1];
  t.oninput = () => { p.title = t.textContent.replace(/\n/g, ''); if (!p.title) t.innerHTML = ''; touch(p); renderSidebar(); updateCrumbs(); };
  t.onkeydown = (e) => {
    if (e.key === 'Enter' || e.key === 'ArrowDown') {
      e.preventDefault();
      const first = p.blocks.find((b) => hasText(b.type));
      if (first) focusBlock(first.id, 0); else insertAfter(null, newBlock());
    }
  };
  t.onpaste = (e) => { e.preventDefault(); document.execCommand('insertText', false, (e.clipboardData.getData('text/plain') || '').replace(/\s*\n\s*/g, ' ')); };
  docEl.appendChild(t);
  const vis = computeVisible(p.blocks); const nums = numbers(vis);
  const list = document.createElement('div'); list.className = 'blocks';
  vis.forEach((b) => list.appendChild(renderBlock(b, nums[b.id])));
  docEl.appendChild(list);
  const end = document.createElement('div'); end.className = 'add-end';
  end.onclick = () => {
    if (S.marker || marquee.moved) return;
    const last = p.blocks[p.blocks.length - 1];
    if (last && last.type === 'TEXT' && !last.text) focusBlock(last.id, 0); else insertAfter(last ? last.id : null, newBlock());
  };
  docEl.appendChild(end);
  pg.appendChild(docEl);
  sc.scrollTop = keep;
  if (S.focusAfter) { const [id, off] = S.focusAfter; S.focusAfter = null; focusBlock(id, off); }
  if (S.focusCell) { const [id, r, c] = S.focusCell; S.focusCell = null; focusCellEl(id, r, c); }
  updateUndoButtons();
}
function refreshSelectionClasses() {
  document.querySelectorAll('#page .block').forEach((el) => el.classList.toggle('selected', S.sel.has(el.dataset.id)));
}
function updateCrumbs() {
  const c = $('#topbar .crumbs'); if (!c || !P()) return;
  const as = c.querySelectorAll('a span'); const cr = crumbs(P().id);
  as.forEach((a, i) => { if (cr[i]) a.textContent = titleOf(cr[i]); });
}

// ====================================================================
// Edição de texto
// ====================================================================
let composing = false;
const MD_BLOCK = [['#### ', 'H3'], ['### ', 'H3'], ['## ', 'H2'], ['# ', 'H1'], ['- ', 'BULLET'], ['* ', 'BULLET'], ['+ ', 'BULLET'], ['1. ', 'NUMBERED'], ['1) ', 'NUMBERED'],
  ['[] ', 'TODO'], ['[ ] ', 'TODO'], ['[x] ', 'TODO'], ['> ', 'TOGGLE'], ['" ', 'QUOTE'], ['| ', 'QUOTE'], ['``` ', 'CODE'], ['$$ ', 'MATH']];
const MD_INLINE = [
  [/\*\*([^*]+)\*\*$/, 'BOLD', 2], [/__([^_]+)__$/, 'BOLD', 2], [/~~([^~]+)~~$/, 'STRIKE', 2], [/==([^=]+)==$/, 'HIGHLIGHT', 2],
  [/(?:^|[^*])\*([^*\s][^*]*?)\*$/, 'ITALIC', 1], [/(?:^|[^_\w])_([^_\s][^_]*?)_$/, 'ITALIC', 1], [/`([^`]+)`$/, 'CODE', 1],
];

function refreshText(el, b, caret) {
  el.innerHTML = blockHTMLInner(b);
  if (caret != null && document.activeElement === el) setSel(el, Math.min(caret, b.text.length));
}
function wireText(el, id) {
  el.addEventListener('compositionstart', () => { composing = true; });
  el.addEventListener('compositionend', () => { composing = false; onInput(el, id); });
  el.addEventListener('input', () => { if (!composing) onInput(el, id); });
  el.addEventListener('keydown', (e) => onKey(e, el, id));
  el.addEventListener('paste', (e) => onPaste(e, el, id));
  el.addEventListener('focus', () => { if (S.sel.size) { S.sel.clear(); refreshSelectionClasses(); } });
  el.addEventListener('blur', () => { setTimeout(() => { if (S.slash && S.slash.blockId === id && !document.activeElement?.closest?.('#slash')) closeSlash(); }, 150); });
  el.addEventListener('click', (e) => {
    const mm = e.target.closest('.mk-math');
    if (mm && !S.marker) { e.preventDefault(); openInlineMathEditor(id, +mm.dataset.pos, mm.getBoundingClientRect()); }
  });
}
function onInput(el, id) {
  const b = blk(id); if (!b) return;
  const nt = readText(el);
  const s = selIn(el); const caret = s ? s[0] : nt.length;
  if (b.type === 'TEXT') {
    for (const [pre, type] of MD_BLOCK) {
      if (nt.startsWith(pre) && caret === pre.length && !b.text.startsWith(pre)) {
        setText(b, nt); setText(b, nt.slice(pre.length));
        if (type === 'MATH') { convert(id, 'MATH'); return; }
        b.type = type; if (pre === '[x] ') b.checked = true;
        touch(P()); S.focusAfter = [id, 0]; renderPage(); return;
      }
    }
    if (nt === '---' && b.text === '--') { b.type = 'DIVIDER'; b.text = ''; b.marks = []; insertAfter(id, newBlock()); return; }
  }
  setText(b, nt);
  // atalhos na linha: **negrito**, *itálico*, `código`, ~~tachado~~, ==marca==, $$equação$$
  if (b.type !== 'CODE' && s && s[0] === s[1]) {
    const before = nt.slice(0, caret);
    const mm = before.match(/\$\$([^$]+)\$\$$/);
    if (mm) {
      const start = caret - mm[0].length;
      setText(b, nt.slice(0, start) + OBJ + nt.slice(caret));
      b.marks = [...b.marks.filter((m) => !(m.t === 'MATH' && m.s === start)), { t: 'MATH', s: start, e: start + 1, c: 0, v: mm[1].trim() }];
      touch(P()); refreshText(el, b, start + 1); closeSlash(); return;
    }
    for (const [re, t, n] of MD_INLINE) {
      const m = before.match(re);
      if (!m) continue;
      const inner = m[1]; const full = inner.length + n * 2;
      const start = caret - full;
      if (start < 0) continue;
      setText(b, nt.slice(0, start) + inner + nt.slice(caret));
      b.marks = t === 'HIGHLIGHT' ? M.paint(b.marks, t, start, start + inner.length, currentMarker()) : M.normalize([...M.remove(b.marks, start, start + inner.length, (x) => x.t === t), { t, s: start, e: start + inner.length, c: 0 }]);
      touch(P()); refreshText(el, b, start + inner.length); return;
    }
  }
  touch(P());
  if (!nt) el.innerHTML = '';
  else if (b.marks.length || el.querySelector('span,div,b,i,u,font,br')) refreshText(el, b, caret);
  // menu "/"
  if (b.type !== 'CODE' && caret > 0) {
    const si = nt.lastIndexOf('/', caret - 1);
    const q = si >= 0 ? nt.slice(si + 1, caret) : '';
    if (si >= 0 && (si === 0 || /\s/.test(nt[si - 1])) && q.length <= 24 && !/\s/.test(q)) { openSlash(id, si, q); return; }
  }
  if (S.slash && S.slash.blockId === id) closeSlash();
}
function insertAtCaret(el, b, str) {
  const sel = selIn(el) || [b.text.length, b.text.length];
  setText(b, b.text.slice(0, sel[0]) + str + b.text.slice(sel[1]));
  touch(P()); refreshText(el, b, sel[0] + str.length);
}
function onKey(e, el, id) {
  const b = blk(id); if (!b) return;
  const ctrl = e.ctrlKey || e.metaKey;
  if (S.slash && S.slash.blockId === id) {
    const opts = slashOptions();
    if (e.key === 'ArrowDown') { e.preventDefault(); S.slash.index = (S.slash.index + 1) % Math.max(1, opts.length); drawSlash(); return; }
    if (e.key === 'ArrowUp') { e.preventDefault(); S.slash.index = (S.slash.index - 1 + opts.length) % Math.max(1, opts.length); drawSlash(); return; }
    if (e.key === 'Enter' || e.key === 'Tab') { e.preventDefault(); if (opts[S.slash.index]) applySlash(opts[S.slash.index][0]); else closeSlash(); return; }
    if (e.key === 'Escape') { e.preventDefault(); closeSlash(); return; }
  }
  const sel = selIn(el) || [0, 0];
  if (e.key === 'Enter' && ctrl) {
    e.preventDefault();
    if (b.type === 'TODO') { b.checked = !b.checked; touch(P()); S.focusAfter = [id, sel[0]]; renderPage(); }
    else if (b.type === 'TOGGLE') { b.collapsed = !b.collapsed; touch(P()); S.focusAfter = [id, sel[0]]; renderPage(); }
    else if (b.type === 'CODE') splitAt(id, b.text.length, b.text.length);
    return;
  }
  if (e.key === 'Enter' && (e.shiftKey || b.type === 'CODE')) { e.preventDefault(); insertAtCaret(el, b, '\n'); return; }
  if (e.key === 'Enter') { e.preventDefault(); splitAt(id, sel[0], sel[1]); return; }
  if (e.key === 'Backspace' && sel[0] === 0 && sel[1] === 0) { e.preventDefault(); backspaceAtStart(id); return; }
  if (e.key === 'Delete' && sel[0] === b.text.length && sel[1] === sel[0]) { e.preventDefault(); mergeNext(id); return; }
  if (e.key === 'Tab' && b.type === 'CODE' && !e.shiftKey) { e.preventDefault(); insertAtCaret(el, b, '  '); return; }
  if (e.key === 'Tab') { e.preventDefault(); indentBlock(id, e.shiftKey ? -1 : 1); return; }
  if (e.key === 'Escape') { e.preventDefault(); e.stopPropagation(); el.blur(); S.sel = new Set([id]); S.selAnchor = id; refreshSelectionClasses(); return; }
  if (ctrl && (e.key === 'a' || e.key === 'A') && sel[0] === 0 && sel[1] === b.text.length && b.text.length) {
    e.preventDefault(); e.stopPropagation(); el.blur(); S.sel = new Set(P().blocks.map((x) => x.id)); refreshSelectionClasses(); return;
  }
  if (e.key === 'ArrowUp' && ctrl && e.shiftKey) { e.preventDefault(); moveBlock(id, -1); return; }
  if (e.key === 'ArrowDown' && ctrl && e.shiftKey) { e.preventDefault(); moveBlock(id, 1); return; }
  if (e.key === 'ArrowUp' && !e.shiftKey && !ctrl && caretOnFirstLine(el)) { e.preventDefault(); moveFocus(id, -1, 'end'); return; }
  if (e.key === 'ArrowDown' && !e.shiftKey && !ctrl && caretOnLastLine(el)) { e.preventDefault(); moveFocus(id, 1, 'start'); return; }
  if (e.key === 'ArrowLeft' && !e.shiftKey && sel[0] === 0 && sel[1] === 0) { e.preventDefault(); moveFocus(id, -1, 'end'); return; }
  if (e.key === 'ArrowRight' && !e.shiftKey && sel[0] === b.text.length && sel[1] === sel[0]) { e.preventDefault(); moveFocus(id, 1, 'start'); return; }
  if (ctrl && e.altKey && /^[0-9]$/.test(e.key)) {
    e.preventDefault();
    const map = { 0: 'TEXT', 1: 'H1', 2: 'H2', 3: 'H3', 4: 'TODO', 5: 'BULLET', 6: 'NUMBERED', 7: 'TOGGLE', 8: 'CODE', 9: 'PAGE' };
    convert(id, map[e.key]); return;
  }
  const k = e.key.toLowerCase();
  if (ctrl && !e.shiftKey && !e.altKey && k === 'b') { e.preventDefault(); fmt('BOLD'); return; }
  if (ctrl && !e.shiftKey && !e.altKey && k === 'i') { e.preventDefault(); fmt('ITALIC'); return; }
  if (ctrl && !e.shiftKey && !e.altKey && k === 'u') { e.preventDefault(); fmt('UNDERLINE'); return; }
  if (ctrl && !e.shiftKey && !e.altKey && k === 'e') { e.preventDefault(); fmt('CODE'); return; }
  if (ctrl && e.shiftKey && (k === 's' || k === 'x')) { e.preventDefault(); fmt('STRIKE'); return; }
  if (ctrl && e.shiftKey && k === 'e') { e.preventDefault(); selectionToMath(); return; }
  if (ctrl && e.shiftKey && k === 'h') { e.preventDefault(); paintSel('HIGHLIGHT', currentMarker()); return; }
  if (ctrl && !e.shiftKey && k === 'd') { e.preventDefault(); duplicateBlocks([id]); return; }
}
function lineRects(el) {
  const s = getSelection(); if (!s.rangeCount) return null;
  const r = s.getRangeAt(0).cloneRange(); r.collapse(true);
  let rect = r.getClientRects()[0];
  if (!rect) { const sp = document.createElement('span'); sp.textContent = '\u200b'; r.insertNode(sp); rect = sp.getBoundingClientRect(); sp.remove(); el.normalize(); }
  return { caret: rect, box: el.getBoundingClientRect() };
}
function caretOnFirstLine(el) { const r = lineRects(el); if (!r) return true; const lh = parseFloat(getComputedStyle(el).lineHeight) || 24; return r.caret.top - r.box.top < lh * 0.8; }
function caretOnLastLine(el) { const r = lineRects(el); if (!r) return true; const lh = parseFloat(getComputedStyle(el).lineHeight) || 24; return r.box.bottom - r.caret.bottom < lh * 0.8; }
function moveFocus(id, dir, where) {
  const vis = computeVisible(P().blocks).filter((b) => hasText(b.type));
  const i = vis.findIndex((b) => b.id === id); const t = vis[i + dir];
  if (!t) { if (dir < 0) focusTitle(); return; }
  focusBlock(t.id, where === 'end' ? t.text.length : 0);
}

// formatação da seleção atual (ou do bloco inteiro)
function currentSel() {
  const sel = getSelection(); if (!sel.rangeCount) return null;
  const node = sel.anchorNode; const el = node && (node.nodeType === 1 ? node : node.parentElement)?.closest('.text');
  if (!el || !el.closest('.block')) return null;
  const id = el.closest('.block').dataset.id; const r = selIn(el);
  return { id, el, s: r ? r[0] : 0, e: r ? r[1] : 0 };
}
let lastSel = null;
function fmt(t) {
  const c = currentSel() || lastSel; if (!c) return; const b = blk(c.id); if (!b) return;
  const [s, e] = c.e > c.s ? [c.s, c.e] : [0, b.text.length];
  b.marks = M.toggle(b.marks, t, s, e); touch(P()); refreshText(c.el, b, null); c.el.focus(); setSel(c.el, c.s, c.e); updateFmtBar();
}
function paintSel(t, color) {
  const c = currentSel() || lastSel; if (!c) return; const b = blk(c.id); if (!b) return;
  const [s, e] = c.e > c.s ? [c.s, c.e] : [0, b.text.length];
  b.marks = M.paint(b.marks, t, s, e, color); touch(P()); refreshText(c.el, b, null); c.el.focus(); setSel(c.el, c.s, c.e);
}

// ====================================================================
// Colar texto formatado (Markdown ou HTML)
// ====================================================================
function parseInline(src) {
  let text = ''; const marks = [];
  const re = /(`[^`\n]+`)|(\$\$[^$\n]+\$\$)|(\$[^\s$][^$\n]*?\$)|(\*\*[^\n]+?\*\*)|(__[^_\n]+__)|(~~[^~\n]+~~)|(==[^=\n]+==)|(\*[^*\s][^*\n]*?\*)|((?<![\w])_[^_\s][^_\n]*?_(?![\w]))|(\[[^\]\n]+\]\([^)\s]+\))|(<(u|ins|b|strong|i|em|s|del|strike|mark|code)>([\s\S]*?)<\/\12>)|(<br\s*\/?>)/gi;
  let last = 0; let m;
  while ((m = re.exec(src))) {
    text += src.slice(last, m.index); last = m.index + m[0].length;
    const tok = m[0]; const s = text.length;
    const add = (inner, t, extra) => { const st = text.length; const r = parseInline(inner); text += r.text; r.marks.forEach((x) => marks.push({ ...x, s: x.s + st, e: x.e + st })); marks.push({ t, s: st, e: text.length, c: 0, ...extra }); };
    if (m[1]) { text += tok.slice(1, -1); marks.push({ t: 'CODE', s, e: text.length, c: 0 }); }
    else if (m[2]) { text += OBJ; marks.push({ t: 'MATH', s, e: s + 1, c: 0, v: tok.slice(2, -2).trim() }); }
    else if (m[3]) { text += OBJ; marks.push({ t: 'MATH', s, e: s + 1, c: 0, v: tok.slice(1, -1).trim() }); }
    else if (m[4] || m[5]) add(tok.slice(2, -2), 'BOLD');
    else if (m[6]) add(tok.slice(2, -2), 'STRIKE');
    else if (m[7]) add(tok.slice(2, -2), 'HIGHLIGHT');
    else if (m[8] || m[9]) add(tok.slice(1, -1), 'ITALIC');
    else if (m[10]) { const lt = tok.slice(1, tok.indexOf('](')); add(lt, 'UNDERLINE'); }
    else if (m[11]) { const tg = m[12].toLowerCase(); add(m[13], { u: 'UNDERLINE', ins: 'UNDERLINE', b: 'BOLD', strong: 'BOLD', i: 'ITALIC', em: 'ITALIC', s: 'STRIKE', del: 'STRIKE', strike: 'STRIKE', mark: 'HIGHLIGHT', code: 'CODE' }[tg]); }
    else if (m[14]) text += '\n';
  }
  text += src.slice(last);
  return { text, marks: M.normalize(marks.filter((x) => x.e > x.s)) };
}
const stripMd = (x) => x.replace(/<\/?(u|ins|b|strong|i|em|s|del|strike|mark|code)>/gi, '').replace(/\*\*|__|~~|==/g, '').trim();
function looksLikeMarkdown(t) {
  if (/<(u|b|strong|i|em|mark)>[^<\n]+<\/\1>/i.test(t)) return true;
  if (/(^|\n)\s*\|.*\|\s*\n\s*\|[\s:|-]+\|/.test(t)) return true;
  return /(^|\n)\s{0,3}(#{1,6}\s|[-*+]\s+\S|\d+[.)]\s+\S|>\s?\S|```|\$\$|-\s\[[ xX]\]|---\s*(\n|$))/.test(t) || /\*\*[^*\n]+\*\*/.test(t);
}
function parseMarkdown(src) {
  const lines = src.replace(/\r/g, '').replace(/\t/g, '    ').split('\n');
  const out = []; let i = 0;
  const indentOf = (s) => Math.floor((s.match(/^ */)[0].length) / 2);
  while (i < lines.length) {
    const raw = lines[i]; const line = raw.trim(); const ind = Math.min(indentOf(raw), 8);
    if (!line) { i++; continue; }
    let m;
    if (line.startsWith('```')) {
      const body = []; i++;
      while (i < lines.length && !lines[i].trim().startsWith('```')) body.push(lines[i++]);
      i++; out.push(newBlock({ type: 'CODE', text: body.join('\n') })); continue;
    }
    if (line === '$$' || (line.startsWith('$$') && !line.slice(2).includes('$$'))) {
      const body = [line.slice(2)]; i++;
      while (i < lines.length && !lines[i].includes('$$')) body.push(lines[i++]);
      if (i < lines.length) body.push(lines[i].replace('$$', ''));
      i++; out.push(newBlock({ type: 'MATH', text: body.join('\n').trim() })); continue;
    }
    if (/^\$\$[^$]+\$\$$/.test(line)) { out.push(newBlock({ type: 'MATH', text: line.slice(2, -2).trim() })); i++; continue; }
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(line)) { out.push(newBlock({ type: 'DIVIDER' })); i++; continue; }
    let type = 'TEXT'; let body = line; let checked = false;
    if ((m = line.match(/^(#{1,6})\s+(.*)$/))) { type = m[1].length === 1 ? 'H1' : m[1].length === 2 ? 'H2' : 'H3'; body = m[2].replace(/\s+#+\s*$/, ''); }
    else if ((m = line.match(/^[-*+]\s+\[([ xX])\]\s*(.*)$/)) || (m = line.match(/^\[([ xX]?)\]\s+(.*)$/))) { type = 'TODO'; checked = /x/i.test(m[1]); body = m[2]; }
    else if ((m = line.match(/^[-*+•]\s+(.*)$/))) { type = 'BULLET'; body = m[1]; }
    else if ((m = line.match(/^\d+[.)]\s+(.*)$/))) { type = 'NUMBERED'; body = m[1]; }
    else if ((m = line.match(/^>\s?(.*)$/))) {
      const q = [m[1]]; i++;
      while (i < lines.length && /^\s*>/.test(lines[i])) q.push(lines[i++].trim().replace(/^>\s?/, ''));
      const r = parseInline(q.join('\n'));
      out.push(newBlock({ type: 'QUOTE', text: r.text, marks: r.marks })); continue;
    }
    if (type === 'TEXT' && /^\|.*\|\s*$/.test(line)) {
      const tl = [];
      while (i < lines.length && /^\s*\|.*\|\s*$/.test(lines[i])) tl.push(lines[i++].trim());
      const isSep = (l) => /^\|[\s:|-]+\|$/.test(l);
      const header = tl.length > 1 && isSep(tl[1]);
      const rows = tl.filter((l) => !isSep(l)).map((l) => l.slice(1, -1).split('|').map(stripMd));
      const w = Math.max(...rows.map((r) => r.length)); rows.forEach((r) => { while (r.length < w) r.push(''); });
      out.push(newBlock({ type: 'TABLE', rows, header }));
      continue;
    }
    const media = mediaFromText(body);
    if (type === 'TEXT' && media) { out.push(newBlock(media)); i++; continue; }
    const r = parseInline(body);
    // título todo em negrito: o próprio título já é negrito
    if (/^H[123]$/.test(type)) r.marks = r.marks.filter((x) => !(x.t === 'BOLD' && x.s === 0 && x.e >= r.text.length));
    out.push(newBlock({ type, text: r.text, marks: r.marks, checked, indent: type === 'TEXT' ? 0 : ind }));
    i++;
  }
  return out;
}
function parseHTML(html) {
  const docu = new DOMParser().parseFromString(html, 'text/html');
  const out = [];
  const inlineOf = (node) => {
    let text = ''; const marks = [];
    const walk = (n, active) => {
      if (n.nodeType === 3) { const t = n.data.replace(/\s+/g, ' '); const s = text.length; text += t; active.forEach((a) => marks.push({ ...a, s, e: text.length })); return; }
      if (n.nodeType !== 1) return;
      const tag = n.tagName;
      if (tag === 'BR') { text += '\n'; return; }
      if (n.classList && (n.classList.contains('katex') || tag === 'MATH')) {
        const ann = n.querySelector('annotation[encoding="application/x-tex"]');
        if (ann) { const s = text.length; text += OBJ; marks.push({ t: 'MATH', s, e: s + 1, c: 0, v: ann.textContent.trim() }); return; }
      }
      if (n.classList && n.classList.contains('katex-html')) return;
      const st = n.getAttribute('style') || '';
      const act = [...active];
      if (tag === 'B' || tag === 'STRONG' || /font-weight:\s*(bold|[6-9]00)/.test(st)) act.push({ t: 'BOLD', c: 0 });
      if (tag === 'I' || tag === 'EM' || /font-style:\s*italic/.test(st)) act.push({ t: 'ITALIC', c: 0 });
      if (tag === 'U' || tag === 'A' || /text-decoration[^;]*underline/.test(st)) act.push({ t: 'UNDERLINE', c: 0 });
      if (tag === 'S' || tag === 'DEL' || tag === 'STRIKE' || /line-through/.test(st)) act.push({ t: 'STRIKE', c: 0 });
      if (tag === 'CODE' || tag === 'KBD') act.push({ t: 'CODE', c: 0 });
      if (tag === 'MARK') act.push({ t: 'HIGHLIGHT', c: 0 });
      n.childNodes.forEach((c) => walk(c, act));
    };
    walk(node, []);
    const lead = text.length - text.trimStart().length;
    const t2 = text.trim();
    return { text: t2, marks: M.normalize(marks.map((x) => ({ ...x, s: x.s - lead, e: x.e - lead }))).map((x) => ({ ...x, s: Math.max(0, x.s), e: Math.min(t2.length, x.e) })).filter((x) => x.e > x.s) };
  };
  const BLOCK = /^(P|DIV|H[1-6]|UL|OL|LI|BLOCKQUOTE|PRE|HR|TABLE|TR|SECTION|ARTICLE|HEADER|FOOTER|MAIN|FIGURE)$/;
  const walkBlocks = (node, depth, listType) => {
    for (const n of node.childNodes) {
      if (n.nodeType === 3) { if (n.data.trim()) { const r = parseInline(n.data.trim()); out.push(newBlock({ text: r.text, marks: r.marks })); } continue; }
      if (n.nodeType !== 1) continue;
      const tag = n.tagName;
      if (/^(SCRIPT|STYLE|META|LINK|TITLE)$/.test(tag)) continue;
      if (tag === 'HR') { out.push(newBlock({ type: 'DIVIDER' })); continue; }
      if (tag === 'PRE') { out.push(newBlock({ type: 'CODE', text: n.textContent.replace(/\n$/, '') })); continue; }
      if (n.classList.contains('katex-display')) { const ann = n.querySelector('annotation[encoding="application/x-tex"]'); if (ann) { out.push(newBlock({ type: 'MATH', text: ann.textContent.trim() })); continue; } }
      if (/^H[1-6]$/.test(tag)) { const r = inlineOf(n); if (r.text) out.push(newBlock({ type: tag === 'H1' ? 'H1' : tag === 'H2' ? 'H2' : 'H3', text: r.text, marks: r.marks })); continue; }
      if (tag === 'UL' || tag === 'OL') { walkBlocks(n, listType ? depth + 1 : depth, tag); continue; }
      if (tag === 'LI') {
        const clone = n.cloneNode(true); clone.querySelectorAll('ul,ol').forEach((x) => x.remove());
        const cb = clone.querySelector('input[type=checkbox]');
        const r = inlineOf(clone);
        out.push(newBlock({ type: cb ? 'TODO' : listType === 'OL' ? 'NUMBERED' : 'BULLET', checked: !!(cb && cb.checked), text: r.text, marks: r.marks, indent: Math.min(depth, 8) }));
        n.querySelectorAll(':scope > ul, :scope > ol').forEach((sub) => walkBlocks(sub, depth + 1, sub.tagName));
        continue;
      }
      if (tag === 'BLOCKQUOTE') { const r = inlineOf(n); if (r.text) out.push(newBlock({ type: 'QUOTE', text: r.text, marks: r.marks })); continue; }
      if (tag === 'TABLE') {
        const rows = [...n.querySelectorAll('tr')].map((tr) => [...tr.children].map((c) => c.textContent.replace(/\s+/g, ' ').trim())).filter((r) => r.some(Boolean));
        if (rows.length) {
          const w = Math.max(...rows.map((r) => r.length)); rows.forEach((r) => { while (r.length < w) r.push(''); });
          out.push(newBlock({ type: 'TABLE', rows, header: !!n.querySelector('th') }));
        }
        continue;
      }
      const hasBlockKids = [...n.children].some((c) => BLOCK.test(c.tagName));
      if (hasBlockKids) { walkBlocks(n, depth, listType); continue; }
      const r = inlineOf(n);
      if (r.text) r.text.split('\n').forEach((ln, k, arr) => { if (arr.length === 1) out.push(newBlock({ text: r.text, marks: r.marks })); else if (ln.trim()) out.push(newBlock({ text: ln.trim() })); });
    }
  };
  walkBlocks(docu.body, 0, null);
  return out;
}
function onPaste(e, el, id) {
  e.preventDefault();
  const b = blk(id);
  const plain = (e.clipboardData.getData('text/plain') || '').replace(/\r/g, '');
  const html = e.clipboardData.getData('text/html') || '';
  if (b.type === 'CODE') { insertAtCaret(el, b, plain); return; }
  const files = [...(e.clipboardData.files || [])];
  if (!plain.trim() && files.length && files[0].type.startsWith('image/')) {
    imageFileToDataURL(files[0], 1400, 1400, false).then((d) => {
      const nb = newBlock({ type: 'IMAGE', text: d, indent: b.indent });
      const p = P();
      if (!b.text.trim() && hasText(b.type)) Object.assign(b, { type: 'IMAGE', text: d, marks: [] }); else p.blocks.splice(bIndex(id) + 1, 0, nb);
      touch(p); renderPage(); toast('Imagem colada');
    }).catch(() => toast('Não foi possível ler a imagem'));
    return;
  }
  let blocks = null;
  const media = mediaFromText(plain);
  if (media) blocks = [newBlock(media)];
  else if (plain && looksLikeMarkdown(plain)) blocks = parseMarkdown(plain);
  else if (html && /<(h[1-6]|li|pre|blockquote|hr|table|strong|b|em|i|mark|code|p)[\s>]/i.test(html) && !/^\s*<meta[^>]*>\s*<span[^>]*>[^<]*<\/span>\s*$/i.test(html)) blocks = parseHTML(html);
  if (!blocks) {
    if (!plain) return;
    if (!plain.includes('\n')) { const r = parseInline(plain); pasteInline(el, b, r.text, r.marks); return; }
    blocks = plain.split('\n').filter((l) => l.trim()).map((l) => { const r = parseInline(l); return newBlock({ text: r.text, marks: r.marks }); });
  }
  if (!blocks.length) return;
  if (blocks.length === 1 && blocks[0].type === 'TEXT') { pasteInline(el, b, blocks[0].text, blocks[0].marks); return; }
  const sel = selIn(el) || [b.text.length, b.text.length];
  const p = P();
  const tailText = b.text.slice(sel[1]); const tailMarks = M.slice(b.marks, sel[1], b.text.length);
  const headText = b.text.slice(0, sel[0]); const headMarks = M.slice(b.marks, 0, sel[0]);
  let insertAt = bIndex(id);
  const pastedCount = blocks.length;
  if (!headText.trim() && !tailText.trim() && isMedia(blocks[0].type)) {
    const f = blocks.shift();
    b.type = f.type; b.text = f.text; b.marks = [];
    if (!blocks.length) { const nb = newBlock({ indent: b.indent }); p.blocks.splice(insertAt + 1, 0, nb); S.focusAfter = [nb.id, 0]; touch(p); renderPage(); return; }
  } else if (!headText.trim() && hasText(blocks[0].type)) {
    const f = blocks.shift();
    b.type = f.type; b.text = f.text; b.marks = f.marks; b.checked = f.checked; b.indent = Math.max(b.indent, f.indent);
  } else if (hasText(blocks[0].type) && blocks[0].type === 'TEXT') {
    const f = blocks.shift();
    b.text = headText + f.text; b.marks = M.normalize([...headMarks, ...M.shift(f.marks, headText.length)]);
  } else { b.text = headText; b.marks = headMarks; }
  const base = b.indent;
  blocks.forEach((nb) => { nb.indent = Math.min(nb.indent + (nb.type === 'TEXT' ? 0 : base), 8); });
  p.blocks.splice(insertAt + 1, 0, ...blocks);
  let last = blocks.length ? blocks[blocks.length - 1] : b;
  if (tailText) {
    if (hasText(last.type)) { const at = last.text.length; last.text += tailText; last.marks = M.normalize([...last.marks, ...M.shift(tailMarks, at)]); S.focusAfter = [last.id, at]; }
    else { const nb = newBlock({ text: tailText, marks: tailMarks }); p.blocks.splice(bIndex(last.id) + 1, 0, nb); last = nb; S.focusAfter = [nb.id, 0]; }
  } else if (hasText(last.type)) S.focusAfter = [last.id, last.text.length];
  touch(p); renderPage();
  toast(`${pastedCount} blocos colados com formatação`);
}
function pasteInline(el, b, text, marks) {
  const sel = selIn(el) || [b.text.length, b.text.length];
  const nt = b.text.slice(0, sel[0]) + text + b.text.slice(sel[1]);
  setText(b, nt);
  b.marks = M.normalize([...b.marks, ...M.shift(marks, sel[0])]);
  touch(P()); refreshText(el, b, sel[0] + text.length);
}

// ====================================================================
// Equações: editores
// ====================================================================
function mathPopup(rect, initial, multi, onChange, onDone, onRemove) {
  const m = popup(`<div class="mathbox">
    ${multi ? '<textarea class="field mono" rows="3" spellcheck="false"></textarea>' : '<input class="field mono" spellcheck="false">'}
    <div class="mprev"></div>
    <div class="mrow"><span class="sub">${ic('info', 13)} LaTeX (KaTeX) • ${multi ? 'Ctrl+Enter' : 'Enter'} conclui</span>
    ${onRemove ? `<button class="lbtn danger sm" data-rm>${ic('trash-2', 14)}</button>` : ''}<button class="primary sm" data-ok>Concluído</button></div></div>`, rect, (box) => {
    const inp = box.querySelector('.field'); const prev = box.querySelector('.mprev');
    inp.value = initial || '';
    const upd = () => { prev.innerHTML = inp.value.trim() ? tex(inp.value, true) : `<span class="sub">Digite a fórmula, ex.: \\frac{a}{b}, x^2, \\sqrt{x}</span>`; onChange(inp.value); };
    inp.oninput = upd; upd();
    const finish = () => { closePopup(); onDone(inp.value); };
    inp.onkeydown = (e) => { if (e.key === 'Enter' && (!multi || e.ctrlKey || e.metaKey)) { e.preventDefault(); finish(); } if (e.key === 'Escape') { e.preventDefault(); finish(); } };
    box.querySelector('[data-ok]').onclick = finish;
    const rm = box.querySelector('[data-rm]'); if (rm) rm.onclick = () => { closePopup(); onRemove(); };
    setTimeout(() => { inp.focus(); inp.select(); }, 0);
  }, { onClose: () => {} });
  return m;
}
function openEquationBlock(id) {
  const b = blk(id); const el = document.querySelector(`.block[data-id="${id}"] .eq`); if (!b || !el) return;
  const r = el.getBoundingClientRect();
  mathPopup({ left: r.left, top: r.top, bottom: r.bottom }, b.text, true,
    (v) => { el.innerHTML = v.trim() ? tex(v, true) : `${ic('sigma', 18)} Adicionar uma equação`; el.classList.toggle('empty', !v.trim()); },
    (v) => { b.text = v.trim(); touch(P()); renderPage(); },
    () => deleteBlock(id));
}
function openInlineMathEditor(id, pos, rect) {
  const b = blk(id); if (!b) return;
  const mk = b.marks.find((m) => m.t === 'MATH' && m.s === pos); if (!mk) return;
  mathPopup(rect, mk.v || '', false,
    (v) => { const el = textEl(id); const span = el && el.querySelector(`.mk-math[data-pos="${pos}"]`); if (span) span.innerHTML = tex(v, false); },
    (v) => { if (!v.trim()) { setText(b, b.text.slice(0, pos) + b.text.slice(pos + 1)); } else mk.v = v.trim(); touch(P()); S.focusAfter = [id, Math.min(pos + 1, b.text.length)]; renderPage(); },
    () => { setText(b, b.text.slice(0, pos) + b.text.slice(pos + 1)); touch(P()); S.focusAfter = [id, pos]; renderPage(); });
}
function insertInlineMath(id, srcText = '', s = null, e = null) {
  const b = blk(id); if (!b) return;
  const el = textEl(id);
  if (s == null) { const sel = el && selIn(el); s = sel ? sel[0] : b.text.length; e = sel ? sel[1] : s; }
  setText(b, b.text.slice(0, s) + OBJ + b.text.slice(e));
  b.marks = [...M.remove(b.marks, s, s + 1, (m) => m.t === 'MATH'), { t: 'MATH', s, e: s + 1, c: 0, v: srcText }];
  touch(P()); renderPage();
  const span = textEl(id)?.querySelector(`.mk-math[data-pos="${s}"]`);
  if (span) openInlineMathEditor(id, s, span.getBoundingClientRect());
}
function selectionToMath() {
  const c = currentSel() || lastSel; if (!c) return; const b = blk(c.id);
  insertInlineMath(c.id, b.text.slice(c.s, c.e).replace(new RegExp(OBJ, 'g'), ''), c.s, c.e);
}

// ====================================================================
// Menu "/"
// ====================================================================
function slashOptions() {
  const q = norm(S.slash?.query || '');
  const all = [...TYPE_ORDER.map((t) => [t, TYPES[t][0], TYPES[t][2], TYPES[t][3]]), ...SLASH_EXTRA];
  return all.filter(([, label, , kw]) => !q || norm(label).includes(q) || kw.split(' ').some((k) => k.startsWith(q)));
}
function openSlash(blockId, start, query) {
  const keep = S.slash && S.slash.blockId === blockId && S.slash.start === start;
  S.slash = { blockId, start, query, index: keep ? S.slash.index : 0 };
  drawSlash();
}
function closeSlash() { S.slash = null; const m = $('#slash'); if (m) m.remove(); }
function drawSlash() {
  let m = $('#slash');
  if (!m) { m = document.createElement('div'); m.id = 'slash'; m.className = 'menu'; $('#floating').appendChild(m); m.onmousedown = (e) => e.preventDefault(); }
  const opts = slashOptions();
  if (S.slash.index >= opts.length) S.slash.index = 0;
  m.innerHTML = '<div class="lbl">Blocos</div>' + (opts.length ? opts.map(([t, label, icon], i) =>
    `<div class="it ${i === S.slash.index ? 'act' : ''}" data-t="${t}"><span class="ib">${ic(icon, 18)}</span><div>${label}</div></div>`).join('') : '<div class="it">Nenhum resultado</div>');
  m.querySelectorAll('.it[data-t]').forEach((it) => { it.onclick = () => applySlash(it.dataset.t); });
  const act = m.querySelector('.it.act'); if (act) act.scrollIntoView({ block: 'nearest' });
  const sel = getSelection(); let rect = null;
  if (sel.rangeCount) rect = sel.getRangeAt(0).getBoundingClientRect();
  if (!rect || (!rect.width && !rect.height && !rect.top)) { const el = textEl(S.slash.blockId); rect = el ? el.getBoundingClientRect() : { left: 300, bottom: 200, top: 200 }; }
  placeMenu(m, rect);
}
function applySlash(type) {
  const st = S.slash; if (!st) return; const b = blk(st.blockId); if (!b) return closeSlash();
  const end = Math.min(st.start + 1 + st.query.length, b.text.length);
  setText(b, b.text.slice(0, st.start) + b.text.slice(end));
  closeSlash(); touch(P());
  if (type === 'INLINE_MATH') { insertInlineMath(b.id, '', st.start, st.start); return; }
  if (!b.text) convert(b.id, type); else insertTypeAfter(b.id, type);
}

// ====================================================================
// Barra de formatação ao selecionar texto
// ====================================================================
function updateFmtBar() {
  const old = $('#fmtbar');
  if (S.marker) { if (old) old.remove(); return; }
  const sel = getSelection(); const c = currentSel();
  if (!c || sel.isCollapsed || c.e <= c.s) { if (old && !old.matches(':hover')) old.remove(); return; }
  lastSel = c;
  let bar = old;
  if (!bar) {
    bar = document.createElement('div'); bar.id = 'fmtbar'; bar.className = 'fmtbar';
    bar.innerHTML = `<button data-t="1" title="Transformar em">${ic('type', 15)} ${ic('chevron-down', 12)}</button><span class="vs"></span>` +
      `<button data-f="BOLD" title="Negrito (Ctrl+B)">${ic('bold', 16)}</button><button data-f="ITALIC" title="Itálico (Ctrl+I)">${ic('italic', 16)}</button>` +
      `<button data-f="UNDERLINE" title="Sublinhado (Ctrl+U)">${ic('underline', 16)}</button><button data-f="STRIKE" title="Tachado (Ctrl+Shift+S)">${ic('strikethrough', 16)}</button>` +
      `<button data-f="CODE" title="Código (Ctrl+E)">${ic('code', 16)}</button><button data-m="1" title="Equação (Ctrl+Shift+E)">${ic('radical', 16)}</button><span class="vs"></span>` +
      `<button data-h="1" title="Marcar (Ctrl+Shift+H)">${ic('highlighter', 16)}<span class="dot" style="background:${currentMarkerCss()}"></span></button>` +
      `<button data-c="1" title="Cores">${ic('baseline', 16)} ${ic('chevron-down', 12)}</button>`;
    bar.onmousedown = (e) => e.preventDefault();
    bar.querySelectorAll('[data-f]').forEach((x) => { x.onclick = () => fmt(x.dataset.f); });
    bar.querySelector('[data-m]').onclick = () => { bar.remove(); selectionToMath(); };
    bar.querySelector('[data-h]').onclick = () => paintSel('HIGHLIGHT', currentMarker());
    bar.querySelector('[data-c]').onclick = (e) => colorMenu(e.currentTarget.getBoundingClientRect(), 'text');
    bar.querySelector('[data-t]').onclick = (e) => { const cc = currentSel() || lastSel; if (cc) typeMenu(e.currentTarget.getBoundingClientRect(), (t) => convert(cc.id, t)); };
    $('#floating').appendChild(bar);
  }
  const r = sel.getRangeAt(0).getBoundingClientRect();
  bar.style.left = Math.max(8, Math.min(r.left, innerWidth - bar.offsetWidth - 8)) + 'px';
  bar.style.top = Math.max(8, r.top - 44) + 'px';
}
document.addEventListener('selectionchange', () => requestAnimationFrame(updateFmtBar));

// ====================================================================
// Menus e janelas flutuantes
// ====================================================================
function placeMenu(m, rect) {
  m.style.left = '0px'; m.style.top = '0px';
  const w = m.offsetWidth; const h = m.offsetHeight;
  let x = rect.left; let y = (rect.bottom ?? rect.top) + 4;
  if (x + w > innerWidth - 8) x = innerWidth - w - 8;
  if (y + h > innerHeight - 8) y = Math.max(8, (rect.top ?? y) - h - 4);
  m.style.left = Math.max(8, x) + 'px'; m.style.top = y + 'px';
}
let popupClose = null;
function popup(html, rect, setup, opts = {}) {
  closePopup();
  const m = document.createElement('div'); m.className = 'menu' + (opts.wide ? ' wide' : ''); m.id = 'popup'; m.innerHTML = html;
  $('#floating').appendChild(m);
  setup && setup(m);
  placeMenu(m, rect);
  const away = (e) => { if (!m.contains(e.target) && !e.target.closest('#colorpick')) closePopup(); };
  setTimeout(() => document.addEventListener('mousedown', away), 0);
  popupClose = () => { document.removeEventListener('mousedown', away); m.remove(); popupClose = null; opts.onClose && opts.onClose(); };
  return m;
}
function closePopup() { if (popupClose) popupClose(); }
function items(m, handlers) { m.querySelectorAll('[data-a]').forEach((it) => { it.onclick = () => { closePopup(); handlers[it.dataset.a](); }; }); }
const mi = (a, icon, label, extra = '', cls = '') => `<div class="it ${cls}" data-a="${a}">${ic(icon, 16)}<span>${label}</span>${extra ? `<span class="sub" style="margin-left:auto">${extra}</span>` : ''}</div>`;

function typeMenu(rect, onPick) {
  popup('<div class="lbl">Transformar em</div>' + TYPE_ORDER.map((t) => `<div class="it" data-a="${t}"><span class="ib">${ic(TYPES[t][2], 16)}</span>${TYPES[t][0]}</div>`).join(''), rect, (m) => {
    const h = {}; TYPE_ORDER.forEach((t) => { h[t] = () => onPick(t); }); items(m, h);
  });
}
function targetIds(id) { return S.sel.size && S.sel.has(id) ? orderedIds([...S.sel]) : [id]; }
function blockMenu(id, rect) {
  const b = blk(id); if (!b) return;
  const ids = targetIds(id); const many = ids.length > 1;
  popup(`<div class="lbl">${many ? ids.length + ' blocos selecionados' : TYPES[b.type][0]}</div>` +
    mi('turn', 'repeat', 'Transformar em…') + mi('color', 'palette', 'Cor e fundo…') +
    mi('dup', 'copy', 'Duplicar', 'Ctrl+D') + mi('up', 'arrow-up', 'Mover para cima', 'Ctrl+Shift+↑') + mi('down', 'arrow-down', 'Mover para baixo', 'Ctrl+Shift+↓') +
    mi('in', 'indent-increase', 'Recuar', 'Tab') + mi('out', 'indent-decrease', 'Avançar', 'Shift+Tab') +
    mi('clr', 'eraser', 'Remover marcações') + mi('copy', 'clipboard-copy', 'Copiar como Markdown') +
    '<div class="sep"></div>' + mi('del', 'trash-2', 'Excluir', 'Del', 'danger'), rect, (m) => items(m, {
    turn: () => typeMenu(rect, (t) => { ids.forEach((x) => { const bb = blk(x); if (bb && (hasText(bb.type) || bb.type === 'MATH')) convert(x, t); }); }),
    color: () => blockColorMenu(rect, ids),
    dup: () => duplicateBlocks(ids),
    up: () => moveBlock(id, -1), down: () => moveBlock(id, 1),
    in: () => { indentBlocks(ids, 1); renderPage(); }, out: () => { indentBlocks(ids, -1); renderPage(); },
    clr: () => { ids.forEach((x) => { const bb = blk(x); if (bb) bb.marks = bb.marks.filter((mk) => mk.t !== 'HIGHLIGHT'); }); touch(P()); renderPage(); },
    copy: () => { navigator.clipboard.writeText(blocksToMarkdown(ids.map(blk))); toast('Copiado como Markdown'); },
    del: () => deleteBlocks(ids),
  }));
}

// ---------- seletores de cor ----------
function swatchRow(list, attr) { return `<div class="swatches">${list.map(([val, css, title, txt]) => `<button class="swb" data-${attr}="${esc(val)}" title="${esc(title)}" style="${css}">${txt || ''}</button>`).join('')}</div>`; }
function paletteRow(attr, kind) {
  const pal = prefs.palette || [];
  return `<div class="lbl">Minha paleta</div><div class="swatches">${pal.map((h) => `<button class="swb" data-${attr}="${h}" title="${h}" style="${kind === 'text' ? `color:${h}` : `background:${h}`}">${kind === 'text' ? 'A' : ''}</button>`).join('')}` +
    `<button class="swb add" data-addpal="1" title="Adicionar cor à paleta">${ic('plus', 14)}</button></div>`;
}
function pickColor(initial, cb) {
  const inp = document.createElement('input'); inp.type = 'color'; inp.id = 'colorpick'; inp.value = isHex(initial) ? initial : '#2383e2';
  inp.style.cssText = 'position:fixed;left:-100px;top:0;opacity:0';
  document.body.appendChild(inp);
  inp.onchange = () => { cb(inp.value); inp.remove(); };
  inp.onblur = () => setTimeout(() => inp.remove(), 300);
  inp.click();
}
function addToPalette(hex) {
  if (!isHex(hex)) return;
  const pal = prefs.palette || [];
  if (!pal.includes(hex.toLowerCase())) { pal.push(hex.toLowerCase()); setPref('palette', pal); pushPalette(); }
}
function wireAddPal(m, reopen) { const a = m.querySelector('[data-addpal]'); if (a) a.onclick = () => pickColor('', (h) => { addToPalette(h); reopen(); }); }
function colorMenu(rect, mode) {
  const c = currentSel() || lastSel;
  const restore = () => { if (c && c.el.isConnected) { c.el.focus(); setSel(c.el, c.s, c.e); } };
  popup('<div class="lbl">Cor do texto</div>' +
    swatchRow([['', `color:var(--text)`, 'Padrão', 'A'], ...NAMED.map((n, i) => [String(i), `color:${n[2]}`, n[1], 'A'])], 'tc') +
    '<div class="lbl">Marca-texto</div>' +
    swatchRow([['', '', 'Nenhum', ic('ban', 14)], ...HL.map((h, i) => [String(i), `background:${dark() ? h[1] + '6B' : h[1]}`, h[0], ''])], 'hc') +
    paletteRow('pc', 'bg') +
    '<div class="sub" style="padding:2px 8px 6px">Cores da paleta: clique = marca-texto • Shift+clique = cor do texto</div>', rect, (m) => {
    m.onmousedown = (e) => { if (!e.target.closest('input')) e.preventDefault(); };
    m.querySelectorAll('[data-tc]').forEach((x) => { x.onclick = () => { restore(); paintSel('COLOR', x.dataset.tc === '' ? null : { c: +x.dataset.tc }); closePopup(); }; });
    m.querySelectorAll('[data-hc]').forEach((x) => { x.onclick = () => { restore(); paintSel('HIGHLIGHT', x.dataset.hc === '' ? null : { c: +x.dataset.hc }); closePopup(); }; });
    m.querySelectorAll('[data-pc]').forEach((x) => { x.onclick = (e) => { restore(); paintSel(e.shiftKey ? 'COLOR' : 'HIGHLIGHT', { c: 0, h: x.dataset.pc }); closePopup(); }; });
    wireAddPal(m, () => colorMenu(rect, mode));
  });
}
function blockColorMenu(rect, ids) {
  const apply = (field, val) => { ids.forEach((x) => { const b = blk(x); if (b) b[field] = val; }); touch(P()); renderPage(); };
  popup('<div class="lbl">Cor do texto do bloco</div>' +
    swatchRow([['', 'color:var(--text)', 'Padrão', 'A'], ...NAMED.map((n) => [n[0], `color:${n[2]}`, n[1], 'A'])], 'bc') +
    '<div class="lbl">Fundo do bloco</div>' +
    swatchRow([['', '', 'Sem fundo', ic('ban', 14)], ...NAMED.map((n) => [n[0], `background:${dark() ? n[4] : n[3]}`, n[1], ''])], 'bb') +
    paletteRow('pb', 'bg') + '<div class="sub" style="padding:2px 8px 6px">Paleta: clique = fundo • Shift+clique = cor do texto</div>', rect, (m) => {
    m.querySelectorAll('[data-bc]').forEach((x) => { x.onclick = () => { closePopup(); apply('color', x.dataset.bc); }; });
    m.querySelectorAll('[data-bb]').forEach((x) => { x.onclick = () => { closePopup(); apply('bg', x.dataset.bb); }; });
    m.querySelectorAll('[data-pb]').forEach((x) => { x.onclick = (e) => { closePopup(); apply(e.shiftKey ? 'color' : 'bg', x.dataset.pb); }; });
    wireAddPal(m, () => blockColorMenu(rect, ids));
  });
}

// ---------- ícone e capa ----------
async function imageFileToDataURL(file, maxW, maxH, square) {
  const url = URL.createObjectURL(file);
  try {
    const img = await new Promise((res, rej) => { const im = new Image(); im.onload = () => res(im); im.onerror = rej; im.src = url; });
    let w = img.naturalWidth; let h = img.naturalHeight; let sx = 0; let sy = 0; let sw = w; let sh = h;
    if (square) { const s = Math.min(w, h); sx = (w - s) / 2; sy = (h - s) / 2; sw = sh = s; w = h = Math.min(s, maxW); }
    else { const k = Math.min(1, maxW / w, maxH / h); w = Math.round(w * k); h = Math.round(h * k); }
    const cv = document.createElement('canvas'); cv.width = w; cv.height = h;
    cv.getContext('2d').drawImage(img, sx, sy, sw, sh, 0, 0, w, h);
    let q = 0.82; let out = cv.toDataURL(square ? 'image/png' : 'image/jpeg', q);
    while (!square && out.length > 600000 && q > 0.4) { q -= 0.1; out = cv.toDataURL('image/jpeg', q); }
    if (square && out.length > 120000) out = cv.toDataURL('image/jpeg', 0.85);
    return out;
  } finally { URL.revokeObjectURL(url); }
}
function chooseFile(cb) { const f = document.createElement('input'); f.type = 'file'; f.accept = 'image/*'; f.onchange = () => f.files[0] && cb(f.files[0]); f.click(); }
function tabsHTML(tabs, active) { return `<div class="tabs">${tabs.map(([k, l]) => `<button class="tab ${k === active ? 'on' : ''}" data-tab="${k}">${l}</button>`).join('')}</div>`; }

function iconPicker(rect, onPick, opts = {}) {
  let tab = 'icons'; let color = prefs.iconColor || ''; let q = '';
  const draw = () => popup(tabsHTML([['icons', 'Ícones'], ['link', 'Link'], ['upload', 'Enviar imagem']], tab) +
    (opts.allowRemove ? `<button class="lbtn sm rm-ic" data-rm>${ic('trash-2', 13)} Remover</button>` : '') + '<div class="tabbody"></div>', rect, (m) => {
    m.querySelectorAll('[data-tab]').forEach((t) => { t.onclick = () => { tab = t.dataset.tab; draw(); }; });
    const rm = m.querySelector('[data-rm]'); if (rm) rm.onclick = () => { closePopup(); onPick(''); };
    const body = m.querySelector('.tabbody');
    if (tab === 'icons') {
      const colors = ['', ...NAMED.map((n) => n[2]), ...(prefs.palette || [])];
      body.innerHTML = `<input class="field sm" placeholder="Buscar ícone (em inglês: star, book, car…)" value="${esc(q)}">` +
        `<div class="swatches small">${colors.map((c) => `<button class="swb ${c === color ? 'on' : ''}" data-col="${c}" style="${c ? `background:${c}` : ''}" title="${c || 'Padrão'}"></button>`).join('')}</div><div class="grid"></div>`;
      const grid = body.querySelector('.grid'); const inp = body.querySelector('input');
      const fill = () => {
        const nq = q.trim().toLowerCase().replace(/\s+/g, '-');
        const names = nq ? Object.keys(icons).map((k) => k.replace(/([a-z0-9])([A-Z])/g, '$1-$2').replace(/([a-zA-Z])([0-9])/g, '$1-$2').toLowerCase()).filter((n) => n.includes(nq)).slice(0, 160)
          : ICON_SET.filter(hasIcon);
        grid.innerHTML = names.map((n) => `<button data-ic="${n}" title="${n}">${ic(n, 20, color)}</button>`).join('') || '<div class="sub">Nada encontrado</div>';
        grid.querySelectorAll('[data-ic]').forEach((b) => { b.onclick = () => { closePopup(); onPick('i:' + b.dataset.ic + (color ? '|' + color : '')); }; });
      };
      inp.oninput = () => { q = inp.value; fill(); };
      body.querySelectorAll('[data-col]').forEach((b) => { b.onclick = () => { color = b.dataset.col; setPref('iconColor', color); body.querySelectorAll('[data-col]').forEach((x) => x.classList.toggle('on', x === b)); fill(); }; });
      fill(); setTimeout(() => inp.focus(), 0);
    } else if (tab === 'link') {
      body.innerHTML = `<input class="field" placeholder="Cole o link da imagem (https://…)"><button class="primary" style="margin-top:8px;width:100%">Aplicar</button><div class="sub" style="margin-top:6px">Funciona com PNG, JPG, GIF e SVG da internet.</div>`;
      const inp = body.querySelector('input');
      const go = () => { const v = inp.value.trim(); if (/^https?:\/\//.test(v)) { closePopup(); onPick(v); } else toast('Cole um link começando com https://'); };
      body.querySelector('button').onclick = go; inp.onkeydown = (e) => { if (e.key === 'Enter') go(); };
      setTimeout(() => inp.focus(), 0);
    } else {
      body.innerHTML = `<button class="lbtn" style="width:100%;height:60px">${ic('upload', 18)} Escolher imagem do computador</button><div class="sub" style="margin-top:6px">A imagem é reduzida para 128×128 e vai junto com a página.</div>`;
      body.querySelector('button').onclick = () => chooseFile(async (f) => { try { const d = await imageFileToDataURL(f, 128, 128, true); closePopup(); onPick(d); } catch (e) { toast('Não foi possível ler a imagem'); } });
    }
  }, { wide: true });
  draw();
}
function coverPicker(rect) {
  const p = P(); let tab = 'gallery';
  const set = (patch) => { Object.assign(p, patch); touch(p); renderPage(); renderSidebar(); };
  const draw = () => popup(tabsHTML([['gallery', 'Galeria'], ['link', 'Link'], ['upload', 'Enviar imagem']], tab) +
    (hasCover(p) ? `<button class="lbtn sm rm-ic" data-rm>${ic('trash-2', 13)} Remover</button>` : '') + '<div class="tabbody"></div>', rect, (m) => {
    m.querySelectorAll('[data-tab]').forEach((t) => { t.onclick = () => { tab = t.dataset.tab; draw(); }; });
    const rm = m.querySelector('[data-rm]'); if (rm) rm.onclick = () => { closePopup(); set({ cover: -1, coverUrl: '' }); };
    const body = m.querySelector('.tabbody');
    if (tab === 'gallery') {
      const solids = [...NAMED.map((n) => n[3]), ...(prefs.palette || [])];
      body.innerHTML = `<div class="lbl">Degradês</div><div class="covers">${COVERS.map((c, i) => `<button data-g="${i}" style="background:${c}"></button>`).join('')}</div>` +
        `<div class="lbl">Cores sólidas</div><div class="covers">${solids.map((c) => `<button data-s="${c}" style="background:${c}"></button>`).join('')}<button class="add" data-ns="1">${ic('plus', 16)}</button></div>`;
      body.querySelectorAll('[data-g]').forEach((b) => { b.onclick = () => { closePopup(); set({ cover: +b.dataset.g, coverUrl: '' }); }; });
      body.querySelectorAll('[data-s]').forEach((b) => { b.onclick = () => { closePopup(); set({ cover: Math.max(0, p.cover), coverUrl: b.dataset.s }); }; });
      body.querySelector('[data-ns]').onclick = () => pickColor('', (h) => { addToPalette(h); closePopup(); set({ cover: Math.max(0, p.cover), coverUrl: h }); });
    } else if (tab === 'link') {
      body.innerHTML = `<input class="field" placeholder="Cole o link da imagem (https://…)"><button class="primary" style="margin-top:8px;width:100%">Aplicar</button><div class="sub" style="margin-top:6px">Dica: imagens largas (1500×600 ou maiores) ficam melhores.</div>`;
      const inp = body.querySelector('input');
      const go = () => { const v = inp.value.trim(); if (/^https?:\/\//.test(v)) { closePopup(); set({ cover: Math.max(0, p.cover), coverUrl: v, coverY: 50 }); } else toast('Cole um link começando com https://'); };
      body.querySelector('button').onclick = go; inp.onkeydown = (e) => { if (e.key === 'Enter') go(); };
      setTimeout(() => inp.focus(), 0);
    } else {
      body.innerHTML = `<button class="lbtn" style="width:100%;height:60px">${ic('upload', 18)} Escolher imagem do computador</button><div class="sub" style="margin-top:6px">A imagem é comprimida para sincronizar rápido.</div>`;
      body.querySelector('button').onclick = () => chooseFile(async (f) => { try { const d = await imageFileToDataURL(f, 1600, 700, false); closePopup(); set({ cover: Math.max(0, p.cover), coverUrl: d, coverY: 50 }); } catch (e) { toast('Não foi possível ler a imagem'); } });
    }
  }, { wide: true });
  draw();
}
function repositionCover(cv, p) {
  cv.classList.add('repos');
  cv.querySelector('.cover-btns').innerHTML = `<button data-ok>${ic('check', 14)} Salvar posição</button>`;
  let y0 = 0; let p0 = p.coverY ?? 50; let dragging = false;
  const down = (e) => { if (e.target.closest('button')) return; dragging = true; y0 = e.clientY; p0 = p.coverY ?? 50; cv.setPointerCapture(e.pointerId); };
  const move = (e) => { if (!dragging) return; p.coverY = Math.max(0, Math.min(100, p0 - (e.clientY - y0) / 3)); cv.style.backgroundPosition = `center ${p.coverY}%`; };
  const up = () => { dragging = false; };
  cv.addEventListener('pointerdown', down); cv.addEventListener('pointermove', move); cv.addEventListener('pointerup', up);
  cv.querySelector('[data-ok]').onclick = (e) => { e.stopPropagation(); touch(p); renderPage(); };
}

function pageMenu(id, rect) {
  const p = S.pages[id];
  popup(mi('fav', 'star', p.favorite ? 'Remover dos favoritos' : 'Adicionar aos favoritos') + mi('sub', 'file-plus', 'Adicionar subpágina') +
    mi('ren', 'pencil', 'Renomear') + mi('dup', 'copy', 'Duplicar') + '<div class="sep"></div>' + mi('del', 'trash-2', 'Mover para a lixeira', '', 'danger'), rect, (m) => items(m, {
    fav: () => toggleFav(id), sub: () => { S.expanded[id] = true; createPage(id); },
    ren: () => { openPage(id); setTimeout(() => focusTitle(), 30); },
    dup: () => duplicatePage(id), del: () => trashPage(id),
  }));
}
function pageMoreMenu(rect) {
  const p = P();
  popup(mi('hl', 'highlighter', 'Ver marcações') + mi('font', 'type', 'Fonte da página: ' + (PAGE_FONTS[p.font] ? PAGE_FONTS[p.font][0] : 'Padrão')) +
    mi('cover', 'image', 'Capa…') + mi('icon', 'smile-plus', 'Ícone…') + mi('dup', 'copy', 'Duplicar página') +
    mi('md', 'download', 'Exportar como Markdown') + mi('copy', 'clipboard-copy', 'Copiar página como Markdown') +
    '<div class="sep"></div>' + mi('del', 'trash-2', 'Mover para a lixeira', '', 'danger'), rect, (m) => items(m, {
    hl: openHighlights,
    font: () => { p.font = (p.font + 1) % PAGE_FONTS.length; touch(p); renderPage(); },
    cover: () => coverPicker(rect),
    icon: () => iconPicker(rect, (x) => { p.icon = x; touch(p); renderAll(); }, { allowRemove: true }),
    dup: () => duplicatePage(p.id), md: () => exportMarkdown(p.id),
    copy: () => { navigator.clipboard.writeText(pageToMarkdown(p)); toast('Página copiada como Markdown'); },
    del: () => trashPage(p.id),
  }));
}
function profileMenu(rect, alignRight) {
  const r2 = alignRight ? { left: rect.right - 260, top: rect.top, bottom: rect.bottom } : rect;
  popup(`<div class="prof">${avatarHTML(36)}<div><div class="pn">${esc(S.user ? S.user.email : 'Sem conta')}</div><div class="sub">${esc(S.user ? (S.sync || 'Conectado') : 'Notas só neste computador')}</div></div></div><div class="sep"></div>` +
    mi('settings', 'settings', 'Ajustes', 'Ctrl+,') + mi('palette', 'palette', 'Minha paleta de cores') +
    (S.user ? mi('sync', 'refresh-cw', 'Sincronizar agora') : '') +
    mi('theme', dark() ? 'sun' : 'moon', dark() ? 'Tema claro' : 'Tema escuro', 'Ctrl+Shift+L') +
    mi('export', 'download', 'Exportar backup') + mi('import', 'upload', 'Importar backup') + '<div class="sep"></div>' +
    (S.user ? mi('out', 'log-out', 'Sair da conta', '', 'danger') : (auth ? mi('in', 'log-in', 'Entrar ou criar conta') : '')), r2, (m) => items(m, {
    settings: openSettings, palette: openPaletteManager,
    sync: () => { pushChanges(); toast('Sincronizando…'); },
    theme: () => { setPref('theme', dark() ? 1 : 2); applyTheme(); renderAll(); },
    export: exportBackup, import: importBackup,
    out: () => { if (confirm('Sair da conta? As notas continuam salvas na nuvem.')) doSignOut(); },
    in: showLogin,
  }));
}

// ====================================================================
// Seleção de vários blocos, seleção por área e arrastar
// ====================================================================
function selectRange(fromId, toId) {
  const vis = computeVisible(P().blocks);
  let a = vis.findIndex((b) => b.id === fromId); let z = vis.findIndex((b) => b.id === toId);
  if (a < 0) a = z; if (a > z) [a, z] = [z, a];
  S.sel = new Set(vis.slice(a, z + 1).map((b) => b.id));
  refreshSelectionClasses();
}
const marquee = { on: false, moved: false, x0: 0, y0: 0, el: null, scroll0: 0 };
document.addEventListener('pointerdown', (e) => {
  if (S.marker || e.button !== 0) return;
  const pageEl = $('#page');
  if (!pageEl.contains(e.target) || S.view.home) return;
  const blockEl = e.target.closest('.block');
  // Shift+clique: seleciona do bloco atual até o clicado
  if (blockEl && e.shiftKey && !e.target.closest('.gut')) {
    const ae = document.activeElement; const fromEl = ae && ae.closest && ae.closest('.block');
    const from = (fromEl && fromEl.dataset.id) || S.selAnchor || (S.sel.size ? [...S.sel][0] : null);
    if (from) { e.preventDefault(); ae && ae.blur && ae.blur(); S.selAnchor = from; selectRange(from, blockEl.dataset.id); return; }
  }
  if (e.target.closest('.text, .title, button, input, textarea, .gut, .cover, .page-icon, .head-btns, .eq, .pagelink, .check, .tog, .emo, a, .tbl-wrap, .media-wrap')) return;
  marquee.on = true; marquee.moved = false; marquee.x0 = e.clientX; marquee.y0 = e.clientY + $('#scroller').scrollTop;
});
document.addEventListener('pointermove', (e) => {
  if (!marquee.on) return;
  const sc = $('#scroller');
  const y0 = marquee.y0 - sc.scrollTop;
  if (!marquee.moved && Math.hypot(e.clientX - marquee.x0, e.clientY - y0) < 6) return;
  if (!marquee.moved) {
    marquee.moved = true; getSelection().removeAllRanges();
    if (document.activeElement && document.activeElement.blur) document.activeElement.blur();
    marquee.el = document.createElement('div'); marquee.el.className = 'marquee'; document.body.appendChild(marquee.el);
  }
  const x1 = Math.min(marquee.x0, e.clientX); const x2 = Math.max(marquee.x0, e.clientX);
  const y1 = Math.min(y0, e.clientY); const y2 = Math.max(y0, e.clientY);
  Object.assign(marquee.el.style, { left: x1 + 'px', top: y1 + 'px', width: (x2 - x1) + 'px', height: (y2 - y1) + 'px' });
  const sel = new Set();
  document.querySelectorAll('#page .block').forEach((b) => {
    const r = b.getBoundingClientRect();
    if (r.bottom > y1 && r.top < y2 && r.right > x1 && r.left < x2) sel.add(b.dataset.id);
  });
  S.sel = sel; refreshSelectionClasses();
  const sr = sc.getBoundingClientRect();
  if (e.clientY > sr.bottom - 40) sc.scrollTop += 12; else if (e.clientY < sr.top + 40) sc.scrollTop -= 12;
});
document.addEventListener('pointerup', () => {
  if (!marquee.on) return;
  marquee.on = false;
  if (marquee.el) { marquee.el.remove(); marquee.el = null; }
  if (!marquee.moved && S.sel.size) { S.sel.clear(); refreshSelectionClasses(); }
  setTimeout(() => { marquee.moved = false; }, 0);
});
document.addEventListener('mousedown', (e) => {
  if (S.sel.size && !e.shiftKey && !e.target.closest('#page .block.selected, #floating, #overlay, .gut') && !e.target.closest('#page')) { S.sel.clear(); refreshSelectionClasses(); }
});

// ---- arrastar blocos pelo ícone ⋮⋮ ----
const dnd = { on: false, moved: false, id: null, ids: [], x0: 0, y0: 0, ghost: null, line: null, before: undefined, raf: 0, y: 0 };
function gripDown(e, id) {
  if (e.button !== 0 || S.marker) return;
  e.preventDefault(); e.stopPropagation();
  Object.assign(dnd, { on: true, moved: false, id, x0: e.clientX, y0: e.clientY, y: e.clientY, before: undefined });
}
function dndStart() {
  dnd.moved = true; closePopup();
  if (document.activeElement && document.activeElement.blur) document.activeElement.blur();
  dnd.ids = S.sel.size && S.sel.has(dnd.id) ? orderedIds([...S.sel].flatMap((x) => withChildren(x))) : withChildren(dnd.id);
  dnd.ids = [...new Set(dnd.ids)];
  if (!S.sel.has(dnd.id)) { S.sel = new Set(dnd.ids); refreshSelectionClasses(); }
  dnd.ghost = document.createElement('div'); dnd.ghost.className = 'dnd-ghost';
  dnd.ids.slice(0, 6).forEach((id) => { const el = document.querySelector(`.block[data-id="${id}"]`); if (el) dnd.ghost.appendChild(el.cloneNode(true)); });
  document.body.appendChild(dnd.ghost);
  dnd.line = document.createElement('div'); dnd.line.className = 'dnd-line'; document.body.appendChild(dnd.line);
  document.body.classList.add('dragging');
  dnd.raf = requestAnimationFrame(dndScroll);
}
function dndTarget(x, y) {
  const els = [...document.querySelectorAll('#page .blocks > .block')].filter((el) => !dnd.ids.includes(el.dataset.id));
  for (const el of els) { const r = el.getBoundingClientRect(); if (y < r.top + r.height / 2) return { before: el.dataset.id, rect: r, top: true }; }
  const last = els[els.length - 1];
  return { before: null, rect: last ? last.getBoundingClientRect() : null, top: false };
}
function dndScroll() {
  if (!dnd.on) return;
  const sc = $('#scroller'); const r = sc.getBoundingClientRect();
  if (dnd.y < r.top + 60) sc.scrollTop -= Math.ceil((r.top + 60 - dnd.y) / 5);
  else if (dnd.y > r.bottom - 60) sc.scrollTop += Math.ceil((dnd.y - (r.bottom - 60)) / 5);
  dnd.raf = requestAnimationFrame(dndScroll);
}
document.addEventListener('pointermove', (e) => {
  if (!dnd.on) return;
  dnd.y = e.clientY;
  if (!dnd.moved) { if (Math.hypot(e.clientX - dnd.x0, e.clientY - dnd.y0) < 4) return; dndStart(); }
  dnd.ghost.style.transform = `translate(${e.clientX + 12}px, ${e.clientY - 10}px)`;
  const t = dndTarget(e.clientX, e.clientY); dnd.before = t.before;
  if (t.rect) {
    const doc2 = $('#page .doc').getBoundingClientRect();
    Object.assign(dnd.line.style, { left: doc2.left + 40 + 'px', width: (doc2.width - 80) + 'px', top: (t.top ? t.rect.top - 2 : t.rect.bottom + 1) + 'px' });
  }
});
document.addEventListener('pointerup', (e) => {
  if (!dnd.on) return;
  dnd.on = false; cancelAnimationFrame(dnd.raf);
  document.body.classList.remove('dragging');
  if (dnd.ghost) dnd.ghost.remove(); if (dnd.line) dnd.line.remove(); dnd.ghost = dnd.line = null;
  if (!dnd.moved) { const g = document.querySelector(`.block[data-id="${dnd.id}"] .g-grip`); blockMenu(dnd.id, g ? g.getBoundingClientRect() : { left: e.clientX, top: e.clientY, bottom: e.clientY }); return; }
  if (dnd.before !== undefined) { moveGroup(dnd.ids, dnd.before); renderPage(); }
});

// ---- teclado com blocos selecionados ----
function blocksToMarkdown(list) {
  let n = 0;
  return list.filter(Boolean).map((b) => {
    const pad = '  '.repeat(b.indent); n = b.type === 'NUMBERED' ? n + 1 : 0;
    const t = inlineToMarkdown(b);
    const L = {
      TEXT: t, H1: '# ' + t, H2: '## ' + t, H3: '### ' + t, BULLET: '- ' + t, NUMBERED: `${n}. ${t}`,
      TODO: (b.checked ? '- [x] ' : '- [ ] ') + t, TOGGLE: '- ' + t, QUOTE: '> ' + t, CALLOUT: '> ' + t,
      CODE: '```\n' + b.text + '\n```', MATH: '$$\n' + b.text + '\n$$', DIVIDER: '---', TABLE: tableToMarkdown(b), IMAGE: b.text.startsWith('data:') ? '![imagem](imagem enviada)' : `![](${b.text})`, VIDEO: b.text, PAGE: '[' + titleOf(S.pages[b.pageId]) + ']',
    }[b.type] ?? t;
    return pad + L;
  }).join('\n');
}
function tableToMarkdown(b) {
  const rows = b.rows || []; if (!rows.length) return '';
  const line = (r) => '| ' + r.map((c) => c.replace(/\|/g, '\\|')).join(' | ') + ' |';
  const out = [line(rows[0]), '| ' + rows[0].map(() => '---').join(' | ') + ' |', ...rows.slice(1).map(line)];
  return out.join('\n');
}
function inlineToMarkdown(b) {
  const text = b.text; if (!text) return '';
  const cuts = new Set([0, text.length]); b.marks.forEach((m) => { cuts.add(m.s); cuts.add(m.e); });
  const pts = [...cuts].sort((x, y) => x - y); let out = '';
  for (let i = 0; i < pts.length - 1; i++) {
    const a = pts[i]; const z = pts[i + 1]; if (z <= a) continue;
    const on = b.marks.filter((m) => m.s <= a && m.e >= z);
    const math = on.find((m) => m.t === 'MATH');
    if (math) { out += '$' + (math.v || '') + '$'; continue; }
    let seg = text.slice(a, z).replace(new RegExp(OBJ, 'g'), '');
    if (on.some((m) => m.t === 'CODE')) seg = '`' + seg + '`';
    if (on.some((m) => m.t === 'BOLD')) seg = '**' + seg + '**';
    if (on.some((m) => m.t === 'ITALIC')) seg = '*' + seg + '*';
    if (on.some((m) => m.t === 'STRIKE')) seg = '~~' + seg + '~~';
    if (on.some((m) => m.t === 'HIGHLIGHT')) seg = '==' + seg + '==';
    out += seg;
  }
  return out;
}
const pageToMarkdown = (p) => `# ${titleOf(p)}\n\n` + blocksToMarkdown(p.blocks);
document.addEventListener('copy', (e) => {
  const ae = document.activeElement;
  if (!S.sel.size || (ae && (ae.isContentEditable || /INPUT|TEXTAREA/.test(ae.tagName)))) return;
  e.preventDefault(); e.clipboardData.setData('text/plain', blocksToMarkdown(orderedIds([...S.sel]).map(blk)));
  toast(`${S.sel.size} blocos copiados`);
});
document.addEventListener('cut', (e) => {
  const ae = document.activeElement;
  if (!S.sel.size || (ae && (ae.isContentEditable || /INPUT|TEXTAREA/.test(ae.tagName)))) return;
  e.preventDefault(); e.clipboardData.setData('text/plain', blocksToMarkdown(orderedIds([...S.sel]).map(blk)));
  deleteBlocks([...S.sel]);
});
function onSelectionKeys(e) {
  if (!S.sel.size || !P() || S.view.home) return false;
  const ae = document.activeElement;
  if (ae && (ae.isContentEditable || /INPUT|TEXTAREA|SELECT/.test(ae.tagName))) return false;
  if (!$('#overlay').hidden || $('#popup')) return false;
  const ctrl = e.ctrlKey || e.metaKey; const ids = orderedIds([...S.sel]);
  const vis = computeVisible(P().blocks);
  if (e.key === 'Delete' || e.key === 'Backspace') { e.preventDefault(); deleteBlocks(ids); return true; }
  if (e.key === 'Escape') { S.sel.clear(); refreshSelectionClasses(); return true; }
  if (e.key === 'Tab') { e.preventDefault(); indentBlocks(ids, e.shiftKey ? -1 : 1); renderPage(); return true; }
  if (ctrl && e.key.toLowerCase() === 'd') { e.preventDefault(); duplicateBlocks(ids); return true; }
  if (ctrl && e.key.toLowerCase() === 'a') { e.preventDefault(); S.sel = new Set(P().blocks.map((b) => b.id)); refreshSelectionClasses(); return true; }
  if (ctrl && e.shiftKey && (e.key === 'ArrowUp' || e.key === 'ArrowDown')) { e.preventDefault(); moveBlock(ids[0], e.key === 'ArrowUp' ? -1 : 1); return true; }
  if (e.key === 'ArrowUp' || e.key === 'ArrowDown') {
    e.preventDefault();
    const idx = vis.map((b) => b.id);
    if (e.shiftKey) {
      const anchor = S.selAnchor && S.sel.has(S.selAnchor) ? S.selAnchor : ids[0];
      const focusEnd = idx.indexOf(anchor) <= idx.indexOf(ids[0]) ? ids[ids.length - 1] : ids[0];
      const j = Math.max(0, Math.min(idx.length - 1, idx.indexOf(focusEnd) + (e.key === 'ArrowUp' ? -1 : 1)));
      S.selAnchor = anchor; selectRange(anchor, idx[j]);
    } else {
      const j = e.key === 'ArrowUp' ? Math.max(0, idx.indexOf(ids[0]) - 1) : Math.min(idx.length - 1, idx.indexOf(ids[ids.length - 1]) + 1);
      S.sel = new Set([idx[j]]); S.selAnchor = idx[j]; refreshSelectionClasses();
      document.querySelector(`.block[data-id="${idx[j]}"]`)?.scrollIntoView({ block: 'nearest' });
    }
    return true;
  }
  if (e.key === 'Enter') {
    e.preventDefault(); const b = blk(ids[0]); S.sel.clear(); refreshSelectionClasses();
    if (b.type === 'MATH') openEquationBlock(b.id); else if (hasText(b.type)) focusBlock(b.id, b.text.length);
    return true;
  }
  return false;
}

// ====================================================================
// Marca-texto de arrastar (mouse, caneta ou toque)
// ====================================================================
function toggleMarker() {
  S.marker = !S.marker; S.sel.clear();
  if (S.marker) { closeSlash(); getSelection().removeAllRanges(); if (document.activeElement && document.activeElement.blur) document.activeElement.blur(); }
  renderAll();
}
function renderMarkerBar() {
  const bar = $('#markerbar'); bar.hidden = !S.marker;
  if (!S.marker) return;
  const cur = currentMarker();
  bar.innerHTML = `<span class="hint">${S.eraser ? 'Borracha: arraste sobre o que quer desmarcar' : 'Arraste sobre o texto para marcar • clique numa marcação para apagar'}</span>` +
    HL.map((h, i) => `<button class="sw-btn ${!S.eraser && !cur.h && cur.c === i ? 'sel' : ''}" data-i="${i}" title="${h[0]}" style="background:${h[1]}"></button>`).join('') +
    (prefs.palette || []).map((h) => `<button class="sw-btn ${!S.eraser && cur.h === h ? 'sel' : ''}" data-h="${h}" title="${h}" style="background:${h}"></button>`).join('') +
    `<button class="sw-btn add" data-add="1" title="Nova cor na paleta">${ic('plus', 14)}</button>` +
    `<button class="pill ${S.eraser ? 'sel' : ''}" data-er="1">${ic('eraser', 15)} Borracha</button><button class="primary" data-ok="1">Pronto</button>`;
  bar.querySelectorAll('[data-i]').forEach((b) => { b.onclick = () => { S.eraser = false; setPref('markerColor', +b.dataset.i); setPref('markerHex', ''); renderMarkerBar(); renderTop(); }; });
  bar.querySelectorAll('[data-h]').forEach((b) => { b.onclick = () => { S.eraser = false; setPref('markerHex', b.dataset.h); renderMarkerBar(); renderTop(); }; });
  bar.querySelector('[data-add]').onclick = () => pickColor('', (h) => { addToPalette(h); S.eraser = false; setPref('markerHex', h.toLowerCase()); renderMarkerBar(); renderTop(); });
  bar.querySelector('[data-er]').onclick = () => { S.eraser = !S.eraser; renderMarkerBar(); };
  bar.querySelector('[data-ok]').onclick = toggleMarker;
}
function hitTest(x, y) {
  const els = [...document.querySelectorAll('#page .block .text')];
  if (!els.length) return null;
  let best = null; let bestD = Infinity;
  for (const el of els) { const r = el.getBoundingClientRect(); const d = y < r.top ? r.top - y : y > r.bottom ? y - r.bottom : 0; if (d < bestD) { bestD = d; best = { el, r }; } }
  if (!best) return null;
  const { el, r } = best;
  const cx = Math.max(r.left + 1, Math.min(x, r.right - 1)); const cy = Math.max(r.top + 1, Math.min(y, r.bottom - 2));
  let off = 0;
  const range = document.caretRangeFromPoint ? document.caretRangeFromPoint(cx, cy) : null;
  if (range && el.contains(range.startContainer)) off = offsetIn(el, range.startContainer, range.startOffset);
  else off = x > r.right - 2 || y > r.bottom ? readText(el).length : 0;
  return { id: el.closest('.block').dataset.id, off };
}
const drag = { on: false, anchor: null, focus: null, moved: false, x: 0, y: 0, sx: 0, sy: 0, raf: 0 };
function computePreview() {
  const vis = computeVisible(P().blocks).filter((b) => hasText(b.type));
  const ia = vis.findIndex((b) => b.id === drag.anchor.id); const ib = vis.findIndex((b) => b.id === drag.focus.id);
  if (ia < 0 || ib < 0) return {};
  const fwd = ia < ib || (ia === ib && drag.anchor.off <= drag.focus.off);
  const [si, so] = fwd ? [ia, drag.anchor.off] : [ib, drag.focus.off];
  const [ei, eo] = fwd ? [ib, drag.focus.off] : [ia, drag.anchor.off];
  const out = {};
  for (let k = si; k <= ei; k++) { const b = vis[k]; const st = k === si ? so : 0; const en = k === ei ? eo : b.text.length; if (en > st) out[b.id] = [st, en]; }
  return out;
}
function setPreview(np) {
  const ids = new Set([...Object.keys(preview), ...Object.keys(np)]);
  preview = np;
  ids.forEach((id) => { const b = blk(id); const el = textEl(id); if (b && el) el.innerHTML = blockHTMLInner(b); });
}
function dragUpdate() { if (!drag.on) return; const f = hitTest(drag.x, drag.y); if (f) drag.focus = f; if (drag.moved && drag.focus) setPreview(computePreview()); }
function autoScroll() {
  if (!drag.on) return;
  const sc = $('#scroller'); const r = sc.getBoundingClientRect(); const zone = 70; let dy = 0;
  if (drag.y < r.top + zone) dy = -Math.ceil((r.top + zone - drag.y) / 4); else if (drag.y > r.bottom - zone) dy = Math.ceil((drag.y - (r.bottom - zone)) / 4);
  if (dy && drag.moved) { sc.scrollTop += dy; dragUpdate(); }
  drag.raf = requestAnimationFrame(autoScroll);
}
document.addEventListener('pointerdown', (e) => {
  if (!S.marker || e.button !== 0) return;
  if (!$('#page').contains(e.target) || e.target.closest('.gut, .pagelink, .cover, .eq')) return;
  const a = hitTest(e.clientX, e.clientY); if (!a) return;
  e.preventDefault();
  drag.on = true; drag.anchor = a; drag.focus = a; drag.moved = false;
  drag.x = drag.sx = e.clientX; drag.y = drag.sy = e.clientY;
  drag.raf = requestAnimationFrame(autoScroll);
});
document.addEventListener('pointermove', (e) => {
  if (!drag.on) return;
  drag.x = e.clientX; drag.y = e.clientY;
  if (!drag.moved && Math.hypot(drag.x - drag.sx, drag.y - drag.sy) > 3) drag.moved = true;
  dragUpdate();
});
function endDrag() {
  if (!drag.on) return;
  drag.on = false; cancelAnimationFrame(drag.raf);
  const p = P();
  if (drag.moved) {
    const ranges = preview; preview = {};
    Object.entries(ranges).forEach(([id, [s, e]]) => { const b = blk(id); if (b) b.marks = M.paint(b.marks, 'HIGHLIGHT', s, e, S.eraser ? null : currentMarker()); });
    touch(p);
  } else {
    const b = blk(drag.anchor.id);
    if (b) {
      const hl = b.marks.filter((m) => m.t === 'HIGHLIGHT'); const o = drag.anchor.off;
      const t = hl.find((m) => o >= m.s && o < m.e) || hl.find((m) => o - 1 >= m.s && o - 1 < m.e);
      if (t) { b.marks = b.marks.filter((m) => m !== t); touch(p); }
    }
    preview = {};
  }
  renderPage();
}
document.addEventListener('pointerup', endDrag);
document.addEventListener('pointercancel', endDrag);

function openHighlights() {
  const p = P(); const list = [];
  p.blocks.forEach((b) => b.marks.filter((m) => m.t === 'HIGHLIGHT').sort((a, c) => a.s - c.s).forEach((m) => list.push([b, m])));
  modal(`<h2>${ic('highlighter', 18)} Marcações (${list.length})</h2><div class="body">` + (list.length ? list.map(([b, m], i) =>
    `<div class="row click" data-i="${i}"><span class="hlbar" style="background:${hlColorOf(m)}"></span><div class="grow">${esc(b.text.slice(m.s, m.e).replace(new RegExp(OBJ, 'g'), '∑'))}</div></div>`).join('') +
    `<div style="margin-top:12px"><button class="lbtn danger" data-clear="1">${ic('eraser', 14)} Limpar todas</button></div>`
    : '<p class="sub">Nenhuma marcação. Clique em "Marca-texto" no topo e arraste sobre o texto.</p>') + '</div>', (m) => {
    m.querySelectorAll('[data-i]').forEach((r) => { r.onclick = () => { const [b] = list[+r.dataset.i]; closeModal(); const el = textEl(b.id); if (el) el.scrollIntoView({ block: 'center' }); }; });
    const c = m.querySelector('[data-clear]');
    if (c) c.onclick = () => { p.blocks.forEach((b) => { b.marks = b.marks.filter((x) => x.t !== 'HIGHLIGHT'); }); touch(p); closeModal(); renderPage(); };
  });
}

// ====================================================================
// Janelas: busca, lixeira, ajustes, paleta
// ====================================================================
function modal(html, setup) {
  const o = $('#overlay'); o.hidden = false; o.innerHTML = `<div class="modal">${html}</div>`;
  o.onmousedown = (e) => { if (e.target === o) closeModal(); };
  setup && setup(o.querySelector('.modal'));
}
function closeModal() { const o = $('#overlay'); o.hidden = true; o.innerHTML = ''; }
function openSearch() {
  modal(`<div class="search-wrap">${ic('search', 18)}<input class="search-input" placeholder="Buscar páginas e conteúdo…"></div><div class="body res"></div>`, (m) => {
    const inp = m.querySelector('input'); const res = m.querySelector('.res');
    const run = () => {
      const q = norm(inp.value.trim());
      const all = Object.values(S.pages).filter((p) => !p.trashed);
      const hits = !q ? S.recents.map((id) => S.pages[id]).filter((p) => p && !p.trashed).map((p) => [p, ''])
        : all.map((p) => { if (norm(p.title).includes(q)) return [p, p.blocks.find((b) => b.text.trim())?.text || '']; const b = p.blocks.find((x) => norm(x.text).includes(q)); return b ? [p, b.text] : null; })
          .filter(Boolean).sort((a, b) => b[0].updatedAt - a[0].updatedAt);
      res.innerHTML = (q ? '' : '<div class="sub" style="padding:4px 6px">Recentes</div>') + (hits.length ? hits.slice(0, 50).map(([p, sn], i) =>
        `<div class="row click" data-i="${i}">${pageIcon(p, 18)}<div class="grow"><div>${esc(titleOf(p))}</div><div class="sub">${esc(crumbs(p.id).slice(0, -1).map(titleOf).join(' / '))}${sn ? ' — ' + esc(sn.replace(new RegExp(OBJ, 'g'), '∑').slice(0, 120)) : ''}</div></div></div>`).join('')
        : '<p class="sub">Nada encontrado.</p>');
      res.querySelectorAll('[data-i]').forEach((r) => { r.onclick = () => { closeModal(); openPage(hits[+r.dataset.i][0].id); }; });
    };
    inp.oninput = run;
    inp.onkeydown = (e) => { if (e.key === 'Enter') { const f = res.querySelector('[data-i]'); if (f) f.click(); } if (e.key === 'Escape') closeModal(); };
    run(); setTimeout(() => inp.focus(), 0);
  });
}
function openTrash() {
  const draw = () => {
    const list = Object.values(S.pages).filter((p) => p.trashed && !(S.pages[p.parentId]?.trashed)).sort((a, b) => b.updatedAt - a.updatedAt);
    modal(`<h2>${ic('trash-2', 18)} Lixeira</h2><div class="body">` + (list.length ? list.map((p, i) =>
      `<div class="row">${pageIcon(p, 18)}<div class="grow">${esc(titleOf(p))}</div><button class="lbtn" data-r="${i}">${ic('undo-2', 14)} Restaurar</button><button class="lbtn danger" data-d="${i}">${ic('x', 14)} Apagar de vez</button></div>`).join('') +
      `<div style="margin-top:12px"><button class="lbtn danger" data-all="1">${ic('trash', 14)} Esvaziar lixeira</button></div>` : '<p class="sub">A lixeira está vazia.</p>') + '</div>', (m) => {
      m.querySelectorAll('[data-r]').forEach((b) => { b.onclick = () => { restorePage(list[+b.dataset.r].id); draw(); }; });
      m.querySelectorAll('[data-d]').forEach((b) => { b.onclick = () => { if (confirm(`Apagar "${titleOf(list[+b.dataset.d])}" e as subpáginas para sempre?`)) { deleteForever(list[+b.dataset.d].id); draw(); } }; });
      const all = m.querySelector('[data-all]');
      if (all) all.onclick = () => { if (confirm('Apagar tudo que está na lixeira para sempre?')) { list.forEach((p) => deleteForever(p.id)); draw(); } };
    });
  };
  draw();
}
function paletteEditorHTML() {
  const pal = prefs.palette || [];
  return `<div class="pal-edit">${pal.map((h, i) => `<div class="pal-item"><span class="pal-sw" style="background:${h}"></span><span class="mono">${h}</span><button class="act" data-del="${i}" title="Remover">${ic('x', 14)}</button></div>`).join('') || '<div class="sub">Nenhuma cor ainda.</div>'}</div>
    <div class="row" style="padding:8px 0 0"><button class="lbtn" data-pick>${ic('pipette', 14)} Escolher cor</button><input class="field sm mono" data-hex placeholder="#ff8800" style="width:120px"><button class="lbtn" data-addhex>${ic('plus', 14)} Adicionar</button></div>
    <div class="sub" style="margin-top:6px">As cores da paleta aparecem no marca-texto, nas cores de texto, no fundo dos blocos, nos ícones e nas capas.</div>`;
}
function wirePaletteEditor(box, redraw) {
  box.querySelectorAll('[data-del]').forEach((b) => { b.onclick = () => { const pal = prefs.palette || []; pal.splice(+b.dataset.del, 1); setPref('palette', pal); pushPalette(); redraw(); }; });
  box.querySelector('[data-pick]').onclick = () => pickColor('', (h) => { addToPalette(h); redraw(); });
  const hx = box.querySelector('[data-hex]');
  box.querySelector('[data-addhex]').onclick = () => { let v = hx.value.trim(); if (!v.startsWith('#')) v = '#' + v; if (isHex(v)) { addToPalette(v); redraw(); } else toast('Use o formato #RRGGBB'); };
}
function openPaletteManager() {
  modal(`<h2>${ic('palette', 18)} Minha paleta de cores</h2><div class="body"><div data-pal></div></div>`, (m) => {
    const box = m.querySelector('[data-pal]');
    const draw = () => { box.innerHTML = paletteEditorHTML(); wirePaletteEditor(box, draw); renderMarkerBar(); };
    draw();
  });
}
function openSettings() {
  const th = prefs.theme || 0; const af = prefs.appFont || 0;
  modal(`<h2>${ic('settings', 18)} Ajustes</h2><div class="body">
    <div class="sub lab">Nome do espaço de trabalho</div><input class="field" data-ws value="${esc(prefs.ws || 'Meu espaço')}">
    <div class="sub lab">Conta e nuvem</div>
    ${S.user ? `<div class="row">${avatarHTML(32)}<div class="grow">Conectado como <b>${esc(S.user.email || '')}</b><div class="sub">${esc(S.sync || 'Sincronizado')}</div></div><button class="lbtn" data-sync>${ic('refresh-cw', 14)} Sincronizar</button><button class="lbtn danger" data-out>${ic('log-out', 14)} Sair</button></div>`
    : `<div class="row"><div class="grow sub" style="white-space:normal">As notas estão só neste computador. Entre com a mesma conta do celular para ver tudo nos dois.</div><button class="lbtn" data-in>${ic('log-in', 14)} Entrar</button></div>`}
    <div class="sub lab">Fonte do app</div>
    <div class="fonts">${APP_FONTS.map((f, i) => `<label class="fopt ${af === i ? 'on' : ''}" style="font-family:${f[1].replace(/"/g, '&quot;')}"><input type="radio" name="af" value="${i}" ${af === i ? 'checked' : ''}><b>Aa</b> ${f[0]}</label>`).join('')}</div>
    <div class="sub lab">Aparência</div>
    <div class="row">${['Seguir o sistema', 'Claro', 'Escuro'].map((l, i) => `<label class="radio"><input type="radio" name="th" value="${i}" ${th === i ? 'checked' : ''}>${l}</label>`).join('')}</div>
    <div class="sub lab">Minha paleta de cores</div><div data-pal></div>
    <div class="sub lab">Cópia de segurança</div>
    <div class="row"><button class="lbtn" data-exp>${ic('download', 14)} Exportar backup (.json)</button><button class="lbtn" data-imp>${ic('upload', 14)} Importar backup</button></div>
    <div class="sub lab">Atalhos</div>
    <div class="sub" style="line-height:1.8">Ctrl+K buscar • Ctrl+N nova página • Ctrl+Shift+M marca-texto • Ctrl+B/I/U formatar • Ctrl+E código • Ctrl+Shift+S tachado • Ctrl+Shift+E equação • Ctrl+Shift+H marcar • Esc seleciona o bloco • Shift+clique seleciona vários • Ctrl+Alt+0…9 transformar bloco • Tab recuar • Ctrl+Shift+↑/↓ mover • Ctrl+D duplicar • Shift+Enter quebra de linha • Ctrl+Shift+L tema</div>
  </div>`, (m) => {
    m.querySelector('[data-ws]').oninput = (e) => { setPref('ws', e.target.value || 'Meu espaço'); renderSidebar(); };
    m.querySelectorAll('input[name=th]').forEach((r) => { r.onchange = () => { setPref('theme', +r.value); applyTheme(); renderAll(); }; });
    m.querySelectorAll('input[name=af]').forEach((r) => { r.onchange = () => { setPref('appFont', +r.value); applyFont(); m.querySelectorAll('.fopt').forEach((l) => l.classList.toggle('on', l.contains(r))); }; });
    const s = m.querySelector('[data-sync]'); if (s) s.onclick = () => { pushChanges(); toast('Sincronizando…'); };
    const o = m.querySelector('[data-out]'); if (o) o.onclick = () => { closeModal(); doSignOut(); };
    const i = m.querySelector('[data-in]'); if (i) i.onclick = () => { closeModal(); showLogin(); };
    m.querySelector('[data-exp]').onclick = exportBackup;
    m.querySelector('[data-imp]').onclick = importBackup;
    const box = m.querySelector('[data-pal]');
    const draw = () => { box.innerHTML = paletteEditorHTML(); wirePaletteEditor(box, draw); renderMarkerBar(); };
    draw();
  });
}
function exportBackup() { download('pauta-backup.json', JSON.stringify(Object.values(S.pages), null, 2), 'application/json'); }
function importBackup() {
  const f = document.createElement('input'); f.type = 'file'; f.accept = '.json,application/json';
  f.onchange = async () => {
    try {
      const arr = JSON.parse(await f.files[0].text()); let n = 0;
      arr.forEach((p) => { if (p && p.id) { const fp = fixPage(p); const cur = S.pages[fp.id]; if (!cur || fp.updatedAt > cur.updatedAt) { S.pages[fp.id] = fp; n++; } } });
      scheduleSave(); renderAll(); toast(`${n} páginas importadas`);
    } catch (e) { toast('Arquivo inválido'); }
  };
  f.click();
}
function applyTheme() {
  const th = prefs.theme || 0;
  document.body.classList.toggle('dark', th === 2 || (th === 0 && matchMedia('(prefers-color-scheme: dark)').matches));
}
function applyFont() { document.documentElement.style.setProperty('--font', (APP_FONTS[prefs.appFont || 0] || APP_FONTS[0])[1]); }
matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { applyTheme(); renderPage(); });
function download(name, text, type = 'text/plain') {
  const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([text], { type })); a.download = name; a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}
function exportMarkdown(id) { const p = S.pages[id]; download(titleOf(p).replace(/[\\/:*?"<>|]/g, '') + '.md', pageToMarkdown(p), 'text/markdown'); }
let toastT = null;
function toast(msg) { const t = $('#toast'); t.textContent = msg; t.hidden = false; clearTimeout(toastT); toastT = setTimeout(() => { t.hidden = true; }, 2200); }

document.addEventListener('keydown', (e) => {
  if (onSelectionKeys(e)) return;
  const ctrl = e.ctrlKey || e.metaKey; const k = e.key.toLowerCase();
  if (ctrl && !e.shiftKey && (k === 'k' || k === 'p')) { e.preventDefault(); openSearch(); }
  else if (ctrl && !e.shiftKey && k === 'n') { e.preventDefault(); createPage(null); }
  else if (ctrl && e.shiftKey && k === 'm') { e.preventDefault(); if (P() && !S.view.home) toggleMarker(); }
  else if (ctrl && e.shiftKey && k === 'l') { e.preventDefault(); setPref('theme', dark() ? 1 : 2); applyTheme(); renderAll(); }
  else if (ctrl && k === ',') { e.preventDefault(); openSettings(); }
  else if (e.key === 'Escape') { if ($('#popup')) closePopup(); else if (!$('#overlay').hidden) closeModal(); else if (S.marker) toggleMarker(); }
});

// ====================================================================
// Conta e sincronização (Firebase)
// ====================================================================
let fbApp = null; let auth = null; let db = null;
try {
  fbApp = initializeApp(firebaseConfig);
  auth = initializeAuth(fbApp, { persistence: [indexedDBLocalPersistence, browserLocalPersistence] });
  try { db = initializeFirestore(fbApp, { localCache: persistentLocalCache() }); } catch (e) { db = getFirestore(fbApp); }
} catch (e) { console.error('Firebase indisponível', e); auth = null; db = null; }

const pushed = {};
const pendingDeletes = new Set(prefs.pendingDeletes || []);
let unsub = null; let unsubMeta = null; let firstSnap = false;
function setSync(s) { if (S.sync === s) return; S.sync = s; renderSidebar(); }
function authError(e) {
  const c = (e && e.code) || '';
  if (c === 'auth/network-request-failed') return 'Sem internet. Conecte-se e tente de novo.';
  if (c === 'auth/invalid-email') return 'E-mail inválido.';
  if (['auth/invalid-credential', 'auth/wrong-password', 'auth/user-not-found', 'auth/invalid-login-credentials'].includes(c)) return 'E-mail ou senha incorretos.';
  if (c === 'auth/email-already-in-use') return 'Já existe uma conta com este e-mail. Use "Entrar".';
  if (c === 'auth/weak-password') return 'Senha fraca: use pelo menos 6 caracteres.';
  if (c === 'auth/too-many-requests') return 'Muitas tentativas. Espere alguns minutos.';
  if (c === 'auth/missing-password') return 'Digite a senha.';
  return (e && e.message) || 'Não foi possível concluir.';
}
const pagesCol = (u) => collection(db, 'users', u, 'pages');
const settingsDoc = (u) => doc(db, 'users', u, 'meta', 'settings');
function startSync(u) {
  if (!db) return;
  if (unsub) unsub(); if (unsubMeta) unsubMeta();
  firstSnap = false; setSync('Sincronizando…');
  unsub = onSnapshot(pagesCol(u), { includeMetadataChanges: true }, (snap) => {
    applyRemote(snap); firstSnap = true; pushChanges();
    if (!snap.metadata.hasPendingWrites) setSync(snap.metadata.fromCache ? 'Sem internet — salvo no computador' : 'Sincronizado');
  }, (err) => setSync('Erro ao sincronizar: ' + (err.message || err.code)));
  unsubMeta = onSnapshot(settingsDoc(u), (d) => {
    const data = d.exists() ? d.data() : null;
    const remote = (data && Array.isArray(data.palette)) ? data.palette.filter(isHex) : [];
    const local = prefs.palette || [];
    const merged = [...new Set([...local, ...remote])];
    if (merged.length !== remote.length) { setPref('palette', merged); pushPalette(); } else if (merged.length !== local.length) { setPref('palette', merged); renderMarkerBar(); }
  }, () => {});
}
function pushPalette() {
  const u = auth && auth.currentUser; if (!u || !db) return;
  setDoc(settingsDoc(u.uid), { palette: prefs.palette || [], updatedAt: now() }, { merge: true }).catch(() => {});
}
function applyRemote(snap) {
  let changed = false; const changedIds = [];
  snap.docs.forEach((d) => {
    const data = d.data(); const upd = data.updatedAt || 0;
    pushed[d.id] = Math.max(pushed[d.id] || 0, upd);
    const local = S.pages[d.id];
    if (data.deleted) { if (local && local.updatedAt <= upd) { delete S.pages[d.id]; changed = true; } return; }
    if (!local || upd > local.updatedAt) { try { S.pages[d.id] = fixPage(JSON.parse(data.data)); resetHist(d.id); changed = true; changedIds.push(d.id); } catch (e) { console.warn(e); } }
  });
  if (!firstSnap && snap.docs.length) {
    const wid = prefs.welcomeId; const w = wid && S.pages[wid];
    if (w && w.updatedAt === w.createdAt && !snap.docs.some((d) => d.id === wid)) { delete S.pages[wid]; changed = true; }
  }
  if (changed) {
    localStorage.setItem('pauta.pages', JSON.stringify(Object.values(S.pages)));
    const editing = document.activeElement && document.activeElement.closest && document.activeElement.closest('#page');
    if (S.view.page && !S.pages[S.view.page]) goHome();
    else if ((!editing || !changedIds.includes(S.view.page)) && !drag.on && !dnd.on && !$('#popup')) { renderSidebar(); renderTop(); if (!editing) renderPage(); }
    else renderSidebar();
  }
}
function pushChanges() {
  const u = auth && auth.currentUser; if (!u || !db || !firstSnap) return;
  const col = pagesCol(u.uid);
  let batch = writeBatch(db); let count = 0;
  const flush = () => {
    if (!count) return;
    setSync('Enviando…');
    batch.commit().then(() => setSync('Sincronizado')).catch(() => setSync('Sem internet — será enviado depois'));
    batch = writeBatch(db); count = 0;
  };
  Object.values(S.pages).forEach((p) => {
    if ((pushed[p.id] ?? -1) >= p.updatedAt) return;
    batch.set(doc(col, p.id), { data: JSON.stringify(p), updatedAt: p.updatedAt, deleted: false });
    pushed[p.id] = p.updatedAt; count++; if (count >= 400) flush();
  });
  pendingDeletes.forEach((id) => { batch.set(doc(col, id), { data: '', updatedAt: now(), deleted: true }); count++; if (count >= 400) flush(); });
  pendingDeletes.clear(); setPref('pendingDeletes', []);
  flush();
}
function doSignOut() {
  pushChanges();
  if (unsub) unsub(); if (unsubMeta) unsubMeta(); unsub = unsubMeta = null; firstSnap = false;
  Object.keys(pushed).forEach((k) => delete pushed[k]);
  signOut(auth).catch(() => {});
  setPref('skipLogin', false);
}
function showLogin() {
  if (!auth) return;
  let creating = false;
  const box = document.createElement('div'); box.className = 'login'; box.id = 'login';
  const draw = () => {
    box.innerHTML = `<div class="box"><div class="logo">${ic('highlighter', 46, '#CB9B00')}</div><h1>Pauta</h1>
      <p>${creating ? 'Crie sua conta para guardar as notas na nuvem' : 'Entre com a mesma conta do celular'}</p>
      <div class="fwrap">${ic('mail', 16)}<input class="field" type="email" placeholder="E-mail" data-e></div>
      <div class="fwrap">${ic('lock', 16)}<input class="field" type="password" placeholder="${creating ? 'Senha (mínimo 6 caracteres)' : 'Senha'}" data-p></div>
      <button class="primary" data-go>${creating ? 'Criar conta' : 'Entrar'}</button>
      <div class="msg" data-m></div>
      <button class="link" data-sw>${creating ? 'Já tenho conta — entrar' : 'Não tem conta? Criar conta'}</button>
      ${creating ? '' : '<button class="link" data-rs>Esqueci a senha</button>'}
      <button class="skip" data-sk>Usar sem conta (só neste computador)</button></div>`;
    const E = box.querySelector('[data-e]'); const Pw = box.querySelector('[data-p]'); const msg = box.querySelector('[data-m]'); const go = box.querySelector('[data-go]');
    const say = (t, ok) => { msg.textContent = t || ''; msg.className = 'msg' + (ok ? ' ok' : ''); };
    const submit = async () => {
      if (!E.value.trim() || !Pw.value) return say('Preencha e-mail e senha.');
      go.disabled = true; go.textContent = 'Aguarde…';
      try {
        if (creating) await createUserWithEmailAndPassword(auth, E.value.trim(), Pw.value); else await signInWithEmailAndPassword(auth, E.value.trim(), Pw.value);
        setPref('skipLogin', false); box.remove();
      } catch (e) { say(authError(e)); go.disabled = false; go.textContent = creating ? 'Criar conta' : 'Entrar'; }
    };
    go.onclick = submit;
    Pw.onkeydown = (e) => { if (e.key === 'Enter') submit(); };
    E.onkeydown = (e) => { if (e.key === 'Enter') Pw.focus(); };
    box.querySelector('[data-sw]').onclick = () => { creating = !creating; draw(); };
    const rs = box.querySelector('[data-rs]');
    if (rs) rs.onclick = async () => {
      if (!E.value.trim()) return say('Digite o seu e-mail primeiro.');
      try { await sendPasswordResetEmail(auth, E.value.trim()); say('Enviamos um link para redefinir a senha em ' + E.value.trim() + '.', true); } catch (e) { say(authError(e)); }
    };
    box.querySelector('[data-sk]').onclick = () => { setPref('skipLogin', true); box.remove(); };
    setTimeout(() => E.focus(), 0);
  };
  draw();
  const old = $('#login'); if (old) old.remove();
  document.body.appendChild(box);
}

// ====================================================================
// Início
// ====================================================================
applyTheme(); applyFont();
loadLocal();
renderAll();
if (auth) {
  let firstAuth = true;
  onAuthStateChanged(auth, (u) => {
    S.user = u ? { uid: u.uid, email: u.email } : null;
    if (u) { startSync(u.uid); pushPalette(); } else { S.sync = ''; if (!firstAuth || !prefs.skipLogin) showLogin(); }
    firstAuth = false;
    renderSidebar(); renderTop();
  });
}
