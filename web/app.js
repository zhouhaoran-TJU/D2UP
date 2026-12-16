'use strict';
/* D2UP 网页版：读取 App 同一份内容 JSON，进度存在 localStorage。 */

const CONTENT_BASE = '../app/src/main/assets/content/';
const TRACK_ORDER = ['basics', 'core', 'llm', 'e2e', 'embodied'];
const APK_URL = 'https://github.com/zhouhaoran-TJU/D2UP/raw/main/dist/D2UP-beta.apk';
const APK_QR = '../dist/download-qr.png';
const CHECKIN_MIN_ANSWERS = 5;
const WRONG_SHARE = 0.4;

const C = { tracks: [], trackById: {}, lessonById: {} };
const $app = document.getElementById('app');
const $nav = document.getElementById('nav');

// ------------------------------------------------------------------ 工具

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
function rich(s) {
  return esc(s).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/`([^`]+?)`/g, '<code>$1</code>');
}
function hexRgb(hex) {
  const n = parseInt(String(hex).slice(1), 16);
  return Number.isNaN(n) ? [79, 70, 229] : [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}
const rgb = (a) => `rgb(${a.map(Math.round).join(',')})`;
const light = (hex, r) => rgb(hexRgb(hex).map((v) => v + (255 - v) * r));
const dark = (hex, r) => rgb(hexRgb(hex).map((v) => v * (1 - r)));
const PALETTE = { blue: '#3B82F6', green: '#10B981', orange: '#F59E0B', purple: '#8B5CF6', red: '#EF4444', gray: '#8A93A3' };
const pad2 = (n) => String(n).padStart(2, '0');
const fmtDate = (d) => `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
const today = () => fmtDate(new Date());
function dayNumber(s) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  return m ? Math.round(Date.UTC(+m[1], +m[2] - 1, +m[3]) / 86400000) : null;
}
const shuffle = (a) => { for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
function toast(msg) {
  const t = document.getElementById('toast');
  t.textContent = msg; t.hidden = false;
  clearTimeout(toast.timer); toast.timer = setTimeout(() => { t.hidden = true; }, 2000);
}
function setAccent(hex) {
  const s = document.documentElement.style;
  s.setProperty('--accent', hex); s.setProperty('--accent-l', light(hex, 0.9)); s.setProperty('--accent-d', dark(hex, 0.35));
}
const ref = (lesson, i) => `${lesson.id}#${i}`;
function byRef(r) {
  const k = r.lastIndexOf('#');
  const lesson = C.lessonById[r.slice(0, k)];
  return lesson ? { lesson, index: +r.slice(k + 1) } : null;
}
const allLessons = () => C.tracks.flatMap((t) => t.lessons);

// ------------------------------------------------------------------ 存储

const S = (() => {
  const KEY = 'd2up_v1';
  let d;
  try { d = JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { d = {}; }
  d = Object.assign({ track: '', onboarded: false, done: [], best: {}, wrong: [], mastered: [], checkins: [],
    daily: {}, seen: {}, rec: {}, last: {}, answered: 0, correct: 0, asks: {}, flags: {}, askDel: [],
    ai: { base: 'https://api.deepseek.com/v1', model: 'deepseek-chat', key: '' } }, d);
  const save = () => { localStorage.setItem(KEY, JSON.stringify(d)); try { Sync.soon(); } catch (e) { /* 初始化前 */ } };
  const day = () => (d.daily[today()] ||= { lessons: 0, answers: 0, reviews: 0 });
  const toggle = (arr, v, on) => {
    const i = d[arr].indexOf(v);
    if (on && i < 0) d[arr].push(v); else if (!on && i >= 0) d[arr].splice(i, 1); else return;
    if (arr === 'wrong' || arr === 'mastered') d.flags[(arr === 'wrong' ? 'w:' : 'm:') + v] = [on ? 1 : 0, Date.now()];
  };
  return {
    d, save,
    isDone: (id) => d.done.includes(id),
    markDone(id) { if (!d.done.includes(id)) { d.done.push(id); day().lessons++; save(); } },
    recordAnswer(r, ok) {
      d.answered++; if (ok) d.correct++; day().answers++;
      toggle('wrong', r, !ok); d.seen[r] = dayNumber(today()); save();
    },
    recordScore(id, p) { if (!(id in d.best) || p > d.best[id]) { d.best[id] = p; save(); } },
    best: (id) => (id in d.best ? d.best[id] : -1),
    recordReview() { day().reviews++; save(); },
    today: () => d.daily[today()] || { lessons: 0, answers: 0, reviews: 0 },
    on: (date) => d.daily[date] || { lessons: 0, answers: 0, reviews: 0 },
    canCheckIn() { const t = this.today(); return t.lessons >= 1 || t.reviews >= 1 || t.answers >= CHECKIN_MIN_ANSWERS; },
    checkedIn: () => d.checkins.includes(today()),
    checkIn() { toggle('checkins', today(), true); save(); },
    setMastered(r, on) { toggle('mastered', r, on); save(); },
    removeWrong(r) { toggle('wrong', r, false); save(); },
  };
})();

function streakCurrent(dates) {
  const set = new Set(dates.map(dayNumber));
  let c = dayNumber(today());
  if (!set.has(c)) c--;
  let n = 0;
  while (set.has(c)) { n++; c--; }
  return n;
}
function streakLongest(dates) {
  const days = [...new Set(dates.map(dayNumber).filter((x) => x !== null))].sort((a, b) => a - b);
  let best = 0, run = 0, prev = null;
  for (const x of days) { run = prev !== null && x === prev + 1 ? run + 1 : 1; best = Math.max(best, run); prev = x; }
  return best;
}

// ------------------------------------------------------------------ 推荐与抽题（与 App 的 Planner 一致）

function recommend(track) {
  const done = new Set(S.d.done);
  const last = S.d.last[track.id];
  const hit = track.lessons.find((l) => l.id === last && !done.has(l.id));
  if (hit) return hit;
  const first = track.lessons.find((l) => !done.has(l.id));
  if (first) return first;
  return track.lessons.reduce((w, l) => (S.best(l.id) < S.best(w.id) ? l : w), track.lessons[0]);
}
function todayLesson(track) {
  const key = `${today()}_${track.id}`;
  let l = C.lessonById[S.d.rec[key]];
  if (!l || l.track !== track) { l = recommend(track); S.d.rec[key] = l.id; S.save(); }
  return l;
}
function nextLesson(track) {
  const done = new Set(S.d.done);
  const last = C.lessonById[S.d.last[track.id]];
  if (last && last.track === track && !done.has(last.id)) return last;
  return track.lessons.find((l) => !done.has(l.id)) || null;
}
function reviewRefs(count) {
  const wrong = new Set(S.d.wrong);
  const w = [], o = [];
  for (const l of allLessons()) {
    if (!S.isDone(l.id)) continue;
    l.quiz.forEach((_, i) => (wrong.has(ref(l, i)) ? w : o).push(ref(l, i)));
  }
  shuffle(w);
  const limit = Math.ceil(count * WRONG_SHARE);
  const picked = w.slice(0, limit);
  const tie = new Map(o.map((r) => [r, Math.random()]));
  const seen = (r) => (r in S.d.seen ? S.d.seen[r] : -Infinity);
  o.sort((a, b) => seen(a) - seen(b) || tie.get(a) - tie.get(b));
  for (const r of o) { if (picked.length >= count) break; picked.push(r); }
  for (const r of w.slice(limit)) { if (picked.length >= count) break; picked.push(r); }
  return shuffle(picked);
}

// ------------------------------------------------------------------ 图：函数、框图、曲线、条形

function evalFn(fn, x) {
  const sig = (v) => 1 / (1 + Math.exp(-v));
  const c01 = (v) => Math.max(0, Math.min(1, v));
  switch (fn) {
    case 'relu': return Math.max(0, x);
    case 'leaky_relu': return x > 0 ? x : 0.1 * x;
    case 'sigmoid': return sig(x);
    case 'tanh': return Math.tanh(x);
    case 'gelu': return 0.5 * x * (1 + Math.tanh(Math.sqrt(2 / Math.PI) * (x + 0.044715 * x ** 3)));
    case 'silu': return x * sig(x);
    case 'softplus': return Math.log1p(Math.exp(x));
    case 'step': return x > 0 ? 1 : 0;
    case 'exp': return Math.exp(x);
    case 'log': return x > 0 ? Math.log(x) : NaN;
    case 'square': case 'mse_loss': return x * x;
    case 'abs': return Math.abs(x);
    case 'sin': return Math.sin(x);
    case 'cos': return Math.cos(x);
    case 'gaussian': return Math.exp(-x * x / 2) / Math.sqrt(2 * Math.PI);
    case 'linear': return x;
    case 'cosine_lr': return 0.5 * (1 + Math.cos(Math.PI * c01(x)));
    case 'warmup_cosine': { const t = c01(x), w = 0.1; return t < w ? t / w : 0.5 * (1 + Math.cos(Math.PI * (t - w) / (1 - w))); }
    case 'linear_decay': return 1 - c01(x);
    case 'alpha_bar_linear': { const t = c01(x) * 1000, b0 = 1e-4, b1 = 0.02; return Math.exp(-(b0 * t + (b1 - b0) * t * t / 2000)); }
    case 'alpha_bar_cosine': { const s = 0.008, f = Math.cos((c01(x) + s) / (1 + s) * Math.PI / 2), f0 = Math.cos(s / (1 + s) * Math.PI / 2); return (f * f) / (f0 * f0); }
    case 'kl_curve': return x > 0 ? x * Math.log(x) : x === 0 ? 0 : NaN;
    case 'huber': return Math.abs(x) <= 1 ? 0.5 * x * x : Math.abs(x) - 0.5;
    case 'ce_loss': return x > 0 ? -Math.log(x) : NaN;
    case 'focal_loss': return x > 0 ? -((1 - x) ** 2) * Math.log(x) : NaN;
    default: return NaN;
  }
}
const textWidth = (s, size) => [...s].reduce((w, ch) => w + (ch.charCodeAt(0) > 255 ? size : size * 0.58), 0);
const num = (v) => (Math.abs(v) >= 100 || Number.isInteger(v) ? v.toFixed(0) : Math.abs(v) < 1 ? v.toFixed(2) : v.toFixed(1));

function diagramSvg(b, accent) {
  const nodes = (b.nodes || []).map((n) => ({ ...n, span: Math.max(1, n.span || 1) }));
  const byId = Object.fromEntries(nodes.map((n) => [n.id, n]));
  const W = 400, H = 48, G = 34;
  const cols = Math.max(1, ...nodes.map((n) => n.col + n.span));
  const rows = Math.max(1, ...nodes.map((n) => n.row + 1));
  const cw = W / cols, gx = Math.min(10, cw * 0.08);
  for (const n of nodes) { n.x = n.col * cw + gx; n.w = n.span * cw - 2 * gx; n.y = 4 + n.row * (H + G); n.h = H; }
  const clip = (n, tx, ty) => {
    const cx = n.x + n.w / 2, cy = n.y + n.h / 2, dx = tx - cx, dy = ty - cy;
    if (!dx && !dy) return [cx, cy];
    const t = Math.min(dx ? (n.w / 2 + 2) / Math.abs(dx) : Infinity, dy ? (n.h / 2 + 2) / Math.abs(dy) : Infinity);
    return [cx + dx * t, cy + dy * t];
  };
  let out = '';
  for (const e of b.edges || []) {
    const f = byId[e.from], t = byId[e.to];
    if (!f || !t || f === t) continue;
    const [x1, y1] = clip(f, t.x + t.w / 2, t.y + t.h / 2);
    const [x2, y2] = clip(t, f.x + f.w / 2, f.y + f.h / 2);
    const a = Math.atan2(y2 - y1, x2 - x1), s = 7;
    out += `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="#7B8494" stroke-width="1.4"${e.dashed ? ' stroke-dasharray="6 4"' : ''}/>`;
    out += `<polygon fill="#7B8494" points="${x2},${y2} ${x2 - s * Math.cos(a - 0.45)},${y2 - s * Math.sin(a - 0.45)} ${x2 - s * Math.cos(a + 0.45)},${y2 - s * Math.sin(a + 0.45)}"/>`;
    if (e.label) {
      const mx = (x1 + x2) / 2, my = (y1 + y2) / 2, lw = textWidth(e.label, 10.5) + 8;
      out += `<rect x="${mx - lw / 2}" y="${my - 8}" width="${lw}" height="16" rx="4" fill="#fff"/><text x="${mx}" y="${my + 4}" font-size="10.5" fill="#6B7280" text-anchor="middle">${esc(e.label)}</text>`;
    }
  }
  for (const n of nodes) {
    const c = PALETTE[n.color] || accent;
    const lines = String(n.label || n.id).split('\n');
    let size = 12.5;
    const widest = Math.max(...lines.map((l) => textWidth(l, size)));
    if (widest > n.w - 10) size = Math.max(size * 0.6, size * (n.w - 10) / widest);
    const lh = size * 1.25, top = n.y + n.h / 2 - lh * lines.length / 2 + size * 0.95;
    out += `<rect x="${n.x}" y="${n.y}" width="${n.w}" height="${n.h}" rx="10" fill="${light(c, 0.86)}" stroke="${c}" stroke-width="1.5"/>`;
    out += lines.map((l, i) => `<text x="${n.x + n.w / 2}" y="${top + i * lh}" font-size="${size}" font-weight="700" fill="${dark(c, 0.45)}" text-anchor="middle">${esc(l)}</text>`).join('');
  }
  return `<svg viewBox="0 0 ${W} ${rows * H + (rows - 1) * G + 8}" role="img" aria-label="${esc(b.title)}">${out}</svg>`;
}

function plotSvg(b, accent) {
  const colors = [accent, '#3B82F6', '#F59E0B'];
  const curves = (b.curves || []).slice(0, 3);
  let x0 = +b.xmin, x1 = +b.xmax;
  if (!(x1 > x0)) { x0 = -3; x1 = 3; }
  const N = 160, xs = Array.from({ length: N + 1 }, (_, i) => x0 + (x1 - x0) * i / N);
  const ys = curves.map((c) => xs.map((x) => evalFn(c.fn, x)));
  const fin = ys.flat().filter(Number.isFinite);
  let lo = fin.length ? Math.min(...fin) : -1, hi = fin.length ? Math.max(...fin) : 1;
  const padY = Math.max(1e-6, (hi - lo) * 0.08);
  let y0 = 'ymin' in b ? +b.ymin : lo - padY, y1 = 'ymax' in b ? +b.ymax : hi + padY;
  if (!(y1 > y0)) { y0 = lo - 1; y1 = hi + 1; }
  const W = 400, H = 240, L = 36, R = 392, T = 6, B = H - 26;
  const px = (x) => L + (R - L) * (x - x0) / (x1 - x0), py = (y) => T + (B - T) * (y1 - y) / (y1 - y0);
  let g = '';
  for (let i = 0; i <= 4; i++) {
    const y = T + (B - T) * i / 4, x = L + (R - L) * i / 4;
    g += `<line x1="${L}" y1="${y}" x2="${R}" y2="${y}" stroke="#EDEFF4"/><line x1="${x}" y1="${T}" x2="${x}" y2="${B}" stroke="#EDEFF4"/>`;
    g += `<text x="${L - 4}" y="${y + 4}" font-size="10" fill="#6B7280" text-anchor="end">${num(y1 - (y1 - y0) * i / 4)}</text>`;
    g += `<text x="${x}" y="${B + 14}" font-size="10" fill="#6B7280" text-anchor="middle">${num(x0 + (x1 - x0) * i / 4)}</text>`;
  }
  if (y0 < 0 && y1 > 0) g += `<line x1="${L}" y1="${py(0)}" x2="${R}" y2="${py(0)}" stroke="#B8BEC9" stroke-width="1.2"/>`;
  if (x0 < 0 && x1 > 0) g += `<line x1="${px(0)}" y1="${T}" x2="${px(0)}" y2="${B}" stroke="#B8BEC9" stroke-width="1.2"/>`;
  const span = y1 - y0;
  const paths = ys.map((arr, c) => {
    let d = '', pen = false;
    arr.forEach((y, i) => {
      if (!Number.isFinite(y)) { pen = false; return; }
      const yy = Math.max(y0 - span, Math.min(y1 + span, y));
      d += `${pen ? 'L' : 'M'}${px(xs[i]).toFixed(1)},${py(yy).toFixed(1)}`; pen = true;
    });
    return `<path d="${d}" fill="none" stroke="${colors[c]}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/>`;
  }).join('');
  const legend = curves.map((c, i) => `<span style="margin-right:14px"><i style="display:inline-block;width:14px;height:4px;border-radius:2px;background:${colors[i]};vertical-align:middle;margin-right:4px"></i>${esc(c.label || c.fn)}</span>`).join('');
  return `<svg viewBox="0 0 ${W} ${H}"><defs><clipPath id="pc"><rect x="${L}" y="${T}" width="${R - L}" height="${B - T}"/></clipPath></defs>${g}<g clip-path="url(#pc)">${paths}</g></svg><div style="font-size:12px;margin-top:6px">${legend}</div>`;
}

function barsHtml(b, accent) {
  const items = b.items || [];
  const max = Math.max(0, ...items.map((i) => Math.abs(+i.value || 0)));
  return `<div class="bars">${items.map((it, i) => {
    const v = +it.value || 0, w = max ? Math.max(4, Math.abs(v) / max * 100) : 0;
    return `<div class="b"><span class="l">${esc(it.label)}</span><span class="tr"><i style="width:${w}%;background:${i % 2 ? light(accent, 0.35) : accent}"></i></span><span class="v">${num(v)}${esc(b.unit || '')}</span></div>`;
  }).join('')}</div>`;
}

// ------------------------------------------------------------------ 正文块

function block(b, accent) {
  const tipStyle = { interview: ['#7C5CFF', '面试提示'], warn: ['#E5484D', '易错点'] };
  switch (b.type) {
    case 'heading': return `<div class="blk h">${esc(b.text)}</div>`;
    case 'text': return `<div class="blk"><p>${rich(b.text)}</p></div>`;
    case 'bullets': return `<div class="blk"><ul>${(b.items || []).map((x) => `<li>${rich(x)}</li>`).join('')}</ul></div>`;
    case 'steps': return `<div class="blk"><ol>${(b.items || []).map((x) => `<li>${rich(x)}</li>`).join('')}</ol></div>`;
    case 'formula': return `<div class="blk formula"><div class="f">${esc(b.text)}</div>${(b.explain || []).length ? `<div class="e">${b.explain.map((x) => `<div>${rich(x)}</div>`).join('')}</div>` : ''}</div>`;
    case 'code': return `<div class="blk"><pre><code>${esc(b.text)}</code></pre></div>`;
    case 'tip': {
      const [c, label] = tipStyle[b.kind] || ['#0EA5E9', '直觉理解'];
      return `<div class="blk tip" style="background:${light(c, 0.9)}"><b style="color:${c}">${label}</b>${rich(b.text)}</div>`;
    }
    case 'table': return `<div class="blk table"><table><tr>${(b.headers || []).map((h) => `<th>${rich(h)}</th>`).join('')}</tr>${(b.rows || []).map((r) => `<tr>${r.map((c) => `<td>${rich(c)}</td>`).join('')}</tr>`).join('')}</table></div>`;
    case 'diagram': case 'plot': case 'bars': {
      const body = b.type === 'diagram' ? diagramSvg(b, accent) : b.type === 'plot' ? plotSvg(b, accent) : barsHtml(b, accent);
      return `<div class="blk figure">${b.title ? `<div class="ft">图 · ${esc(b.title)}</div>` : ''}${body}${b.caption ? `<div class="cap">${rich(b.caption)}</div>` : ''}</div>`;
    }
    default: return '';
  }
}
const keypointsHtml = (kps) => (kps && kps.length ? `<div class="keypoints"><b>本课要点</b>${kps.map((k, i) => `<div>${i + 1}. ${rich(k)}</div>`).join('')}</div>` : '');

// ------------------------------------------------------------------ AI 问答

function lessonText(l) {
  const parts = [`课程：${l.track.title} / ${l.title}`, l.summary];
  for (const b of l.blocks) {
    if (b.type === 'heading') { parts.push(`\n## ${b.text}`); continue; }
    if (['diagram', 'plot', 'bars'].includes(b.type)) parts.push('[图]');
    for (const k of ['title', 'text', 'caption']) if (b[k]) parts.push(b[k]);
    if (b.nodes) parts.push('节点：' + b.nodes.map((n) => String(n.label).replace(/\n/g, ' ')).join(' → '));
    for (const k of ['items', 'explain', 'headers']) if (b[k]) parts.push(b[k].join(' | '));
    if (b.rows) b.rows.forEach((r) => parts.push(r.join(' | ')));
  }
  if (l.keypoints.length) parts.push('要点：' + l.keypoints.join('；'));
  return parts.join('\n').slice(0, 12000);
}
async function askAI(l, question) {
  const ai = S.d.ai, past = (S.d.asks[l.id] || []).slice(-4);
  const messages = [{ role: 'system', content: '你是一位耐心的 AI 算法导师，帮助学习者准备大模型、自动驾驶端到端、具身智能方向的算法岗。'
    + '学习者正在学下面这节课，已经读过课程内容。问题里的「这里」「这个公式」「上面」等都指本课内容，引号里的文字是从课程中引用的原文。'
    + '请紧扣本课内容，用中文简明地回答：先给直觉，再讲关键公式和符号含义，必要时举小例子；课程里没有的内容可以补充，但要说明。不要复述课程背景。'
    + '回答控制在 400 字以内，用短段落或要点，不要使用 LaTeX。\n\n=== 本课内容 ===\n' + lessonText(l) }];
  past.forEach((x) => messages.push({ role: 'user', content: x.q }, { role: 'assistant', content: x.a }));
  messages.push({ role: 'user', content: question });
  const r = await fetch(ai.base.replace(/\/+$/, '') + '/chat/completions', {
    method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${ai.key}` },
    body: JSON.stringify({ model: ai.model, messages, temperature: 0.3 }),
  });
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(`HTTP ${r.status}：${(data.error && data.error.message) || ''}`.slice(0, 200));
  return data.choices[0].message.content.trim();
}
function aiSettings(onSaved) {
  const ai = S.d.ai;
  const field = (id, label, v, type) => `<div class="hint" style="margin-top:12px;font-weight:700">${label}</div><input id="${id}" type="${type}" value="${esc(v)}" style="width:100%;padding:10px;border:1px solid var(--line);border-radius:10px;font:inherit">`;
  const dlg = dialog('AI 问答设置', `<div class="sub">支持 OpenAI 兼容接口，如 DeepSeek、通义千问、火山方舟、Kimi。Key 只存在本浏览器。</div>
    ${field('ai-base', '接口地址', ai.base, 'url')}${field('ai-model', '模型名', ai.model, 'text')}${field('ai-key', 'API Key', ai.key, 'password')}
    <button class="btn" id="ai-save">保存</button>`);
  dlg.querySelector('#ai-save').onclick = () => {
    const v = (id) => dlg.querySelector(id).value.trim();
    S.d.ai = { base: v('#ai-base') || 'https://api.deepseek.com/v1', model: v('#ai-model') || 'deepseek-chat', key: v('#ai-key') };
    S.save(); dlg.close(); toast('已保存'); if (onSaved) onSaved();
  };
}
const shortQuote = (s) => { s = s.replace(/\s+/g, ' ').trim(); return s.length > 60 ? s.slice(0, 60) + '…' : s; };
function answerHtml(a) {
  return a.split('\n').filter((x) => x.trim()).map((x) => `<div style="margin-top:4px">${rich(x.replace(/^#+\s*/, ''))}</div>`).join('');
}
function askPage(id) {
  const l = C.lessonById[id];
  if (!l) return go('learn');
  hideNav(); setAccent(l.track.color);
  const items = S.d.asks[l.id] || [];
  const fmt = (t) => { const d = new Date(t); return `${d.getMonth() + 1}月${d.getDate()}日 ${pad2(d.getHours())}:${pad2(d.getMinutes())}`; };
  const heads = l.blocks.filter((b) => b.type === 'heading').map((b) => b.text);
  $app.innerHTML = `${topbar('问答 · ' + l.title, '问题和回答保存在本课，方便回顾')}
    <div class="summary" style="margin-top:6px"><b>📖 已加载本课全部内容（约 ${lessonText(l).length} 字）</b>
      <div class="sub" style="margin-top:2px">直接问课程里的某个点即可，不用再交代背景。点下面的小节快速提问：</div>
      <div style="display:flex;flex-wrap:wrap;gap:6px;margin-top:8px">${heads.map((h, i) => `<button class="chip" data-h="${i}" style="background:#fff;font-size:12.5px;padding:4px 10px;margin:0">${esc(h)}</button>`).join('')}</div></div>
    ${S.d.ai.key ? '' : `<div class="card"><h2>先配置大模型 API Key</h2><div class="sub">填一个 OpenAI 兼容接口的 Key 即可，例如 DeepSeek。Key 只保存在本浏览器。</div><button class="btn" id="cfg">去设置</button></div>`}
    ${items.length ? '' : '<div class="hint" style="text-align:center;padding:24px 16px">还没有提问。问答会一直保存在这节课里。<br>在课程页选中一段文字，也能引用原文直接提问。</div>'}
    <div id="chat">${items.map((x, i) => `<div style="margin-top:12px"><div style="display:flex;justify-content:flex-end"><div style="max-width:85%;text-align:right">${x.quote ? `<div class="hint" style="display:inline-block;background:var(--accent-l);border-radius:8px;padding:2px 10px;margin-bottom:4px">📝 原文：${esc(shortQuote(x.quote))}</div><br>` : ''}<div style="display:inline-block;text-align:left;background:var(--accent);color:#fff;border-radius:14px;padding:10px 14px;white-space:pre-wrap">${esc(x.q)}</div></div></div>
      <div class="card" style="margin-right:24px;margin-top:6px">${answerHtml(x.a)}<div class="hint" style="margin-top:8px">${fmt(x.t)} · <a href="javascript:void 0" data-del="${i}" style="color:var(--hint)">删除</a></div></div></div>`).join('')}</div>
    <div style="height:90px"></div>
    <div class="ivbar"><div class="in"><textarea id="q" rows="1" placeholder="直接问本课的某个点，例如：为什么要除以 √dₖ" style="flex:1;resize:none;border:0;background:#F1F3F7;border-radius:18px;padding:10px 14px;font:inherit"></textarea>
      <button id="send" style="background:var(--accent);color:#fff;padding:0 18px">发送</button>
      <button id="set" style="background:#ECEEF3;width:44px">⚙</button></div></div>`;
  window.scrollTo(0, document.body.scrollHeight);
  const cfg = document.getElementById('cfg'); if (cfg) cfg.onclick = () => aiSettings(() => askPage(id));
  document.getElementById('set').onclick = () => aiSettings(() => askPage(id));
  $app.querySelectorAll('[data-del]').forEach((el) => el.onclick = () => {
    if (confirm('删除这条问答？')) {
      const [gone] = items.splice(+el.dataset.del, 1); S.d.asks[l.id] = items;
      S.d.askDel.push(gone.id || String(gone.t)); S.save(); askPage(id);
    }
  });
  const send = document.getElementById('send'), q = document.getElementById('q');
  const fill = (t) => { q.value = t; q.focus(); q.setSelectionRange(t.length, t.length); };
  $app.querySelectorAll('[data-h]').forEach((el) => el.onclick = () => fill(`「${heads[+el.dataset.h]}」这部分我没太懂，帮我讲清楚：`));
  let pending = null;
  try { pending = JSON.parse(sessionStorage.getItem('d2up_quote') || 'null'); } catch (e) { pending = null; }
  if (pending && pending.lesson === l.id) { sessionStorage.removeItem('d2up_quote'); fill(`关于「${shortQuote(pending.quote)}」：`); } else pending = null;
  q.onkeydown = (e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); send.click(); } };
  send.onclick = async () => {
    const question = q.value.trim();
    if (!question || send.disabled) return;
    if (!S.d.ai.key) return aiSettings(() => askPage(id));
    send.disabled = true; send.textContent = '思考中…'; q.value = '';
    const chat = document.getElementById('chat');
    chat.insertAdjacentHTML('beforeend', `<div class="card sub" id="pending">${esc(question)}<br><br>正在思考…</div>`);
    window.scrollTo(0, document.body.scrollHeight);
    try {
      const a = await askAI(l, question);
      const now = Date.now(), item = { id: `${now}-${Math.floor(Math.random() * 0xffff).toString(16)}`, q: question, a, t: now };
      if (pending) { item.quote = pending.quote; item.block = pending.block; }
      (S.d.asks[l.id] ||= []).push(item); S.save();
      askPage(id);
    } catch (e) {
      document.getElementById('pending').remove();
      if (!q.value) q.value = question;
      send.disabled = false; send.textContent = '发送';
      alert(`提问失败：${e.message}\n\n请检查网络、接口地址、模型名和 Key。部分接口不允许浏览器直接调用（跨域），可改用 App。`);
    }
  };
}
/** 给提过问的原文加下划线，点开看关联问答；找不到原文位置时在块下方加标记。 */
function decorateNotes(l) {
  const groups = new Map();
  (S.d.asks[l.id] || []).forEach((x) => {
    if (!x.quote || !(x.block >= 0)) return;
    const k = `${x.block}\u0000${x.quote}`;
    if (!groups.has(k)) groups.set(k, { block: x.block, quote: x.quote, n: 0 });
    groups.get(k).n++;
  });
  for (const g of groups.values()) {
    const el = $app.querySelector(`[data-bi="${g.block}"]`);
    if (!el) continue;
    let done = false;
    const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
    for (let node = walker.nextNode(); node && !done; node = walker.nextNode()) {
      const at = node.nodeValue.indexOf(g.quote);
      if (at < 0) continue;
      const range = document.createRange();
      range.setStart(node, at); range.setEnd(node, at + g.quote.length);
      const mark = document.createElement('mark');
      mark.className = 'note';
      range.surroundContents(mark);
      mark.onclick = () => openNote(l, g.block, g.quote);
      done = true;
    }
    if (!done) {
      const badge = document.createElement('div');
      badge.className = 'note-badge';
      badge.textContent = `📝 ${shortQuote(g.quote)}${g.n > 1 ? `（${g.n} 条）` : ''}`;
      badge.onclick = () => openNote(l, g.block, g.quote);
      el.insertAdjacentElement('afterend', badge);
    }
  }
}
function openNote(l, blockIndex, quote) {
  const items = (S.d.asks[l.id] || []).filter((x) => x.block === blockIndex && x.quote === quote);
  const dlg = dialog('📝 笔记', `<div class="summary" style="margin-top:0">「${esc(shortQuote(quote))}」</div>
    ${items.map((x) => `<div style="font-weight:700;margin-top:14px">Q：${esc(x.q)}</div>${answerHtml(x.a)}`).join('')}
    <button class="btn" id="more">继续追问</button>`);
  dlg.querySelector('#more').onclick = () => {
    sessionStorage.setItem('d2up_quote', JSON.stringify({ lesson: l.id, quote, block: blockIndex }));
    dlg.close(); go('ask/' + l.id);
  };
}
function askSummary(l) {
  const items = S.d.asks[l.id] || [];
  return `<div class="card" style="cursor:pointer" onclick="go('ask/${l.id}')"><div class="row"><h2 class="grow">我的提问（${items.length}）</h2><span style="color:var(--accent);font-size:13px">${items.length ? '全部 ›' : '去提问 ›'}</span></div>
    ${items.length ? items.slice(-3).map((x) => `<div style="margin-top:10px;font-weight:700;font-size:13.5px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">Q：${esc(x.q)}</div><div class="sub" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(x.a.replace(/\n/g, ' '))}</div>`).join('')
      : '<div class="sub" style="margin-top:6px">学习中有疑惑，点「提问」，AI 会结合本课内容回答，问答会留在这节课里。</div>'}</div>`;
}

// ------------------------------------------------------------------ 账号与同步（Supabase，规则见 docs/SYNC.md）

const SUPA_URL = 'https://iovsvxbcoktihubvkffg.supabase.co';
const SUPA_KEY = 'sb_publishable_T2d0JTqq-SGGOH3t8onh2w_gamQQULB';

function mergeSync(a, b) {
  const uni = (x, y) => [...new Set([...(x || []), ...(y || [])].map(String))].sort();
  const maxMap = (x, y) => { const o = {}; for (const m of [x || {}, y || {}]) for (const k in m) if (!(k in o) || m[k] > o[k]) o[k] = m[k]; return o; };
  const out = { v: 1, done: uni(a.done, b.done), checkins: uni(a.checkins, b.checkins), askDel: uni(a.askDel, b.askDel),
    best: maxMap(a.best, b.best), seen: maxMap(a.seen, b.seen),
    answered: Math.max(a.answered || 0, b.answered || 0), correct: Math.max(a.correct || 0, b.correct || 0), daily: {}, flags: {}, asks: {} };
  for (const src of [a.daily || {}, b.daily || {}]) for (const day in src) {
    const cur = (out.daily[day] ||= { lessons: 0, answers: 0, reviews: 0 });
    for (const k of ['lessons', 'answers', 'reviews']) cur[k] = Math.max(cur[k], src[day][k] || 0);
  }
  for (const src of [a.flags || {}, b.flags || {}]) for (const k in src) {
    if (!out.flags[k] || src[k][1] > out.flags[k][1]) out.flags[k] = src[k];
  }
  const del = new Set(out.askDel);
  for (const src of [a.asks || {}, b.asks || {}]) for (const l in src) {
    const m = (out.asks[l] ||= new Map());
    for (const it of src[l] || []) { const id = it.id || String(it.t); if (!del.has(id) && !m.has(id)) m.set(id, it); }
  }
  for (const l in out.asks) { const list = [...out.asks[l].values()].sort((x, y) => x.t - y.t); if (list.length) out.asks[l] = list; else delete out.asks[l]; }
  return out;
}

const USER_DOMAIN = '@users.d2up.app';
const normalizeUser = (u) => { u = String(u || '').trim().toLowerCase(); return /^[a-z0-9_]{3,20}$/.test(u) ? u : null; };

const Sync = (() => {
  const KEY = 'd2up_account';
  let s; try { s = JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { s = {}; }
  const keep = () => localStorage.setItem(KEY, JSON.stringify(s));
  let timer = null, running = false;
  async function api(method, path, body, bearer) {
    const headers = { apikey: SUPA_KEY, 'Content-Type': 'application/json' };
    if (bearer) headers.Authorization = `Bearer ${bearer}`;
    if (path.startsWith('/rest/') && method === 'POST') headers.Prefer = 'resolution=merge-duplicates,return=minimal';
    const r = await fetch(SUPA_URL + path, { method, headers, body: body ? JSON.stringify(body) : undefined });
    const text = await r.text();
    let data = {}; try { data = text ? JSON.parse(text) : {}; } catch (e) { data = {}; }
    if (!r.ok) throw new Error(`${data.code || ''} ${data.msg || data.message || data.error_description || text}`.trim());
    return data;
  }
  const friendly = (m) => /Invalid login credentials/.test(m) ? '用户名或密码不对' : /Email not confirmed/.test(m) ? '账号未激活：服务器开着邮箱确认，请联系管理员关闭'
    : /already registered|already exists/.test(m) ? '这个用户名已被注册，换一个或直接登录' : /Password should be/.test(m) ? '密码至少 6 位'
    : /rate limit/.test(m) ? '操作太频繁，请稍后再试'
    : /PGRST205/.test(m) ? '服务器还没建表，请先运行 docs/supabase.sql' : m || '网络错误';
  function session(r, email) {
    Object.assign(s, { access: r.access_token, refresh: r.refresh_token, expires: Date.now() / 1000 + (r.expires_in || 3600) });
    if (r.user) Object.assign(s, { uid: r.user.id, email: r.user.email || email });
    keep();
  }
  async function token() {
    if (Date.now() / 1000 > (s.expires || 0) - 60) session(await api('POST', '/auth/v1/token?grant_type=refresh_token', { refresh_token: s.refresh }), s.email);
    return s.access;
  }
  const exportLocal = () => { const d = S.d; return { v: 1, done: d.done, checkins: d.checkins, best: d.best, seen: d.seen, daily: d.daily,
    answered: d.answered, correct: d.correct, asks: d.asks, askDel: d.askDel,
    flags: Object.assign({}, ...d.wrong.map((r) => ({ ['w:' + r]: [1, 0] })), ...d.mastered.map((r) => ({ ['m:' + r]: [1, 0] })), d.flags) }; };
  function importMerged(m) {
    const d = S.d;
    Object.assign(d, { done: m.done, checkins: m.checkins, best: m.best, seen: m.seen, daily: m.daily, answered: m.answered,
      correct: m.correct, asks: m.asks, askDel: m.askDel, flags: m.flags });
    d.wrong = Object.keys(m.flags).filter((k) => k.startsWith('w:') && m.flags[k][0] === 1).map((k) => k.slice(2));
    d.mastered = Object.keys(m.flags).filter((k) => k.startsWith('m:') && m.flags[k][0] === 1).map((k) => k.slice(2));
    localStorage.setItem('d2up_v1', JSON.stringify(d));
  }
  async function sync() {
    if (!s.refresh || running) return null;
    running = true;
    try {
      const access = await token();
      const rows = await api('GET', `/rest/v1/user_data?select=data&user_id=eq.${s.uid}`, null, access);
      const remote = (rows[0] && rows[0].data) || {};
      const merged = mergeSync(exportLocal(), remote);
      importMerged(merged);
      if (JSON.stringify(merged) !== JSON.stringify(mergeSync(remote, {}))) {
        await api('POST', '/rest/v1/user_data?on_conflict=user_id', { user_id: s.uid, data: merged, updated_at: new Date().toISOString() }, access);
      }
      s.synced = Date.now(); keep();
      return null;
    } catch (e) {
      if (/refresh_token|Invalid Refresh Token/.test(e.message)) { s = {}; keep(); return '登录已过期，请重新登录'; }
      return friendly(e.message);
    } finally { running = false; }
  }
  return {
    loggedIn: () => !!s.refresh, synced: () => s.synced || 0,
    email: () => (s.email || '').replace(USER_DOMAIN, ''),
    async signIn(username, password, signUp) {
      const user = normalizeUser(username);
      if (!user) return '用户名需 3-20 位，只能用字母、数字和下划线';
      const email = user + USER_DOMAIN;
      try {
        const r = await api('POST', signUp ? '/auth/v1/signup' : '/auth/v1/token?grant_type=password', { email, password });
        if (!r.access_token) return signUp ? '注册成功，但服务器开着邮箱确认，暂时无法登录，请联系管理员关闭' : '登录失败';
        session(r, email); return null;
      } catch (e) { return friendly(e.message); }
    },
    logout() { s = {}; keep(); },
    sync,
    soon() { if (!s.refresh) return; clearTimeout(timer); timer = setTimeout(sync, 3000); },
  };
})();

function accountDialog() {
  if (Sync.loggedIn()) {
    const t = Sync.synced();
    const dlg = dialog('账号与同步', `<div style="font-weight:700;font-size:16px">用户名：${esc(Sync.email())}</div>
      <div class="sub">${t ? '上次同步：' + new Date(t).toLocaleString() : '还没同步过'}</div>
      <div class="hint" style="margin-top:8px">同步内容：学习进度、考试分数、错题、打卡、问答笔记。API Key 不上传。</div>
      <button class="btn" id="a-sync">立即同步</button><button class="btn gray" id="a-out">退出登录</button>`);
    dlg.querySelector('#a-sync').onclick = async () => { const e = await Sync.sync(); toast(e ? '同步失败：' + e : '同步完成'); dlg.close(); route(); };
    dlg.querySelector('#a-out').onclick = () => { if (confirm('退出后本机数据保留，不再同步。确定退出？')) { Sync.logout(); dlg.close(); route(); } };
    return;
  }
  const input = (id, type, ph) => `<input id="${id}" type="${type}" placeholder="${ph}" style="width:100%;padding:10px;border:1px solid var(--line);border-radius:10px;font:inherit;margin-top:10px">`;
  const dlg = dialog('账号与同步', `<div class="sub">登录后，问答笔记、学习进度和打卡会保存到账号，换设备登录即可继续。本机已有的数据会自动合并上去。没有邮箱绑定，密码忘了无法找回，请记好。</div>
    ${input('a-email', 'text', '用户名（字母、数字、下划线，3-20 位）')}${input('a-pass', 'password', '密码（至少 6 位）')}
    <div style="display:flex;gap:10px"><button class="btn" id="a-in">登录</button><button class="btn soft" id="a-up">注册</button></div>`);
  const go2 = async (signUp) => {
    const email = dlg.querySelector('#a-email').value.trim(), pass = dlg.querySelector('#a-pass').value;
    if (!normalizeUser(email) || pass.length < 6) return toast('用户名需 3-20 位字母、数字或下划线，密码至少 6 位');
    toast(signUp ? '正在注册' : '正在登录');
    const e = await Sync.signIn(email, pass, signUp);
    if (e) return toast(e);
    const se = await Sync.sync();
    toast(se ? '已登录，同步失败：' + se : '登录成功，已同步'); dlg.close(); route();
  };
  dlg.querySelector('#a-in').onclick = () => go2(false);
  dlg.querySelector('#a-up').onclick = () => go2(true);
}

// ------------------------------------------------------------------ 路由

function go(hash) { location.hash = hash; }
function route() {
  const [path, query] = location.hash.slice(1).split('?');
  const q = new URLSearchParams(query || '');
  const parts = path.split('/').filter(Boolean);
  window.scrollTo(0, 0);
  if (!S.d.onboarded) return onboarding();
  const track = C.trackById[S.d.track] || C.tracks[0];
  setAccent(track.color);
  if (parts[0] === 'lesson') return lessonPage(parts[1]);
  if (parts[0] === 'ask') return askPage(parts[1]);
  if (parts[0] === 'quiz') return quizPage(q);
  if (parts[0] === 'interview') return interviewPage(q);
  return home(parts[0] || 'learn', track);
}

function topbar(title, sub) {
  return `<div class="topbar"><button onclick="history.length > 1 ? history.back() : go('')" aria-label="返回">←</button><div class="grow"><div class="t">${esc(title)}</div>${sub ? `<div class="hint">${esc(sub)}</div>` : ''}</div></div>`;
}
function showNav(tab) {
  $nav.hidden = false;
  document.body.classList.remove('nonav');
  $nav.innerHTML = '<div class="brand">D2UP<small>每天进步一点点</small></div>' + [['learn', '📖', '学习'], ['exam', '📝', '考试'], ['checkin', '👤', '我的']]
    .map(([k, ic, n]) => `<button class="${k === tab ? 'on' : ''}" onclick="go('${k}')"><span class="ic">${ic}</span>${n}</button>`).join('');
}
/** 子页面：手机上隐藏底栏；宽屏保留侧边栏但不高亮。 */
const hideNav = () => { showNav(''); document.body.classList.add('nonav'); };

// ------------------------------------------------------------------ 首次选方向

function onboarding() {
  hideNav(); setAccent('#4F46E5');
  $app.innerHTML = `<h1 style="color:#4F46E5;font-size:34px;margin-top:24px">D2UP</h1>
    <div class="sub">每天进步一点点。选择你想主攻的方向：</div>
    ${C.tracks.map((t) => `<div class="action" style="margin-top:14px;padding:16px" data-t="${t.id}">
      <div class="mark" style="width:48px;height:48px;border-radius:14px;background:${t.color};color:#fff;font-size:20px">${esc(t.title[0])}</div>
      <div class="grow"><div class="t" style="font-size:17px">${esc(t.title)}</div><div class="sub">${esc(t.subtitle)}</div>
      <div style="color:${t.color};font-size:12px">${t.lessons.length} 课 · ${t.lessons.reduce((n, l) => n + l.quiz.length, 0)} 道题</div></div></div>`).join('')}
    <div class="hint" style="text-align:center;margin-top:18px">之后可随时切换方向</div>`;
  $app.querySelectorAll('[data-t]').forEach((el) => el.onclick = () => {
    S.d.track = el.dataset.t; S.d.onboarded = true; S.save(); go('learn'); route();
  });
}

// ------------------------------------------------------------------ 首页三个页签

function trackChips(current) {
  return `<div class="chips">${C.tracks.map((t) => `<button class="${t.id === current.id ? 'on' : ''}" style="${t.id === current.id ? `background:${t.color}` : ''}" data-track="${t.id}">${esc(t.title)}</button>`).join('')}</div>`;
}
function bindChips() {
  $app.querySelectorAll('[data-track]').forEach((el) => el.onclick = () => { S.d.track = el.dataset.track; S.save(); route(); });
}
const countQuiz = (t) => t.lessons.reduce((n, l) => n + l.quiz.length, 0);
const countIv = (t) => t.lessons.reduce((n, l) => n + l.interview.length, 0);

function checkinCard(withWeek) {
  const t = S.today(), checked = S.checkedIn(), can = S.canCheckIn();
  let week = '';
  if (withWeek) {
    const d = new Date(); d.setDate(d.getDate() - (d.getDay() + 6) % 7);
    week = '<div class="week">' + '一二三四五六日'.split('').map((n) => {
      const date = fmtDate(d), on = S.d.checkins.includes(date), isToday = date === today();
      const cell = `<div><div style="${isToday ? 'color:var(--accent);font-weight:700' : ''}">${n}</div><div class="dot ${on ? 'on' : isToday ? 'today' : ''}">${on ? '✓' : d.getDate()}</div></div>`;
      d.setDate(d.getDate() + 1); return cell;
    }).join('') + '</div>';
  }
  return `<div class="card"><div class="row"><div class="grow"><h2 style="color:${checked ? 'var(--green)' : ''}">${checked ? '今日已打卡 ✓' : '今日打卡'}</h2>
    <div class="sub">今天学完 ${t.lessons} 课 · 复习 ${t.reviews} 次 · 答题 ${t.answers} 道</div></div>
    ${checked ? '' : `<button class="btn" style="width:auto;margin:0" id="checkin" ${can ? '' : 'disabled'}>${can ? '立即打卡' : '未解锁'}</button>`}</div>
    ${!checked && !can ? `<div class="hint" style="margin-top:6px">完成今日推荐的考试、做一次复习考试，或答 ${CHECKIN_MIN_ANSWERS} 道题，即可打卡</div>` : ''}${week}</div>`;
}
function bindCheckin() {
  const b = document.getElementById('checkin');
  if (b) b.onclick = () => { if (S.canCheckIn()) { S.checkIn(); toast(`打卡成功！已连续 ${streakCurrent(S.d.checkins)} 天`); route(); } };
}

function home(tab, track) {
  showNav(tab);
  if (tab === 'exam') return examTab(track);
  if (tab === 'checkin') return checkinTab(track);
  const rec = todayLesson(track);
  const studied = S.isDone(rec.id), reviewed = S.today().reviews > 0, checked = S.checkedIn();
  const next = nextLesson(track);
  let goLabel, goAction, goSoft = false;
  if (!studied) { goLabel = rec.id === S.d.last[track.id] ? '继续学习' : '开始学习'; goAction = `go('lesson/${rec.id}')`; }
  else if (!reviewed) { goLabel = '开始复习考试（10 题）'; goAction = "go('quiz?mode=review&count=10')"; }
  else { goSoft = true; goLabel = next ? '今日任务完成 · 再学一课' : '再来一组复习'; goAction = next ? `go('lesson/${next.id}')` : "go('quiz?mode=review&count=10')"; }
  const done = new Set(S.d.done);
  const finished = track.lessons.filter((l) => done.has(l.id)).length;
  const hour = new Date().getHours();
  const greet = hour < 6 ? '夜深了' : hour < 12 ? '早上好' : hour < 18 ? '下午好' : '晚上好';
  $app.innerHTML = `<div class="row"><div class="grow"><h1 style="color:var(--accent)">D2UP</h1><div class="sub">${greet}，今天也来进步一点</div></div>
      <button class="streak" onclick="go('checkin')">🔥 ${streakCurrent(S.d.checkins)} 天</button>
</div>
    <div class="g2"><div class="card"><div class="row"><div class="grow" style="color:var(--accent);font-size:12px;font-weight:700">今日推荐 · ${esc(track.title)}</div><span class="hint">约 ${rec.minutes} 分钟</span></div>
      <div style="font-size:20px;font-weight:700;margin-top:6px">${esc(rec.title)}</div><div class="sub">${esc(rec.summary)}</div>
      ${rec.keypoints.slice(0, 3).map((k) => `<div style="font-size:12.5px;color:#454B59;margin-top:2px">· ${rich(k)}</div>`).join('')}
      <div class="steps3"><span class="${studied ? 'done' : ''}"><b>${studied ? '✓' : 1}</b>学习+考试</span><span class="${reviewed ? 'done' : ''}"><b>${reviewed ? '✓' : 2}</b>复习考试</span><span class="${checked ? 'done' : ''}"><b>${checked ? '✓' : 3}</b>打卡</span></div>
      <button class="btn ${goSoft ? 'soft' : ''}" onclick="${goAction}">${goLabel}</button></div>
    ${checkinCard(true)}</div>
    <div class="section">选择方向</div>${trackChips(track)}
    <div class="hero" style="background:linear-gradient(135deg, ${track.color}, ${dark(track.color, 0.3)})">
      <div style="font-size:22px;font-weight:700">${esc(track.title)}</div><div style="opacity:.85;font-size:13px">${esc(track.subtitle)}</div>
      <div class="bar"><i style="width:${track.lessons.length ? finished * 100 / track.lessons.length : 0}%"></i></div>
      <div style="font-size:12px;opacity:.9;margin-top:8px">已学 ${finished}/${track.lessons.length} 课 · ${countQuiz(track)} 道练习 · ${countIv(track)} 道面试题</div>
      <div class="actions"><button style="background:rgba(255,255,255,.2);color:#fff" id="jd">岗位要求</button>
      <button style="background:#fff;color:${dark(track.color, 0.1)}" onclick="${next ? `go('lesson/${next.id}')` : "go('exam')"}">${next ? (finished ? '继续学习' : '开始学习') : '全部学完 · 去考试'}</button></div></div>
    <div class="chapters">${track.chapters.map((ch) => `<div class="chap"><div class="row" style="margin:22px 0 8px"><h2 class="grow">${esc(ch.title)}</h2><span class="hint">${ch.lessons.filter((l) => done.has(l.id)).length}/${ch.lessons.length}</span></div>
      <div class="list">${ch.lessons.map((l) => {
        const isDone = done.has(l.id), best = S.best(l.id);
        return `<div class="item" onclick="go('lesson/${l.id}')"><div class="mark" style="background:${isDone ? 'var(--accent)' : 'var(--accent-l)'};color:${isDone ? '#fff' : 'var(--accent)'}">${isDone ? '✓' : l.index + 1}</div>
          <div class="grow"><div class="t">${esc(l.title)}</div><div class="s">${esc(l.summary)}</div>
          <div class="hint" style="margin-top:4px">${esc(l.level)} · ${l.minutes} 分钟 ${l.tags.slice(0, 2).map((t) => `<span class="chip" style="margin-left:6px">${esc(t)}</span>`).join('')}${best >= 0 ? `<span style="color:${best >= 80 ? 'var(--green)' : '#EA580C'}">考试 ${best}%</span>` : ''}</div></div>
          ${l === next ? '<span class="chip" style="background:var(--accent);color:#fff">下一课</span>' : ''}</div>`;
      }).join('')}</div></div>`).join('')}</div>`;
  bindChips(); bindCheckin();
  document.getElementById('jd').onclick = () => dialog(`${track.title} · 岗位要求`,
    `<div class="sub">${esc(track.intro)}</div>${track.jd.map((j) => `<h2 style="color:var(--accent);margin-top:16px">${esc(j.role)}</h2>${j.points.map((p) => `<div style="margin-top:4px">• ${esc(p)}</div>`).join('')}`).join('')}`);
}

function dialog(title, html) {
  const dlg = document.createElement('dialog');
  dlg.innerHTML = `<h2 style="font-size:18px">${esc(title)}</h2><div style="max-height:65vh;overflow:auto;margin-top:8px">${html}</div><button class="btn gray">关闭</button>`;
  dlg.querySelector('.btn.gray').onclick = () => dlg.close();
  dlg.addEventListener('close', () => dlg.remove());
  document.body.appendChild(dlg); dlg.showModal();
  return dlg;
}

function actionCard(title, sub, color, hash) {
  return `<div class="action" onclick="go('${hash}')"><i style="background:${color}"></i><div class="grow"><div class="t">${esc(title)}</div><div class="sub">${esc(sub)}</div></div><span class="hint" style="font-size:22px">›</span></div>`;
}

function examTab(track) {
  const learned = S.d.done.length, answered = S.d.answered;
  const rate = answered ? Math.round(S.d.correct * 100 / answered) : 0;
  $app.innerHTML = `<h1>考试</h1><div class="sub">学完就考，定期复习，把知识记牢</div><div style="margin-top:14px">${trackChips(track)}</div>
    <div class="card stats"><div><b style="color:var(--accent)">${answered}</b><small>累计答题</small></div><div><b style="color:var(--accent)">${rate}%</b><small>正确率</small></div>
      <div><b style="color:#E5484D">${S.d.wrong.length}</b><small>错题</small></div><div><b style="color:var(--green)">${S.d.mastered.length}</b><small>已掌握面试题</small></div></div>
    <div class="exam-grid"><div><div class="section">复习考试</div>
    ${actionCard('复习考试 · 10 题', learned ? `从已学的 ${learned} 课里抽题，错题和久未复习的优先` : '学完第一课后开放', '#16A34A', 'quiz?mode=review&count=10')}
    ${learned >= 3 ? actionCard('综合复习 · 20 题', '覆盖更多已学内容，适合周末回顾', '#0D9488', 'quiz?mode=review&count=20') : ''}
    <div class="section">面试问答</div>
    ${actionCard(`面试卡 · ${track.title}`, `${countIv(track)} 道题，先自己说，再看参考答案`, '#7C5CFF', `interview?mode=track&key=${track.id}`)}
    ${actionCard('高频面试题 · 全方向', '汇总所有标记为「高频」的问题', '#F59E0B', 'interview?mode=hot')}</div>
    <div><div class="section">自由练习 · ${esc(track.title)}</div>
    ${actionCard('随机 10 题', `从「${track.title}」全部 ${countQuiz(track)} 道题中抽取`, 'var(--accent)', `quiz?mode=random&track=${track.id}&count=10`)}
    ${actionCard('全方向混合 20 题', '五个方向一起练，模拟综合笔试', '#0EA5E9', 'quiz?mode=random&count=20')}
    ${actionCard(`错题本 (${S.d.wrong.length})`, '答错的题自动收录，答对后移出', '#E5484D', 'quiz?mode=wrong')}</div></div>
    <div class="section">课后考试 · 按课程</div>
    <div class="list">${track.lessons.map((l) => {
      const best = S.best(l.id), isDone = S.isDone(l.id);
      return `<div class="item" onclick="go('quiz?mode=lesson&lesson=${l.id}')"><div class="grow" style="color:${isDone ? 'var(--text)' : 'var(--sub)'}">${isDone ? '✓ ' : ''}${esc(l.title)}</div><span style="font-size:12px;color:${best >= 80 ? 'var(--green)' : 'var(--hint)'}">${best >= 0 ? best + '%' : l.quiz.length + ' 题'}</span></div>`;
    }).join('')}</div>`;
  bindChips();
}

let calOffset = 0;
function checkinTab(track) {
  const ck = S.d.checkins;
  const m = new Date(); m.setDate(1); m.setMonth(m.getMonth() + calOffset);
  const lead = (m.getDay() + 6) % 7, days = new Date(m.getFullYear(), m.getMonth() + 1, 0).getDate();
  let cells = '一二三四五六日'.split('').map((n) => `<div class="n">${n}</div>`).join('');
  for (let i = 0; i < Math.ceil((lead + days) / 7) * 7; i++) {
    const day = i - lead + 1;
    if (day < 1 || day > days) { cells += '<div></div>'; continue; }
    const date = `${m.getFullYear()}-${pad2(m.getMonth() + 1)}-${pad2(day)}`, a = S.on(date);
    const cls = ck.includes(date) ? 'on' : date === today() ? 'today' : a.lessons || a.answers || a.reviews ? 'active' : '';
    cells += `<div><div class="d ${cls}">${day}</div></div>`;
  }
  const answered = S.d.answered, total = allLessons().length;
  const t = Sync.synced(), name = Sync.loggedIn() ? Sync.email() : '未登录';
  const rows = [
    ['s-acc', '账号与同步', Sync.loggedIn() ? esc(name) + ' · 多设备同步已开启' : '未登录，登录后笔记和进度可在多设备共享'],
    ['s-ai', 'AI 问答设置', S.d.ai.key ? '已配置 · ' + esc(S.d.ai.model) : '未配置，学习时提问需要 API Key'],
    ['s-track', '主攻方向', `当前：${esc(track.title)} · 点击重新选择`],
    ['s-apk', '下载安卓 App', '扫码下载，登录同一账号即可同步'],
  ];
  $app.innerHTML = `<h1>我的</h1>
    <div class="action" id="acc" style="padding:16px;margin-top:14px"><div class="mark" style="width:52px;height:52px;border-radius:26px;font-size:22px;background:${Sync.loggedIn() ? 'var(--accent)' : '#C5CAD4'};color:#fff">${Sync.loggedIn() ? esc(name[0].toUpperCase()) : '?'}</div>
      <div class="grow"><div class="t" style="font-size:18px">${esc(name)}</div><div class="sub">${!Sync.loggedIn() ? '登录后，笔记和进度可在多设备共享' : t ? '已同步 · ' + new Date(t).toLocaleString() : '还没同步过'}</div></div>
      <span class="chip" style="background:var(--accent);color:#fff;font-size:13px;padding:4px 12px">${Sync.loggedIn() ? '管理' : '登录 / 注册'}</span></div>
    <div class="g2"><div>
    <div class="hero" style="background:linear-gradient(135deg,#FF8A3D,#EF4444)"><div style="font-size:13px;opacity:.85">当前连续</div>
      <div style="font-size:36px;font-weight:700">${streakCurrent(ck)} 天</div><div style="font-size:13px;opacity:.9">最长连续 ${streakLongest(ck)} 天 · 累计打卡 ${ck.length} 天</div></div>
    ${checkinCard(false)}
    <div class="card"><div class="row"><button class="icon-btn" style="background:none" id="prev">‹</button><h2 class="grow" style="text-align:center">${m.getFullYear()} 年 ${m.getMonth() + 1} 月</h2>
      <button class="icon-btn" style="background:none" id="next" ${calOffset < 0 ? '' : 'disabled'}>›</button></div>
      <div class="cal">${cells}</div><div class="hint" style="text-align:center;margin-top:10px">深色：已打卡 · 浅色：有学习未打卡</div></div></div><div>
    <div class="card"><h2>学习统计</h2><div class="stats" style="margin-top:12px"><div><b style="color:var(--accent)">${S.d.done.length}/${total}</b><small>已学课程</small></div>
      <div><b style="color:var(--accent)">${answered}</b><small>答题</small></div><div><b style="color:var(--accent)">${answered ? Math.round(S.d.correct * 100 / answered) : 0}%</b><small>正确率</small></div></div>
      ${C.tracks.map((t) => { const n = t.lessons.filter((l) => S.isDone(l.id)).length; return `<div class="row" style="margin-top:10px;font-size:13px"><span style="width:96px">${esc(t.title)}</span><div class="progress grow"><i style="width:${n * 100 / t.lessons.length}%;background:${t.color}"></i></div><span class="sub" style="width:44px;text-align:right">${n}/${t.lessons.length}</span></div>`; }).join('')}</div>
    <div class="section">设置</div>
    <div class="list">${rows.map(([id, title, sub]) => `<div class="item" id="${id}"><div class="grow"><div style="font-size:15px">${title}</div><div class="hint">${sub}</div></div><span class="hint" style="font-size:20px">›</span></div>`).join('')}</div></div></div>`;
  bindCheckin();
  document.getElementById('acc').onclick = accountDialog;
  document.getElementById('s-acc').onclick = accountDialog;
  document.getElementById('s-ai').onclick = () => aiSettings(route);
  document.getElementById('s-track').onclick = () => { S.d.onboarded = false; S.save(); route(); };
  document.getElementById('s-apk').onclick = () => {
    const dlg = dialog('下载安卓 App', `<div style="text-align:center"><img src="${APK_QR}?v=${window.D2UP_VERSION || ''}" alt="下载二维码" style="width:220px;height:220px;image-rendering:pixelated">
      <div class="sub">用手机浏览器扫码下载安装</div><div class="hint" style="margin-top:4px">装好后登录同一账号，进度和笔记自动同步</div></div>
      <a class="btn" href="${APK_URL}" style="text-decoration:none">直接下载 APK</a>`);
    return dlg;
  };
  document.getElementById('prev').onclick = () => { calOffset--; route(); };
  document.getElementById('next').onclick = () => { if (calOffset < 0) { calOffset++; route(); } };
}

// ------------------------------------------------------------------ 课程页

function lessonPage(id) {
  const l = C.lessonById[id];
  if (!l) return go('learn');
  hideNav(); setAccent(l.track.color);
  S.d.last[l.track.id] = l.id; S.save();
  const accent = l.track.color, done = S.isDone(l.id), best = S.best(l.id);
  const prev = l.track.lessons[l.index - 1], next = l.track.lessons[l.index + 1];
  const heads = l.blocks.map((b, i) => [b, i]).filter(([b]) => b.type === 'heading');
  const side = `<aside class="side"><button class="btn" id="fab2" style="margin-top:12px">💬 提问</button>
    <div class="hint" style="margin-top:6px;text-align:center">选中正文里的文字，可引用它提问</div>
    <div class="card"><div class="sub" style="font-weight:700">目录</div>
      ${heads.map(([b, i]) => `<a class="toc" data-go="${i}">${esc(b.text)}</a>`).join('')}</div>
    ${keypointsHtml(l.keypoints).replace('class="keypoints"', 'class="keypoints" style="margin-top:12px"')}
    ${askSummary(l)}
    <button class="btn ${done ? 'soft' : ''}" onclick="go('quiz?mode=lesson&lesson=${l.id}')">${done ? `重新考试（${l.quiz.length} 题）` : '学完了，开始课后考试'}</button>
    <button class="btn gray" style="margin-top:8px" onclick="go('interview?mode=lesson&key=${l.id}')">面试问答练习（${l.interview.length}）</button></aside>`;
  $app.innerHTML = `${topbar(l.track.title, l.chapter.title)}<div class="lesson-wrap"><div class="lesson">
    <div><span class="chip" style="background:var(--accent);color:#fff">第 ${l.index + 1} 课</span>${l.tags.map((t) => `<span class="chip">${esc(t)}</span>`).join('')}</div>
    <h1>${esc(l.title)}</h1><div class="hint">${esc(l.level)} · 约 ${l.minutes} 分钟 · ${l.quiz.length} 道练习 · ${l.interview.length} 道面试题</div>
    <div class="summary">${esc(l.summary)}</div>
    <div class="hint" style="margin-top:8px">💡 选中任意一段文字，点右下角按钮引用它提问；提过问的原文会加下划线，点开看笔记</div>
    ${l.keypoints.length ? `<div class="sub" style="margin-top:8px">本课你将学到：${l.keypoints.map(esc).join('；')}</div>` : ''}
    ${l.blocks.map((b, i) => block(b, accent).replace('<div class="blk', `<div data-bi="${i}" class="blk`)).join('')}
    ${keypointsHtml(l.keypoints)}
    <div style="text-align:center;margin-top:20px;font-size:12.5px;color:${done ? 'var(--green)' : 'var(--sub)'}">${done ? `✓ 已完成本课 · 考试最佳 ${Math.max(best, 0)}%` : `考完 ${l.quiz.length} 道题即完成本课，题目都来自上面的内容`}</div>
    <button class="btn ${done ? 'soft' : ''}" style="margin-top:8px" onclick="go('quiz?mode=lesson&lesson=${l.id}')">${done ? `重新考试（${l.quiz.length} 题）` : '学完了，开始课后考试'}</button>
    <div class="action" onclick="go('interview?mode=lesson&key=${l.id}')" style="justify-content:center;text-align:center;margin-top:10px"><div><div class="t" style="color:#7C5CFF">面试问答练习</div><div class="sub">${l.interview.length} 道开放题，练习口述表达</div></div></div>
    <div class="narrow-only">${askSummary(l)}</div>
    <div class="lnav"><button ${prev ? `onclick="go('lesson/${prev.id}')"` : 'disabled'}>‹ 上一课${prev ? `<br>${esc(prev.title)}` : ''}</button>
      <button ${next ? `onclick="go('lesson/${next.id}')"` : 'disabled'}>下一课 ›${next ? `<br>${esc(next.title)}` : ''}</button></div><div style="height:70px"></div></div>${side}</div>
    <button class="fab" id="fab">💬 提问</button>`;
  $app.querySelectorAll('[data-go]').forEach((a) => a.onclick = () => $app.querySelector(`[data-bi="${a.dataset.go}"]`).scrollIntoView({ behavior: 'smooth', block: 'start' }));
  const fab = document.getElementById('fab');
  const selected = () => {
    const sel = window.getSelection(), t = sel ? sel.toString().trim() : '';
    return t && $app.querySelector('.lesson').contains(sel.anchorNode) ? t : '';
  };
  const blockOf = (node) => { const el = node && (node.nodeType === 1 ? node : node.parentElement); const b = el && el.closest('[data-bi]'); return b ? +b.dataset.bi : -1; };
  decorateNotes(l);
  const fab2 = document.getElementById('fab2');
  document.onselectionchange = () => { if (fab.isConnected) fab.textContent = fab2.textContent = selected() ? '💬 问选中的内容' : '💬 提问'; };
  const ask = () => {
    const t = selected();
    if (t) sessionStorage.setItem('d2up_quote', JSON.stringify({ lesson: l.id, quote: t.slice(0, 300), block: blockOf(window.getSelection().anchorNode) }));
    go('ask/' + l.id);
  };
  fab.onmousedown = fab2.onmousedown = (e) => e.preventDefault();
  fab.onclick = fab2.onclick = ask;
}

// ------------------------------------------------------------------ 考试页

function quizPage(q) {
  hideNav();
  const mode = q.get('mode') || 'random';
  let refs = [], title;
  const build = () => {
    refs = [];
    if (mode === 'lesson') {
      const l = C.lessonById[q.get('lesson')];
      title = l ? `课后考试 · ${l.title}` : '课后考试';
      if (l) { setAccent(l.track.color); refs = l.quiz.map((_, i) => ref(l, i)); }
    } else if (mode === 'review') {
      title = '复习考试'; refs = reviewRefs(+q.get('count') || 10);
    } else if (mode === 'wrong') {
      title = '错题本';
      for (const r of [...S.d.wrong]) { const x = byRef(r); if (x && x.index < x.lesson.quiz.length) refs.push(r); else S.removeWrong(r); }
      shuffle(refs);
    } else {
      const only = C.trackById[q.get('track') || ''];
      title = only ? `${only.title} · 随机练习` : '全方向混合练习';
      refs = shuffle((only ? only.lessons : allLessons()).flatMap((l) => l.quiz.map((_, i) => ref(l, i)))).slice(0, +q.get('count') || 10);
    }
  };
  build();
  if (!refs.length) {
    const [t, h] = mode === 'wrong' ? ['错题本是空的', '答错的题会自动收录到这里'] : mode === 'review' ? ['还没有学完的课', '先学完一课并通过课后考试，再来复习'] : ['暂无题目', '换个方向试试'];
    $app.innerHTML = `${topbar(title)}<div class="empty"><h2>${t}</h2><div class="sub" style="margin-top:8px">${h}</div></div>`;
    return;
  }
  let pos = 0, correct = 0, missed = [];
  const show = () => {
    window.scrollTo(0, 0);
    const r = refs[pos], { lesson, index } = byRef(r), qz = lesson.quiz[index], accent = lesson.track.color;
    $app.innerHTML = `${topbar(title, `${refs.length} 道题`)}
      <div class="qbar"><div class="progress grow"><i style="width:${(pos + 1) * 100 / refs.length}%;background:${accent}"></i></div><b class="sub">${pos + 1} / ${refs.length}</b></div>
      <div style="margin-top:18px"><span class="chip" style="background:${light(accent, 0.88)};color:${dark(accent, 0.2)}">${esc(lesson.track.title)} · ${esc(lesson.title)}</span></div>
      <div class="qtext">${rich(qz.q)}</div>
      ${qz.options.map((o, i) => `<button class="opt" data-i="${i}">${String.fromCharCode(65 + i)}.&nbsp; ${rich(o)}</button>`).join('')}
      <div id="after" hidden><div class="explain"><b id="verdict"></b><div style="margin-top:4px">${rich(qz.explain)}</div></div>
      <button class="btn" style="background:${accent}" id="nextq">${pos + 1 < refs.length ? '下一题' : '查看结果'}</button></div>`;
    let answered = false;
    $app.querySelectorAll('.opt').forEach((el) => el.onclick = () => {
      if (answered) return; answered = true;
      const choice = +el.dataset.i, ok = choice === qz.answer;
      S.recordAnswer(r, ok);
      if (ok) correct++; else missed.push(r);
      $app.querySelectorAll('.opt').forEach((o, j) => { if (j === qz.answer) o.classList.add('right'); else if (j === choice) o.classList.add('wrong'); });
      const v = document.getElementById('verdict');
      v.textContent = ok ? '✓ 回答正确' : `✗ 正确答案是 ${String.fromCharCode(65 + qz.answer)}`;
      v.style.color = ok ? 'var(--green)' : 'var(--red)';
      document.getElementById('after').hidden = false;
      document.getElementById('nextq').scrollIntoView({ behavior: 'smooth', block: 'end' });
    });
    document.getElementById('nextq').onclick = () => { pos++; pos < refs.length ? show() : result(); };
  };
  const result = () => {
    window.scrollTo(0, 0);
    const pct = Math.round(correct * 100 / refs.length);
    const exam = mode === 'lesson' ? C.lessonById[q.get('lesson')] : null;
    let first = false;
    if (exam) { first = !S.isDone(exam.id); S.recordScore(exam.id, pct); S.markDone(exam.id); } else if (mode === 'review') S.recordReview();
    const color = pct >= 80 ? 'var(--green)' : pct >= 60 ? '#F59E0B' : 'var(--red)';
    const comment = pct === 100 ? '全对，太强了！' : pct >= 80 ? '掌握得不错' : pct >= 60 ? '还差一点，回看错题' : '建议回到课程再学一遍';
    $app.innerHTML = `${topbar(title)}<div class="card score" style="margin-top:24px"><b style="color:${color}">${pct}%</b><div>答对 ${correct} / ${refs.length}</div><div class="sub">${comment}</div>
      ${first ? '<div style="color:var(--green);font-weight:700;margin-top:6px">本课已完成，已计入学习进度</div>' : ''}
      ${!S.checkedIn() && S.canCheckIn() ? '<div style="color:#EA580C;font-weight:700;margin-top:10px">今日打卡已解锁，回首页打卡吧</div>' : ''}</div>
      ${exam ? keypointsHtml(exam.keypoints) : ''}
      ${exam && pct < 60 ? `<button class="btn" style="background:#FFEDD5;color:#C2410C" onclick="go('lesson/${exam.id}')">回看课程，再考一次</button>` : ''}
      ${missed.length ? `<div class="section">本次错题（已加入错题本）</div>${missed.map((r) => { const { lesson, index } = byRef(r), x = lesson.quiz[index]; return `<div class="card"><b>${rich(x.q)}</b><div style="color:var(--green);margin-top:6px">答案：${rich(x.options[x.answer])}</div><div class="sub">${rich(x.explain)}</div></div>`; }).join('')}` : ''}
      <button class="btn" id="again">${mode === 'review' ? '再抽一组' : '再考一次'}</button><button class="btn gray" onclick="go('${mode === 'lesson' ? 'learn' : 'exam'}')">返回</button>`;
    document.getElementById('again').onclick = () => { build(); pos = 0; correct = 0; missed = []; refs.length ? show() : go('exam'); };
  };
  show();
}

// ------------------------------------------------------------------ 面试卡

function interviewPage(q) {
  hideNav();
  const mode = q.get('mode'), key = q.get('key');
  let refs = [], title = '高频面试题';
  const add = (l, hot) => l.interview.forEach((iv, i) => { if (!hot || iv.level === '高频') refs.push(ref(l, i)); });
  if (mode === 'lesson' && C.lessonById[key]) { const l = C.lessonById[key]; title = l.title; add(l); }
  else if (mode === 'track' && C.trackById[key]) { const t = C.trackById[key]; title = `${t.title} · 面试卡`; t.lessons.forEach((l) => add(l)); }
  else allLessons().forEach((l) => add(l, true));
  if (!refs.length) { $app.innerHTML = `${topbar(title)}<div class="empty"><h2>暂无面试题</h2></div>`; return; }
  let pos = Math.max(0, refs.findIndex((r) => !S.d.mastered.includes(r))), revealed = false;
  const show = () => {
    window.scrollTo(0, 0);
    const r = refs[pos], { lesson, index } = byRef(r), iv = lesson.interview[index], accent = lesson.track.color;
    const mastered = S.d.mastered.includes(r), mc = refs.filter((x) => S.d.mastered.includes(x)).length;
    const lc = iv.level === '高频' ? '#EA580C' : iv.level === '进阶' ? '#7C5CFF' : '#0EA5E9';
    $app.innerHTML = `${topbar(title, `${refs.length} 道题`)}
      <div class="row" style="margin-top:8px"><b class="sub grow">${pos + 1} / ${refs.length}　已掌握 ${mc}</b><span class="chip" style="background:${lc};color:#fff">${esc(iv.level)}</span></div>
      <div class="card"><div style="color:${accent};font-size:12px">${esc(lesson.track.title)} · ${esc(lesson.title)}</div>
        <div style="font-size:19px;font-weight:700;margin-top:10px">${rich(iv.q)}</div>
        ${revealed ? `<div style="border-top:1px solid var(--line);margin-top:16px;padding-top:12px"><div class="sub" style="font-weight:700">参考答案</div>${iv.a.split('\n').filter((x) => x.trim()).map((x) => `<div style="margin-top:6px">${rich(x.trim())}</div>`).join('')}</div>`
          : `<div class="hint" style="margin-top:16px">先试着用 1 分钟口述你的答案，再看参考</div><button class="btn" id="reveal" style="background:${light(accent, 0.86)};color:${dark(accent, 0.25)}">显示参考答案</button>`}</div>
      <div class="ivbar"><div class="in"><button style="width:56px;background:#ECEEF3" id="p" ${pos ? '' : 'disabled'}>‹</button>
        <button class="grow" id="m" style="background:${mastered ? light('#16A34A', 0.82) : '#ECEEF3'};color:${mastered ? '#15803D' : 'var(--text)'}">${mastered ? '✓ 已掌握' : '标记掌握'}</button>
        <button class="grow" id="n" style="background:${accent};color:#fff">${pos + 1 < refs.length ? '下一题 ›' : '完成'}</button></div></div>`;
    const move = (d) => { if (pos + d >= 0 && pos + d < refs.length) { pos += d; revealed = false; show(); } };
    const rv = document.getElementById('reveal'); if (rv) rv.onclick = () => { revealed = true; show(); };
    document.getElementById('p').onclick = () => move(-1);
    document.getElementById('m').onclick = () => { S.setMastered(r, !mastered); if (!mastered && pos + 1 < refs.length) move(1); else show(); };
    document.getElementById('n').onclick = () => (pos + 1 < refs.length ? move(1) : history.back());
  };
  show();
}

// ------------------------------------------------------------------ 启动

async function load() {
  const tracks = await Promise.all(TRACK_ORDER.map((id) => fetch(`${CONTENT_BASE}${id}.json?v=${window.D2UP_VERSION || ''}`).then((r) => {
    if (!r.ok) throw new Error(`${id}: HTTP ${r.status}`);
    return r.json();
  })));
  for (const t of tracks) {
    t.lessons = [];
    for (const ch of t.chapters) for (const l of ch.lessons) {
      Object.assign(l, { track: t, chapter: ch, index: t.lessons.length, tags: l.tags || [], keypoints: l.keypoints || [], quiz: l.quiz || [], interview: l.interview || [], blocks: l.blocks || [] });
      t.lessons.push(l); C.lessonById[l.id] = l;
    }
    C.tracks.push(t); C.trackById[t.id] = t;
  }
}
window.addEventListener('hashchange', route);
load().then(() => { route(); Sync.sync().then((e) => { if (!e && Sync.loggedIn()) route(); }); }).catch((e) => {
  $app.innerHTML = `<div class="empty"><h2>内容加载失败</h2><div class="sub" style="margin-top:8px">${esc(e.message)}</div><div class="hint">请通过 http 访问（不能直接双击打开文件）</div></div>`;
});
