import { daysUntil, isoLocal, shiftedDate } from './calendar.mjs';

const key = 'fresh-pantry:web:v1';
const zones = { fridge: { name: '冷藏', icon: '✣' }, freezer: { name: '冷冻', icon: '❄' }, pantry: { name: '常温', icon: '✷' } };
const $ = id => document.getElementById(id);
const form = $('food-form');
let state = restore();
let tab = 'pantry';
let filter = 'all';
let editId;
let undoFood;
let messageTimer;
let opener;

function restore() {
  try {
    const previous = JSON.parse(localStorage.getItem(key));
    if (previous && Array.isArray(previous.foods) && Array.isArray(previous.groceries)) {
      return {
        foods: previous.foods.filter(row => row && typeof row.id === 'string' && typeof row.name === 'string' && typeof row.quantity === 'string' && Object.hasOwn(zones, row.zone) && /^\d{4}-\d{2}-\d{2}$/u.test(row.expiry)),
        groceries: previous.groceries.filter(row => row && typeof row.id === 'string' && typeof row.name === 'string' && typeof row.checked === 'boolean'),
      };
    }
  } catch { /* Browsers that prevent storage can still use the preview. */ }
  return { foods: [], groceries: [] };
}

function store() {
  try { localStorage.setItem(key, JSON.stringify(state)); }
  catch { /* Keep the session usable when local storage is disabled. */ }
}

function id() {
  return crypto.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

function el(tag, text, css) {
  const element = document.createElement(tag);
  if (text !== undefined) element.textContent = text;
  if (css) element.className = css;
  return element;
}

function action(text, type, callback) {
  const button = el('button', text, 'row-button');
  button.type = 'button';
  button.dataset.action = type;
  button.addEventListener('click', callback);
  return button;
}

function message(text, canUndo = false) {
  clearTimeout(messageTimer);
  $('feedback').textContent = text;
  $('snackbar').hidden = false;
  $('undo').hidden = !canUndo;
  messageTimer = setTimeout(() => { $('snackbar').hidden = true; }, canUndo ? 12_000 : 4500);
}

function freshness(delta) {
  if (delta < 0) return '已过期';
  if (!delta) return '今天到期';
  if (delta === 1) return '明天到期';
  return `${delta} 天后`;
}

function visibleFoods(day) {
  return state.foods.filter(food => filter === 'all' || (filter === 'soon' ? daysUntil(food.expiry, day) <= 2 : food.zone === filter))
    .sort((a, b) => a.expiry.localeCompare(b.expiry) || a.name.localeCompare(b.name, 'zh-CN'));
}

function render() {
  const day = isoLocal();
  $('today').textContent = new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'short' }).format(new Date());
  for (const button of document.querySelectorAll('[data-tab]')) button.setAttribute('aria-pressed', String(button.dataset.tab === tab));
  for (const button of document.querySelectorAll('[data-filter]')) button.setAttribute('aria-pressed', String(button.dataset.filter === filter));
  $('show-soon').setAttribute('aria-pressed', String(filter === 'soon'));
  $('pantry').hidden = tab !== 'pantry';
  $('shops').hidden = tab !== 'shops';
  $('soon-count').textContent = state.foods.filter(food => daysUntil(food.expiry, day) <= 2).length;
  $('food-count').textContent = `${state.foods.length} 件食材`;
  const foods = visibleFoods(day);
  $('foods').replaceChildren(...foods.map(food => foodCard(food, day)));
  $('empty-food').hidden = state.foods.length !== 0;
  if (!foods.length && state.foods.length) $('foods').append(el('div', '这个分类还没有食材。', 'empty'));
  const remaining = state.groceries.filter(row => !row.checked).length;
  $('grocery-summary').textContent = remaining ? `${remaining} 件待买 · ${state.groceries.length - remaining} 件已买` : state.groceries.length ? '清单上的东西都买齐了。' : '清单还是空的。';
  const rows = state.groceries.toSorted((a, b) => Number(a.checked) - Number(b.checked));
  $('groceries').replaceChildren(...rows.map(groceryCard));
}

function foodCard(food, day) {
  const card = el('article', undefined, 'food');
  card.dataset.food = food.id;
  const icon = el('span', zones[food.zone].icon, 'food-icon');
  icon.setAttribute('aria-hidden', 'true');
  const details = el('div', undefined, 'details');
  details.append(el('b', food.name), el('small', [food.quantity, zones[food.zone].name].filter(Boolean).join(' · ')));
  const date = el('div');
  const delta = daysUntil(food.expiry, day);
  const badge = el('span', freshness(delta), 'date-pill');
  if (delta <= 2) badge.dataset.level = delta <= 0 ? 'hot' : 'soon';
  date.append(badge, el('small', food.expiry, 'expiry-sub'));
  date.title = food.expiry;
  const buttons = el('div', undefined, 'food-actions');
  const edit = action('编辑', 'edit', event => open(food, event.currentTarget));
  edit.setAttribute('aria-label', `编辑 ${food.name}`);
  const consume = action('用完', 'consume', () => {
    undoFood = food;
    state.foods = state.foods.filter(item => item.id !== food.id);
    store();
    render();
    message(`已标记「${food.name}」用完。`, true);
    $('undo').focus({ preventScroll: true });
  });
  consume.setAttribute('aria-label', `用完 ${food.name}`);
  buttons.append(edit, consume);
  card.append(icon, details, date, buttons);
  return card;
}

function groceryCard(entry) {
  const row = el('li', undefined, 'grocery');
  const label = el('label');
  const input = el('input');
  input.type = 'checkbox';
  input.checked = entry.checked;
  input.addEventListener('change', () => {
    entry.checked = input.checked;
    store();
    render();
    $(input.id)?.focus({ preventScroll: true });
  });
  input.id = `grocery-${entry.id}`;
  label.append(input, el('span', entry.name));
  const remove = action('删除', 'delete', () => {
    state.groceries = state.groceries.filter(item => item.id !== entry.id);
    store();
    render();
    $('item').focus();
    message(`已删除「${entry.name}」。`);
  });
  remove.setAttribute('aria-label', `删除 ${entry.name}`);
  row.append(label, remove);
  return row;
}

function open(food, source) {
  opener = source;
  editId = food?.id;
  $('form-title').textContent = food ? '编辑食材' : '添加食材';
  form.elements.name.value = food?.name ?? '';
  form.elements.name.setCustomValidity('');
  form.elements.quantity.value = food?.quantity ?? '';
  form.elements.zone.value = food?.zone ?? 'fridge';
  form.elements.expiry.value = food?.expiry ?? shiftedDate(2);
  $('food-dialog').showModal();
}

function defaultSample() {
  const samples = [
    ['草莓', '1 盒', 'fridge', 0], ['酸奶', '2 杯', 'fridge', 1],
    ['鸡蛋', '6 枚', 'fridge', 5], ['燕麦', '半袋', 'pantry', 17],
  ];
  state.foods = samples.map(([name, quantity, zone, days]) => ({ id: id(), name, quantity, zone, expiry: shiftedDate(days) }));
  filter = 'all';
  store();
  render();
  $('add').focus({ preventScroll: true });
  message('已添加 4 件示例食材。');
}

form.elements.name.addEventListener('input', () => form.elements.name.setCustomValidity(''));
form.addEventListener('submit', event => {
  event.preventDefault();
  const name = form.elements.name.value.trim();
  if (!name) {
    form.elements.name.setCustomValidity('请输入食材名称。');
    form.elements.name.reportValidity();
    return;
  }
  const value = { id: editId ?? id(), name, quantity: form.elements.quantity.value.trim(), zone: form.elements.zone.value, expiry: form.elements.expiry.value };
  const existing = state.foods.findIndex(food => food.id === editId);
  if (existing < 0) state.foods.push(value);
  else state.foods[existing] = value;
  if (filter !== 'all' && (filter === 'soon' ? daysUntil(value.expiry) > 2 : filter !== value.zone)) filter = 'all';
  store();
  $('food-dialog').close();
  render();
  $('add').focus({ preventScroll: true });
  message(`已保存「${name}」。`);
});

$('cancel').addEventListener('click', () => { $('food-dialog').close(); opener?.focus(); });
$('add').addEventListener('click', event => open(null, event.currentTarget));
$('load-sample').addEventListener('click', defaultSample);
$('undo').addEventListener('click', () => {
  if (!undoFood) return;
  if (!state.foods.some(item => item.id === undoFood.id)) state.foods.push(undoFood);
  undoFood = undefined;
  store();
  render();
  $('add').focus({ preventScroll: true });
  message('已恢复到食材清单。');
});
$('show-soon').addEventListener('click', () => { filter = filter === 'soon' ? 'all' : 'soon'; render(); });
for (const button of document.querySelectorAll('[data-filter]')) button.addEventListener('click', () => { filter = button.dataset.filter; render(); });
for (const button of document.querySelectorAll('[data-tab]')) button.addEventListener('click', () => { tab = button.dataset.tab; render(); });
$('grocery-form').addEventListener('submit', event => {
  event.preventDefault();
  const input = $('item');
  const name = input.value.trim();
  if (!name) return;
  const normalized = value => value.normalize('NFKC').toLowerCase();
  const existing = state.groceries.find(item => normalized(item.name) === normalized(name));
  if (existing && !existing.checked) {
    message('购物清单里已经有这一项。');
    return;
  }
  if (existing) existing.checked = false;
  else state.groceries.push({ id: id(), name, checked: false });
  input.value = '';
  store();
  render();
  if (existing) message('已放回待买清单。');
});
window.addEventListener('focus', render);
render();
