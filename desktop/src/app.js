// Pauta para PC — mesmas páginas, blocos e marca-texto do app Android,
// sincronizado com o mesmo banco do Firebase (users/{uid}/pages/{pageId}).
import { initializeApp } from 'firebase/app';
import {
  initializeAuth, indexedDBLocalPersistence, browserLocalPersistence, onAuthStateChanged,
  signInWithEmailAndPassword, createUserWithEmailAndPassword, sendPasswordResetEmail, signOut,
} from 'firebase/auth';
import {
  initializeFirestore, persistentLocalCache, getFirestore, collection, doc, onSnapshot, writeBatch,
} from 'firebase/firestore';

const firebaseConfig = {
  apiKey: 'AIzaSyCQm3FvrgLyaBgX2dgUN9MFy2p3x4tLvzc',
  authDomain: 'pauta-notas-db0d3.firebaseapp.com',
  projectId: 'pauta-notas-db0d3',
  storageBucket: 'pauta-notas-db0d3.firebasestorage.app',
  messagingSenderId: '301839473324',
  appId: '1:301839473324:web:277795480da7495d089d09',
};

// ====================================================================
// Constantes
// ====================================================================
const TYPES = {
  TEXT: ['Texto', 'Escreva algo ou digite / para comandos', '¶', 'texto paragrafo'],
  H1: ['Título 1', 'Título 1', 'H1', 'titulo 1 h1 cabecalho'],
  H2: ['Título 2', 'Título 2', 'H2', 'titulo 2 h2 cabecalho'],
  H3: ['Título 3', 'Título 3', 'H3', 'titulo 3 h3 cabecalho'],
  TODO: ['Lista de tarefas', 'Tarefa', '☑', 'tarefa todo checkbox'],
  BULLET: ['Lista com marcadores', 'Lista', '•', 'lista marcadores bullet'],
  NUMBERED: ['Lista numerada', 'Lista', '1.', 'lista numerada numeros'],
  TOGGLE: ['Lista alternante', 'Alternar', '▸', 'alternar toggle'],
  PAGE: ['Página', '', '📄', 'pagina subpagina page'],
  QUOTE: ['Citação', 'Citação', '❝', 'citacao quote'],
  CALLOUT: ['Destaque', 'Escreva um destaque', '💡', 'destaque callout aviso'],
  CODE: ['Código', 'Código', '</>', 'codigo code'],
  DIVIDER: ['Divisor', '', '—', 'divisor linha separador'],
};
const TYPE_ORDER = ['TEXT', 'H1', 'H2', 'H3', 'TODO', 'BULLET', 'NUMBERED', 'TOGGLE', 'PAGE', 'QUOTE', 'CALLOUT', 'CODE', 'DIVIDER'];
const KEEPS = new Set(['BULLET', 'NUMBERED', 'TODO', 'TOGGLE']);
const hasText = (t) => t !== 'DIVIDER' && t !== 'PAGE';

const HL = [
  ['Amarelo', '#FFE45C'], ['Verde', '#9BE7A0'], ['Azul', '#8FD3FF'], ['Rosa', '#FFA3D1'],
  ['Laranja', '#FFC078'], ['Roxo', '#D0B3FF'], ['Vermelho', '#FF9C9C'], ['Cinza', '#D9D9D6'],
];
const TC = [
  ['Cinza', '#9B9A97'], ['Marrom', '#8C6A5A'], ['Laranja', '#D9730D'], ['Amarelo', '#CB9B00'], ['Verde', '#0F7B6C'],
  ['Azul', '#2E7BD6'], ['Roxo', '#8A5BD1'], ['Rosa', '#C4317F'], ['Vermelho', '#E03E3E'],
];
const COVERS = [
  'linear-gradient(135deg,#FFD86F,#FC6262)', 'linear-gradient(135deg,#7F7FD5,#86A8E7,#91EAE4)',
  'linear-gradient(135deg,#11998E,#38EF7D)', 'linear-gradient(135deg,#FC5C7D,#6A82FB)',
  'linear-gradient(135deg,#232526,#414345)', 'linear-gradient(135deg,#F7F3E9,#E2D1C3)',
  'linear-gradient(135deg,#1E3C72,#2A5298)', 'linear-gradient(135deg,#FFB75E,#ED8F03)',
  'linear-gradient(135deg,#DA4453,#89216B)', 'linear-gradient(135deg,#A8E063,#56AB2F)',
];
const FONTS = [['Padrão', ''], ['Serifa', 'Georgia, "Times New Roman", serif'], ['Mono', 'Consolas, Menlo, monospace']];
const EMOJIS = ('📄 📝 📚 📖 📒 📓 📔 🗂️ 📁 📌 📍 📎 ✏️ 🖍️ 🖊️ 📐 ✅ ☑️ ⭐ 🌟 🔥 💡 🎯 🚀 🏆 🎓 🧠 💪 ⚡ 🔔 ⏰ 📅 ' +
  '💰 💵 🧾 📊 📈 🛒 🏪 🔧 🔨 🪛 ⚙️ 🧰 🏠 🚓 🚒 👮 ⚖️ 📜 🗒️ 🔍 💬 ❤️ 💚 💙 💜 🧡 💛 🖤 🤍 😀 😎 🤓 ' +
  '🙂 🤔 👋 👍 🙏 🎵 🎮 🎬 📷 🍕 ☕ 🌱 🌎 ☀️ 🌙 🌈').split(' ');

const uid = () => (crypto.randomUUID ? crypto.randomUUID() : 'id' + Date.now() + Math.random().toString(16).slice(2));
const now = () => Date.now();
const $ = (s, r = document) => r.querySelector(s);
const esc = (s) => s.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const norm = (s) => (s || '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '');

// ====================================================================
// Estado
// ====================================================================
const prefs = JSON.parse(localStorage.getItem('pauta.prefs') || '{}');
const S = {
  pages: {},
  view: prefs.lastPage ? { page: prefs.lastPage } : { home: true },
  expanded: prefs.expanded || {},
  marker: false,
  markerColor: prefs.markerColor ?? 0,
  eraser: false,
  recents: prefs.recents || [],
  user: null,
  sync: '',
  slash: null, // {blockId, start, query, index}
  focusAfter: null,
};
function savePrefs() {
  localStorage.setItem('pauta.prefs', JSON.stringify({
    ...prefs, expanded: S.expanded, markerColor: S.markerColor, recents: S.recents,
    lastPage: S.view.page || null,
  }));
}
function setPref(k, v) { prefs[k] = v; savePrefs(); }

function newBlock(o = {}) {
  return { id: uid(), type: 'TEXT', text: '', checked: false, collapsed: false, indent: 0, pageId: null, emoji: '💡', marks: [], ...o };
}
function newPage(o = {}) {
  const t = now();
  return { id: uid(), parentId: null, title: '', icon: '', cover: -1, font: 0, favorite: false, trashed: false, createdAt: t, updatedAt: t, blocks: [newBlock()], ...o };
}
function fixPage(p) {
  p.blocks = (p.blocks || []).map((b) => {
    const nb = newBlock(b);
    nb.text = nb.text || '';
    nb.marks = (nb.marks || []).filter((m) => m && m.e > m.s && m.s >= 0 && m.e <= nb.text.length);
    return nb;
  });
  if (!p.blocks.length) p.blocks = [newBlock()];
  return { ...newPage(), ...p, blocks: p.blocks };
}

function loadLocal() {
  try {
    const arr = JSON.parse(localStorage.getItem('pauta.pages') || '[]');
    arr.forEach((p) => { S.pages[p.id] = fixPage(p); });
  } catch (e) { console.error(e); }
  if (!Object.keys(S.pages).length) createWelcome();
}
let saveTimer = null;
function scheduleSave() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    localStorage.setItem('pauta.pages', JSON.stringify(Object.values(S.pages)));
    pushChanges();
  }, 500);
}
function touch(p) { p.updatedAt = now(); scheduleSave(); }
window.addEventListener('beforeunload', () => {
  localStorage.setItem('pauta.pages', JSON.stringify(Object.values(S.pages)));
  pushChanges();
});

function createWelcome() {
  const marked = 'Experimente: ative o marca-texto e passe o mouse sobre esta frase.';
  const hs = marked.indexOf('passe o mouse');
  const p = newPage({
    title: 'Bem-vindo ao Pauta', icon: '👋', cover: 0,
    blocks: [
      newBlock({ text: 'Tudo aqui é feito de blocos. Clique em qualquer linha para escrever.' }),
      newBlock({ type: 'H2', text: 'Primeiros passos' }),
      newBlock({ type: 'TODO', text: 'Digite / para ver todos os tipos de bloco' }),
      newBlock({ type: 'TODO', text: 'Use #, -, [] e > no começo da linha como atalhos' }),
      newBlock({ type: 'TODO', text: 'Selecione um trecho para formatar (Ctrl+B, Ctrl+I, Ctrl+U)' }),
      newBlock({ type: 'H2', text: 'Marca-texto' }),
      newBlock({ type: 'CALLOUT', emoji: '🖍️', text: 'Clique em "Marca-texto" no topo, escolha a cor e arraste o mouse sobre as palavras. Dá para continuar arrastando para o parágrafo seguinte. Clique numa marcação para apagá-la.' }),
      newBlock({ text: marked, marks: [{ t: 'HIGHLIGHT', s: hs, e: hs + 13, c: 0 }] }),
      newBlock({ type: 'TOGGLE', text: 'Clique na seta para abrir' }),
      newBlock({ text: 'Este conteúdo fica escondido dentro da lista alternante.', indent: 1 }),
      newBlock(),
    ],
  });
  p.updatedAt = p.createdAt;
  S.pages[p.id] = p;
  setPref('welcomeId', p.id);
}

// ====================================================================
// Marcações (mesma lógica do Android)
// ====================================================================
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
    return marks.map((m) => ({ ...m, s: map(m.s, true), e: map(m.e, false) })).filter((m) => m.e > m.s);
  },
  clamp(marks, len) {
    return marks.map((m) => ({ ...m, s: Math.max(0, Math.min(m.s, len)), e: Math.max(0, Math.min(m.e, len)) })).filter((m) => m.e > m.s);
  },
  normalize(marks) {
    const groups = {};
    marks.filter((m) => m.e > m.s).forEach((m) => { (groups[m.t + ':' + (m.c || 0)] ||= []).push(m); });
    const out = [];
    Object.values(groups).forEach((list) => {
      list.sort((a, b) => a.s - b.s);
      let cur = { ...list[0] };
      for (const m of list.slice(1)) {
        if (m.s <= cur.e) cur.e = Math.max(cur.e, m.e); else { out.push(cur); cur = { ...m }; }
      }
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
  paint(marks, t, s, e, c) {
    if (e <= s) return marks;
    const base = M.remove(marks, s, e, (m) => m.t === t);
    return c == null ? base : M.normalize([...base, { t, s, e, c }]);
  },
  slice(marks, s, e) {
    return marks.map((m) => ({ ...m, s: Math.max(m.s, s) - s, e: Math.min(m.e, e) - s })).filter((m) => m.e > m.s);
  },
  shift(marks, by) { return marks.map((m) => ({ ...m, s: m.s + by, e: m.e + by })); },
};

const dark = () => document.body.classList.contains('dark');
function hlColor(i) {
  const c = (HL[i] || HL[0])[1];
  return dark() ? c + '6B' : c;
}

/** HTML do texto com as marcações (e a prévia do marca-texto). */
function styledHTML(text, marks, preview, previewColor) {
  if (!text) return '';
  const len = text.length;
  const cuts = new Set([0, len]);
  marks.forEach((m) => { cuts.add(Math.max(0, Math.min(m.s, len))); cuts.add(Math.max(0, Math.min(m.e, len))); });
  if (preview) { cuts.add(preview[0]); cuts.add(preview[1]); }
  const pts = [...cuts].sort((a, b) => a - b);
  let html = '';
  for (let i = 0; i < pts.length - 1; i++) {
    const a = pts[i]; const b = pts[i + 1];
    if (b <= a) continue;
    const seg = esc(text.slice(a, b));
    const on = marks.filter((m) => m.s <= a && m.e >= b);
    const st = []; const deco = []; let cls = '';
    on.forEach((m) => {
      if (m.t === 'BOLD') st.push('font-weight:700');
      if (m.t === 'ITALIC') st.push('font-style:italic');
      if (m.t === 'UNDERLINE') deco.push('underline');
      if (m.t === 'STRIKE') deco.push('line-through');
      if (m.t === 'CODE') cls = 'mk-code';
      if (m.t === 'HIGHLIGHT') st.push('background:' + hlColor(m.c));
      if (m.t === 'COLOR') st.push('color:' + (TC[m.c] || TC[0])[1]);
    });
    if (preview && a >= preview[0] && b <= preview[1]) st.push('background:' + previewColor);
    if (deco.length) st.push('text-decoration:' + deco.join(' '));
    html += st.length || cls ? `<span${cls ? ` class="${cls}"` : ''}${st.length ? ` style="${st.join(';')}"` : ''}>${seg}</span>` : seg;
  }
  return html;
}

// ====================================================================
// Operações de página
// ====================================================================
const P = () => S.pages[S.view.page];
const childrenOf = (pid) => Object.values(S.pages).filter((p) => p.parentId === pid && !p.trashed).sort((a, b) => a.createdAt - b.createdAt);
const titleOf = (p) => (p && p.title.trim()) || 'Sem título';
const iconOf = (p) => (p && p.icon) || '📄';
function crumbs(id) {
  const out = []; let cur = S.pages[id]; let g = 0;
  while (cur && g++ < 50) { out.unshift(cur); cur = S.pages[cur.parentId]; }
  return out;
}
function subtree(id) {
  const out = []; const q = [id];
  while (q.length) {
    const c = q.shift(); if (out.includes(c)) continue; out.push(c);
    Object.values(S.pages).filter((p) => p.parentId === c).forEach((p) => q.push(p.id));
  }
  return out;
}
function openPage(id) {
  if (!S.pages[id]) return;
  S.view = { page: id };
  S.recents = [id, ...S.recents.filter((x) => x !== id)].slice(0, 12);
  let cur = S.pages[S.pages[id].parentId];
  while (cur) { S.expanded[cur.id] = true; cur = S.pages[cur.parentId]; }
  S.marker = false;
  savePrefs();
  renderAll();
  $('#scroller').scrollTop = 0;
}
function goHome() { S.view = { home: true }; S.marker = false; savePrefs(); renderAll(); }
function createPage(parentId, open = true, link = true) {
  const p = newPage({ parentId });
  S.pages[p.id] = p;
  if (parentId && link && S.pages[parentId]) {
    const par = S.pages[parentId];
    const last = par.blocks[par.blocks.length - 1];
    const lb = newBlock({ type: 'PAGE', pageId: p.id });
    if (last && last.type === 'TEXT' && !last.text) par.blocks.splice(par.blocks.length - 1, 0, lb); else par.blocks.push(lb);
    touch(par);
  }
  touch(p);
  if (open) { openPage(p.id); setTimeout(() => focusTitle(), 30); }
  return p.id;
}
function trashPage(id) {
  subtree(id).forEach((pid) => { const p = S.pages[pid]; if (p) { p.trashed = true; p.favorite = false; touch(p); } });
  if (S.view.page && subtree(id).includes(S.view.page)) { const par = S.pages[S.pages[id]?.parentId]; par && !par.trashed ? openPage(par.id) : goHome(); }
  else renderAll();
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
  setPref('pendingDeletes', [...pendingDeletes]);
  scheduleSave();
  renderAll();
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
// Operações de bloco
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
  const nb = newBlock({
    type: childIndent > b.indent ? 'TEXT' : (KEEPS.has(b.type) ? b.type : 'TEXT'),
    text: after, marks: M.slice(adj, s, merged.length), indent: childIndent,
  });
  b.text = before; b.marks = M.slice(adj, 0, s);
  insertAfter(b.id, nb);
}
function backspaceAtStart(id) {
  const p = P(); const i = bIndex(id); const b = p.blocks[i];
  if (b.type !== 'TEXT') { b.type = 'TEXT'; touch(p); S.focusAfter = [id, 0]; renderPage(); return; }
  if (b.indent > 0) { b.indent--; touch(p); S.focusAfter = [id, 0]; renderPage(); return; }
  if (i === 0) return;
  const prev = p.blocks[i - 1];
  if (!hasText(prev.type)) { p.blocks.splice(i - 1, 1); touch(p); S.focusAfter = [id, 0]; renderPage(); return; }
  const at = prev.text.length;
  prev.marks = M.normalize([...prev.marks, ...M.shift(b.marks, at)]);
  prev.text += b.text;
  p.blocks.splice(i, 1);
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
function deleteBlock(id) {
  const p = P(); const i = bIndex(id); if (i < 0) return;
  const b = p.blocks[i];
  if (b.type === 'PAGE' && b.pageId && S.pages[b.pageId]) trashPage(b.pageId);
  p.blocks.splice(i, 1);
  if (!p.blocks.length) p.blocks.push(newBlock());
  const t = p.blocks[Math.max(0, i - 1)];
  if (t && hasText(t.type)) S.focusAfter = [t.id, t.text.length];
  touch(p); renderPage();
}
function moveBlock(id, dir) {
  const p = P(); const i = bIndex(id); const j = i + dir;
  if (i < 0 || j < 0 || j >= p.blocks.length) return;
  [p.blocks[i], p.blocks[j]] = [p.blocks[j], p.blocks[i]];
  touch(p); S.focusAfter = [id, caretOf(id)]; renderPage();
}
function indentBlock(id, d) {
  const p = P(); const i = bIndex(id); const b = p.blocks[i];
  const max = i === 0 ? 0 : p.blocks[i - 1].indent + 1;
  b.indent = Math.max(0, Math.min(b.indent + d, max, 6));
  touch(p); S.focusAfter = [id, caretOf(id)]; renderPage();
}
function convert(id, type) {
  const p = P(); const b = blk(id); if (!b) return;
  if (type === 'DIVIDER') {
    b.type = 'DIVIDER'; b.text = ''; b.marks = [];
    insertAfter(id, newBlock()); return;
  }
  if (type === 'PAGE') {
    const cid = createPage(p.id, false, false);
    if (b.text.trim()) S.pages[cid].title = b.text;
    b.type = 'PAGE'; b.pageId = cid; b.text = ''; b.marks = [];
    touch(p); openPage(cid); setTimeout(() => focusTitle(), 30); return;
  }
  b.type = type; touch(p); S.focusAfter = [id, b.text.length]; renderPage();
}
function insertTypeAfter(afterId, type) {
  const ind = afterId && blk(afterId) ? blk(afterId).indent : 0;
  const nb = newBlock({ type: type === 'PAGE' || type === 'DIVIDER' ? 'TEXT' : type, indent: ind });
  insertAfter(afterId, nb, type !== 'PAGE' && type !== 'DIVIDER');
  if (type === 'PAGE' || type === 'DIVIDER') convert(nb.id, type);
}
function duplicateBlock(id) {
  const b = blk(id); if (!b || b.type === 'PAGE') return;
  insertAfter(id, { ...JSON.parse(JSON.stringify(b)), id: uid() }, false);
}

// ====================================================================
// Cursor
// ====================================================================
function textEl(id) { return document.querySelector(`.block[data-id="${id}"] .text`); }
function offsetIn(el, node, off) {
  const r = document.createRange();
  r.selectNodeContents(el);
  try { r.setEnd(node, off); } catch (e) { return 0; }
  return r.toString().length;
}
function selIn(el) {
  const sel = getSelection();
  if (!sel.rangeCount || !el.contains(sel.anchorNode)) return null;
  const r = sel.getRangeAt(0);
  const a = offsetIn(el, r.startContainer, r.startOffset);
  const b = offsetIn(el, r.endContainer, r.endOffset);
  return [Math.min(a, b), Math.max(a, b)];
}
function caretOf(id) { const el = textEl(id); const s = el && selIn(el); return s ? s[0] : 0; }
function pointAt(el, off) {
  const w = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
  let n; let left = off;
  while ((n = w.nextNode())) {
    if (left <= n.length) return [n, left];
    left -= n.length;
  }
  return [el, el.childNodes.length];
}
function setSel(el, s, e = s) {
  const r = document.createRange();
  const [a, ao] = pointAt(el, s); const [b, bo] = pointAt(el, e);
  r.setStart(a, ao); r.setEnd(b, bo);
  const sel = getSelection(); sel.removeAllRanges(); sel.addRange(r);
}
function focusBlock(id, off) {
  const el = textEl(id); if (!el) return;
  el.focus({ preventScroll: true });
  setSel(el, Math.min(off, el.textContent.length));
  const r = el.getBoundingClientRect(); const sc = $('#scroller').getBoundingClientRect();
  if (r.top < sc.top + 40 || r.bottom > sc.bottom - 40) el.scrollIntoView({ block: 'center' });
}
function focusTitle() { const t = $('.title'); if (t) { t.focus(); setSel(t, t.textContent.length); } }

// ====================================================================
// Renderização
// ====================================================================
function renderAll() { renderSidebar(); renderTop(); renderPage(); renderMarkerBar(); }

function treeRow(p, depth, opts = {}) {
  const kids = childrenOf(p.id);
  const open = !!S.expanded[p.id];
  const row = document.createElement('div');
  row.className = 'tree-row' + (S.view.page === p.id ? ' sel' : '');
  row.style.paddingLeft = (6 + depth * 14) + 'px';
  row.innerHTML = `<span class="arrow">${opts.flat ? '' : (open ? '▼' : '▶')}</span><span class="ico">${iconOf(p)}</span><span class="t">${esc(titleOf(p))}</span>` +
    `<button class="act more" title="Opções">⋯</button>${opts.flat ? '' : '<button class="act add" title="Adicionar subpágina">+</button>'}`;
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
function renderSidebar() {
  const sb = $('#sidebar'); sb.innerHTML = '';
  const ws = prefs.ws || 'Meu espaço';
  sb.insertAdjacentHTML('beforeend', `<div class="ws"><span class="av">${esc(ws[0] || 'M')}</span><span class="name">${esc(ws)}</span></div>`);
  const nav = (ic, label, fn) => { const d = document.createElement('div'); d.className = 'nav'; d.innerHTML = `<span class="ic">${ic}</span>${label}`; d.onclick = fn; sb.appendChild(d); };
  nav('🔍', 'Buscar <span style="margin-left:auto;font-size:11px;opacity:.6">Ctrl+K</span>', openSearch);
  nav('🏠', 'Início', goHome);
  nav('⚙️', 'Ajustes', openSettings);
  const sc = document.createElement('div'); sc.className = 'side-scroll'; sb.appendChild(sc);
  const favs = Object.values(S.pages).filter((p) => p.favorite && !p.trashed).sort((a, b) => titleOf(a).localeCompare(titleOf(b)));
  if (favs.length) {
    sc.insertAdjacentHTML('beforeend', '<div class="sec"><span>Favoritos</span></div>');
    favs.forEach((p) => sc.appendChild(treeRow(p, 0, { flat: true })));
  }
  const sec = document.createElement('div'); sec.className = 'sec';
  sec.innerHTML = '<span>Particular</span><button title="Nova página">+</button>';
  sec.querySelector('button').onclick = () => createPage(null);
  sc.appendChild(sec);
  const walk = (pid, d) => childrenOf(pid).forEach((p) => { sc.appendChild(treeRow(p, d)); if (S.expanded[p.id]) walk(p.id, d + 1); });
  walk(null, 0);
  const np = document.createElement('div'); np.className = 'nav'; np.innerHTML = '<span class="ic">＋</span>Nova página'; np.onclick = () => createPage(null); sc.appendChild(np);
  const tr = document.createElement('div'); tr.className = 'nav'; tr.style.marginTop = '10px'; tr.innerHTML = '<span class="ic">🗑️</span>Lixeira'; tr.onclick = openTrash; sc.appendChild(tr);
  const foot = document.createElement('div'); foot.className = 'side-foot';
  if (S.user) {
    const ok = /Sincronizado/.test(S.sync); const warn = /Sem internet|Erro/.test(S.sync);
    foot.innerHTML = `<span class="dot ${ok ? 'ok' : warn ? 'warn' : ''}"></span><span title="${esc(S.user.email || '')}">${esc(S.sync || 'Conectado')} · ${esc(S.user.email || '')}</span>`;
  } else if (auth) {
    foot.innerHTML = '<span class="dot"></span><span>Só neste computador</span><button class="lbtn" style="height:24px;font-size:12px">Entrar</button>';
    foot.querySelector('button').onclick = showLogin;
  } else {
    foot.innerHTML = '<span class="dot"></span><span>Só neste computador</span>';
  }
  sb.appendChild(foot);
}

function renderTop() {
  const tb = $('#topbar'); tb.innerHTML = '';
  const c = document.createElement('div'); c.className = 'crumbs'; tb.appendChild(c);
  if (S.view.home || !P()) { c.innerHTML = '<a>🏠 Início</a>'; return; }
  crumbs(P().id).forEach((p, i, arr) => {
    const a = document.createElement('a'); a.textContent = `${iconOf(p)} ${titleOf(p)}`; a.onclick = () => openPage(p.id); c.appendChild(a);
    if (i < arr.length - 1) c.insertAdjacentHTML('beforeend', '<span class="slash">/</span>');
  });
  const mk = document.createElement('button');
  mk.className = 'tbtn' + (S.marker ? ' on' : '');
  mk.innerHTML = `<span class="sw" style="background:${HL[S.markerColor][1]}"></span>Marca-texto`;
  mk.title = 'Marca-texto (Ctrl+Shift+M)';
  mk.onclick = toggleMarker;
  tb.appendChild(mk);
  const st = document.createElement('button'); st.className = 'tbtn'; st.title = 'Favorito';
  st.textContent = P().favorite ? '★' : '☆'; st.style.color = P().favorite ? '#f2b600' : '';
  st.onclick = () => toggleFav(P().id); tb.appendChild(st);
  const more = document.createElement('button'); more.className = 'tbtn'; more.textContent = '⋯';
  more.onclick = (e) => pageMoreMenu(e.currentTarget.getBoundingClientRect()); tb.appendChild(more);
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
  const n = {}; const c = new Array(10).fill(0);
  vis.forEach((b) => {
    const i = Math.min(b.indent, 9);
    for (let j = i + 1; j < 10; j++) c[j] = 0;
    if (b.type === 'NUMBERED') { c[i]++; n[b.id] = c[i]; } else c[i] = 0;
  });
  return n;
}

let preview = {}; // blockId -> [s, e]
function previewColor() { return S.eraser ? (dark() ? '#191919' : '#ffffff') : hlColor(S.markerColor); }

function blockHTMLInner(b) {
  const h = styledHTML(b.text, b.marks, preview[b.id], previewColor());
  // uma quebra no fim precisa de <br> para aparecer a linha vazia
  return b.text.endsWith('\n') ? h + '<br>' : h;
}

function renderBlock(b, num) {
  const d = document.createElement('div');
  d.className = `block t-${b.type}` + (b.type === 'TODO' && b.checked ? ' done' : '') + (b.type !== 'TEXT' ? ' ph' : '');
  d.dataset.id = b.id;
  d.style.marginLeft = (b.indent * 26) + 'px';
  const font = FONTS[P().font] ? FONTS[P().font][1] : '';
  let pre = '';
  if (b.type === 'BULLET') pre = `<span class="pre bul">${['•', '◦', '▪'][b.indent % 3]}</span>`;
  if (b.type === 'NUMBERED') pre = `<span class="pre num">${num}.</span>`;
  if (b.type === 'TODO') pre = `<span class="pre"><span class="check">${b.checked ? '✓' : ''}</span></span>`;
  if (b.type === 'TOGGLE') pre = `<span class="pre"><span class="tog ${b.collapsed ? '' : 'open'}">▶</span></span>`;
  if (b.type === 'CALLOUT') pre = `<span class="pre emo">${b.emoji || '💡'}</span>`;
  const gut = '<span class="gut"><button class="g-add" title="Inserir abaixo">+</button><button class="g-menu" title="Opções do bloco">⋮⋮</button></span>';
  if (b.type === 'DIVIDER') {
    d.innerHTML = gut + '<div class="divider"></div>';
  } else if (b.type === 'PAGE') {
    const t = S.pages[b.pageId];
    d.innerHTML = gut + `<div class="pagelink ${!t || t.trashed ? 'gone' : ''}">${iconOf(t)} <span class="t">${esc(titleOf(t))}${!t || t.trashed ? ' (na lixeira)' : ''}</span></div>`;
    d.querySelector('.pagelink').onclick = () => { if (t && !t.trashed) openPage(t.id); };
  } else {
    d.innerHTML = gut + pre + `<div class="text" spellcheck="true" data-ph="${esc(TYPES[b.type][1])}"></div>`;
    const el = d.querySelector('.text');
    if (font && b.type !== 'CODE') el.style.fontFamily = font;
    el.innerHTML = blockHTMLInner(b);
    el.contentEditable = S.marker ? 'false' : 'true';
    wireText(el, b.id);
  }
  const chk = d.querySelector('.check');
  if (chk) chk.onclick = () => { if (S.marker) return; b.checked = !b.checked; touch(P()); renderPage(); };
  const tog = d.querySelector('.tog');
  if (tog) tog.onclick = () => { if (S.marker) return; b.collapsed = !b.collapsed; touch(P()); renderPage(); };
  const emo = d.querySelector('.emo');
  if (emo) emo.onclick = (e) => { if (!S.marker) emojiPicker(e.currentTarget.getBoundingClientRect(), (x) => { b.emoji = x || '💡'; touch(P()); renderPage(); }, false); };
  d.querySelector('.g-add').onclick = () => { insertTypeAfter(b.id, 'TEXT'); };
  d.querySelector('.g-menu').onclick = (e) => blockMenu(b.id, e.currentTarget.getBoundingClientRect());
  return d;
}

function renderHome(pg) {
  const h = document.createElement('div'); h.className = 'home';
  const hr = new Date().getHours();
  h.innerHTML = `<h1>${hr < 12 ? 'Bom dia' : hr < 18 ? 'Boa tarde' : 'Boa noite'}</h1>`;
  const sec = (title, list) => {
    if (!list.length) return;
    h.insertAdjacentHTML('beforeend', `<h3>${title}</h3>`);
    const cards = document.createElement('div'); cards.className = 'cards';
    list.forEach((p) => {
      const c = document.createElement('div'); c.className = 'card';
      c.innerHTML = `<div class="cv" style="${p.cover >= 0 ? 'background:' + COVERS[p.cover % COVERS.length] : ''}"></div><div class="ci">${iconOf(p)}</div><div class="ct">${esc(titleOf(p))}</div>`;
      c.onclick = () => openPage(p.id); cards.appendChild(c);
    });
    h.appendChild(cards);
  };
  sec('Visitados recentemente', S.recents.map((id) => S.pages[id]).filter((p) => p && !p.trashed));
  sec('Favoritos', Object.values(S.pages).filter((p) => p.favorite && !p.trashed));
  sec('Todas as páginas', childrenOf(null));
  const b = document.createElement('button'); b.className = 'lbtn'; b.style.marginTop = '24px'; b.textContent = '+ Nova página';
  b.onclick = () => createPage(null); h.appendChild(b);
  pg.appendChild(h);
}

function renderPage() {
  const pg = $('#page'); pg.innerHTML = '';
  document.body.classList.toggle('marker-mode', S.marker);
  const p = P();
  if (S.view.home || !p || p.trashed) { if (!S.view.home) S.view = { home: true }; renderHome(pg); return; }
  if (p.cover >= 0) {
    const cv = document.createElement('div'); cv.className = 'cover'; cv.style.background = COVERS[p.cover % COVERS.length];
    cv.innerHTML = '<button class="cover-btn">Trocar capa</button>';
    cv.onclick = (e) => coverPicker(e.currentTarget.querySelector('.cover-btn').getBoundingClientRect());
    pg.appendChild(cv);
  }
  const docEl = document.createElement('div'); docEl.className = 'doc' + (p.cover >= 0 ? ' has-cover' : '');
  if (p.icon) {
    const ic = document.createElement('div'); ic.className = 'page-icon'; ic.textContent = p.icon;
    ic.onclick = (e) => emojiPicker(e.currentTarget.getBoundingClientRect(), (x) => { p.icon = x; touch(p); renderAll(); }, true);
    docEl.appendChild(ic);
  } else docEl.insertAdjacentHTML('beforeend', '<div class="no-icon-top"></div>');
  const hb = document.createElement('div'); hb.className = 'head-btns';
  if (!p.icon) { const b = document.createElement('button'); b.textContent = '😀 Adicionar ícone'; b.onclick = (e) => emojiPicker(e.currentTarget.getBoundingClientRect(), (x) => { p.icon = x; touch(p); renderAll(); }, true); hb.appendChild(b); }
  if (p.cover < 0) { const b = document.createElement('button'); b.textContent = '🖼️ Adicionar capa'; b.onclick = () => { p.cover = Math.floor(Math.random() * COVERS.length); touch(p); renderPage(); }; hb.appendChild(b); }
  docEl.appendChild(hb);
  const t = document.createElement('div'); t.className = 'title'; t.textContent = p.title;
  t.contentEditable = S.marker ? 'false' : 'true';
  if (FONTS[p.font]?.[1]) t.style.fontFamily = FONTS[p.font][1];
  t.oninput = () => { p.title = t.textContent.replace(/\n/g, ''); if (!p.title) t.innerHTML = ''; touch(p); renderSidebar(); updateCrumbs(); };
  t.onkeydown = (e) => {
    if (e.key === 'Enter' || (e.key === 'ArrowDown')) {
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
    if (S.marker) return;
    const last = p.blocks[p.blocks.length - 1];
    if (last && last.type === 'TEXT' && !last.text) focusBlock(last.id, 0); else insertAfter(last ? last.id : null, newBlock());
  };
  docEl.appendChild(end);
  pg.appendChild(docEl);
  if (S.focusAfter) { const [id, off] = S.focusAfter; S.focusAfter = null; focusBlock(id, off); }
}
function updateCrumbs() {
  const c = $('#topbar .crumbs'); if (!c || !P()) return;
  const as = c.querySelectorAll('a'); const cr = crumbs(P().id);
  as.forEach((a, i) => { if (cr[i]) a.textContent = `${iconOf(cr[i])} ${titleOf(cr[i])}`; });
}

// ====================================================================
// Edição de texto
// ====================================================================
let composing = false;
const MD = [['# ', 'H1'], ['## ', 'H2'], ['### ', 'H3'], ['- ', 'BULLET'], ['* ', 'BULLET'], ['1. ', 'NUMBERED'], ['[] ', 'TODO'], ['[ ] ', 'TODO'], ['> ', 'TOGGLE'], ['" ', 'QUOTE'], ['| ', 'QUOTE'], ['``` ', 'CODE']];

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
  el.addEventListener('focus', () => { lastFocus = id; });
  el.addEventListener('blur', () => { setTimeout(() => { if (S.slash && S.slash.blockId === id && !menuHasFocus) closeSlash(); }, 150); });
}
let lastFocus = null;
let menuHasFocus = false;

function onInput(el, id) {
  const b = blk(id); if (!b) return;
  const nt = el.textContent;
  const s = selIn(el); const caret = s ? s[0] : nt.length;
  if (b.type === 'TEXT') {
    for (const [pre, type] of MD) {
      if (nt.startsWith(pre) && caret === pre.length && !b.text.startsWith(pre)) {
        setText(b, nt); setText(b, nt.slice(pre.length)); b.type = type;
        touch(P()); S.focusAfter = [id, 0]; renderPage(); return;
      }
    }
    if (nt === '---' && b.text === '--') { b.type = 'DIVIDER'; b.text = ''; b.marks = []; insertAfter(id, newBlock()); return; }
  }
  setText(b, nt);
  touch(P());
  if (!nt) el.innerHTML = '';
  else if (b.marks.length || el.querySelector('span,br,div,b,i,u,font')) refreshText(el, b, caret);
  // menu "/"
  if (b.type !== 'CODE' && caret > 0) {
    const si = nt.lastIndexOf('/', caret - 1);
    const q = si >= 0 ? nt.slice(si + 1, caret) : '';
    if (si >= 0 && (si === 0 || /\s/.test(nt[si - 1])) && q.length <= 20 && !/\s/.test(q)) {
      openSlash(id, si, q); return;
    }
  }
  if (S.slash && S.slash.blockId === id) closeSlash();
}

function onKey(e, el, id) {
  const b = blk(id); if (!b) return;
  const ctrl = e.ctrlKey || e.metaKey;
  if (S.slash && S.slash.blockId === id) {
    const opts = slashOptions();
    if (e.key === 'ArrowDown') { e.preventDefault(); S.slash.index = (S.slash.index + 1) % Math.max(1, opts.length); drawSlash(); return; }
    if (e.key === 'ArrowUp') { e.preventDefault(); S.slash.index = (S.slash.index - 1 + opts.length) % Math.max(1, opts.length); drawSlash(); return; }
    if (e.key === 'Enter' || e.key === 'Tab') { e.preventDefault(); if (opts[S.slash.index]) applySlash(opts[S.slash.index]); else closeSlash(); return; }
    if (e.key === 'Escape') { e.preventDefault(); closeSlash(); return; }
  }
  const sel = selIn(el) || [0, 0];
  if (e.key === 'Enter' && !e.shiftKey && !(b.type === 'CODE')) { e.preventDefault(); splitAt(id, sel[0], sel[1]); return; }
  if (e.key === 'Enter' && (b.type === 'CODE' || e.shiftKey)) {
    e.preventDefault();
    if (b.type !== 'CODE') return;
    if (ctrl) { splitAt(id, b.text.length, b.text.length); return; }
    const nt = b.text.slice(0, sel[0]) + '\n' + b.text.slice(sel[1]);
    setText(b, nt); touch(P()); refreshText(el, b, sel[0] + 1);
    // garante que a quebra final apareça
    if (sel[0] + 1 === nt.length && !nt.endsWith('\n\n')) { /* ok */ }
    return;
  }
  if (e.key === 'Backspace' && sel[0] === 0 && sel[1] === 0) { e.preventDefault(); backspaceAtStart(id); return; }
  if (e.key === 'Delete' && sel[0] === b.text.length && sel[1] === sel[0]) { e.preventDefault(); mergeNext(id); return; }
  if (e.key === 'Tab') { e.preventDefault(); indentBlock(id, e.shiftKey ? -1 : 1); return; }
  if (e.key === 'ArrowUp' && ctrl && e.shiftKey) { e.preventDefault(); moveBlock(id, -1); return; }
  if (e.key === 'ArrowDown' && ctrl && e.shiftKey) { e.preventDefault(); moveBlock(id, 1); return; }
  if (e.key === 'ArrowUp' && !e.shiftKey && sel[0] === 0) { e.preventDefault(); moveFocus(id, -1, 'end'); return; }
  if (e.key === 'ArrowDown' && !e.shiftKey && sel[1] === b.text.length) { e.preventDefault(); moveFocus(id, 1, 'start'); return; }
  if (e.key === 'ArrowLeft' && !e.shiftKey && sel[0] === 0 && sel[1] === 0) { e.preventDefault(); moveFocus(id, -1, 'end'); return; }
  if (e.key === 'ArrowRight' && !e.shiftKey && sel[0] === b.text.length && sel[1] === sel[0]) { e.preventDefault(); moveFocus(id, 1, 'start'); return; }
  if (ctrl && !e.shiftKey && (e.key === 'b' || e.key === 'B')) { e.preventDefault(); fmt('BOLD'); return; }
  if (ctrl && !e.shiftKey && (e.key === 'i' || e.key === 'I')) { e.preventDefault(); fmt('ITALIC'); return; }
  if (ctrl && !e.shiftKey && (e.key === 'u' || e.key === 'U')) { e.preventDefault(); fmt('UNDERLINE'); return; }
  if (ctrl && !e.shiftKey && (e.key === 'e' || e.key === 'E')) { e.preventDefault(); fmt('CODE'); return; }
  if (ctrl && e.shiftKey && (e.key === 'x' || e.key === 'X')) { e.preventDefault(); fmt('STRIKE'); return; }
  if (ctrl && e.shiftKey && (e.key === 'h' || e.key === 'H')) { e.preventDefault(); paintSel('HIGHLIGHT', S.markerColor); return; }
  if (ctrl && (e.key === 'd' || e.key === 'D')) { e.preventDefault(); duplicateBlock(id); return; }
  if (ctrl && e.shiftKey && (e.key === 'Delete' || e.key === 'Backspace')) { e.preventDefault(); deleteBlock(id); return; }
  if (e.key === 'Escape') { el.blur(); }
}
function moveFocus(id, dir, where) {
  const vis = computeVisible(P().blocks).filter((b) => hasText(b.type));
  const i = vis.findIndex((b) => b.id === id); const t = vis[i + dir];
  if (!t) { if (dir < 0) focusTitle(); return; }
  focusBlock(t.id, where === 'end' ? t.text.length : 0);
}
function onPaste(e, el, id) {
  e.preventDefault();
  const b = blk(id); const txt = (e.clipboardData.getData('text/plain') || '').replace(/\r/g, '');
  if (!txt) return;
  const sel = selIn(el) || [b.text.length, b.text.length];
  if (b.type === 'CODE' || !txt.includes('\n')) {
    const nt = b.text.slice(0, sel[0]) + txt + b.text.slice(sel[1]);
    setText(b, nt); touch(P()); refreshText(el, b, sel[0] + txt.length); return;
  }
  const lines = txt.split('\n');
  const tail = b.text.slice(sel[1]);
  setText(b, b.text.slice(0, sel[0]) + lines[0]);
  let after = id; const p = P(); const type = KEEPS.has(b.type) ? b.type : 'TEXT';
  lines.slice(1).forEach((ln, k) => {
    const nb = newBlock({ type, indent: b.indent, text: k === lines.length - 2 ? ln + tail : ln });
    p.blocks.splice(bIndex(after) + 1, 0, nb); after = nb.id;
  });
  touch(p); S.focusAfter = [after, blk(after).text.length - tail.length]; renderPage();
}

// formatação da seleção atual (ou do bloco inteiro)
function currentSel() {
  const sel = getSelection(); if (!sel.rangeCount) return null;
  const node = sel.anchorNode; const el = node && (node.nodeType === 1 ? node : node.parentElement)?.closest('.text');
  if (!el) return null;
  const id = el.closest('.block').dataset.id; const r = selIn(el);
  return { id, el, s: r ? r[0] : 0, e: r ? r[1] : 0 };
}
function fmt(t) {
  const c = currentSel(); if (!c) return; const b = blk(c.id);
  const [s, e] = c.e > c.s ? [c.s, c.e] : [0, b.text.length];
  b.marks = M.toggle(b.marks, t, s, e); touch(P()); refreshText(c.el, b, null); setSel(c.el, c.s, c.e); updateFmtBar();
}
function paintSel(t, color) {
  const c = currentSel(); if (!c) return; const b = blk(c.id);
  const [s, e] = c.e > c.s ? [c.s, c.e] : [0, b.text.length];
  b.marks = M.paint(b.marks, t, s, e, color); touch(P()); refreshText(c.el, b, null); setSel(c.el, c.s, c.e);
}

// ====================================================================
// Menu "/"
// ====================================================================
function slashOptions() {
  const q = norm(S.slash?.query || '');
  return TYPE_ORDER.filter((t) => !q || norm(TYPES[t][0]).includes(q) || TYPES[t][3].split(' ').some((k) => k.startsWith(q)));
}
function openSlash(blockId, start, query) {
  const keep = S.slash && S.slash.blockId === blockId && S.slash.start === start;
  S.slash = { blockId, start, query, index: keep ? Math.min(S.slash.index, 99) : 0 };
  drawSlash();
}
function closeSlash() { S.slash = null; const m = $('#slash'); if (m) m.remove(); }
function drawSlash() {
  let m = $('#slash');
  if (!m) { m = document.createElement('div'); m.id = 'slash'; m.className = 'menu'; $('#floating').appendChild(m); m.onmousedown = (e) => e.preventDefault(); }
  const opts = slashOptions();
  if (S.slash.index >= opts.length) S.slash.index = 0;
  m.innerHTML = '<div class="lbl">Blocos básicos</div>' + (opts.length ? opts.map((t, i) =>
    `<div class="it ${i === S.slash.index ? 'act' : ''}" data-t="${t}"><span class="ib">${TYPES[t][2]}</span><div><div>${TYPES[t][0]}</div></div></div>`).join('') : '<div class="it">Nenhum resultado</div>');
  m.querySelectorAll('.it[data-t]').forEach((it) => { it.onclick = () => applySlash(it.dataset.t); });
  const act = m.querySelector('.it.act'); if (act) act.scrollIntoView({ block: 'nearest' });
  const sel = getSelection(); let rect = null;
  if (sel.rangeCount) { rect = sel.getRangeAt(0).getBoundingClientRect(); }
  if (!rect || (!rect.width && !rect.height && !rect.top)) { const el = textEl(S.slash.blockId); rect = el ? el.getBoundingClientRect() : { left: 300, bottom: 200, top: 200 }; }
  placeMenu(m, rect);
}
function applySlash(type) {
  const st = S.slash; if (!st) return; const b = blk(st.blockId); if (!b) return closeSlash();
  const end = Math.min(st.start + 1 + st.query.length, b.text.length);
  setText(b, b.text.slice(0, st.start) + b.text.slice(end));
  closeSlash();
  touch(P());
  if (!b.text) convert(b.id, type); else insertTypeAfter(b.id, type);
}

// ====================================================================
// Barra de formatação ao selecionar
// ====================================================================
function updateFmtBar() {
  const old = $('#fmtbar');
  if (S.marker) { if (old) old.remove(); return; }
  const sel = getSelection();
  const c = currentSel();
  if (!c || sel.isCollapsed || c.e <= c.s) { if (old) old.remove(); return; }
  let bar = old;
  if (!bar) {
    bar = document.createElement('div'); bar.id = 'fmtbar'; bar.className = 'fmtbar';
    bar.innerHTML = '<button data-f="BOLD" title="Negrito (Ctrl+B)"><b>B</b></button><button data-f="ITALIC" title="Itálico (Ctrl+I)"><i>I</i></button>' +
      '<button data-f="UNDERLINE" title="Sublinhado (Ctrl+U)"><u>U</u></button><button data-f="STRIKE" title="Tachado"><s>S</s></button>' +
      '<button data-f="CODE" title="Código (Ctrl+E)">&lt;/&gt;</button><span class="vs"></span>' +
      '<button data-h="1" title="Marcar (Ctrl+Shift+H)">🖍️</button><button data-c="1" title="Cores">A ▾</button><span class="vs"></span><button data-t="1" title="Transformar em">Transformar ▾</button>';
    bar.onmousedown = (e) => e.preventDefault();
    bar.querySelectorAll('[data-f]').forEach((x) => { x.onclick = () => fmt(x.dataset.f); });
    bar.querySelector('[data-h]').onclick = () => paintSel('HIGHLIGHT', S.markerColor);
    bar.querySelector('[data-c]').onclick = (e) => colorMenu(e.currentTarget.getBoundingClientRect());
    bar.querySelector('[data-t]').onclick = (e) => { const cc = currentSel(); if (cc) typeMenu(e.currentTarget.getBoundingClientRect(), (t) => convert(cc.id, t)); };
    $('#floating').appendChild(bar);
  }
  const r = sel.getRangeAt(0).getBoundingClientRect();
  bar.style.left = Math.max(8, Math.min(r.left, innerWidth - 420)) + 'px';
  bar.style.top = Math.max(8, r.top - 42) + 'px';
}
document.addEventListener('selectionchange', () => requestAnimationFrame(updateFmtBar));

// ====================================================================
// Menus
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
function popup(html, rect, setup) {
  closePopup();
  const m = document.createElement('div'); m.className = 'menu'; m.id = 'popup'; m.innerHTML = html;
  $('#floating').appendChild(m);
  setup && setup(m);
  placeMenu(m, rect);
  const away = (e) => { if (!m.contains(e.target)) closePopup(); };
  setTimeout(() => document.addEventListener('mousedown', away), 0);
  popupClose = () => { document.removeEventListener('mousedown', away); m.remove(); popupClose = null; };
  return m;
}
function closePopup() { if (popupClose) popupClose(); }
function items(m, handlers) { m.querySelectorAll('[data-a]').forEach((it) => { it.onclick = () => { closePopup(); handlers[it.dataset.a](); }; }); }

function typeMenu(rect, onPick) {
  popup('<div class="lbl">Transformar em</div>' + TYPE_ORDER.map((t) => `<div class="it" data-a="${t}"><span class="ib">${TYPES[t][2]}</span>${TYPES[t][0]}</div>`).join(''), rect, (m) => {
    const h = {}; TYPE_ORDER.forEach((t) => { h[t] = () => onPick(t); }); items(m, h);
  });
}
function blockMenu(id, rect) {
  const b = blk(id); if (!b) return;
  popup(`<div class="lbl">${TYPES[b.type][0]}</div>` +
    (hasText(b.type) ? '<div class="it" data-a="turn">↻ Transformar em…</div>' : '') +
    (b.type !== 'PAGE' ? '<div class="it" data-a="dup">⧉ Duplicar <span class="sub" style="margin-left:auto">Ctrl+D</span></div>' : '') +
    '<div class="it" data-a="up">↑ Mover para cima</div><div class="it" data-a="down">↓ Mover para baixo</div>' +
    '<div class="it" data-a="in">→ Recuar <span class="sub" style="margin-left:auto">Tab</span></div><div class="it" data-a="out">← Avançar <span class="sub" style="margin-left:auto">Shift+Tab</span></div>' +
    (hasText(b.type) ? '<div class="it" data-a="clr">🖍️ Remover marcações</div>' : '') +
    '<div class="sep"></div><div class="it danger" data-a="del">🗑 Excluir</div>', rect, (m) => items(m, {
    turn: () => typeMenu(rect, (t) => convert(id, t)),
    dup: () => duplicateBlock(id),
    up: () => moveBlock(id, -1), down: () => moveBlock(id, 1),
    in: () => indentBlock(id, 1), out: () => indentBlock(id, -1),
    clr: () => { b.marks = b.marks.filter((x) => x.t !== 'HIGHLIGHT'); touch(P()); renderPage(); },
    del: () => deleteBlock(id),
  }));
}
function colorMenu(rect) {
  const c = currentSel();
  popup('<div class="lbl">Cor do texto</div><div class="colors">' +
    `<button data-tc="-1">A</button>` + TC.map((x, i) => `<button data-tc="${i}" style="color:${x[1]}" title="${x[0]}">A</button>`).join('') +
    '</div><div class="lbl">Marca-texto</div><div class="colors"><button data-hc="-1">✕</button>' +
    HL.map((x, i) => `<button data-hc="${i}" style="background:${hlColor(i)}" title="${x[0]}">A</button>`).join('') + '</div>', rect, (m) => {
    m.onmousedown = (e) => e.preventDefault();
    const restore = () => { if (c) setSel(c.el, c.s, c.e); };
    m.querySelectorAll('[data-tc]').forEach((x) => { x.onclick = () => { restore(); const v = +x.dataset.tc; paintSel('COLOR', v < 0 ? null : v); closePopup(); }; });
    m.querySelectorAll('[data-hc]').forEach((x) => { x.onclick = () => { restore(); const v = +x.dataset.hc; paintSel('HIGHLIGHT', v < 0 ? null : v); closePopup(); }; });
  });
}
function emojiPicker(rect, onPick, allowRemove) {
  popup((allowRemove ? '<div class="it" data-x="">Remover ícone</div>' : '') + '<div class="grid">' + EMOJIS.map((e) => `<button data-x="${e}">${e}</button>`).join('') + '</div>', rect, (m) => {
    m.style.maxHeight = '400px';
    m.querySelectorAll('[data-x]').forEach((x) => { x.onclick = () => { closePopup(); onPick(x.dataset.x); }; });
  });
}
function coverPicker(rect) {
  const p = P();
  popup('<div class="lbl">Capa</div><div class="covers">' + COVERS.map((c, i) => `<button data-c="${i}" style="background:${c}"></button>`).join('') +
    '</div><div class="sep"></div><div class="it" data-c="-1">Remover capa</div>', rect, (m) => {
    m.querySelectorAll('[data-c]').forEach((x) => { x.onclick = () => { closePopup(); p.cover = +x.dataset.c; touch(p); renderPage(); }; });
  });
}
function pageMenu(id, rect) {
  const p = S.pages[id];
  popup(`<div class="it" data-a="fav">${p.favorite ? '★ Remover dos favoritos' : '☆ Adicionar aos favoritos'}</div>` +
    '<div class="it" data-a="sub">＋ Adicionar subpágina</div><div class="it" data-a="ren">✎ Renomear</div><div class="it" data-a="dup">⧉ Duplicar</div>' +
    '<div class="sep"></div><div class="it danger" data-a="del">🗑 Mover para a lixeira</div>', rect, (m) => items(m, {
    fav: () => toggleFav(id), sub: () => { S.expanded[id] = true; createPage(id); },
    ren: () => { openPage(id); setTimeout(() => focusTitle(), 30); },
    dup: () => duplicatePage(id), del: () => trashPage(id),
  }));
}
function pageMoreMenu(rect) {
  const p = P();
  popup('<div class="it" data-a="hl">🖍️ Ver marcações</div>' +
    `<div class="it" data-a="font">🔤 Fonte: ${FONTS[p.font] ? FONTS[p.font][0] : 'Padrão'}</div>` +
    '<div class="it" data-a="cover">🖼️ Capa</div><div class="it" data-a="icon">😀 Ícone</div>' +
    '<div class="it" data-a="dup">⧉ Duplicar página</div><div class="it" data-a="md">⬇ Exportar como Markdown</div>' +
    '<div class="sep"></div><div class="it danger" data-a="del">🗑 Mover para a lixeira</div>', rect, (m) => items(m, {
    hl: openHighlights,
    font: () => { p.font = (p.font + 1) % FONTS.length; touch(p); renderPage(); },
    cover: () => coverPicker(rect),
    icon: () => emojiPicker(rect, (x) => { p.icon = x; touch(p); renderAll(); }, true),
    dup: () => duplicatePage(p.id), md: () => exportMarkdown(p.id), del: () => trashPage(p.id),
  }));
}

// ====================================================================
// Marca-texto de arrastar (mouse, caneta ou toque)
// ====================================================================
function toggleMarker() {
  S.marker = !S.marker;
  if (S.marker) { closeSlash(); getSelection().removeAllRanges(); if (document.activeElement) document.activeElement.blur(); }
  renderAll();
}
function renderMarkerBar() {
  const bar = $('#markerbar');
  bar.hidden = !S.marker;
  if (!S.marker) return;
  bar.innerHTML = `<span class="hint">${S.eraser ? 'Borracha: arraste sobre o que quer desmarcar' : 'Arraste sobre o texto para marcar • clique numa marcação para apagar'}</span>` +
    HL.map((h, i) => `<button class="sw-btn ${!S.eraser && S.markerColor === i ? 'sel' : ''}" data-i="${i}" title="${h[0]}" style="background:${h[1]}"></button>`).join('') +
    `<button class="pill ${S.eraser ? 'sel' : ''}" data-er="1">🧽 Borracha</button><button class="primary" data-ok="1">Pronto</button>`;
  bar.querySelectorAll('[data-i]').forEach((b) => { b.onclick = () => { S.eraser = false; S.markerColor = +b.dataset.i; savePrefs(); renderMarkerBar(); renderTop(); }; });
  bar.querySelector('[data-er]').onclick = () => { S.eraser = !S.eraser; renderMarkerBar(); };
  bar.querySelector('[data-ok]').onclick = toggleMarker;
}

function hitTest(x, y) {
  const els = [...document.querySelectorAll('#page .block .text')];
  if (!els.length) return null;
  let best = null; let bestD = Infinity;
  for (const el of els) {
    const r = el.getBoundingClientRect();
    const d = y < r.top ? r.top - y : y > r.bottom ? y - r.bottom : 0;
    if (d < bestD) { bestD = d; best = { el, r }; }
  }
  if (!best) return null;
  const { el, r } = best;
  const cx = Math.max(r.left + 1, Math.min(x, r.right - 1));
  const cy = Math.max(r.top + 1, Math.min(y, r.bottom - 2));
  let off = 0;
  const range = document.caretRangeFromPoint ? document.caretRangeFromPoint(cx, cy) : null;
  if (range && el.contains(range.startContainer)) off = offsetIn(el, range.startContainer, range.startOffset);
  else off = x > r.right - 2 || y > r.bottom ? el.textContent.length : 0;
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
  for (let k = si; k <= ei; k++) {
    const b = vis[k]; const st = k === si ? so : 0; const en = k === ei ? eo : b.text.length;
    if (en > st) out[b.id] = [st, en];
  }
  return out;
}
function setPreview(np) {
  const ids = new Set([...Object.keys(preview), ...Object.keys(np)]);
  preview = np;
  ids.forEach((id) => { const b = blk(id); const el = textEl(id); if (b && el) el.innerHTML = blockHTMLInner(b); });
}
function dragUpdate() {
  if (!drag.on) return;
  const f = hitTest(drag.x, drag.y); if (f) drag.focus = f;
  if (drag.moved && drag.focus) setPreview(computePreview());
}
function autoScroll() {
  if (!drag.on) return;
  const sc = $('#scroller'); const r = sc.getBoundingClientRect(); const zone = 70;
  let dy = 0;
  if (drag.y < r.top + zone) dy = -Math.ceil((r.top + zone - drag.y) / 4);
  else if (drag.y > r.bottom - zone) dy = Math.ceil((drag.y - (r.bottom - zone)) / 4);
  if (dy && drag.moved) { sc.scrollTop += dy; dragUpdate(); }
  drag.raf = requestAnimationFrame(autoScroll);
}
document.addEventListener('pointerdown', (e) => {
  if (!S.marker || e.button !== 0) return;
  if (!$('#page').contains(e.target) || e.target.closest('.gut, .pagelink, .cover')) return;
  const a = hitTest(e.clientX, e.clientY); if (!a) return;
  e.preventDefault();
  drag.on = true; drag.anchor = a; drag.focus = a; drag.moved = false;
  drag.x = drag.sx = e.clientX; drag.y = drag.sy = e.clientY;
  try { e.target.setPointerCapture && e.target.setPointerCapture(e.pointerId); } catch (_) { /* ignora */ }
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
    Object.entries(ranges).forEach(([id, [s, e]]) => {
      const b = blk(id); if (b) b.marks = M.paint(b.marks, 'HIGHLIGHT', s, e, S.eraser ? null : S.markerColor);
    });
    touch(p);
  } else {
    const b = blk(drag.anchor.id);
    if (b) {
      const hl = b.marks.filter((m) => m.t === 'HIGHLIGHT');
      const o = drag.anchor.off;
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
  const p = P();
  const list = [];
  p.blocks.forEach((b) => b.marks.filter((m) => m.t === 'HIGHLIGHT').sort((a, c) => a.s - c.s).forEach((m) => list.push([b, m])));
  modal(`<h2>Marcações (${list.length})</h2><div class="body">` + (list.length ? list.map(([b, m], i) =>
    `<div class="row click" data-i="${i}"><span style="width:5px;align-self:stretch;border-radius:3px;background:${hlColor(m.c)}"></span><div class="grow">${esc(b.text.slice(m.s, m.e))}</div></div>`).join('') +
    '<div style="margin-top:12px"><button class="lbtn danger" data-clear="1">Limpar todas</button></div>'
    : '<p class="sub">Nenhuma marcação. Clique em "Marca-texto" no topo e arraste sobre o texto.</p>') + '</div>', (m) => {
    m.querySelectorAll('[data-i]').forEach((r) => { r.onclick = () => { const [b] = list[+r.dataset.i]; closeModal(); const el = textEl(b.id); if (el) el.scrollIntoView({ block: 'center' }); }; });
    const c = m.querySelector('[data-clear]');
    if (c) c.onclick = () => { p.blocks.forEach((b) => { b.marks = b.marks.filter((x) => x.t !== 'HIGHLIGHT'); }); touch(p); closeModal(); renderPage(); };
  });
}

// ====================================================================
// Janelas: busca, lixeira, ajustes
// ====================================================================
function modal(html, setup) {
  const o = $('#overlay'); o.hidden = false; o.innerHTML = `<div class="modal">${html}</div>`;
  o.onmousedown = (e) => { if (e.target === o) closeModal(); };
  setup && setup(o.querySelector('.modal'));
}
function closeModal() { const o = $('#overlay'); o.hidden = true; o.innerHTML = ''; }

function openSearch() {
  modal('<input class="search-input" placeholder="Buscar páginas e conteúdo…"><div class="body res"></div>', (m) => {
    const inp = m.querySelector('input'); const res = m.querySelector('.res');
    const run = () => {
      const q = norm(inp.value.trim());
      const all = Object.values(S.pages).filter((p) => !p.trashed);
      const hits = !q ? S.recents.map((id) => S.pages[id]).filter((p) => p && !p.trashed).map((p) => [p, ''])
        : all.map((p) => {
          if (norm(p.title).includes(q)) return [p, p.blocks.find((b) => b.text.trim())?.text || ''];
          const b = p.blocks.find((x) => norm(x.text).includes(q)); return b ? [p, b.text] : null;
        }).filter(Boolean).sort((a, b) => b[0].updatedAt - a[0].updatedAt);
      res.innerHTML = (q ? '' : '<div class="sub" style="padding:4px 6px">Recentes</div>') + (hits.length ? hits.slice(0, 50).map(([p, sn], i) =>
        `<div class="row click" data-i="${i}"><span>${iconOf(p)}</span><div class="grow"><div>${esc(titleOf(p))}</div><div class="sub">${esc(crumbs(p.id).slice(0, -1).map(titleOf).join(' / '))}${sn ? ' — ' + esc(sn.slice(0, 120)) : ''}</div></div></div>`).join('')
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
    modal('<h2>Lixeira</h2><div class="body">' + (list.length ? list.map((p, i) =>
      `<div class="row"><span>${iconOf(p)}</span><div class="grow">${esc(titleOf(p))}</div><button class="lbtn" data-r="${i}">Restaurar</button><button class="lbtn danger" data-d="${i}">Apagar de vez</button></div>`).join('') +
      '<div style="margin-top:12px"><button class="lbtn danger" data-all="1">Esvaziar lixeira</button></div>' : '<p class="sub">A lixeira está vazia.</p>') + '</div>', (m) => {
      m.querySelectorAll('[data-r]').forEach((b) => { b.onclick = () => { restorePage(list[+b.dataset.r].id); draw(); }; });
      m.querySelectorAll('[data-d]').forEach((b) => {
        b.onclick = () => { if (confirmBox(`Apagar "${titleOf(list[+b.dataset.d])}" e as subpáginas para sempre?`)) { deleteForever(list[+b.dataset.d].id); draw(); } };
      });
      const all = m.querySelector('[data-all]');
      if (all) all.onclick = () => { if (confirmBox('Apagar tudo que está na lixeira para sempre?')) { list.forEach((p) => deleteForever(p.id)); draw(); } };
    });
  };
  draw();
}
function confirmBox(msg) { return window.confirm(msg); }
function openSettings() {
  const th = prefs.theme || 0;
  modal(`<h2>Ajustes</h2><div class="body">
    <div class="sub" style="margin:6px 0">Nome do espaço de trabalho</div>
    <input class="field" data-ws value="${esc(prefs.ws || 'Meu espaço')}">
    <div class="sub" style="margin:18px 0 6px">Conta e nuvem</div>
    ${S.user ? `<div class="row"><div class="grow">Conectado como <b>${esc(S.user.email || '')}</b><div class="sub">${esc(S.sync || 'Sincronizado')}</div></div><button class="lbtn" data-sync>Sincronizar agora</button><button class="lbtn danger" data-out>Sair</button></div>`
    : `<div class="row"><div class="grow sub" style="white-space:normal">As notas estão só neste computador. Entre com a mesma conta do celular para ver tudo nos dois.</div><button class="lbtn" data-in>Entrar</button></div>`}
    <div class="sub" style="margin:18px 0 6px">Aparência</div>
    <div class="row">${['Seguir o sistema', 'Claro', 'Escuro'].map((l, i) => `<label style="display:flex;gap:6px;align-items:center;margin-right:14px"><input type="radio" name="th" value="${i}" ${th === i ? 'checked' : ''}>${l}</label>`).join('')}</div>
    <div class="sub" style="margin:18px 0 6px">Cópia de segurança</div>
    <div class="row"><button class="lbtn" data-exp>Exportar backup (.json)</button><button class="lbtn" data-imp>Importar backup</button></div>
    <div class="sub" style="margin-top:18px">Atalhos: Ctrl+K buscar • Ctrl+N nova página • Ctrl+Shift+M marca-texto • Ctrl+B/I/U formatar • Tab recuar • Ctrl+Shift+↑/↓ mover bloco</div>
  </div>`, (m) => {
    m.querySelector('[data-ws]').oninput = (e) => { setPref('ws', e.target.value || 'Meu espaço'); renderSidebar(); };
    m.querySelectorAll('input[name=th]').forEach((r) => { r.onchange = () => { setPref('theme', +r.value); applyTheme(); renderPage(); }; });
    const s = m.querySelector('[data-sync]'); if (s) s.onclick = () => { pushChanges(); toast('Sincronizando…'); };
    const o = m.querySelector('[data-out]'); if (o) o.onclick = () => { closeModal(); doSignOut(); };
    const i = m.querySelector('[data-in]'); if (i) i.onclick = () => { closeModal(); showLogin(); };
    m.querySelector('[data-exp]').onclick = () => download('pauta-backup.json', JSON.stringify(Object.values(S.pages), null, 2), 'application/json');
    m.querySelector('[data-imp]').onclick = () => {
      const f = document.createElement('input'); f.type = 'file'; f.accept = '.json,application/json';
      f.onchange = async () => {
        try {
          const arr = JSON.parse(await f.files[0].text());
          let n = 0; arr.forEach((p) => { if (p && p.id) { const fp = fixPage(p); const cur = S.pages[fp.id]; if (!cur || fp.updatedAt > cur.updatedAt) { S.pages[fp.id] = fp; n++; } } });
          scheduleSave(); renderAll(); toast(`${n} páginas importadas`);
        } catch (e) { toast('Arquivo inválido'); }
      };
      f.click();
    };
  });
}
function applyTheme() {
  const th = prefs.theme || 0;
  const d = th === 2 || (th === 0 && matchMedia('(prefers-color-scheme: dark)').matches);
  document.body.classList.toggle('dark', d);
}
matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => { applyTheme(); renderPage(); });

function download(name, text, type = 'text/plain') {
  const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([text], { type })); a.download = name; a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}
function exportMarkdown(id) {
  const p = S.pages[id]; let n = 0;
  const lines = [`# ${p.icon ? p.icon + ' ' : ''}${titleOf(p)}`, ''];
  p.blocks.forEach((b) => {
    const pad = '  '.repeat(b.indent); n = b.type === 'NUMBERED' ? n + 1 : 0;
    const L = {
      TEXT: b.text, H1: '# ' + b.text, H2: '## ' + b.text, H3: '### ' + b.text, BULLET: '- ' + b.text, NUMBERED: `${n}. ${b.text}`,
      TODO: (b.checked ? '- [x] ' : '- [ ] ') + b.text, TOGGLE: '- ' + b.text, QUOTE: '> ' + b.text, CALLOUT: `> ${b.emoji} ${b.text}`,
      CODE: '```\n' + b.text + '\n```', DIVIDER: '---', PAGE: '📄 ' + titleOf(S.pages[b.pageId]),
    }[b.type];
    lines.push(pad + L);
  });
  download(titleOf(p).replace(/[\\/:*?"<>|]/g, '') + '.md', lines.join('\n'), 'text/markdown');
}
let toastT = null;
function toast(msg) { const t = $('#toast'); t.textContent = msg; t.hidden = false; clearTimeout(toastT); toastT = setTimeout(() => { t.hidden = true; }, 2200); }

document.addEventListener('keydown', (e) => {
  const ctrl = e.ctrlKey || e.metaKey;
  if (ctrl && (e.key === 'k' || e.key === 'K' || e.key === 'p' || e.key === 'P')) { e.preventDefault(); openSearch(); }
  else if (ctrl && !e.shiftKey && (e.key === 'n' || e.key === 'N')) { e.preventDefault(); createPage(null); }
  else if (ctrl && e.shiftKey && (e.key === 'm' || e.key === 'M')) { e.preventDefault(); if (P() && !S.view.home) toggleMarker(); }
  else if (e.key === 'Escape') { if (!$('#overlay').hidden) closeModal(); else if (S.marker) toggleMarker(); closePopup(); }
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
let unsub = null; let firstSnap = false;

function setSync(s) { S.sync = s; renderSidebar(); }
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
function pagesCol(u) { return collection(db, 'users', u, 'pages'); }

function startSync(u) {
  if (!db) return;
  if (unsub) unsub();
  firstSnap = false; setSync('Sincronizando…');
  unsub = onSnapshot(pagesCol(u), { includeMetadataChanges: true }, (snap) => {
    applyRemote(snap);
    firstSnap = true;
    pushChanges();
    if (!snap.metadata.hasPendingWrites) setSync(snap.metadata.fromCache ? 'Sem internet — salvo no computador' : 'Sincronizado');
  }, (err) => setSync('Erro ao sincronizar: ' + (err.message || err.code)));
}
function applyRemote(snap) {
  let changed = false;
  snap.docs.forEach((d) => {
    const data = d.data(); const upd = data.updatedAt || 0;
    pushed[d.id] = Math.max(pushed[d.id] || 0, upd);
    const local = S.pages[d.id];
    if (data.deleted) { if (local && local.updatedAt <= upd) { delete S.pages[d.id]; changed = true; } return; }
    if (!local || upd > local.updatedAt) {
      try { S.pages[d.id] = fixPage(JSON.parse(data.data)); changed = true; } catch (e) { console.warn(e); }
    }
  });
  if (!firstSnap && snap.docs.length) {
    const wid = prefs.welcomeId; const w = wid && S.pages[wid];
    if (w && w.updatedAt === w.createdAt && !snap.docs.some((d) => d.id === wid)) { delete S.pages[wid]; changed = true; }
  }
  if (changed) {
    localStorage.setItem('pauta.pages', JSON.stringify(Object.values(S.pages)));
    const editing = document.activeElement && document.activeElement.closest && document.activeElement.closest('#page');
    if (S.view.page && !S.pages[S.view.page]) goHome();
    else if (!editing && !drag.on) renderAll();
    else { renderSidebar(); }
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
    pushed[p.id] = p.updatedAt; count++;
    if (count >= 400) flush();
  });
  pendingDeletes.forEach((id) => { batch.set(doc(col, id), { data: '', updatedAt: now(), deleted: true }); count++; if (count >= 400) flush(); });
  pendingDeletes.clear(); setPref('pendingDeletes', []);
  flush();
}
function doSignOut() {
  pushChanges();
  if (unsub) unsub(); unsub = null; firstSnap = false;
  Object.keys(pushed).forEach((k) => delete pushed[k]);
  signOut(auth).catch(() => {});
  setPref('skipLogin', false);
}

function showLogin() {
  if (!auth) return;
  let creating = false;
  const box = document.createElement('div'); box.className = 'login'; box.id = 'login';
  const draw = () => {
    box.innerHTML = `<div class="box"><div class="logo">🖍️</div><h1>Pauta</h1>
      <p>${creating ? 'Crie sua conta para guardar as notas na nuvem' : 'Entre com a mesma conta do celular'}</p>
      <input class="field" type="email" placeholder="E-mail" data-e>
      <input class="field" type="password" placeholder="${creating ? 'Senha (mínimo 6 caracteres)' : 'Senha'}" data-p>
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
        if (creating) await createUserWithEmailAndPassword(auth, E.value.trim(), Pw.value);
        else await signInWithEmailAndPassword(auth, E.value.trim(), Pw.value);
        setPref('skipLogin', false);
        box.remove();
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
applyTheme();
loadLocal();
renderAll();
if (auth) {
  let firstAuth = true;
  onAuthStateChanged(auth, (u) => {
    S.user = u ? { uid: u.uid, email: u.email } : null;
    if (u) startSync(u.uid);
    else { S.sync = ''; if (firstAuth && !prefs.skipLogin) showLogin(); else if (!firstAuth) showLogin(); }
    firstAuth = false;
    renderSidebar();
  });
}
