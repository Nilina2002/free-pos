'use strict';

/* Store settings — edit to suit. Denominations drive the change guide and cash counters. */
const STORE = {
  name: 'FREE POS',
  address: '',
  footer: 'Thank you. Please come again.',
  denominations: [5000, 2000, 1000, 500, 100, 50, 20, 10, 5, 2, 1],
  lowStock: 5,
  quickKeys: 12
};

/* ================= helpers ================= */

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => (
  { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

/* Money is handled in integer cents on the client to avoid float drift. */
const toCents = (v) => Math.round(Number(v || 0) * 100);
const fromCents = (c) => (c / 100).toFixed(2);
const fmt = (c) => (c / 100).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const fmtV = (v) => fmt(toCents(v));
const fmtInt = (n) => Number(n).toLocaleString();
/* Signed display that never shows "-0.00" or "+0.00". */
const signed = (v, sign) => (toCents(v) ? sign : '') + fmtV(v);

const fmtDateTime = (iso) => (iso ? new Date(iso).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }) : '');
const fmtTime = (iso) => new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
const dateStr = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const todayStr = () => dateStr(new Date());

function debounce(fn, ms) {
  let t;
  const wrapped = (...args) => { clearTimeout(t); t = setTimeout(() => fn(...args), ms); };
  wrapped.cancel = () => clearTimeout(t);
  return wrapped;
}

async function api(path, options = {}) {
  const opts = { ...options, headers: { 'Content-Type': 'application/json', ...(options.headers || {}) } };
  if (opts.body && typeof opts.body !== 'string') opts.body = JSON.stringify(opts.body);
  let res;
  try {
    res = await fetch(path, opts);
  } catch {
    const err = new Error('Cannot reach the server');
    err.status = 0;
    throw err;
  }
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) {
    const err = new Error((data && data.message) || `Request failed (${res.status})`);
    err.status = res.status;
    err.data = data;
    throw err;
  }
  return data;
}

function status(msg, isError = false) {
  const el = $('#statusMsg');
  el.textContent = msg;
  el.classList.toggle('err', isError);
  if (isError) beep('error');
}

const cashierId = () => ($('#cashierSelect').value ? Number($('#cashierSelect').value) : null);

/* Greedy note/coin breakdown, e.g. 1,350 -> 1 x 1000, 3 x 100, 1 x 50. */
function breakdown(cents) {
  let rest = Math.round(cents / 100);
  const parts = [];
  for (const d of STORE.denominations) {
    const n = Math.floor(rest / d);
    if (n > 0) { parts.push([n, d]); rest -= n * d; }
  }
  return parts;
}

/* ================= sound ================= */

let soundOn = localStorage.getItem('pos.sound') !== 'off';
let audioCtx;

function beep(kind) {
  if (!soundOn) return;
  try {
    audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)();
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.type = kind === 'error' ? 'square' : 'sine';
    osc.frequency.value = kind === 'error' ? 220 : kind === 'done' ? 660 : 1200;
    gain.gain.value = 0.06;
    osc.connect(gain).connect(audioCtx.destination);
    const len = kind === 'error' ? 0.22 : kind === 'done' ? 0.15 : 0.06;
    osc.start();
    osc.stop(audioCtx.currentTime + len);
  } catch { /* audio unavailable */ }
}

function renderSoundBtn() { $('#soundBtn').textContent = `Sound: ${soundOn ? 'on' : 'off'}`; }
$('#soundBtn').addEventListener('click', () => {
  soundOn = !soundOn;
  localStorage.setItem('pos.sound', soundOn ? 'on' : 'off');
  renderSoundBtn();
});

/* ================= navigation ================= */

const views = {
  register: { onShow: () => { loadTiles(); $('#scanInput').focus(); } },
  products: { onShow: () => loadProducts() },
  sales:    { onShow: () => loadSales() },
  shift:    { onShow: () => loadShift() },
  staff:    { onShow: () => loadStaff() }
};

function showView(name) {
  $$('#tabs button').forEach((b) => b.classList.toggle('active', b.dataset.view === name));
  $$('.view').forEach((v) => v.classList.toggle('active', v.id === `view-${name}`));
  views[name].onShow();
}

$('#tabs').addEventListener('click', (e) => {
  const btn = e.target.closest('button[data-view]');
  if (btn) showView(btn.dataset.view);
});
document.addEventListener('click', (e) => {
  const go = e.target.closest('[data-goto]');
  if (go) showView(go.dataset.goto);
});

const currentView = () => $('#tabs button.active').dataset.view;

$$('dialog [data-close]').forEach((b) => b.addEventListener('click', () => b.closest('dialog').close()));

/* ================= cashier ================= */

let staff = [];

async function refreshCashiers() {
  try {
    staff = await api('/api/users');
  } catch (e) {
    status(e.message, true);
    return;
  }
  const sel = $('#cashierSelect');
  const saved = localStorage.getItem('pos.cashierId') || '';
  sel.innerHTML = '<option value="">(none)</option>' +
    staff.map((u) => `<option value="${u.id}">${esc(u.name)}</option>`).join('');
  sel.value = staff.some((u) => String(u.id) === saved) ? saved : '';
}

$('#cashierSelect').addEventListener('change', (e) => localStorage.setItem('pos.cashierId', e.target.value));

/* ================= customer display ================= */

const channel = 'BroadcastChannel' in window ? new BroadcastChannel('freepos-display') : null;
let displayState = { type: 'idle' };

function sendDisplay(state) {
  displayState = { ...state, store: STORE.name };
  if (channel) channel.postMessage(displayState);
}
if (channel) channel.onmessage = (e) => { if (e.data && e.data.type === 'hello') channel.postMessage(displayState); };

$('#displayBtn').addEventListener('click', () => {
  window.open('customer.html', 'freepos-customer', 'width=900,height=600');
});

/* ================= register ================= */

let cart = [];                // { productId, name, priceCents, qty, stock }
let payMethod = 'CASH';
let lookupResults = [];
let lookupIndex = -1;
let lastAddedId = null;

const scanInput = $('#scanInput');
const lookupList = $('#lookupList');

const subtotalCents = () => cart.reduce((s, l) => s + l.priceCents * l.qty, 0);
const discountCents = () => Math.max(0, toCents($('#discountInput').value));
const totalCents = () => Math.max(0, subtotalCents() - discountCents());
const cardCents = () => (payMethod === 'CARD' ? totalCents() : payMethod === 'SPLIT' ? toCents($('#cardInput').value) : 0);
const cashDueCents = () => Math.max(0, totalCents() - cardCents());

function addToCart(p, qty = 1) {
  if (!p.active) { status(`${p.name} is not available for sale`, true); return; }
  let line = cart.find((l) => l.productId === p.id);
  if (line) {
    line.qty += qty;
    line.stock = p.stockQuantity;
  } else {
    line = { productId: p.id, name: p.name, priceCents: toCents(p.price), qty, stock: p.stockQuantity };
    cart.push(line);
  }
  lastAddedId = p.id;
  if (line.qty > line.stock) {
    status(`Only ${line.stock} of ${p.name} in stock`, true);
  } else {
    beep('ok');
    status(`Added ${qty > 1 ? qty + ' x ' : ''}${p.name}`);
  }
  renderCart(p.id);
}

function lastLine() {
  return cart.find((l) => l.productId === lastAddedId) || cart[cart.length - 1];
}

function renderCart(flashId) {
  const tbody = $('#cartTable tbody');
  tbody.innerHTML = cart.map((l, i) => `
    <tr data-id="${l.productId}" class="${l.productId === flashId ? 'flash' : ''}">
      <td class="num">${i + 1}</td>
      <td>${esc(l.name)}${l.qty > l.stock ? ` <span class="low">(only ${l.stock} in stock)</span>` : ''}</td>
      <td class="num">${fmt(l.priceCents)}</td>
      <td class="qty">
        <span class="qty-ctl">
          <button type="button" data-act="dec" aria-label="Decrease">&minus;</button>
          <input type="number" min="1" value="${l.qty}" data-act="set" aria-label="Quantity">
          <button type="button" data-act="inc" aria-label="Increase">+</button>
        </span>
      </td>
      <td class="num">${fmt(l.priceCents * l.qty)}</td>
      <td class="actions"><button type="button" class="remove" data-act="remove" title="Remove">&times;</button></td>
    </tr>`).join('');
  $('#cartEmpty').classList.toggle('hidden', cart.length > 0);
  const count = cart.reduce((s, l) => s + l.qty, 0);
  $('#cartCount').textContent = `${count} item${count === 1 ? '' : 's'}`;
  if (flashId) {
    const row = $(`#cartTable tr[data-id="${flashId}"]`);
    if (row) {
      row.scrollIntoView({ block: 'nearest' });
      setTimeout(() => row.classList.remove('flash'), 500);
    }
  }
  renderTotals();
}

function renderTotals() {
  const sub = subtotalCents();
  const total = totalCents();
  $('#subtotal').textContent = fmt(sub);
  $('#grandTotal').textContent = fmt(total);

  const cashDue = cashDueCents();
  $('#cashDue').textContent = fmt(cashDue);

  // Quick-cash buttons: exact cash due plus the next round notes above it.
  const amounts = [cashDue];
  for (const step of [100, 500, 1000, 5000]) {
    const v = Math.ceil(cashDue / (step * 100)) * step * 100;
    if (v > cashDue && !amounts.includes(v)) amounts.push(v);
  }
  $('#quickCash').innerHTML = amounts.slice(0, 4).map((c, i) =>
    `<button type="button" data-cents="${c}">${i === 0 ? 'Exact' : fmt(c)}</button>`).join('');

  const tendered = toCents($('#tenderedInput').value);
  const change = tendered - cashDue;
  const changeEl = $('#changeDue');
  changeEl.textContent = fmt(Math.max(0, change));
  changeEl.classList.toggle('short', payMethod !== 'CARD' && tendered > 0 && change < 0);
  $('#changeBreakdown').innerHTML = change > 0
    ? 'Give: ' + breakdown(change).map(([n, d]) => `<b>${n}</b> &times; ${fmtInt(d)}`).join(' &nbsp;·&nbsp; ')
    : '';

  let problem = '';
  if (discountCents() > sub) problem = 'Discount is more than the subtotal';
  else if (payMethod === 'SPLIT' && cart.length && (cardCents() <= 0 || cardCents() >= total)) {
    if ($('#cardInput').value !== '') problem = 'Card amount must be more than 0 and less than the total';
    else problem = ' ';
  }
  const cashOk = payMethod === 'CARD' || tendered >= cashDue;
  $('#payBtn').disabled = cart.length === 0 || !cashOk || !!problem;
  $('#payError').textContent = problem;

  sendDisplay(cart.length ? {
    type: 'cart',
    lines: cart.map((l) => ({ name: l.name, qty: l.qty, amount: fmt(l.priceCents * l.qty) })),
    subtotal: fmt(sub),
    discount: discountCents() ? fmt(discountCents()) : null,
    total: fmt(total)
  } : { type: 'idle' });
}

$('#cartTable').addEventListener('click', (e) => {
  const btn = e.target.closest('button[data-act]');
  if (!btn) return;
  const id = Number(btn.closest('tr').dataset.id);
  const line = cart.find((l) => l.productId === id);
  if (btn.dataset.act === 'inc') line.qty++;
  if (btn.dataset.act === 'dec') line.qty = Math.max(1, line.qty - 1);
  if (btn.dataset.act === 'remove') cart = cart.filter((l) => l !== line);
  renderCart();
});

$('#cartTable').addEventListener('change', (e) => {
  if (e.target.dataset.act !== 'set') return;
  const id = Number(e.target.closest('tr').dataset.id);
  const line = cart.find((l) => l.productId === id);
  line.qty = Math.max(1, parseInt(e.target.value, 10) || 1);
  renderCart();
});

/* ---- quick keys ---- */

let tilesHidden = localStorage.getItem('pos.tiles') === 'hidden';
let tileProducts = [];

async function loadTiles() {
  try {
    tileProducts = await api(`/api/reports/quick-pick?limit=${STORE.quickKeys}`);
  } catch { tileProducts = []; }
  $('#tiles').innerHTML = tileProducts.map((p, i) => `
    <button class="tile ${p.stockQuantity <= 0 ? 'out' : ''}" data-i="${i}" title="${esc(p.name)} (stock ${p.stockQuantity})">
      <span class="t-name">${esc(p.name)}</span>
      <span class="t-price">${fmtV(p.price)}</span>
    </button>`).join('') || '<div class="muted">Products you add will appear here; best sellers rise to the top.</div>';
  applyTilesHidden();
}

function applyTilesHidden() {
  $('#tiles').classList.toggle('hidden-tiles', tilesHidden);
  $('#quickToggle').textContent = tilesHidden ? 'Show' : 'Hide';
}

$('#tiles').addEventListener('click', (e) => {
  const t = e.target.closest('.tile');
  if (!t) return;
  addToCart(tileProducts[Number(t.dataset.i)]);
  scanInput.focus();
});
$('#quickToggle').addEventListener('click', () => {
  tilesHidden = !tilesHidden;
  localStorage.setItem('pos.tiles', tilesHidden ? 'hidden' : 'shown');
  applyTilesHidden();
});

/* ---- product lookup / scanning ---- */

function closeLookup() {
  lookupList.classList.add('hidden');
  lookupResults = [];
  lookupIndex = -1;
}

function renderLookup() {
  lookupList.innerHTML = !lookupResults.length
    ? '<li class="none">No matching products</li>'
    : lookupResults.map((p, i) => `
      <li data-i="${i}" class="${i === lookupIndex ? 'sel' : ''}">
        <span class="name">${esc(p.name)}</span>
        <span class="meta">${esc(p.barcode || '')}</span>
        <span class="meta ${p.stockQuantity <= STORE.lowStock ? 'low' : ''}">stock ${p.stockQuantity}</span>
        <span class="num">${fmtV(p.price)}</span>
      </li>`).join('');
  lookupList.classList.remove('hidden');
}

/* "3*4791001" or "3 * tea" -> { qty: 3, term: "4791001" } */
function parseScan(raw) {
  const m = raw.match(/^(\d{1,4})\s*\*\s*(.+)$/);
  return m ? { qty: Math.max(1, parseInt(m[1], 10)), term: m[2].trim() } : { qty: 1, term: raw.trim() };
}

async function runLookup(term) {
  try {
    lookupResults = await api(`/api/products/lookup?q=${encodeURIComponent(term)}`);
    lookupIndex = lookupResults.length ? 0 : -1;
    if (parseScan(scanInput.value).term === term) renderLookup();
  } catch (e) {
    status(e.message, true);
  }
}

const debouncedLookup = debounce((q) => runLookup(q), 180);

scanInput.addEventListener('input', () => {
  const { term } = parseScan(scanInput.value);
  if (term.length < 2) { debouncedLookup.cancel(); closeLookup(); return; }
  debouncedLookup(term);
});

function pickLookup(i) {
  const p = lookupResults[i];
  if (!p) return;
  addToCart(p, parseScan(scanInput.value).qty);
  scanInput.value = '';
  closeLookup();
  scanInput.focus();
}

lookupList.addEventListener('mousedown', (e) => {
  const li = e.target.closest('li[data-i]');
  if (li) { e.preventDefault(); pickLookup(Number(li.dataset.i)); }
});

scanInput.addEventListener('blur', () => setTimeout(closeLookup, 150));

scanInput.addEventListener('keydown', async (e) => {
  const open = !lookupList.classList.contains('hidden') && lookupResults.length;
  const empty = scanInput.value === '';

  if (e.key === 'ArrowDown' && open) {
    e.preventDefault();
    lookupIndex = Math.min(lookupResults.length - 1, lookupIndex + 1);
    renderLookup();
  } else if (e.key === 'ArrowUp' && open) {
    e.preventDefault();
    lookupIndex = Math.max(0, lookupIndex - 1);
    renderLookup();
  } else if (e.key === 'Enter') {
    e.preventDefault();
    const { qty, term } = parseScan(scanInput.value);
    if (!term) return;
    if (open && lookupIndex >= 0 && lookupResults[lookupIndex].barcode !== term) {
      pickLookup(lookupIndex);
      return;
    }
    // Treat as a scanned barcode first; fall back to name search.
    debouncedLookup.cancel();
    try {
      const p = await api(`/api/products/barcode/${encodeURIComponent(term)}`);
      addToCart(p, qty);
      scanInput.value = '';
      closeLookup();
    } catch (err) {
      if (err.status !== 404) { status(err.message, true); return; }
      await runLookup(term);
      if (lookupResults.length === 1) pickLookup(0);
      else if (!lookupResults.length) status(`No product found for "${term}"`, true);
    }
  } else if (e.key === 'Escape' && open) {
    e.stopPropagation();
    closeLookup();
  } else if (empty && cart.length && (e.key === '+' || e.key === '-')) {
    // Fast quantity changes on the last item without leaving the scan box.
    e.preventDefault();
    const line = lastLine();
    line.qty = Math.max(1, line.qty + (e.key === '+' ? 1 : -1));
    renderCart(line.productId);
  } else if (empty && cart.length && e.key === 'Delete') {
    e.preventDefault();
    const line = lastLine();
    cart = cart.filter((l) => l !== line);
    lastAddedId = null;
    status(`Removed ${line.name}`);
    renderCart();
  }
});

/* ---- payment ---- */

function setPayMethod(method) {
  payMethod = method;
  $$('#paySeg button').forEach((b) => b.classList.toggle('active', b.dataset.method === method));
  $('#cashBox').classList.toggle('hidden', method === 'CARD');
  $('#splitBox').classList.toggle('hidden', method !== 'SPLIT');
  renderTotals();
}

$('#paySeg').addEventListener('click', (e) => {
  const btn = e.target.closest('button[data-method]');
  if (btn) setPayMethod(btn.dataset.method);
});

$('#quickCash').addEventListener('click', (e) => {
  const btn = e.target.closest('button[data-cents]');
  if (!btn) return;
  $('#tenderedInput').value = fromCents(Number(btn.dataset.cents));
  renderTotals();
});

$('#discPctBtn').addEventListener('click', () => {
  const pct = prompt('Discount percentage (e.g. 10)');
  if (pct === null) return;
  const n = Number(pct);
  if (!(n >= 0 && n <= 100)) { status('Enter a percentage between 0 and 100', true); return; }
  $('#discountInput').value = fromCents(Math.round(subtotalCents() * n / 100));
  renderTotals();
});

$('#tenderedInput').addEventListener('input', renderTotals);
$('#cardInput').addEventListener('input', renderTotals);
$('#discountInput').addEventListener('input', renderTotals);
$('#tenderedInput').addEventListener('keydown', (e) => { if (e.key === 'Enter') pay(); });

function resetSale() {
  cart = [];
  lastAddedId = null;
  $('#discountInput').value = '';
  $('#tenderedInput').value = '';
  $('#cardInput').value = '';
  $('#payError').textContent = '';
  setPayMethod('CASH');
  renderCart();
}

$('#clearCartBtn').addEventListener('click', () => clearSale());

function clearSale() {
  if (cart.length && !confirm('Clear the current sale?')) return;
  resetSale();
  scanInput.focus();
}

let paying = false;
async function pay() {
  if (paying || $('#payBtn').disabled) return;
  paying = true;
  $('#payBtn').disabled = true;
  $('#payError').textContent = '';
  try {
    const sale = await api('/api/sales', {
      method: 'POST',
      body: {
        items: cart.map((l) => ({ productId: l.productId, quantity: l.qty })),
        discount: fromCents(discountCents()),
        paymentMethod: payMethod,
        amountTendered: payMethod === 'CARD' ? null : fromCents(toCents($('#tenderedInput').value)),
        cardAmount: payMethod === 'SPLIT' ? fromCents(cardCents()) : null,
        cashierId: cashierId()
      }
    });
    resetSale();
    beep('done');
    const change = toCents(sale.changeDue);
    status(`Sale #${sale.id} completed` + (change > 0 ? `. Change ${fmt(change)}` : ''));
    sendDisplay({ type: 'paid', total: fmtV(sale.total), change: change > 0 ? fmt(change) : null });
    setTimeout(() => { if (!cart.length) sendDisplay({ type: 'idle' }); }, 8000);
    openReceipt(sale);
    refreshShiftBadge();
    loadTiles();
  } catch (e) {
    $('#payError').textContent = e.message;
    status(e.message, true);
    renderTotals();
  } finally {
    paying = false;
  }
}

$('#payBtn').addEventListener('click', pay);

/* ---- hold / recall ---- */

const heldSales = () => JSON.parse(localStorage.getItem('pos.held') || '[]');
const saveHeld = (list) => { localStorage.setItem('pos.held', JSON.stringify(list)); renderHeldCount(); };

function renderHeldCount() {
  const n = heldSales().length;
  const el = $('#heldCount');
  el.textContent = n;
  el.classList.toggle('has', n > 0);
}

function holdSale(silent) {
  if (!cart.length) { if (!silent) status('Nothing to hold', true); return false; }
  const list = heldSales();
  list.push({
    id: Date.now(),
    at: new Date().toISOString(),
    cart,
    discount: $('#discountInput').value,
    total: totalCents()
  });
  saveHeld(list);
  status(`Sale held (${cart.length} line${cart.length === 1 ? '' : 's'}, ${fmt(totalCents())})`);
  resetSale();
  scanInput.focus();
  return true;
}

function openHeld() {
  const list = heldSales();
  $('#heldList').innerHTML = list.length ? list.map((h) => `
    <div class="held-item">
      <div class="info">
        ${fmtTime(h.at)} &nbsp; <b>${fmt(h.total)}</b>
        <small>${esc(h.cart.map((l) => `${l.qty} x ${l.name}`).join(', '))}</small>
      </div>
      <button class="btn btn-sm btn-primary" data-resume="${h.id}">Resume</button>
      <button class="btn btn-sm btn-danger" data-drop="${h.id}">Discard</button>
    </div>`).join('') : '<div class="muted">No held sales.</div>';
  if (!$('#heldDialog').open) $('#heldDialog').showModal();
}

$('#heldList').addEventListener('click', (e) => {
  const resume = e.target.closest('[data-resume]');
  const drop = e.target.closest('[data-drop]');
  if (resume) {
    const list = heldSales();
    const h = list.find((x) => String(x.id) === resume.dataset.resume);
    if (cart.length) holdSale(true); // park the current sale rather than lose it
    saveHeld(heldSales().filter((x) => x.id !== h.id));
    cart = h.cart;
    $('#discountInput').value = h.discount || '';
    renderCart();
    $('#heldDialog').close();
    status('Held sale resumed');
    scanInput.focus();
  }
  if (drop && confirm('Discard this held sale?')) {
    saveHeld(heldSales().filter((x) => String(x.id) !== drop.dataset.drop));
    openHeld();
  }
});

$('#holdBtn').addEventListener('click', () => holdSale(false));
$('#recallBtn').addEventListener('click', openHeld);

/* ================= receipt, returns, void ================= */

const receiptDialog = $('#receiptDialog');
let receiptSale = null;

const methodLabel = (m) => ({ CASH: 'Cash', CARD: 'Card', SPLIT: 'Split' }[m] || m);

function saleState(s) {
  if (s.status === 'VOIDED') return '<span class="tag void">Voided</span>';
  const refunded = toCents(s.refundedTotal);
  if (refunded >= toCents(s.total) && refunded > 0) return '<span class="tag void">Returned</span>';
  if (refunded > 0) return '<span class="tag">Part returned</span>';
  return '<span class="tag">Completed</span>';
}

function renderReceipt(s) {
  const lines = s.items.map((i) => `
    <tr><td colspan="2">${esc(i.productName)}</td></tr>
    <tr class="sub"><td>&nbsp; ${i.quantity} x ${fmtV(i.unitPrice)}${i.returnedQuantity ? ` (${i.returnedQuantity} returned)` : ''}</td><td class="r">${fmtV(i.lineTotal)}</td></tr>`).join('');
  const discount = toCents(s.discount);
  const card = toCents(s.cardAmount);
  const tendered = toCents(s.amountTendered);
  const returns = (s.returns || []).map((r) => `
    <tr class="ret"><td>Return ${fmtDateTime(r.createdAt)}</td><td class="r">-${fmtV(r.amount)}</td></tr>
    ${r.lines.map((l) => `<tr class="sub ret"><td>&nbsp; ${l.quantity} x ${esc(l.productName)}</td><td class="r">${methodLabel(r.refundMethod)}</td></tr>`).join('')}
    ${r.reason ? `<tr class="sub"><td colspan="2">&nbsp; ${esc(r.reason)}</td></tr>` : ''}`).join('');
  return `
    <div class="c">
      <h4>${esc(STORE.name)}</h4>
      ${STORE.address ? `<div>${esc(STORE.address)}</div>` : ''}
    </div>
    <hr>
    <table>
      <tr><td>Receipt #${s.id}</td><td class="r">${fmtDateTime(s.createdAt)}</td></tr>
      ${s.cashierName ? `<tr><td colspan="2">Cashier: ${esc(s.cashierName)}</td></tr>` : ''}
    </table>
    ${s.status === 'VOIDED' ? `<div class="voided">VOIDED ${fmtDateTime(s.voidedAt)}</div>` : ''}
    <hr>
    <table>${lines}</table>
    <hr>
    <table>
      <tr><td>Subtotal</td><td class="r">${fmtV(s.subtotal)}</td></tr>
      ${discount ? `<tr><td>Discount</td><td class="r">-${fmt(discount)}</td></tr>` : ''}
      <tr class="big"><td>TOTAL</td><td class="r">${fmtV(s.total)}</td></tr>
      ${card ? `<tr><td>Card</td><td class="r">${fmt(card)}</td></tr>` : ''}
      ${tendered ? `<tr><td>Cash</td><td class="r">${fmt(tendered)}</td></tr>
                    <tr><td>Change</td><td class="r">${fmtV(s.changeDue)}</td></tr>` : ''}
      <tr><td>Items</td><td class="r">${s.itemCount}</td></tr>
    </table>
    ${returns ? `<hr><div class="sect">Returns</div><table>${returns}
      <tr class="big"><td>Net paid</td><td class="r">${fmt(toCents(s.total) - toCents(s.refundedTotal))}</td></tr></table>` : ''}
    <hr>
    <div class="c">${esc(STORE.footer)}</div>`;
}

function openReceipt(sale) {
  receiptSale = sale;
  $('#receipt').innerHTML = renderReceipt(sale);
  $('#receiptError').textContent = '';
  const completed = sale.status === 'COMPLETED';
  const anyReturnable = sale.items.some((i) => i.quantity > i.returnedQuantity);
  $('#voidBtn').classList.toggle('hidden', !completed || toCents(sale.refundedTotal) > 0);
  $('#returnBtn').classList.toggle('hidden', !completed || !anyReturnable);
  if (!receiptDialog.open) receiptDialog.showModal();
  $('#receiptDialog [data-close]').focus();
}

async function openSaleById(id) {
  try {
    openReceipt(await api(`/api/sales/${id}`));
  } catch (err) {
    status(err.message, true);
  }
}

$('#printBtn').addEventListener('click', () => window.print());

$('#voidBtn').addEventListener('click', async () => {
  if (!receiptSale || !confirm(`Void sale #${receiptSale.id}? Every item goes back into stock.`)) return;
  try {
    const sale = await api(`/api/sales/${receiptSale.id}/void`, { method: 'POST' });
    openReceipt(sale);
    status(`Sale #${sale.id} voided`);
    afterSaleChange();
  } catch (e) {
    $('#receiptError').textContent = e.message;
  }
});

receiptDialog.addEventListener('close', () => {
  if (currentView() === 'register') scanInput.focus();
});

function afterSaleChange() {
  if (currentView() === 'sales') loadSales();
  refreshShiftBadge();
}

/* ---- returns ---- */

const returnDialog = $('#returnDialog');
const returnForm = $('#returnForm');

function paidEachCents(sale, item) {
  // What the customer actually paid per unit after the order discount was shared out.
  const sub = toCents(sale.subtotal);
  return sub ? Math.round(toCents(item.unitPrice) * toCents(sale.total) / sub) : 0;
}

function openReturn() {
  const s = receiptSale;
  $('#returnTitle').textContent = `Return items from receipt #${s.id}`;
  $('#returnTable tbody').innerHTML = s.items.map((i) => {
    const left = i.quantity - i.returnedQuantity;
    return `<tr>
      <td>${esc(i.productName)}</td>
      <td class="num">${fmt(paidEachCents(s, i))}</td>
      <td class="num">${left}</td>
      <td class="qty"><input type="number" min="0" max="${left}" value="0" data-item="${i.itemId}" ${left ? '' : 'disabled'} style="width:70px"></td>
    </tr>`;
  }).join('');
  const sel = returnForm.refundMethod;
  sel.querySelector('option[value=CARD]').disabled = toCents(s.cardAmount) === 0;
  sel.value = s.paymentMethod === 'CARD' ? 'CARD' : 'CASH';
  returnForm.reason.value = '';
  $('[data-error]', returnForm).textContent = '';
  updateRefund();
  returnDialog.showModal();
  $('#returnTable input:not([disabled])')?.focus();
}

function returnLines() {
  return $$('#returnTable input[data-item]')
    .map((inp) => ({ itemId: Number(inp.dataset.item), quantity: Math.min(Number(inp.max), Math.max(0, parseInt(inp.value, 10) || 0)) }))
    .filter((l) => l.quantity > 0);
}

function updateRefund() {
  const s = receiptSale;
  const est = returnLines().reduce((sum, l) => {
    const item = s.items.find((i) => i.itemId === l.itemId);
    return sum + paidEachCents(s, item) * l.quantity;
  }, 0);
  $('#refundTotal').textContent = fmt(Math.min(est, toCents(s.total) - toCents(s.refundedTotal)));
}

$('#returnTable').addEventListener('input', updateRefund);
$('#returnBtn').addEventListener('click', openReturn);

returnForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const lines = returnLines();
  if (!lines.length) { $('[data-error]', returnForm).textContent = 'Enter a quantity for at least one item'; return; }
  try {
    const sale = await api(`/api/sales/${receiptSale.id}/returns`, {
      method: 'POST',
      body: { lines, refundMethod: returnForm.refundMethod.value, reason: returnForm.reason.value, cashierId: cashierId() }
    });
    returnDialog.close();
    const last = sale.returns[sale.returns.length - 1];
    status(`Refund ${fmtV(last.amount)} by ${methodLabel(last.refundMethod).toLowerCase()} on sale #${sale.id}`);
    beep('done');
    openReceipt(sale);
    afterSaleChange();
  } catch (err) {
    $('[data-error]', returnForm).textContent = err.message;
  }
});

/* ================= products ================= */

let productPage = 0;
const productDialog = $('#productDialog');
const productForm = $('#productForm');

async function loadProducts() {
  const q = $('#productSearch').value.trim();
  const low = $('#lowStockOnly').checked;
  const params = new URLSearchParams({ page: productPage, size: 50 });
  if (q && !low) params.set('search', q);
  if (low) { params.set('lowStock', 'true'); params.set('threshold', STORE.lowStock); }
  try {
    const data = await api(`/api/products?${params}`);
    $('#productTable tbody').innerHTML = data.content.map((p) => `
      <tr>
        <td>${esc(p.name)}</td>
        <td>${esc(p.barcode || '')}</td>
        <td class="num">${fmtV(p.price)}</td>
        <td class="num ${p.stockQuantity <= STORE.lowStock ? 'low' : ''}">${p.stockQuantity}</td>
        <td>${p.active ? '<span class="tag">Active</span>' : '<span class="tag off">Inactive</span>'}</td>
        <td class="actions">
          <button class="btn btn-sm" data-stock="${p.id}">Stock</button>
          <button class="btn btn-sm" data-edit="${p.id}">Edit</button>
        </td>
      </tr>`).join('') || `<tr><td colspan="6" class="empty">${low ? 'Nothing is low on stock.' : 'No products found.'}</td></tr>`;
    renderPager(data);
  } catch (e) {
    status(e.message, true);
  }
}

function renderPager(data) {
  const pager = $('#productPager');
  if (data.totalPages <= 1) { pager.textContent = `${data.totalElements} product${data.totalElements === 1 ? '' : 's'}`; return; }
  pager.innerHTML = `
    <span>${data.totalElements} products, page ${data.page + 1} of ${data.totalPages}</span>
    <button class="btn btn-sm" data-page="${data.page - 1}" ${data.page === 0 ? 'disabled' : ''}>Prev</button>
    <button class="btn btn-sm" data-page="${data.page + 1}" ${data.page + 1 >= data.totalPages ? 'disabled' : ''}>Next</button>`;
}

$('#productPager').addEventListener('click', (e) => {
  const btn = e.target.closest('button[data-page]');
  if (btn) { productPage = Number(btn.dataset.page); loadProducts(); }
});

$('#productSearch').addEventListener('input', debounce(() => { productPage = 0; loadProducts(); }, 250));
$('#lowStockOnly').addEventListener('change', () => { productPage = 0; loadProducts(); });

function openProductForm(p) {
  productForm.reset();
  productForm.id.value = p?.id ?? '';
  productForm.name.value = p?.name ?? '';
  productForm.barcode.value = p?.barcode ?? '';
  productForm.price.value = p ? fromCents(toCents(p.price)) : '';
  productForm.stockQuantity.value = p?.stockQuantity ?? 0;
  productForm.description.value = p?.description ?? '';
  productForm.active.checked = p ? p.active : true;
  $('#productFormTitle').textContent = p ? 'Edit product' : 'New product';
  $('#productDelete').classList.toggle('hidden', !p);
  $('[data-error]', productForm).textContent = '';
  productDialog.showModal();
  productForm.name.focus();
}

$('#newProductBtn').addEventListener('click', () => openProductForm(null));

// A scanner ends with Enter; don't let that submit the form from the barcode field.
productForm.barcode.addEventListener('keydown', (e) => {
  if (e.key === 'Enter') { e.preventDefault(); productForm.price.focus(); }
});

$('#productTable').addEventListener('click', async (e) => {
  const edit = e.target.closest('button[data-edit]');
  const stock = e.target.closest('button[data-stock]');
  try {
    if (edit) openProductForm(await api(`/api/products/${edit.dataset.edit}`));
    if (stock) openStock(Number(stock.dataset.stock));
  } catch (err) {
    status(err.message, true);
  }
});

productForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const f = productForm;
  const id = f.id.value;
  const body = {
    name: f.name.value,
    barcode: f.barcode.value,
    description: f.description.value,
    price: f.price.value,
    stockQuantity: f.stockQuantity.value === '' ? null : Number(f.stockQuantity.value),
    active: f.active.checked
  };
  try {
    await api(id ? `/api/products/${id}` : '/api/products', { method: id ? 'PUT' : 'POST', body });
    productDialog.close();
    status(`Saved ${body.name}`);
    loadProducts();
  } catch (err) {
    $('[data-error]', f).textContent = err.message;
  }
});

$('#productDelete').addEventListener('click', async () => {
  const id = productForm.id.value;
  if (!id || !confirm(`Delete ${productForm.name.value}?`)) return;
  try {
    await api(`/api/products/${id}`, { method: 'DELETE' });
    productDialog.close();
    status('Product deleted');
    loadProducts();
  } catch (err) {
    $('[data-error]', productForm).textContent = err.message;
  }
});

/* ---- stock receive / adjust ---- */

const stockDialog = $('#stockDialog');
const stockForm = $('#stockForm');
let stockProductId = null;
let stockType = 'RECEIVE';
const MOVE_LABEL = { INITIAL: 'Opening', SALE: 'Sale', VOID: 'Void', RETURN: 'Return', RECEIVE: 'Received', ADJUST: 'Adjusted' };

function setStockType(type) {
  stockType = type;
  $$('#stockTypeSeg button').forEach((b) => b.classList.toggle('active', b.dataset.type === type));
  $('#stockQtyLabel').textContent = type === 'RECEIVE' ? 'Units received' : 'Change (e.g. -2)';
  stockForm.quantity.min = type === 'RECEIVE' ? '1' : '';
  stockForm.reason.placeholder = type === 'RECEIVE' ? 'Supplier or invoice (optional)' : 'Required, e.g. damaged, stock count';
}

$('#stockTypeSeg').addEventListener('click', (e) => {
  const b = e.target.closest('button[data-type]');
  if (b) setStockType(b.dataset.type);
});

async function openStock(id) {
  stockProductId = id;
  const [p, history] = await Promise.all([api(`/api/products/${id}`), api(`/api/products/${id}/stock?limit=200`)]);
  $('#stockTitle').textContent = p.name;
  $('#stockNow').textContent = p.stockQuantity;
  stockForm.reset();
  setStockType('RECEIVE');
  $('[data-error]', stockForm).textContent = '';
  $('#stockHistory tbody').innerHTML = history.map((m) => `
    <tr>
      <td>${fmtDateTime(m.createdAt)}</td>
      <td>${MOVE_LABEL[m.type] || m.type}</td>
      <td class="num ${m.quantityChange > 0 ? 'plus' : 'minus'}">${m.quantityChange > 0 ? '+' : ''}${m.quantityChange}</td>
      <td class="num">${m.balanceAfter}</td>
      <td>${esc([m.reference, m.reason].filter(Boolean).join(': '))}</td>
    </tr>`).join('') || '<tr><td colspan="5" class="empty">No movements yet.</td></tr>';
  if (!stockDialog.open) stockDialog.showModal();
  stockForm.quantity.focus();
}

stockForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  try {
    const p = await api(`/api/products/${stockProductId}/stock`, {
      method: 'POST',
      body: { type: stockType, quantity: Number(stockForm.quantity.value), reason: stockForm.reason.value }
    });
    status(`${p.name}: stock now ${p.stockQuantity}`);
    await openStock(stockProductId);
    loadProducts();
  } catch (err) {
    $('[data-error]', stockForm).textContent = err.message;
  }
});

/* ---- CSV export / import ---- */

const CSV_COLUMNS = ['name', 'barcode', 'price', 'stockQuantity', 'description', 'active'];

function csvCell(v) {
  const s = String(v ?? '');
  return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

function parseCsv(text) {
  const rows = [];
  let row = [];
  let cell = '';
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quoted) {
      if (c === '"' && text[i + 1] === '"') { cell += '"'; i++; }
      else if (c === '"') quoted = false;
      else cell += c;
    } else if (c === '"') quoted = true;
    else if (c === ',') { row.push(cell); cell = ''; }
    else if (c === '\n' || c === '\r') {
      if (c === '\r' && text[i + 1] === '\n') i++;
      row.push(cell); rows.push(row); row = []; cell = '';
    } else cell += c;
  }
  if (cell !== '' || row.length) { row.push(cell); rows.push(row); }
  return rows.filter((r) => r.some((c) => c.trim() !== ''));
}

$('#exportBtn').addEventListener('click', async () => {
  try {
    const products = await api('/api/products/all');
    const lines = [CSV_COLUMNS.join(',')].concat(products.map((p) => CSV_COLUMNS.map((c) => csvCell(p[c])).join(',')));
    const blob = new Blob(['﻿' + lines.join('\r\n')], { type: 'text/csv' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `products-${todayStr()}.csv`;
    a.click();
    URL.revokeObjectURL(a.href);
    status(`Exported ${products.length} products`);
  } catch (e) {
    status(e.message, true);
  }
});

$('#importBtn').addEventListener('click', () => $('#importFile').click());

$('#importFile').addEventListener('change', async (e) => {
  const file = e.target.files[0];
  e.target.value = '';
  if (!file) return;
  const rows = parseCsv((await file.text()).replace(/^﻿/, ''));
  if (rows.length < 2) { status('The CSV file has no data rows', true); return; }
  const header = rows[0].map((h) => h.trim().toLowerCase().replace(/[^a-z]/g, ''));
  const col = (names) => header.findIndex((h) => names.includes(h));
  const idx = {
    name: col(['name', 'product', 'productname']),
    barcode: col(['barcode', 'code', 'sku', 'ean']),
    price: col(['price', 'unitprice', 'sellingprice']),
    stock: col(['stockquantity', 'stock', 'qty', 'quantity']),
    description: col(['description', 'desc']),
    active: col(['active', 'enabled'])
  };
  if (idx.name < 0 || idx.price < 0) { status('CSV needs at least "name" and "price" columns', true); return; }
  const get = (r, i) => (i >= 0 ? (r[i] ?? '').trim() : '');
  const body = rows.slice(1).map((r) => ({
    name: get(r, idx.name),
    barcode: get(r, idx.barcode),
    description: get(r, idx.description),
    price: get(r, idx.price).replace(/,/g, '') || null,
    stockQuantity: idx.stock >= 0 ? (parseInt(get(r, idx.stock), 10) || 0) : 0,
    active: idx.active >= 0 ? !/^(false|no|0|n)$/i.test(get(r, idx.active)) : true
  }));
  if (!confirm(`Import ${body.length} rows from ${file.name}? Rows with a barcode that already exists will update that product.`)) return;
  try {
    const result = await api('/api/products/import', { method: 'POST', body });
    $('#importBody').innerHTML = `
      <p>Created <b>${result.created}</b>, updated <b>${result.updated}</b>, skipped <b>${result.errors.length}</b>.</p>
      ${result.errors.length ? `<div class="history-wrap"><table class="grid compact"><tbody>
        ${result.errors.map((er) => `<tr><td>${esc(er)}</td></tr>`).join('')}</tbody></table></div>` : ''}`;
    $('#importDialog').showModal();
    loadProducts();
  } catch (err) {
    status(err.message, true);
  }
});

/* ================= sales ================= */

async function loadSales() {
  const dateInput = $('#salesDate');
  if (!dateInput.value) dateInput.value = todayStr();
  const date = dateInput.value;
  try {
    const [summary, page, hourly, top] = await Promise.all([
      api(`/api/sales/summary?date=${date}`),
      api(`/api/sales?date=${date}&size=500`),
      api(`/api/reports/hourly?date=${date}`),
      api(`/api/reports/top-products?date=${date}&limit=8`)
    ]);
    $('#salesSummary').innerHTML = `
      <div><span>Sales</span><b>${summary.saleCount}</b></div>
      <div><span>Gross</span><b>${fmtV(summary.grossTotal)}</b></div>
      <div class="${toCents(summary.refundTotal) ? 'neg' : ''}"><span>Refunds (${summary.returnCount})</span><b>${fmtV(summary.refundTotal)}</b></div>
      <div><span>Net</span><b>${fmtV(summary.netTotal)}</b></div>
      <div><span>Cash (net)</span><b>${fmtV(summary.cashTotal)}</b></div>
      <div><span>Card (net)</span><b>${fmtV(summary.cardTotal)}</b></div>
      <div><span>Average sale</span><b>${fmtV(summary.averageSale)}</b></div>`;
    renderHourly(hourly);
    $('#topTable tbody').innerHTML = top.map((t) => `
      <tr><td>${esc(t.name)}</td><td class="num">${t.quantity}</td><td class="num">${fmtV(t.revenue)}</td></tr>`).join('')
      || '<tr><td colspan="3" class="empty">No sales.</td></tr>';
    $('#salesTable tbody').innerHTML = page.content.map((s) => `
      <tr data-id="${s.id}">
        <td>#${s.id}</td>
        <td>${fmtTime(s.createdAt)}</td>
        <td>${esc(s.cashierName || '')}</td>
        <td>${methodLabel(s.paymentMethod)}</td>
        <td class="num">${fmtV(s.total)}</td>
        <td class="num">${toCents(s.refundedTotal) ? fmtV(s.refundedTotal) : ''}</td>
        <td>${saleState(s)}</td>
      </tr>`).join('');
    $('#salesEmpty').classList.toggle('hidden', page.content.length > 0);
  } catch (e) {
    status(e.message, true);
  }
}

function renderHourly(hours) {
  const withSales = hours.filter((h) => h.saleCount > 0);
  const el = $('#hourly');
  if (!withSales.length) { el.innerHTML = '<div class="none">No sales on this date.</div>'; return; }
  // Show the trading day (06:00-22:00) widened to include any hour with sales.
  const first = Math.min(6, withSales[0].hour);
  const last = Math.max(21, withSales[withSales.length - 1].hour);
  const max = Math.max(...withSales.map((h) => toCents(h.total)));
  el.innerHTML = hours.slice(first, last + 1).map((h) => {
    const pct = max ? Math.round(toCents(h.total) / max * 100) : 0;
    return `<div class="bar ${h.saleCount ? '' : 'zero'}" title="${String(h.hour).padStart(2, '0')}:00: ${h.saleCount} sale(s), ${fmtV(h.total)}">
      <i style="height:${Math.max(pct, 1)}%"></i><span>${h.hour}</span></div>`;
  }).join('');
}

function shiftDay(delta) {
  const d = new Date(`${$('#salesDate').value || todayStr()}T12:00:00`);
  d.setDate(d.getDate() + delta);
  $('#salesDate').value = dateStr(d);
  loadSales();
}

$('#salesDate').addEventListener('change', loadSales);
$('#salesTodayBtn').addEventListener('click', () => { $('#salesDate').value = todayStr(); loadSales(); });
$('#salesPrevDay').addEventListener('click', () => shiftDay(-1));
$('#salesNextDay').addEventListener('click', () => shiftDay(1));

$('#salesTable').addEventListener('click', (e) => {
  const row = e.target.closest('tr[data-id]');
  if (row) openSaleById(row.dataset.id);
});

function lookupReceipt() {
  const id = $('#receiptLookup').value.replace(/[^0-9]/g, '');
  if (id) openSaleById(id);
}
$('#receiptLookupBtn').addEventListener('click', lookupReceipt);
$('#receiptLookup').addEventListener('keydown', (e) => { if (e.key === 'Enter') lookupReceipt(); });

/* ================= shift ================= */

let currentShift = null;
let cashType = 'PAY_OUT';

function buildCounter(container, target) {
  container.innerHTML = STORE.denominations.map((d) => `
    <label><span>${fmtInt(d)}</span><input type="number" min="0" step="1" data-d="${d}" placeholder="0"></label>`).join('');
  container.addEventListener('input', () => {
    const total = $$('input[data-d]', container).reduce((s, i) => s + Number(i.dataset.d) * (parseInt(i.value, 10) || 0), 0);
    target.value = total ? total.toFixed(2) : '';
  });
}
buildCounter($('[data-counter=open]'), $('#openShiftForm').openingFloat);
buildCounter($('[data-counter=close]'), $('#closeShiftForm').countedCash);

async function refreshShiftBadge() {
  try {
    currentShift = await api('/api/shifts/current');
  } catch {
    currentShift = null;
  }
  const badge = $('#shiftBadge');
  badge.textContent = currentShift ? `Shift open since ${fmtTime(currentShift.openedAt)}` : 'No shift open';
  badge.className = 'top-btn ' + (currentShift ? 'on' : 'off');
  $('#noShiftNotice').classList.toggle('hidden', !!currentShift);
}

$('#shiftBadge').addEventListener('click', () => showView('shift'));

function reportKv(r, live) {
  const varianceCls = r.variance == null ? '' : toCents(r.variance) < 0 ? 'short' : toCents(r.variance) > 0 ? 'over' : '';
  return `
    <div class="kv-title">Sales</div>
    <dl class="kv">
      <dt>Sales</dt><dd>${r.saleCount}</dd>
      <dt>Gross</dt><dd>${fmtV(r.grossSales)}</dd>
      <dt>Refunds (${r.returnCount})</dt><dd>${signed(r.refunds, '-')}</dd>
      <dt class="strong">Net sales</dt><dd class="strong">${fmtV(r.netSales)}</dd>
      <dt>Card sales</dt><dd>${fmtV(r.cardSales)}</dd>
      <dt>Card refunds</dt><dd>${signed(r.cardRefunds, '-')}</dd>
      <dt>Voided sales</dt><dd>${r.voidedCount}</dd>
    </dl>
    <div class="kv-title">Cash drawer</div>
    <dl class="kv">
      <dt>Opening float</dt><dd>${fmtV(r.openingFloat)}</dd>
      <dt>Cash sales</dt><dd>${signed(r.cashSales, '+')}</dd>
      <dt>Cash refunds</dt><dd>${signed(r.cashRefunds, '-')}</dd>
      <dt>Paid in</dt><dd>${signed(r.payIns, '+')}</dd>
      <dt>Paid out</dt><dd>${signed(r.payOuts, '-')}</dd>
      ${live ? '' : `<dt class="strong">Expected in drawer</dt><dd class="strong">${fmtV(r.expectedCash)}</dd>`}
      ${r.countedCash != null ? `<dt>Counted</dt><dd>${fmtV(r.countedCash)}</dd>
        <dt class="strong">Over / short</dt><dd class="strong ${varianceCls}">${toCents(r.variance) > 0 ? '+' : ''}${fmtV(r.variance)}</dd>` : ''}
    </dl>
    ${r.cashMovements.length ? `<div class="kv-title">Pay ins / outs</div><dl class="kv">
      ${r.cashMovements.map((m) => `<dt>${fmtTime(m.createdAt)} ${esc(m.reason)}</dt><dd>${m.type === 'PAY_IN' ? '+' : '-'}${fmtV(m.amount)}</dd>`).join('')}
    </dl>` : ''}
    ${r.closingNote ? `<div class="kv-title">Note</div><p>${esc(r.closingNote)}</p>` : ''}`;
}

async function loadShift() {
  await refreshShiftBadge();
  const open = !!currentShift;
  $('#shiftClosed').classList.toggle('hidden', open);
  $('#shiftOpen').classList.toggle('hidden', !open);
  if (open) {
    $('#shiftSince').textContent = `#${currentShift.id}, opened ${fmtDateTime(currentShift.openedAt)}${currentShift.openedBy ? ' by ' + esc(currentShift.openedBy) : ''}`;
    $('#shiftLive').innerHTML = reportKv(currentShift, true);
  }
  try {
    const shifts = await api('/api/shifts?limit=20');
    $('#shiftTable tbody').innerHTML = shifts.map((s) => {
      const v = s.variance == null ? '' : toCents(s.variance);
      return `<tr data-id="${s.id}">
        <td>${s.id}</td>
        <td>${fmtDateTime(s.openedAt)}</td>
        <td>${s.closedAt ? fmtDateTime(s.closedAt) : '<span class="tag">Open</span>'}</td>
        <td>${esc(s.closedBy || s.openedBy || '')}</td>
        <td class="num">${fmtV(s.netSales)}</td>
        <td class="num">${s.closedAt ? fmtV(s.expectedCash) : ''}</td>
        <td class="num">${s.countedCash != null ? fmtV(s.countedCash) : ''}</td>
        <td class="num ${v === '' ? '' : v < 0 ? 'short' : v > 0 ? 'over' : ''}">${v === '' ? '' : (v > 0 ? '+' : '') + fmt(v)}</td>
      </tr>`;
    }).join('') || '<tr><td colspan="8" class="empty">No shifts yet.</td></tr>';
  } catch (e) {
    status(e.message, true);
  }
}

function openReport(r) {
  $('#reportBody').innerHTML = `
    <div class="c"><h4>${esc(STORE.name)}</h4><div>${r.status === 'CLOSED' ? 'END OF SHIFT REPORT' : 'SHIFT REPORT (OPEN)'}</div></div>
    <hr>
    <table>
      <tr><td>Shift #${r.id}</td><td class="r"></td></tr>
      <tr><td>Opened</td><td class="r">${fmtDateTime(r.openedAt)}</td></tr>
      ${r.closedAt ? `<tr><td>Closed</td><td class="r">${fmtDateTime(r.closedAt)}</td></tr>` : ''}
      ${r.openedBy ? `<tr><td>Opened by</td><td class="r">${esc(r.openedBy)}</td></tr>` : ''}
      ${r.closedBy ? `<tr><td>Closed by</td><td class="r">${esc(r.closedBy)}</td></tr>` : ''}
    </table>
    <hr>
    ${reportKv(r, r.status !== 'CLOSED')}`;
  $('#reportDialog').showModal();
}

$('#reportPrint').addEventListener('click', () => window.print());

$('#shiftTable').addEventListener('click', async (e) => {
  const row = e.target.closest('tr[data-id]');
  if (!row) return;
  try { openReport(await api(`/api/shifts/${row.dataset.id}`)); } catch (err) { status(err.message, true); }
});

$('#openShiftForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const f = e.target;
  try {
    await api('/api/shifts/open', { method: 'POST', body: { openingFloat: f.openingFloat.value, cashierId: cashierId() } });
    f.reset();
    $$('[data-counter=open] input').forEach((i) => { i.value = ''; });
    status('Shift opened');
    loadShift();
  } catch (err) {
    $('[data-error]', f).textContent = err.message;
  }
});

$('#cashTypeSeg').addEventListener('click', (e) => {
  const b = e.target.closest('button[data-type]');
  if (!b) return;
  cashType = b.dataset.type;
  $$('#cashTypeSeg button').forEach((x) => x.classList.toggle('active', x === b));
});

$('#cashForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const f = e.target;
  try {
    await api('/api/shifts/current/cash', { method: 'POST', body: { type: cashType, amount: f.amount.value, reason: f.reason.value } });
    status(`${cashType === 'PAY_IN' ? 'Pay in' : 'Pay out'} of ${fmtV(f.amount.value)} recorded`);
    f.reset();
    $('[data-error]', f).textContent = '';
    loadShift();
  } catch (err) {
    $('[data-error]', f).textContent = err.message;
  }
});

$('#closeShiftForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const f = e.target;
  if (!confirm(`Close the shift with ${fmtV(f.countedCash.value)} counted?`)) return;
  try {
    const report = await api('/api/shifts/current/close', {
      method: 'POST', body: { countedCash: f.countedCash.value, note: f.note.value, cashierId: cashierId() }
    });
    f.reset();
    $$('[data-counter=close] input').forEach((i) => { i.value = ''; });
    $('[data-error]', f).textContent = '';
    status('Shift closed');
    await loadShift();
    openReport(report);
  } catch (err) {
    $('[data-error]', f).textContent = err.message;
  }
});

/* ================= staff ================= */

const staffForm = $('#staffForm');
const ROLE_LABEL = { CASHIER: 'Cashier', MANAGER: 'Manager', ADMIN: 'Admin' };

async function loadStaff() {
  await refreshCashiers();
  $('#staffTable tbody').innerHTML = staff.map((u) => `
    <tr>
      <td>${esc(u.name)}</td>
      <td>${ROLE_LABEL[u.role] || u.role}</td>
      <td class="actions">
        <button class="btn btn-sm" data-edit="${u.id}">Edit</button>
        <button class="btn btn-sm btn-danger" data-del="${u.id}">Remove</button>
      </td>
    </tr>`).join('');
  $('#staffEmpty').classList.toggle('hidden', staff.length > 0);
}

function resetStaffForm() {
  staffForm.reset();
  staffForm.id.value = '';
  $('#staffFormTitle').textContent = 'Add staff member';
  $('[data-error]', staffForm).textContent = '';
}

$('#staffCancel').addEventListener('click', resetStaffForm);

$('#staffTable').addEventListener('click', async (e) => {
  const edit = e.target.closest('button[data-edit]');
  const del = e.target.closest('button[data-del]');
  if (edit) {
    const u = staff.find((x) => String(x.id) === edit.dataset.edit);
    staffForm.id.value = u.id;
    staffForm.name.value = u.name;
    staffForm.role.value = u.role;
    $('#staffFormTitle').textContent = 'Edit staff member';
    staffForm.name.focus();
  }
  if (del) {
    const u = staff.find((x) => String(x.id) === del.dataset.del);
    if (!confirm(`Remove ${u.name}?`)) return;
    try {
      await api(`/api/users/${u.id}`, { method: 'DELETE' });
      status(`Removed ${u.name}`);
      loadStaff();
    } catch (err) {
      status(err.message, true);
    }
  }
});

staffForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const id = staffForm.id.value;
  const body = { name: staffForm.name.value, role: staffForm.role.value };
  try {
    await api(id ? `/api/users/${id}` : '/api/users', { method: id ? 'PUT' : 'POST', body });
    status(`Saved ${body.name}`);
    resetStaffForm();
    loadStaff();
  } catch (err) {
    $('[data-error]', staffForm).textContent = err.message;
  }
});

/* ================= keyboard & clock ================= */

document.addEventListener('keydown', (e) => {
  if (document.querySelector('dialog[open]')) return;
  const onRegister = currentView() === 'register';
  if (e.key === 'F2') {
    e.preventDefault();
    if (!onRegister) showView('register');
    scanInput.focus();
    scanInput.select();
  } else if (e.key === 'F4' && onRegister) {
    e.preventDefault();
    holdSale(false);
  } else if (e.key === 'F6' && onRegister) {
    e.preventDefault();
    openHeld();
  } else if (e.key === 'F9' && onRegister) {
    e.preventDefault();
    if (payMethod !== 'CARD' && !$('#tenderedInput').value && cart.length) {
      $(payMethod === 'SPLIT' && !$('#cardInput').value ? '#cardInput' : '#tenderedInput').focus();
    } else {
      pay();
    }
  } else if (e.key === 'Escape' && onRegister) {
    clearSale();
  }
});

function tick() {
  $('#clock').textContent = new Date().toLocaleString([], {
    weekday: 'short', day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit'
  });
}

/* ================= init ================= */

tick();
setInterval(tick, 15000);
renderSoundBtn();
renderHeldCount();
refreshCashiers();
refreshShiftBadge();
loadTiles();
renderCart();
scanInput.focus();
