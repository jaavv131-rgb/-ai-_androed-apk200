import type { CodingFile } from '../types';

export interface CodingTemplateDef {
  id: string;
  titleAr: string;
  titleEn: string;
  descAr: string;
  descEn: string;
  files: CodingFile[];
}

export const CODING_TEMPLATES: CodingTemplateDef[] = [
  {
    id: 'portfolio',
    titleAr: 'موقع شخصي احترافي',
    titleEn: 'Personal Portfolio',
    descAr: 'صفحة تعريفية متجاوبة بهوية داكنة عصرية',
    descEn: 'Responsive dark portfolio site',
    files: [
      {
        path: 'index.html',
        language: 'html',
        content: `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>موقعي الشخصي</title>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <header class="hero">
    <span class="tag">مطور ومبدع رقمي</span>
    <h1>أهلاً بك في مساحتي الرقمية</h1>
    <p>أصمم وأبني تجارب ويب سريعة وجميلة باستخدام أحدث التقنيات.</p>
    <button id="contactBtn">تواصل معي</button>
    <p id="status" class="status"></p>
  </header>
  <section class="grid">
    <article class="card"><h3>تصميم واجهات</h3><p>تجارب استخدام واضحة وسلسة على كل الشاشات.</p></article>
    <article class="card"><h3>تطوير الويب</h3><p>تطبيقات سريعة بأكواد منظمة وقابلة للتوسع.</p></article>
    <article class="card"><h3>حلول ذكية</h3><p>دمج الأدوات الحديثة لتسريع الإنتاجية.</p></article>
  </section>
  <script src="app.js"></script>
</body>
</html>`,
      },
      {
        path: 'style.css',
        language: 'css',
        content: `body{margin:0;font-family:system-ui,sans-serif;background:#06090f;color:#f3f4f6;padding:32px 18px}
.hero{max-width:720px;margin:0 auto 36px;text-align:center}
.tag{display:inline-block;padding:4px 12px;border-radius:99px;background:rgba(0,230,118,.15);color:#4dffae;font-weight:700;font-size:.85rem}
h1{font-size:2.2rem;margin:14px 0 8px}
p{color:#9ca3af;line-height:1.6}
button{margin-top:14px;background:#00e676;color:#03150c;border:none;padding:12px 24px;border-radius:10px;font-weight:800;cursor:pointer}
.status{color:#4dffae;min-height:24px;margin-top:10px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:14px;max-width:860px;margin:0 auto}
.card{background:#0c121c;border:1px solid rgba(255,255,255,.1);border-radius:16px;padding:18px}`,
      },
      {
        path: 'app.js',
        language: 'javascript',
        content: `document.getElementById('contactBtn')?.addEventListener('click', () => {
  const el = document.getElementById('status');
  if (el) el.textContent = 'شكراً لتواصلك! تم تسجيل رسالتك بنجاح.';
});`,
      },
    ],
  },
  {
    id: 'todo',
    titleAr: 'تطبيق إدارة المهام',
    titleEn: 'Task Manager App',
    descAr: 'إضافة، إنجاز، وحذف المهام مع حفظ تلقائي',
    descEn: 'Add, toggle, and delete tasks',
    files: [
      {
        path: 'index.html',
        language: 'html',
        content: `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>مهامي اليومية</title>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <main class="box">
    <h1>مهامي اليومية</h1>
    <form id="form" class="row">
      <input id="input" placeholder="أضف مهمة جديدة..." required />
      <button type="submit">إضافة</button>
    </form>
    <ul id="list"></ul>
  </main>
  <script src="app.js"></script>
</body>
</html>`,
      },
      {
        path: 'style.css',
        language: 'css',
        content: `body{margin:0;min-height:100vh;display:grid;place-items:center;background:#06090f;color:#f3f4f6;font-family:system-ui,sans-serif;padding:16px}
.box{width:100%;max-width:440px;background:#0c121c;border:1px solid rgba(255,255,255,.12);border-radius:18px;padding:20px}
.row{display:flex;gap:8px;margin-bottom:14px}
input{flex:1;padding:10px;border-radius:10px;border:1px solid rgba(255,255,255,.2);background:#06090f;color:#fff}
button{background:#00e676;color:#03150c;border:none;border-radius:10px;padding:0 16px;font-weight:800;cursor:pointer}
ul{list-style:none;padding:0;margin:0;display:flex;flex-direction:column;gap:8px}
li{display:flex;justify-content:space-between;align-items:center;background:#141d2b;padding:10px 12px;border-radius:10px;cursor:pointer}
li.done span{text-decoration:line-through;opacity:.55}`,
      },
      {
        path: 'app.js',
        language: 'javascript',
        content: `const list = document.getElementById('list');
const form = document.getElementById('form');
const input = document.getElementById('input');
let items = JSON.parse(localStorage.getItem('sham_todo_demo') || '[]');
function render(){
  localStorage.setItem('sham_todo_demo', JSON.stringify(items));
  list.innerHTML = '';
  items.forEach((it, idx) => {
    const li = document.createElement('li');
    if (it.done) li.className = 'done';
    const span = document.createElement('span');
    span.textContent = it.text;
    span.onclick = () => { items[idx].done = !items[idx].done; render(); };
    const del = document.createElement('button');
    del.textContent = '×';
    del.onclick = () => { items.splice(idx, 1); render(); };
    li.append(span, del);
    list.append(li);
  });
}
form.onsubmit = (e) => {
  e.preventDefault();
  if (!input.value.trim()) return;
  items.unshift({ text: input.value.trim(), done: false });
  input.value = '';
  render();
};
render();`,
      },
    ],
  },
  {
    id: 'game',
    titleAr: 'لعبة التقاط النجوم',
    titleEn: 'Star Catcher Game',
    descAr: 'لعبة Canvas تفاعلية تعمل باللمس ولوحة المفاتيح',
    descEn: 'Interactive Canvas arcade game',
    files: [
      {
        path: 'index.html',
        language: 'html',
        content: `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>التقاط النجوم</title>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <div class="hud">النقاط: <strong id="score">0</strong></div>
  <canvas id="c" width="360" height="460"></canvas>
  <script src="app.js"></script>
</body>
</html>`,
      },
      {
        path: 'style.css',
        language: 'css',
        content: `body{margin:0;min-height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px;background:#06090f;color:#4dffae;font-family:system-ui,sans-serif}
canvas{background:#0c121c;border:2px solid #00e676;border-radius:14px;touch-action:none;max-width:94vw}`,
      },
      {
        path: 'app.js',
        language: 'javascript',
        content: `const c = document.getElementById('c');
const ctx = c.getContext('2d');
const scoreEl = document.getElementById('score');
let px = 145, score = 0;
let star = { x: 180, y: 0, s: 2.6 };
c.addEventListener('pointermove', (e) => {
  const r = c.getBoundingClientRect();
  px = ((e.clientX - r.left) / r.width) * c.width - 35;
});
function loop(){
  ctx.clearRect(0, 0, c.width, c.height);
  star.y += star.s;
  if (star.y > c.height - 28 && star.x > px && star.x < px + 70) {
    score++; scoreEl.textContent = score;
    star = { x: 20 + Math.random() * 320, y: 0, s: Math.min(7, star.s + 0.15) };
  } else if (star.y > c.height) {
    star = { x: 20 + Math.random() * 320, y: 0, s: 2.6 };
  }
  ctx.fillStyle = '#00e676';
  ctx.fillRect(Math.max(0, Math.min(c.width - 70, px)), c.height - 22, 70, 12);
  ctx.fillStyle = '#f59e0b';
  ctx.beginPath(); ctx.arc(star.x, star.y, 10, 0, Math.PI * 2); ctx.fill();
  requestAnimationFrame(loop);
}
loop();`,
      },
    ],
  },
  {
    id: 'calculator',
    titleAr: 'حاسبة ذكية',
    titleEn: 'Smart Calculator',
    descAr: 'أداة حساب سريعة وواجهة أنيقة',
    descEn: 'Clean interactive calculator',
    files: [
      {
        path: 'index.html',
        language: 'html',
        content: `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Calculator</title>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <div class="calc">
    <div id="disp" class="disp">0</div>
    <div id="keys" class="keys"></div>
  </div>
  <script src="app.js"></script>
</body>
</html>`,
      },
      {
        path: 'style.css',
        language: 'css',
        content: `body{margin:0;min-height:100vh;display:grid;place-items:center;background:#06090f;font-family:system-ui,sans-serif}
.calc{width:290px;background:#0c121c;border:1px solid rgba(255,255,255,.15);border-radius:18px;padding:16px}
.disp{background:#06090f;color:#4dffae;font-size:2rem;text-align:right;padding:14px;border-radius:12px;margin-bottom:12px;overflow:auto}
.keys{display:grid;grid-template-columns:repeat(4,1fr);gap:8px}
button{height:52px;border-radius:10px;border:none;background:#141d2b;color:#fff;font-size:1.1rem;font-weight:700;cursor:pointer}
button.eq{background:#00e676;color:#03150c;grid-column:span 2}`,
      },
      {
        path: 'app.js',
        language: 'javascript',
        content: `const disp = document.getElementById('disp');
const keys = document.getElementById('keys');
const layout = ['7','8','9','/','4','5','6','*','1','2','3','-','C','0','.','+','='];
let expr = '';
function safeEval(s){
  if (!/^[0-9+\\-*/.\\s()]+$/.test(s)) return 'Err';
  try { return String(Function('"use strict";return (' + s + ')')()); } catch { return 'Err'; }
}
layout.forEach((k) => {
  const b = document.createElement('button');
  b.textContent = k;
  if (k === '=') b.className = 'eq';
  b.onclick = () => {
    if (k === 'C') expr = '';
    else if (k === '=') expr = safeEval(expr);
    else expr += k;
    disp.textContent = expr || '0';
  };
  keys.append(b);
});`,
      },
    ],
  },
];

export function bundleProjectToHtml(files: CodingFile[]): string {
  const htmlFile = files.find((f) => f.path.toLowerCase().endsWith('.html'));
  const css = files
    .filter((f) => f.path.toLowerCase().endsWith('.css'))
    .map((f) => f.content)
    .join('\n');
  const js = files
    .filter((f) => /\.(m?js)$/i.test(f.path))
    .map((f) => f.content)
    .join('\n');

  const errorHook = `<script>window.addEventListener('error',function(e){parent.postMessage({type:'sham_preview_err',msg:e.message||'Runtime error'},'*')});</script>`;
  if (!htmlFile) {
    return `<!doctype html><html><head><meta charset="utf-8"><style>${css}</style>${errorHook}</head><body><div id="app"></div><script>${js}<\/script></body></html>`;
  }
  let doc = htmlFile.content
    .replace(/<link[^>]+rel=["']stylesheet["'][^>]*>/gi, '')
    .replace(/<script[^>]+src=["'][^"']+["'][^>]*>\s*<\/script>/gi, '');
  if (css) doc = doc.replace(/<\/head>/i, `<style>${css}</style></head>`);
  doc = doc.replace(/<\/head>/i, `${errorHook}</head>`);
  if (js) doc = doc.replace(/<\/body>/i, `<script>${js}<\/script></body>`);
  return doc;
}
