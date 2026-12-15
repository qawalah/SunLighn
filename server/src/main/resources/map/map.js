/* SunWhere map. Tap your subject, then where you stand: it says when the sun or the moon lines up with the two, the
   way the app's Line up a street does, and shows the shared guides where they were taken. No account, no key. */
(function () {
  'use strict';
  const A = window.Astro;
  const $ = s => document.querySelector(s);
  const app = $('#app'), sheet = $('#sheet'), head = $('#head'), body = $('#body');
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const wideQ = matchMedia('(orientation: landscape) and (min-width: 560px)');
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const icon = (id, cls) => `<svg${cls ? ` class="${cls}"` : ''} aria-hidden="true"><use href="#i-${id}"/></svg>`;
  const DAY = 86400000;

  // ---------- state ----------
  const S = {
    sub: null, you: null, subName: '', moon: false, mode: 0,       // mode 0: behind the subject, 1: behind you
    hits: null, near: null, pick: -1, t: Date.now(), tz: null, tzName: '',
    view: 'plan', guide: null, place: null, searching: null, showAll: false,
    guides: [], showGuides: true, look: 'map', here: null,
    all: null, height: 'low', dayActive: false, open: {},
  };
  // how high the body may be when it lines up (the app's words: low up to 6°, medium to 20°, high above)
  const HEIGHTS = { low: [-1, 6, 'Low'], mid: [6, 20, 'Medium'], high: [20, 91, 'High'], any: [-1, 91, 'Any'] };
  const inBand = (h, k) => h.alt > HEIGHTS[k][0] && h.alt <= HEIGHTS[k][1];
  let job = null;

  // ---------- the map ----------
  const LOOKS = {
    map: { name: 'Map', url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png', max: 19,
      credit: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors' },
    terrain: { name: 'Terrain', url: 'https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png', max: 17,
      credit: '&copy; OpenStreetMap contributors, SRTM · <a href="https://opentopomap.org">OpenTopoMap</a> (CC-BY-SA)' },
    streets: { name: 'Clear streets', url: 'https://{s}.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png', max: 19,
      credit: '&copy; OpenStreetMap contributors · Tiles HOT, <a href="https://www.openstreetmap.fr">OSM France</a>' },
  };
  const map = L.map('map', { zoomControl: false, attributionControl: true, worldCopyJump: true, tap: false })
    .setView([26.2172, 50.1971], 3);
  map.attributionControl.setPrefix('');
  L.control.scale({ imperial: false, position: 'bottomleft' }).addTo(map);
  let tiles = null;
  function setLook(k) {
    S.look = LOOKS[k] ? k : 'map';
    if (tiles) map.removeLayer(tiles);
    const l = LOOKS[S.look];
    tiles = L.tileLayer(l.url, { maxZoom: l.max, maxNativeZoom: l.max, attribution: l.credit, crossOrigin: true }).addTo(map);
    try { localStorage.setItem('sw_look', S.look); } catch (e) { /* private mode */ }
  }
  setLook((() => { try { return localStorage.getItem('sw_look'); } catch (e) { return null; } })() || 'map');

  const shotLayer = L.layerGroup().addTo(map);     // the line, the pins, the body
  const skyLayer = L.layerGroup().addTo(map);      // the day's path round you
  const guideLayer = L.layerGroup().addTo(map);    // the shared guides
  const focusLayer = L.layerGroup().addTo(map);    // a guide's own lines

  const youIcon = L.divIcon({ className: 'pin-you', iconSize: [40, 48], iconAnchor: [20, 46],
    html: '<svg viewBox="0 0 40 48"><circle cx="20" cy="45" r="5" fill="var(--you)" opacity=".25"/><path d="M20 44S7 31.6 7 20.5a13 13 0 0 1 26 0C33 31.6 20 44 20 44Z" fill="var(--you)"/><circle cx="20" cy="20.5" r="5.2" fill="#fff"/></svg>' });
  const subIcon = L.divIcon({ className: 'dot-sub', iconSize: [26, 26], iconAnchor: [13, 13], html: '<i></i>' });
  let youMarker = null, subMarker = null;

  // ---------- words ----------
  function fmt(ms, opts) {
    try { return new Intl.DateTimeFormat(undefined, Object.assign({ timeZone: S.tz || undefined }, opts)).format(new Date(ms)); }
    catch (e) { return new Intl.DateTimeFormat(undefined, opts).format(new Date(ms)); }
  }
  const clock = ms => fmt(ms, { hour: 'numeric', minute: '2-digit' });
  // the time set large: the figures, and the AM / PM (where the phone uses them) small beside them
  function clockHtml(ms) {
    let parts;
    try { parts = new Intl.DateTimeFormat(undefined, { timeZone: S.tz || undefined, hour: 'numeric', minute: '2-digit' }).formatToParts(new Date(ms)); }
    catch (e) { return esc(clock(ms)); }
    const period = parts.filter(p => p.type === 'dayPeriod').map(p => p.value).join('');
    const figs = parts.filter(p => p.type !== 'dayPeriod').map(p => p.value).join('').trim();
    return esc(figs) + (period ? `<small>${esc(period)}</small>` : '');
  }
  // the place's offset from UTC at an instant, minutes
  function offset(ms) {
    if (!S.tz) return -new Date(ms).getTimezoneOffset();
    try {
      const p = {}; new Intl.DateTimeFormat('en-US', { timeZone: S.tz, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
        .formatToParts(new Date(ms)).forEach(x => { p[x.type] = x.value; });
      return Math.round((Date.UTC(+p.year, +p.month - 1, +p.day, +p.hour % 24, +p.minute) - Math.floor(ms / 60000) * 60000) / 60000);
    } catch (e) { return -new Date(ms).getTimezoneOffset(); }
  }
  function dayStart(ms) { const o = offset(ms) * 60000, local = ms + o; return local - ((local % DAY) + DAY) % DAY - o; }
  function dayWords(ms) {
    const d = Math.round((dayStart(ms) - dayStart(Date.now())) / DAY);
    if (d === 0) return 'Today';
    if (d === 1) return 'Tomorrow';
    if (d === -1) return 'Yesterday';
    return fmt(ms, { weekday: 'long', month: 'short', day: 'numeric', year: Math.abs(d) > 300 ? 'numeric' : undefined });
  }
  const shortDay = ms => fmt(ms, { month: 'short', day: 'numeric' });
  const deg = v => `${v.toFixed(1)}° up`;
  function side(h, moon) {
    const low = h.alt <= 6;
    if (moon) return low ? (h.setting ? 'Moonset' : 'Moonrise') : (h.setting ? 'Moon going down' : 'Moon going up');
    return low ? (h.setting ? 'Sunset' : 'Sunrise') : (h.setting ? 'Afternoon, going down' : 'Morning, going up');
  }
  function dist(m) { return m < 1000 ? `${Math.round(m / 5) * 5} m` : `${(m / 1000).toFixed(m < 10000 ? 1 : 0)} km`; }
  const bodyName = () => S.moon ? 'moon' : 'sun';

  // ---------- the sheet ----------
  const wide = () => wideQ.matches;
  let snap = 'peek';
  function peekPx() { return Math.min(window.innerHeight * 0.6, head.offsetHeight + 26 + 8); }
  function snapPx(which) {
    const full = sheet.offsetHeight;
    if (which === 'full') return full;
    if (which === 'half') return Math.max(peekPx(), Math.min(full, Math.round(window.innerHeight * 0.52)));
    return peekPx();
  }
  function setSnap(which, keep) {
    if (wide()) { document.documentElement.style.setProperty('--map-foot', '0px'); return; }
    snap = which;
    const y = snapPx(which);
    sheet.style.setProperty('--sheet-y', y + 'px');
    sheet.style.setProperty('--body-pad', Math.max(0, sheet.offsetHeight - y) + 'px');
    document.documentElement.style.setProperty('--map-foot', Math.min(y, window.innerHeight * 0.55) + 'px');
    if (!keep) refit(false);
  }
  (function dragSheet() {
    let y0 = 0, h0 = 0, t0 = 0, moved = false, active = false;
    function down(e) {
      if (wide() || (e.target.closest('button,a,input') && !e.target.closest('.grab'))) return;
      active = true; moved = false; y0 = e.clientY; t0 = performance.now();
      h0 = parseFloat(getComputedStyle(sheet).getPropertyValue('--sheet-y')) || snapPx(snap);
      sheet.classList.add('dragging');
      e.currentTarget.setPointerCapture(e.pointerId);
    }
    function move(e) {
      if (!active) return;
      const dy = y0 - e.clientY;
      if (Math.abs(dy) > 4) moved = true;
      const y = Math.max(snapPx('peek') - 40, Math.min(sheet.offsetHeight, h0 + dy));
      sheet.style.setProperty('--sheet-y', y + 'px');
    }
    function up(e) {
      if (!active) return;
      active = false; sheet.classList.remove('dragging');
      const y = parseFloat(getComputedStyle(sheet).getPropertyValue('--sheet-y'));
      const v = (y0 - e.clientY) / Math.max(1, performance.now() - t0);
      if (!moved) { setSnap(snap === 'peek' ? 'half' : snap === 'half' ? 'full' : 'half'); return; }
      const opts = ['peek', 'half', 'full'].map(k => [k, snapPx(k)]);
      let target;
      if (Math.abs(v) > 0.5) {
        const i = opts.findIndex(o => o[0] === snap);
        target = opts[Math.max(0, Math.min(2, i + (v > 0 ? 1 : -1)))][0];
      } else target = opts.reduce((a, b) => Math.abs(b[1] - y) < Math.abs(a[1] - y) ? b : a)[0];
      setSnap(target);
    }
    [$('#grab'), head].forEach(el => {
      el.addEventListener('pointerdown', down);
      el.addEventListener('pointermove', move);
      el.addEventListener('pointerup', up);
      el.addEventListener('pointercancel', up);
    });
    $('#grab').addEventListener('keydown', e => {
      if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); setSnap(snap === 'full' ? 'peek' : snap === 'peek' ? 'half' : 'full'); }
    });
  })();
  wideQ.addEventListener('change', () => { setTimeout(() => { map.invalidateSize(); setSnap(snap); }, 60); });
  window.addEventListener('resize', () => { map.invalidateSize(); setSnap(snap, true); drawSky(); });

  // ---------- the bar that says what happened ----------
  let barTimer = 0;
  function say(text, keys, ms) {
    const bar = $('#bar');
    $('#bar-text').textContent = text;
    const k = $('#bar-keys'); k.innerHTML = '';
    (keys || []).forEach(([label, fn]) => {
      const b = document.createElement('button'); b.type = 'button'; b.textContent = label;
      b.onclick = () => { hideBar(); fn(); }; k.appendChild(b);
    });
    bar.hidden = false; bar.style.animation = 'none'; void bar.offsetWidth; bar.style.animation = '';
    clearTimeout(barTimer);
    barTimer = setTimeout(hideBar, ms || (keys && keys.length ? 10000 : 4500));
  }
  function hideBar() { $('#bar').hidden = true; }
  // what a screen reader is told once the answer is worked out
  let lastSaid = '';
  function announce(text) { if (text === lastSaid) return; lastSaid = text; $('#announce').textContent = text; }

  // a radio group moved by the arrow keys, one tab stop for the group
  function radios(group) {
    if (!group) return;
    const parts = Array.from(group.querySelectorAll('[role="radio"]'));
    parts.forEach(b => { b.tabIndex = b.getAttribute('aria-checked') === 'true' ? 0 : -1; });
    if (!parts.some(b => b.tabIndex === 0) && parts[0]) parts[0].tabIndex = 0;
    group.onkeydown = e => {
      const i = parts.indexOf(document.activeElement); if (i < 0) return;
      const step = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key];
      if (!step) return;
      e.preventDefault();
      const label = group.getAttribute('aria-label');
      parts[(i + step + parts.length) % parts.length].click();     // may draw the sheet again
      if (group.isConnected) radios(group);
      const now = document.querySelector(`[role="radiogroup"][aria-label="${label}"] [aria-checked="true"]`);
      if (now) now.focus();
    };
  }

  // ---------- points ----------
  function before() { return { sub: S.sub && S.sub.slice(), you: S.you && S.you.slice(), subName: S.subName }; }
  function restore(b) { S.sub = b.sub; S.you = b.you; S.subName = b.subName; S.pick = -1; S.view = 'plan'; changed(true); }
  function setSub(ll, name, undoable) {
    const b = before(), first = !S.sub;
    S.sub = [ll[0], ll[1]]; S.subName = name || ''; S.pick = -1; S.view = 'plan';
    if (!name) nameSub();
    zone();
    changed(first || !S.you);
    if (!first && undoable !== false) say('Your subject moved.', [['Undo', () => restore(b)]]);
  }
  function setYou(ll, undoable) {
    const b = before(), first = !S.you;
    S.you = [ll[0], ll[1]]; S.pick = -1; S.view = 'plan';
    changed(first);
    if (!first && undoable !== false) say('You moved.', [['Undo', () => restore(b)]]);
  }
  function drawPins() {
    if (S.sub) {
      if (!subMarker) {
        subMarker = L.marker(S.sub, { icon: subIcon, draggable: true, keyboard: true, title: 'Your subject', zIndexOffset: 500 }).addTo(map);
        subMarker.on('dragend', () => { const p = subMarker.getLatLng(); setSub([p.lat, p.lng], null); });
      } else subMarker.setLatLng(S.sub);
    } else if (subMarker) { map.removeLayer(subMarker); subMarker = null; }
    if (S.you) {
      if (!youMarker) {
        youMarker = L.marker(S.you, { icon: youIcon, draggable: true, keyboard: true, title: 'Where you stand', zIndexOffset: 600 }).addTo(map);
        youMarker.on('dragend', () => { const p = youMarker.getLatLng(); setYou([p.lat, p.lng]); });
      } else youMarker.setLatLng(S.you);
    } else if (youMarker) { map.removeLayer(youMarker); youMarker = null; }
  }

  async function nameSub() {
    const at = S.sub && S.sub.slice();
    try {
      const r = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&accept-language=en&lat=${at[0]}&lon=${at[1]}`);
      const j = await r.json();
      if (!S.sub || S.sub[0] !== at[0] || S.sub[1] !== at[1] || S.subName) return;
      const a = j.address || {};
      S.subName = j.name || a.building || a.tourism || a.amenity || a.road || a.suburb || '';
      render();
    } catch (e) { /* the name is a nicety */ }
  }
  const zones = {};
  async function zone() {
    const at = S.sub && S.sub.slice();
    if (!at) return;
    const key = at[0].toFixed(1) + ',' + at[1].toFixed(1);
    if (zones[key]) { setZone(zones[key]); return; }
    try {
      const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${at[0].toFixed(3)}&longitude=${at[1].toFixed(3)}&current=is_day&timezone=auto`);
      const j = await r.json();
      if (j && j.timezone) { zones[key] = j.timezone; setZone(j.timezone); }
    } catch (e) { /* the phone's own zone */ }
  }
  function setZone(tz) {
    if (S.tz === tz) return;
    S.tz = tz;
    const mine = Intl.DateTimeFormat().resolvedOptions().timeZone;
    S.tzName = tz === mine ? '' : (tz.split('/').pop() || tz).replace(/_/g, ' ');
    render();
  }

  // ---------- the answer ----------
  function lineBearing() { const b = A.bearing(S.you[0], S.you[1], S.sub[0], S.sub[1]); return S.mode === 0 ? b : A.norm360(b + 180); }
  function changed(fit) {
    if (job) job.cancel();
    S.hits = null; S.all = null; S.near = null; S.showAll = false; S.open = {}; S.dayActive = false;
    drawPins(); drawLine(); saveHash();
    if (S.sub && S.you && A.distance(S.you[0], S.you[1], S.sub[0], S.sub[1]) > 3) {
      const brg = lineBearing(), moon = S.moon, start = Date.now() - 60000;
      job = A.search(moon, S.you[0], S.you[1], brg, start, 370, (p) => { S.progress = p; paintWorking(); });
      const mine = job;
      job.promise.then(list => {
        if (!list || mine !== job) return;
        S.all = list;
        if (!list.length) S.near = A.nearest(moon, S.you[0], S.you[1], brg, start, 370);
        applyHeight();
        render(); drawLine(true); drawSky(); tellAnswer();
      });
    }
    render(); drawSky();
    if (fit) refit(true);
  }
  // the times at the height chosen; the soonest of them is the answer
  function applyHeight() {
    if (!S.all) return;
    S.hits = S.all.filter(h => inBand(h, S.height));
    S.pick = S.hits.length ? 0 : -1; S.open = {}; S.showAll = false;
    if (S.hits.length) S.t = S.hits[0].t;
  }
  function tellAnswer() {
    if (!S.all) return;
    const b = bodyName();
    if (!S.all.length) { announce(`The ${b} never lines up here in the coming year.`); return; }
    if (!S.hits.length) { announce(`The ${b} lines up here, but never ${HEIGHTS[S.height][2].toLowerCase()} in the coming year.`); return; }
    const h = S.hits[0];
    announce(`Soonest: ${dayWords(h.t)} at ${clock(h.t)}. ${side(h, S.moon)}, ${deg(h.alt)}. ${S.hits.length} times in the coming year.`);
  }
  function paintWorking() { const w = document.querySelector('.working i'); if (w) w.style.setProperty('--p', Math.round((S.progress || 0) * 100) + '%'); }

  function refit(force) {
    if (!force) return;
    const pts = [S.sub, S.you].filter(Boolean);
    if (!pts.length) return;
    const pad = wide() ? [[40, 40], [80, 40]] : [[30, 140], [70, parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--map-foot')) + 40 || 200]];
    if (pts.length === 1) { map.setView(pts[0], Math.max(map.getZoom(), 16), { animate: !reduce }); return; }
    const end = lineEnd();
    map.fitBounds(L.latLngBounds(pts.concat(end ? [end] : [])), { paddingTopLeft: pad[0], paddingBottomRight: pad[1], maxZoom: 17, animate: !reduce });
  }
  function lineEnd() {
    if (!S.sub || !S.you) return null;
    const d = A.distance(S.you[0], S.you[1], S.sub[0], S.sub[1]);
    const from = S.mode === 0 ? S.sub : S.you;
    return A.destination(from[0], from[1], lineBearing(), Math.max(80, Math.min(d * 0.7, 3000)));
  }

  function drawLine(animate) {
    shotLayer.clearLayers();
    if (!S.sub || !S.you) return;
    const end = lineEnd();
    const color = getComputedStyle(document.body).getPropertyValue('--body').trim();
    L.polyline([S.you, S.sub], { color, weight: 4, opacity: .95, lineCap: 'round', interactive: false }).addTo(shotLayer);
    const ext = L.polyline(S.mode === 0 ? [S.sub, end] : [S.you, end], { color, weight: 3, opacity: .9, dashArray: '2 8', lineCap: 'round', interactive: false }).addTo(shotLayer);
    const h = S.hits && S.pick >= 0 ? S.hits[S.pick] : null;
    const lab = h ? `${clock(h.t)} · ${shortDay(h.t)}` : S.hits ? 'Never lined up' : '';
    L.marker(end, { interactive: false, keyboard: false, icon: L.divIcon({ className: '', iconSize: [0, 0],
      html: `<div class="badge"><span class="b">${icon(bodyName())}</span>${lab ? `<span class="lab">${esc(lab)}</span>` : ''}</div>` }) }).addTo(shotLayer);
    if (animate && !reduce) {
      [ext].forEach(l => { const el = l.getElement && l.getElement(); if (!el) return; const len = el.getTotalLength ? el.getTotalLength() : 600; el.style.setProperty('--len', len); el.classList.add('drawline'); });
    }
  }

  // the day's path round where you stand: the body's direction round you, its height towards you (overhead at the middle)
  function drawSky() {
    skyLayer.clearLayers();
    const at = S.you || S.here;
    if (!at || S.view === 'guide' || !S.dayActive) return;
    const size = map.getSize(), foot = wide() ? 0 : parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--map-foot')) || 0;
    const Rpx = Math.max(70, Math.min(size.x, size.y - foot) * 0.36);
    const mpp = 156543.03392 * Math.cos(at[0] * Math.PI / 180) / Math.pow(2, map.getZoom());
    const R = Rpx * mpp;
    const t0 = dayStart(S.t), color = getComputedStyle(document.body).getPropertyValue('--body').trim();
    const segs = []; let cur = null;
    for (let m = 0; m <= 1440; m += 6) {
      const t = t0 + m * 60000, p = A.pos(S.moon, t, at[0], at[1]);
      if (p[1] < 0) { cur = null; continue; }
      if (!cur) { cur = []; segs.push(cur); }
      cur.push(A.destination(at[0], at[1], p[0], R * (1 - p[1] / 90)));
    }
    L.circle(at, { radius: R, color, weight: 1, opacity: .35, fill: false, dashArray: '3 6', interactive: false }).addTo(skyLayer);
    segs.forEach(s => L.polyline(s, { color, weight: 2.5, opacity: .8, interactive: false }).addTo(skyLayer));
    for (let hr = 0; hr < 24; hr++) {
      const t = t0 + hr * 3600000, p = A.pos(S.moon, t, at[0], at[1]);
      if (p[1] < 0) continue;
      const ll = A.destination(at[0], at[1], p[0], R * (1 - p[1] / 90));
      L.circleMarker(ll, { radius: 2.5, color, weight: 0, fillColor: color, fillOpacity: .9, interactive: false }).addTo(skyLayer);
      if (hr % 3 === 0) L.marker(A.destination(at[0], at[1], p[0], R * (1 - p[1] / 90) + 18 * mpp), { interactive: false, keyboard: false,
        icon: L.divIcon({ className: '', iconSize: [0, 0], html: `<div class="hour">${esc(clock(t))}</div>` }) }).addTo(skyLayer);
    }
    const p = A.pos(S.moon, S.t, at[0], at[1]);
    if (S.hits && S.pick >= 0 && Math.abs(S.hits[S.pick].t - S.t) < 90000) return;   // the badge at the line's end is the body then
    const r = p[1] >= 0 ? R * (1 - p[1] / 90) : R;
    const ll = A.destination(at[0], at[1], p[0], r);
    L.polyline([at, ll], { color, weight: 1.5, opacity: .55, interactive: false }).addTo(skyLayer);
    L.marker(ll, { interactive: false, keyboard: false, icon: L.divIcon({ className: '', iconSize: [22, 22], iconAnchor: [11, 11], html: `<div class="bodynow${p[1] < 0 ? ' below' : ''}"></div>` }) }).addTo(skyLayer);
  }
  map.on('zoomend', drawSky);

  // ---------- render ----------
  function render() {
    app.classList.toggle('cover', !S.sub && S.view === 'plan');
    if (S.view === 'guide') renderGuide();
    else if (S.view === 'place') renderPlace();
    else renderPlan();
    requestAnimationFrame(() => setSnap(snap, true));
  }

  function renderPlan() {
    if (!S.sub) {
      head.innerHTML = `<h1 class="cover-words">Get the <b>${bodyName()}</b> exactly <b>where</b> you want it in your photo.</h1>
        <p class="lede">Tap what you want to photograph, or search for it.</p>`;
      body.innerHTML = guidesNear();
      bindGuideRows();
      return;
    }
    if (!S.you) {
      head.innerHTML = `<div class="step">${icon('subject')}Your subject${S.subName ? ': ' + esc(S.subName) : ''}</div>
        <h1 class="title">Now tap where you will stand.</h1>
        <button type="button" class="primary" id="use-loc">${icon('locate')}Use my location</button>`;
      body.innerHTML = `<div class="seg" role="radiogroup" aria-label="Which end of the line">
          <button type="button" role="radio" data-m="0" aria-checked="${S.mode === 0}">Behind the subject</button>
          <button type="button" role="radio" data-m="1" aria-checked="${S.mode === 1}">Behind you</button></div>
        <p class="note">${icon('info')}<span>Stand on the far side of the subject from the ${bodyName()} for it to sit behind the subject; drag either point to move it.</span></p>
        ${guidesNear()}`;
      $('#use-loc').onclick = () => locate(true);
      bindSeg(); bindGuideRows();
      return;
    }
    const d = A.distance(S.you[0], S.you[1], S.sub[0], S.sub[1]);
    const brg = lineBearing();
    if (!S.all) {
      head.innerHTML = `<div class="answer"><div class="when">${S.moon ? 'Moon' : 'Sun'} · ${esc(A.compass(brg))} ${Math.round(brg)}°</div>
        <h1 class="title">Working out when the ${bodyName()} lines up…</h1>
        <div class="working"><i></i><span>Looking through the coming year</span></div></div>`;
      paintWorking();
      body.innerHTML = choices() + keysRow() + dayPart();
      bindKeys(); bindDay();
      return;
    }
    if (!S.all.length) {
      const n = S.near;
      const miss = n ? `The closest it comes is ${Math.abs(n.off).toFixed(1)}° ${n.off > 0 ? 'to the right' : 'to the left'} of your line, ${dayWords(n.t)} at ${clock(n.t)}.` : `It is not up while it faces that way.`;
      head.innerHTML = `<div class="answer never"><div class="when">${S.moon ? 'Moon' : 'Sun'} · ${esc(A.compass(brg))} ${Math.round(brg)}°</div>
        <h1 class="title">The ${bodyName()} never lines up here in the coming year.</h1>
        <p class="sub" style="padding-right:0">${esc(miss)}</p>
        ${n ? `<button type="button" class="primary" id="line-up">${icon('line')}Line it up</button>` : ''}</div>`;
      body.innerHTML = `<p class="note">${icon('info')}<span>Line it up moves where you stand round the subject, the same ${dist(d)} away, to where the ${bodyName()} does line up.</span></p>` + choices(true) + keysRow() + dayPart();
      if (n) $('#line-up').onclick = () => {
        const b = before(), lb = A.norm360(n.az + Math.sign(n.off) * 0.5);
        const p = A.destination(S.sub[0], S.sub[1], S.mode === 0 ? A.norm360(lb + 180) : lb, d);
        setYou(p, false);
        say(`Moved where you stand round the subject, now ${A.compass(A.bearing(S.sub[0], S.sub[1], p[0], p[1]))} of it, so it lines up.`, [['Undo', () => restore(b)]]);
        refit(true);
      };
      bindKeys(); bindDay();
      return;
    }
    if (!S.hits.length) {
      // it lines up, only never at the height asked: say how low it does get, and offer the rest
      const lowest = S.all.reduce((a, b) => b.alt < a.alt ? b : a), soonest = S.all[0];
      const band = HEIGHTS[S.height][2].toLowerCase();
      head.innerHTML = `<div class="answer never"><div class="when">${S.moon ? 'Moon' : 'Sun'} · ${esc(A.compass(brg))} ${Math.round(brg)}°</div>
        <h1 class="title">It lines up here, but never ${esc(band)} in the coming year.</h1>
        <p class="sub" style="padding-right:0">The lowest is ${deg(lowest.alt)}, ${esc(dayWords(lowest.t))} at ${esc(clock(lowest.t))}. The soonest is ${esc(dayWords(soonest.t).toLowerCase())} at ${esc(clock(soonest.t))}, ${deg(soonest.alt)}.</p>
        <button type="button" class="primary" id="any-height">${icon('line')}Show every height</button></div>`;
      body.innerHTML = choices() + keysRow() + dayPart();
      $('#any-height').onclick = () => setHeight('any');
      bindKeys(); bindDay();
      return;
    }
    const h = S.hits[Math.max(0, S.pick)];
    const soon = S.pick === 0 ? 'Soonest' : 'Lined up';
    const lit = S.moon ? ` · ${Math.round(h.lit * 100)}% lit` : '';
    head.innerHTML = `<div class="answer"><div class="when">${soon} · ${esc(dayWords(h.t))}${countdown(h.t)}</div>
      <div class="timeline"><span class="time">${clockHtml(h.t)}</span><span class="side"><b>${esc(side(h, S.moon))}</b>${deg(h.alt)} · ${esc(A.compass(h.az))}${lit}</span></div></div>
      <a class="primary" id="go-dir" href="${dirUrl()}" target="_blank" rel="noopener">${icon('directions')}Directions to the spot</a>`;
    body.innerHTML = choices() + `<p class="note">${icon('pin')}<span>Distance ${dist(d)} from your subject${S.subName ? ', ' + esc(S.subName) : ''}, facing ${esc(A.compass(A.bearing(S.you[0], S.you[1], S.sub[0], S.sub[1])))}.${S.tzName ? ` Times are ${esc(S.tzName)} time.` : ''}</span></p>`
      + keysRow() + dayPart() + timesPart()
      + `<p class="note">${icon('hill')}<span>Worked out on level ground. The app counts the hills and the buildings in the way.</span></p>`;
    bindKeys(); bindDay(); bindTimes();
  }

  // "in 23 min" while the moment is under a day away
  function countdown(t) {
    const m = Math.round((t - Date.now()) / 60000);
    if (m < 0 || m >= 1440) return '';
    return m < 60 ? ` · in ${m} min` : ` · in ${Math.floor(m / 60)} h ${String(m % 60).padStart(2, '0')} min`;
  }
  const dirUrl = () => `https://www.google.com/maps/dir/?api=1&destination=${S.you[0].toFixed(6)},${S.you[1].toFixed(6)}&travelmode=walking`;

  // the two choices that change the answer, together under it: which end of the line, and how high
  function choices(noHeight) {
    return `<div class="choices">
      <div class="seg" role="radiogroup" aria-label="Which end of the line">
        <button type="button" role="radio" data-m="0" aria-checked="${S.mode === 0}">Behind the subject</button>
        <button type="button" role="radio" data-m="1" aria-checked="${S.mode === 1}">Behind you</button></div>
      ${noHeight ? '' : `<div class="choice-name" id="h-name">${S.moon ? 'Moon' : 'Sun'} height<small>${esc(heightWords())}</small></div>
      <div class="seg four" role="radiogroup" aria-label="${S.moon ? 'Moon' : 'Sun'} height">
        ${Object.keys(HEIGHTS).map(k => `<button type="button" role="radio" data-h="${k}" aria-checked="${S.height === k}">${HEIGHTS[k][2]}</button>`).join('')}</div>`}</div>`;
  }
  function heightWords() {
    return { low: 'up to 6° · sunset light', mid: '6° to 20°', high: 'above 20°', any: 'every time it lines up' }[S.height]
      .replace('sunset', S.moon ? 'moonset' : 'sunset');
  }
  function setHeight(k) {
    if (S.height === k) return;
    S.height = k; saveHash(); applyHeight();
    render(); drawLine(); drawSky(); tellAnswer();
  }

  function keysRow() {
    return `<div class="keys">
      <button type="button" class="namedkey" id="k-share"><span class="ring">${icon('share')}</span>Share</button>
      <button type="button" class="namedkey" id="k-app"><span class="ring">${icon('viewfinder')}</span>In the app</button>
      <button type="button" class="namedkey" id="k-swap"><span class="ring">${icon('swap')}</span>Swap</button>
      <button type="button" class="namedkey" id="k-clear"><span class="ring">${icon('clear')}</span>Clear</button></div>`;
  }
  function bindSeg() {
    body.querySelectorAll('.seg [data-m]').forEach(b => b.onclick = () => {
      if (S.mode === +b.dataset.m) return;
      S.mode = +b.dataset.m; S.pick = -1; changed(false);
    });
    body.querySelectorAll('.seg [data-h]').forEach(b => b.onclick = () => setHeight(b.dataset.h));
    body.querySelectorAll('[role="radiogroup"]').forEach(radios);
  }
  function bindKeys() {
    bindSeg();
    $('#k-share').onclick = share;
    $('#k-app').onclick = () => openInApp(S.hits && S.pick >= 0 ? S.hits[S.pick] : null);
    $('#k-swap').onclick = () => { const b = before(); const s = S.sub; S.sub = S.you; S.you = s; S.subName = ''; S.pick = -1; nameSub(); changed(false); say('You and the subject swapped places.', [['Undo', () => restore(b)]]); };
    $('#k-clear').onclick = () => { const b = before(); S.sub = null; S.you = null; S.subName = ''; S.pick = -1; changed(false); say('Cleared.', [['Undo', () => { restore(b); refit(true); }]]); };
  }

  // the day: ‹ day ›, the light across its hours, the time on it, and what the body is doing then
  function dayPart() {
    const at = S.you;
    const p = A.pos(S.moon, S.t, at[0], at[1]), sunAlt = A.sun(S.t, at[0], at[1])[1];
    const off = S.sub ? A.angDiff(p[0], lineBearing()) : 0;
    // as the search: down to 1° under the horizon is still sunset or sunrise
    const lined = p[1] >= -1 && Math.abs(off) < 0.35 ? `Lined up` : p[1] < -1 ? `The ${bodyName()} is below the horizon` :
      `${Math.abs(off) < 10 ? Math.abs(off).toFixed(1) : Math.round(Math.abs(off))}° ${off > 0 ? 'right' : 'left'} of your line`;
    return `<div class="section"><h2>The day<small>${esc(A.light(sunAlt))}</small></h2>
      <div class="dayrow"><button type="button" class="icon-btn" id="d-prev" aria-label="The day before">${icon('left')}</button>
        <span class="day"><button type="button" id="d-day" aria-label="${esc(dayWords(S.t))}: pick another day">${esc(dayWords(S.t))}</button><input type="date" id="d-pick" tabindex="-1" aria-hidden="true" value="${isoDay(S.t)}"></span>
        <button type="button" class="icon-btn" id="d-next" aria-label="The day after">${icon('right')}</button></div>
      <div class="strip" id="strip" role="slider" tabindex="0" aria-label="Time of day" aria-valuemin="0" aria-valuemax="1439" aria-valuenow="${Math.round((S.t - dayStart(S.t)) / 60000)}" aria-valuetext="${esc(clock(S.t))}">
        <canvas id="strip-c" width="560" height="44"></canvas><div class="hours" id="strip-h"></div></div>
      <div class="readout"><span class="clock">${clockHtml(S.t)}</span>
        <span class="what">${p[1] >= -1 ? (p[1] < 0.5 ? 'on the horizon' : deg(p[1])) : 'below the horizon'} · ${esc(A.compass(p[0]))} ${Math.round(p[0])}°${S.moon ? ` · ${Math.round(A.moonLit(S.t) * 100)}% lit` : ''}</span>
        <button type="button" class="now-key" id="d-now">Now</button>
        <span class="lined">${esc(lined)}</span></div></div>`;
  }
  function isoDay(ms) { const o = offset(ms) * 60000; return new Date(dayStart(ms) + o).toISOString().slice(0, 10); }
  function bindDay() {
    $('#d-prev').onclick = () => setTime(S.t - DAY);
    $('#d-next').onclick = () => setTime(S.t + DAY);
    $('#d-now').onclick = () => setTime(Date.now());
    $('#d-day').onclick = () => { const i = $('#d-pick'); try { i.showPicker(); } catch (e) { i.focus(); } };
    $('#d-pick').onchange = e => {
      const v = e.target.value; if (!v) return;
      const [y, m, dd] = v.split('-').map(Number), into = S.t - dayStart(S.t);
      const guess = Date.UTC(y, m - 1, dd) + into;
      setTime(guess - offset(guess) * 60000);
    };
    paintStrip();
    const strip = $('#strip');
    const at = x => { const r = strip.getBoundingClientRect(); return Math.max(0, Math.min(1439, Math.round((x - r.left) / r.width * 1440))); };
    let dragging = false;
    strip.addEventListener('pointerdown', e => { dragging = true; strip.setPointerCapture(e.pointerId); setTime(dayStart(S.t) + at(e.clientX) * 60000, true); });
    strip.addEventListener('pointermove', e => { if (dragging) setTime(dayStart(S.t) + at(e.clientX) * 60000, true); });
    const end = () => { if (dragging) { dragging = false; render(); } };
    strip.addEventListener('pointerup', end); strip.addEventListener('pointercancel', end);
    strip.addEventListener('keydown', e => {
      const step = e.shiftKey ? 60 : 10;
      if (e.key === 'ArrowRight') { e.preventDefault(); setTime(S.t + step * 60000); }
      if (e.key === 'ArrowLeft') { e.preventDefault(); setTime(S.t - step * 60000); }
    });
  }
  function paintStrip() {
    const c = $('#strip-c'); if (!c) return;
    const at = S.you || S.here, ctx = c.getContext('2d'), W = c.width, H = c.height, t0 = dayStart(S.t);
    const night = matchMedia('(prefers-color-scheme: dark)').matches;
    const col = a => a > 6 ? (night ? '#5A6478' : '#E9DFC4') : a > -4 ? '#E8A33C' : a > -6 ? '#4C6FB0' : a > -18 ? (night ? '#2C3A5C' : '#3B4A6B') : (night ? '#0B0F18' : '#1E2433');
    for (let i = 0; i < 144; i++) { ctx.fillStyle = col(A.sun(t0 + i * 600000, at[0], at[1])[1]); ctx.fillRect(Math.floor(i * W / 144), 0, Math.ceil(W / 144) + 1, H); }
    // the body's own height over the light: a line, higher when it is higher
    ctx.strokeStyle = getComputedStyle(document.body).getPropertyValue('--body').trim(); ctx.lineWidth = 3; ctx.beginPath();
    let pen = false;
    for (let i = 0; i <= 144; i++) {
      const a = A.pos(S.moon, t0 + i * 600000, at[0], at[1])[1];
      if (a < 0) { pen = false; continue; }
      const x = i * W / 144, y = H - 3 - (H - 6) * Math.min(1, a / 70);
      if (!pen) { ctx.moveTo(x, y); pen = true; } else ctx.lineTo(x, y);
    }
    ctx.stroke();
    const strip = $('#strip'), hours = $('#strip-h');
    hours.innerHTML = [0, 6, 12, 18].map(h => `<span style="left:${(h / 24 * 100).toFixed(2)}%;${h === 0 ? 'transform:none' : ''}">${esc(clock(t0 + h * 3600000))}</span>`).join('');
    strip.querySelectorAll('.mark,.head').forEach(e => e.remove());
    (S.hits || []).filter(h => h.t >= t0 && h.t < t0 + DAY).forEach(h => {
      const m = document.createElement('span'); m.className = 'mark'; m.style.left = ((h.t - t0) / DAY * 100) + '%'; m.title = `Lined up ${clock(h.t)}`; strip.appendChild(m);
    });
    const hd = document.createElement('span'); hd.className = 'head'; hd.style.left = ((S.t - t0) / DAY * 100) + '%'; strip.appendChild(hd);
  }
  function setTime(t, live) {
    S.t = t; S.dayActive = true;
    if (S.hits) { const i = S.hits.findIndex(h => Math.abs(h.t - t) < 90000); S.pick = i; }
    drawSky(); drawLine();
    if (live) {
      // only the day's own parts while a finger is on the strip
      const box = document.querySelector('.readout'); const tmp = document.createElement('div'); tmp.innerHTML = dayPart();
      const nb = tmp.querySelector('.readout'); if (box && nb) box.replaceWith(nb); $('#d-now').onclick = () => setTime(Date.now());
      const hd = document.querySelector('#strip .head'); if (hd) hd.style.left = ((S.t - dayStart(S.t)) / DAY * 100) + '%';
      const s = $('#strip'); s.setAttribute('aria-valuetext', clock(S.t));
      return;
    }
    const y = body.scrollTop; render(); body.scrollTop = y;
  }

  // the year's times: days in a row on the same side of the day are one run, opened to its days; split by month,
  // and by side (Sunset, then Sunrise) when both come
  function runsOf(list) {
    const runs = [];
    list.forEach((h, i) => {
      const r = runs[runs.length - 1], prev = r && list[r.to];
      if (r && h.setting === prev.setting && h.t - prev.t < 1.6 * DAY && fmt(h.t, { month: 'numeric' }) === fmt(prev.t, { month: 'numeric' })) r.to = i;
      else runs.push({ from: i, to: i, setting: h.setting });
    });
    return runs;
  }
  function timesPart() {
    const list = S.hits, runs = runsOf(list);
    const sides = [...new Set(runs.map(r => r.setting))].sort((x, y) => (y ? 1 : 0) - (x ? 1 : 0));   // setting first
    const max = S.showAll ? runs.length : Math.min(runs.length, 8);
    let shown = 0;
    let out = `<div class="section"><h2>Every lined-up time<small>${list.length} ${list.length === 1 ? 'day' : 'days'} in the coming year</small></h2>`;
    sides.forEach(st => {
      const mine = runs.filter(r => r.setting === st);
      if (sides.length > 1 && shown < max) out += `<div class="sidehead">${esc(st ? (S.moon ? 'Moonset side' : 'Sunset side') : (S.moon ? 'Moonrise side' : 'Sunrise side'))}</div>`;
      let month = '';
      mine.forEach(r => {
        if (shown >= max) return; shown++;
        const h0 = list[r.from], h1 = list[r.to], n = r.to - r.from + 1;
        const m = fmt(h0.t, { month: 'long', year: 'numeric' });
        if (m !== month) { out += `<div class="month">${esc(m)}</div>`; month = m; }
        if (n === 1) { out += dayRow(r.from); return; }
        const open = !!S.open[r.from], picked = S.pick >= r.from && S.pick <= r.to;
        const lo = Math.min(...list.slice(r.from, r.to + 1).map(h => h.alt)), hi = Math.max(...list.slice(r.from, r.to + 1).map(h => h.alt));
        const t0 = clock(h0.t), t1 = clock(h1.t);
        out += `<button type="button" class="hit run" data-run="${r.from}" aria-expanded="${open}" aria-current="${picked}">
          <span class="d"><b>${esc(fmt(h0.t, { day: 'numeric' }))}–${esc(fmt(h1.t, { day: 'numeric' }))}</b>${n} days</span>
          <span class="t">${clockHtml(h0.t)}</span>
          <span class="w"><b>${esc(side(h0, S.moon))}</b>${t0 === t1 ? '' : ` · to ${esc(t1)}`}<br>${lo.toFixed(1) === hi.toFixed(1) ? deg(lo) : `${lo.toFixed(1)}° to ${deg(hi)}`}${S.moon ? ` · ${Math.round(h0.lit * 100)}% to ${Math.round(h1.lit * 100)}%` : ''}</span>
          ${icon('right', 'chev')}</button>`;
        if (open) { out += '<div class="rundays">'; for (let i = r.from; i <= r.to; i++) out += dayRow(i); out += '</div>'; }
      });
    });
    if (runs.length > max) out += `<button type="button" class="more" id="t-more">Show all ${list.length} days</button>`;
    return out + '</div>';
  }
  function dayRow(i) {
    const h = S.hits[i];
    return `<button type="button" class="hit" data-i="${i}" aria-current="${i === S.pick}">
        <span class="d"><b>${esc(fmt(h.t, { day: 'numeric' }))}</b>${esc(fmt(h.t, { weekday: 'short' }))}</span>
        <span class="t">${clockHtml(h.t)}</span>
        <span class="w"><b>${esc(side(h, S.moon))}</b> · ${deg(h.alt)}${S.moon ? ` · ${Math.round(h.lit * 100)}% lit` : ''}</span></button>`;
  }
  function bindTimes() {
    body.querySelectorAll('.hit[data-i]').forEach(b => b.onclick = () => {
      const i = +b.dataset.i; S.pick = i; S.t = S.hits[i].t; S.dayActive = false;
      render(); drawLine(); drawSky();
      body.scrollTo({ top: 0, behavior: reduce ? 'auto' : 'smooth' });
      if (!wide() && snap === 'full') setSnap('half');
      announce(`${dayWords(S.t)} at ${clock(S.t)}.`);
    });
    body.querySelectorAll('.run').forEach(b => b.onclick = () => {
      const k = +b.dataset.run; S.open[k] = !S.open[k];
      const y = body.scrollTop; render(); body.scrollTop = y;
      const again = body.querySelector(`.run[data-run="${k}"]`); if (again) again.focus();
    });
    const m = $('#t-more'); if (m) m.onclick = () => { S.showAll = true; const y = body.scrollTop; render(); body.scrollTop = y; };
  }

  // ---------- the app's own link: the shot as a code, the way ShotLink writes it ----------
  const num = v => v.toFixed(7).replace(/0+$/, '').replace(/\.$/, '');
  const enc = s => encodeURIComponent(s || '').replace(/%20/g, '+');
  async function code(h) {
    const text = ['1', enc(S.subName || 'Shot'), num(S.you[0]), num(S.you[1]), num(S.sub[0]), num(S.sub[1]), String(S.mode),
      '30', '3', String(h ? h.t : 0), S.moon ? '1' : '0', enc(S.subName), '0', ''].join('|');
    const raw = new TextEncoder().encode(text);
    let bytes;
    if (window.CompressionStream) {
      try { bytes = new Uint8Array(await new Response(new Blob([raw]).stream().pipeThrough(new CompressionStream('deflate-raw'))).arrayBuffer()); }
      catch (e) { bytes = null; }
    }
    if (!bytes) {   // a stored deflate block: valid for the app's reader, only not smaller
      bytes = new Uint8Array(raw.length + 5);
      bytes[0] = 1; bytes[1] = raw.length & 255; bytes[2] = raw.length >> 8; bytes[3] = ~raw.length & 255; bytes[4] = (~raw.length >> 8) & 255;
      bytes.set(raw, 5);
    }
    let s = ''; bytes.forEach(b => { s += String.fromCharCode(b); });
    return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }
  async function openInApp(h) { location.href = '/s/#' + await code(h); }
  async function share() {
    const h = S.hits && S.pick >= 0 ? S.hits[S.pick] : null;
    saveHash();
    const url = location.href;     // the map with both points: it works with or without the app
    const words = h ? `${side(h, S.moon)} ${dayWords(h.t).toLowerCase()} at ${clock(h.t)}${S.subName ? ', ' + S.subName : ''}` : 'A shot to plan';
    if (navigator.share) { try { await navigator.share({ title: 'SunWhere', text: words, url }); return; } catch (e) { if (e.name === 'AbortError') return; } }
    try { await navigator.clipboard.writeText(url); say('Link copied. It opens this shot on the map.'); }
    catch (e) { say('Could not copy the link.'); }
  }

  // ---------- guides ----------
  async function loadGuides() {
    try {
      const r = await fetch('/api/map/guides');
      if (!r.ok) throw new Error(r.status);
      S.guides = await r.json();
    } catch (e) { S.guides = []; }
    drawGuides();
    if (S.view === 'plan') render();
  }
  function drawGuides() {
    guideLayer.clearLayers();
    if (!S.showGuides) return;
    S.guides.forEach(g => g.shots.forEach((s, i) => {
      const cls = `gpin ${s.moon ? 'moon' : 'sun'}${S.guide === g ? ' on' : S.guide ? ' dim' : ''}`;
      const m = L.marker(s.sub, { title: `${g.title}: ${s.name}`, keyboard: false, riseOnHover: true,
        icon: L.divIcon({ className: '', iconSize: [30, 30], iconAnchor: [15, 15], html: `<div class="${cls}"><i>${icon(s.moon ? 'moon' : 'sun')}</i></div>` }) });
      m.on('click', e => { L.DomEvent.stopPropagation(e); openGuide(g, i); });
      m.addTo(guideLayer);
    }));
  }
  function guidesNear() {
    if (!S.showGuides) return '';
    const b = map.getBounds();
    const near = S.guides.filter(g => g.shots.some(s => b.contains(s.sub))).slice(0, 8);
    const words = !S.guides.length ? 'No guides shared yet. Share one from the app and it shows here.'
      : near.length ? '' : `No guides on this part of the map. Zoom out: ${S.guides.length} ${S.guides.length === 1 ? 'guide is' : 'guides are'} pinned elsewhere.`;
    return `<div class="section"><h2>Shared guides here</h2>
      ${words ? `<p class="note">${icon('guide')}<span>${esc(words)}</span></p>` : ''}
      ${near.map(g => `<button type="button" class="guide-row" data-g="${esc(g.id)}">
        <span class="thumb${g.hasCard ? ' img' : ''}${g.shots[0].moon ? ' moon' : ''}"${g.hasCard ? ` style="background-image:url('/g/${encodeURIComponent(g.id)}/card.png')"` : ''}></span>
        <span><b>${esc(g.title)}</b><span>@${esc(g.authorHandle || g.author)} · ${esc(g.city)} · ${g.shots.length} ${g.shots.length === 1 ? 'shot' : 'shots'}</span></span></button>`).join('')}</div>`;
  }
  function bindGuideRows() {
    body.querySelectorAll('.guide-row').forEach(b => b.onclick = () => { const g = S.guides.find(x => x.id === b.dataset.g); if (g) openGuide(g, -1); });
  }
  map.on('moveend', () => { if (S.view === 'plan' && !S.you) { const y = body.scrollTop; renderPlan(); body.scrollTop = y; } });

  const months = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  function openGuide(g, shot) {
    const wasPlan = S.view !== 'guide';
    S.view = 'guide'; S.guide = g; S.guideShot = shot;
    if (wasPlan) history.pushState({ v: 'guide' }, '');
    drawGuides(); drawSky();
    focusLayer.clearLayers();
    g.shots.forEach(s => {
      const c = s.moon ? getComputedStyle(document.documentElement).getPropertyValue('--moon') : getComputedStyle(document.documentElement).getPropertyValue('--sun');
      L.polyline([s.you, s.sub], { color: c.trim(), weight: 3, opacity: .8, dashArray: '1 7', lineCap: 'round', interactive: false }).addTo(focusLayer);
      L.circleMarker(s.you, { radius: 5, color: '#fff', weight: 2, fillColor: getComputedStyle(document.documentElement).getPropertyValue('--you').trim(), fillOpacity: 1, interactive: false }).addTo(focusLayer);
    });
    const pts = shot >= 0 ? [g.shots[shot].you, g.shots[shot].sub] : g.shots.flatMap(s => [s.you, s.sub]);
    const foot = wide() ? 40 : Math.max(240, window.innerHeight * 0.5);
    map.fitBounds(L.latLngBounds(pts), { paddingTopLeft: [40, 130], paddingBottomRight: [70, foot], maxZoom: 16, animate: !reduce });
    render();
    if (!wide()) setSnap('half');
    body.scrollTop = 0; sheet.scrollTop = 0;
    guideZone(g);
  }
  async function guideZone(g) {
    if (g.tz) return;
    const s = g.shots[0];
    try {
      const r = await fetch(`https://api.open-meteo.com/v1/forecast?latitude=${s.sub[0].toFixed(3)}&longitude=${s.sub[1].toFixed(3)}&current=is_day&timezone=auto`);
      const j = await r.json(); g.tz = j.timezone; if (S.guide === g) render();
    } catch (e) { /* the phone's own zone */ }
  }
  function renderGuide() {
    const g = S.guide;
    const keep = S.tz; S.tz = g.tz || null;
    head.innerHTML = `<button type="button" class="back" id="g-back">${icon('back')}${S.sub ? 'Back to your shot' : 'Back to the map'}</button>
      <h1 class="title" style="margin-top:2px">${esc(g.title)}</h1>
      <p class="sub">${esc(g.city)}${g.country ? ', ' + esc(g.country) : ''} · ${months[(g.month || 1) - 1]} ${g.year}</p>`;
    body.innerHTML = `${g.hasCard ? `<img class="guide-card" src="/g/${encodeURIComponent(g.id)}/card.png" alt="${esc(g.title)}, the guide's card" loading="lazy">` : ''}
      <div class="byline"><span>By @${esc(g.authorHandle || g.author)}</span><span class="likes" aria-label="${g.likes} likes">${icon('heart')}${g.likes}</span></div>
      ${g.summary ? `<p class="summary">${esc(g.summary)}</p>` : ''}
      <div class="section"><h2>The shots<small>${g.shots.length}</small></h2>
      ${g.shots.map((s, i) => {
        const d = A.distance(s.you[0], s.you[1], s.sub[0], s.sub[1]);
        return `<div class="shot" id="shot-${i}"><div class="top"><span class="glyph ${s.moon ? 'moon' : 'sun'}">${icon(s.moon ? 'moon' : 'sun')}</span>
          <span><b>${esc(s.name)}</b><span class="meta">${s.t ? esc(fmt(s.t, { weekday: 'short', month: 'short', day: 'numeric' })) + ' · ' + esc(clock(s.t)) + ' · ' : ''}${s.subject ? esc(s.subject) + ' · ' : ''}Distance ${dist(d)}</span></span></div>
          ${s.about ? `<p class="about">${esc(s.about)}</p>` : ''}
          <div class="pair"><button type="button" class="secondary" data-plan="${i}">${icon('line')}Plan it here</button>
            <a class="secondary" href="/s/#${encodeURIComponent(s.code)}">${icon('viewfinder')}In the app</a></div></div>`;
      }).join('')}</div>
      <a class="secondary" href="/g/${encodeURIComponent(g.id)}">${icon('open')}The guide's page</a>
      ${g.tz && g.tz !== Intl.DateTimeFormat().resolvedOptions().timeZone ? `<p class="note">${icon('clock')}<span>Times are ${esc(g.tz.split('/').pop().replace(/_/g, ' '))} time.</span></p>` : ''}`;
    S.tz = keep;
    $('#g-back').onclick = () => history.back();
    body.querySelectorAll('[data-plan]').forEach(b => b.onclick = () => {
      const s = g.shots[+b.dataset.plan];
      closeGuide(true);
      S.moon = !!s.moon; setBodyUi();
      S.mode = s.behindYou ? 1 : 0;
      S.sub = s.sub.slice(); S.you = s.you.slice(); S.subName = s.subject || ''; S.pick = -1;
      if (s.t) S.t = s.t;
      zone(); changed(true);
      if (!wide()) setSnap('half');
      if (s.t) {
        const wait = setInterval(() => {
          if (!S.all) return; clearInterval(wait);
          const hit = S.all.find(h => Math.abs(h.t - s.t) < 3 * 3600000);
          if (!hit) return;
          if (!inBand(hit, S.height)) { S.height = Object.keys(HEIGHTS).find(k => k !== 'any' && inBand(hit, k)) || 'any'; applyHeight(); saveHash(); }
          const i = S.hits.indexOf(hit);
          if (i >= 0) { S.pick = i; S.t = hit.t; render(); drawLine(); drawSky(); }
        }, 200);
      }
    });
    if (S.guideShot >= 0) requestAnimationFrame(() => { const el = document.getElementById('shot-' + S.guideShot); if (el) el.scrollIntoView({ block: 'nearest' }); });
  }
  function closeGuide(fromCode) {
    S.view = 'plan'; S.guide = null; focusLayer.clearLayers(); drawGuides(); render(); drawSky();
    if (fromCode && history.state && history.state.v) history.back();
  }

  // ---------- a place: from the search, or a tap once both points are set ----------
  function openPlace(p) {
    const was = S.view;
    S.view = 'place'; S.place = p;
    if (was === 'plan') history.pushState({ v: 'place' }, '');
    placeMark.setLatLng(p.ll).addTo(map);
    render();
    if (!wide()) setSnap('peek');
  }
  const placeMark = L.circleMarker([0, 0], { radius: 9, color: '#fff', weight: 3, fillColor: '#1C1B19', fillOpacity: .9, interactive: false });
  function renderPlace() {
    const p = S.place;
    head.innerHTML = `<button type="button" class="back" id="p-back">${icon('back')}Back</button>
      <h1 class="title" style="margin-top:2px">${esc(p.name || 'This place')}</h1>
      ${p.line ? `<p class="sub">${esc(p.line)}</p>` : ''}
      <div class="pair" style="margin-top:14px"><button type="button" class="primary" id="p-sub" style="margin-top:0">${icon('subject')}Photograph this</button>
        <button type="button" class="secondary" id="p-you" style="margin-top:0">${icon('pin')}Stand here</button></div>`;
    body.innerHTML = '';
    $('#p-back').onclick = () => history.back();
    $('#p-sub').onclick = () => { closePlace(); setSub(p.ll, p.name || ''); if (!S.you) say(`Your subject is set. Now tap where you will stand.`); };
    $('#p-you').onclick = () => { closePlace(); setYou(p.ll); };
  }
  function closePlace() {
    map.removeLayer(placeMark);
    S.view = 'plan'; S.place = null;
    if (history.state && history.state.v === 'place') history.back(); else render();
  }
  window.addEventListener('popstate', () => {
    if (S.view === 'guide') { S.view = 'plan'; S.guide = null; focusLayer.clearLayers(); drawGuides(); render(); drawSky(); refit(true); }
    else if (S.view === 'place') { map.removeLayer(placeMark); S.view = 'plan'; S.place = null; render(); }
    else if (!$('#results').hidden) closeResults();
  });

  // ---------- map touches ----------
  map.on('click', e => {
    if (!$('#looks').hidden) { $('#looks').hidden = true; return; }
    if (!$('#results').hidden) { closeResults(); return; }
    const ll = [e.latlng.lat, e.latlng.lng];
    if (S.view === 'guide') { history.back(); return; }
    if (S.view === 'place') { S.place = { ll, name: '', line: `${ll[0].toFixed(5)}, ${ll[1].toFixed(5)}` }; placeMark.setLatLng(ll); render(); return; }
    if (map.getZoom() < 12) {
      map.setView(ll, Math.max(15, map.getZoom() + 4), { animate: !reduce });
      say('Zoomed in. Now tap the exact spot.');
      return;
    }
    if (!S.sub) { setSub(ll, ''); return; }
    if (!S.you) { setYou(ll); return; }
    openPlace({ ll, name: '', line: `${ll[0].toFixed(5)}, ${ll[1].toFixed(5)}` });
  });
  map.on('contextmenu', e => {
    if (S.view !== 'plan') return;
    openPlace({ ll: [e.latlng.lat, e.latlng.lng], name: '', line: `${e.latlng.lat.toFixed(5)}, ${e.latlng.lng.toFixed(5)}` });
  });

  // ---------- my location ----------
  let hereMark = null;
  function locate(asYou) {
    const k = $('#k-locate');
    if (!navigator.geolocation) { say('This browser cannot tell where you are.'); return; }
    k.classList.add('busy');
    navigator.geolocation.getCurrentPosition(pos => {
      k.classList.remove('busy');
      const ll = [pos.coords.latitude, pos.coords.longitude];
      S.here = ll;
      if (!hereMark) hereMark = L.marker(ll, { interactive: false, keyboard: false, icon: L.divIcon({ className: '', iconSize: [18, 18], iconAnchor: [9, 9], html: '<div class="here"></div>' }) }).addTo(map);
      else hereMark.setLatLng(ll);
      if (asYou && S.sub) { setYou(ll); refit(true); return; }
      map.setView(ll, Math.max(map.getZoom(), 15), { animate: !reduce });
      if (S.sub && !S.you) say('Stand here?', [['Place it', () => { setYou(ll); refit(true); }], ['No', () => {}]], 20000);
      else if (S.sub && S.you) say('Stand here?', [['Place it', () => setYou(ll)], ['No', () => {}]], 20000);
      drawSky();
    }, err => {
      k.classList.remove('busy');
      say(err.code === 1 ? 'Location is not allowed for this page. Allow it in the browser to use it.' : 'Your location could not be found just now.');
    }, { enableHighAccuracy: true, timeout: 12000, maximumAge: 30000 });
  }
  $('#k-locate').onclick = () => locate(false);

  // ---------- the keys over the map ----------
  function setBodyUi() {
    document.body.dataset.body = bodyName();
    document.querySelectorAll('#bodyswitch [data-b]').forEach(b => b.setAttribute('aria-checked', String((b.dataset.b === 'moon') === S.moon)));
    radios($('#bodyswitch'));
  }
  document.querySelectorAll('#bodyswitch [data-b]').forEach(b => b.onclick = () => {
    const moon = b.dataset.b === 'moon';
    if (moon === S.moon) return;
    S.moon = moon; S.pick = -1; setBodyUi();
    if (S.view === 'guide') { history.back(); }
    changed(false);
  });
  $('#k-guides').onclick = () => {
    S.showGuides = !S.showGuides;
    $('#k-guides').setAttribute('aria-pressed', String(S.showGuides));
    $('#k-guides').setAttribute('aria-label', S.showGuides ? 'Hide the shared guides' : 'Show the shared guides');
    drawGuides(); if (S.view === 'plan') render();
    say(S.showGuides ? 'Shared guides shown on the map.' : 'Shared guides hidden.');
  };
  $('#k-layers').onclick = () => {
    const box = $('#looks');
    if (!box.hidden) { box.hidden = true; return; }
    const c = map.getCenter(), z = Math.max(3, Math.min(15, map.getZoom()));
    const n = Math.pow(2, z), x = Math.floor((c.lng + 180) / 360 * n), r = c.lat * Math.PI / 180;
    const y = Math.floor((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * n);
    box.innerHTML = Object.keys(LOOKS).map(k => {
      const u = LOOKS[k].url.replace('{s}', 'a').replace('{z}', z).replace('{x}', x).replace('{y}', y);
      return `<button type="button" class="look" role="radio" aria-checked="${k === S.look}" data-k="${k}"><img src="${u}" alt="" loading="lazy">${esc(LOOKS[k].name)}</button>`;
    }).join('');
    box.hidden = false;
    box.querySelectorAll('.look').forEach(b => b.onclick = () => { setLook(b.dataset.k); box.hidden = true; });
  };

  // ---------- search ----------
  const q = $('#q'), results = $('#results');
  q.addEventListener('input', () => { $('#q-clear').hidden = !q.value; });
  $('#q-clear').onclick = () => { q.value = ''; $('#q-clear').hidden = true; closeResults(); q.focus(); };
  q.addEventListener('keydown', e => { if (e.key === 'Escape') { closeResults(); q.blur(); } });
  $('#search').addEventListener('submit', async e => {
    e.preventDefault();
    const text = q.value.trim();
    if (!text) return;
    q.blur();
    const co = text.match(/^\s*(-?\d{1,2}(?:\.\d+)?)\s*[,\s]\s*(-?\d{1,3}(?:\.\d+)?)\s*$/) || text.match(/@(-?\d+\.\d+),(-?\d+\.\d+)/) || text.match(/[?&](?:q|query|ll|destination)=(-?\d+\.\d+),(-?\d+\.\d+)/);
    if (co && Math.abs(+co[1]) <= 90 && Math.abs(+co[2]) <= 180) {
      const ll = [+co[1], +co[2]];
      map.setView(ll, 16, { animate: !reduce });
      openPlace({ ll, name: 'These coordinates', line: `${ll[0].toFixed(5)}, ${ll[1].toFixed(5)}` });
      return;
    }
    if (results.hidden) history.pushState({ v: 'results' }, '');
    results.hidden = false;
    results.innerHTML = `<p class="note" style="padding:10px 18px;margin:0">${icon('search')}<span>Looking for “${esc(text)}”…</span></p>`;
    const c = map.getCenter(), near = map.getZoom() >= 8;
    const bias = near ? `&lat=${c.lat.toFixed(4)}&lon=${c.lng.toFixed(4)}` : '';
    const [nom, pho] = await Promise.all([
      fetch(`https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10&addressdetails=1&accept-language=en&q=${encodeURIComponent(text)}`).then(r => r.json()).catch(() => []),
      fetch(`https://photon.komoot.io/api/?lang=en&limit=12&q=${encodeURIComponent(text)}${bias}`).then(r => r.json()).then(j => j.features || []).catch(() => []),
    ]);
    const rows = [];
    const seen = (ll, name) => rows.some(r => A.distance(r.ll[0], r.ll[1], ll[0], ll[1]) < 40 || (r.name === name && A.distance(r.ll[0], r.ll[1], ll[0], ll[1]) < 300));
    nom.forEach(n => {
      const ll = [+n.lat, +n.lon], a = n.address || {};
      const name = n.name || (n.display_name || '').split(',')[0];
      if (seen(ll, name)) return;
      rows.push({ ll, name, kind: (n.type || '').replace(/_/g, ' '), city: a.city || a.town || a.village || a.county || a.state || '', country: a.country || '', line: (n.display_name || '').split(',').slice(1, 4).join(',').trim() });
    });
    pho.forEach(f => {
      const p = f.properties || {}, ll = [f.geometry.coordinates[1], f.geometry.coordinates[0]];
      const name = p.name || p.street || '';
      if (!name || seen(ll, name)) return;
      rows.push({ ll, name, kind: (p.osm_value || '').replace(/_/g, ' '), city: p.city || p.county || p.state || '', country: p.country || '', line: [p.street, p.district, p.city, p.country].filter(Boolean).join(', ') });
    });
    if (near) rows.forEach(r => { r.far = A.distance(c.lat, c.lng, r.ll[0], r.ll[1]); });
    if (near) rows.sort((a, b) => a.far - b.far);
    if (!rows.length) {
      results.innerHTML = `<p class="note" style="padding:12px 18px;margin:0">${icon('info')}<span>Nothing found for “${esc(text)}”. Try its name on the map, or paste its coordinates.</span></p>`;
      return;
    }
    const groups = new Map();
    rows.forEach(r => { const k = [r.city, r.country].filter(Boolean).join(', ') || 'Other places'; if (!groups.has(k)) groups.set(k, []); groups.get(k).push(r); });
    let html = ''; let idx = 0; const flat = [];
    groups.forEach((list, k) => {
      html += `<div class="group">${esc(k)}</div>`;
      list.forEach(r => {
        flat.push(r);
        html += `<button type="button" class="result" role="option" data-r="${idx++}">${icon('pin')}<div><b>${esc(r.name)}</b><span>${esc([r.kind && r.kind !== 'yes' ? r.kind[0].toUpperCase() + r.kind.slice(1) : '', r.line].filter(Boolean).join(' · '))}</span></div>${r.far != null && r.far < 300000 ? `<span class="far">${dist(r.far)}</span>` : ''}</button>`;
      });
    });
    results.innerHTML = html;
    results.querySelectorAll('.result').forEach(b => b.onclick = () => {
      const r = flat[+b.dataset.r];
      closeResults(true);
      map.setView(r.ll, 17, { animate: !reduce });
      openPlace({ ll: r.ll, name: r.name, line: r.line });
    });
  });
  function closeResults(keepHistory) {
    if (results.hidden) return;
    results.hidden = true;
    if (!keepHistory && history.state && history.state.v === 'results') history.back();
    else if (keepHistory && history.state && history.state.v === 'results') history.replaceState(null, '');
  }

  // ---------- the address keeps the shot, so a reload or a link brings it back ----------
  function saveHash() {
    const p = [];
    if (S.sub) p.push('s=' + S.sub.map(v => v.toFixed(6)).join(','));
    if (S.you) p.push('y=' + S.you.map(v => v.toFixed(6)).join(','));
    if (S.moon) p.push('b=moon');
    if (S.mode) p.push('m=1');
    if (S.height !== 'low') p.push('h=' + S.height);
    if (S.subName) p.push('n=' + encodeURIComponent(S.subName));
    history.replaceState(history.state, '', p.length ? '#' + p.join('&') : location.pathname);
  }
  function readHash() {
    const h = new URLSearchParams(location.hash.slice(1));
    const ll = v => { const a = (v || '').split(',').map(Number); return a.length === 2 && a.every(isFinite) && Math.abs(a[0]) <= 90 && Math.abs(a[1]) <= 180 ? a : null; };
    S.sub = ll(h.get('s')); S.you = S.sub ? ll(h.get('y')) : null;
    S.moon = h.get('b') === 'moon'; S.mode = h.get('m') === '1' ? 1 : 0; S.subName = h.get('n') || '';
    S.height = HEIGHTS[h.get('h')] ? h.get('h') : 'low';
  }

  // the skip link lands on the answer, the sheet raised to show it
  document.querySelector('.skip').addEventListener('click', e => {
    e.preventDefault();
    if (!wide() && snap === 'peek') setSnap('half');
    sheet.focus();
  });

  // ---------- start ----------
  readHash(); setBodyUi();
  render(); setSnap('peek', true);
  if (S.sub) { zone(); if (!S.subName) nameSub(); changed(true); }
  else {
    // start on the visitor's part of the world when the browser says it (no asking): its time zone's city
    try {
      const tz = Intl.DateTimeFormat().resolvedOptions().timeZone || '';
      const known = { 'Asia/Riyadh': [24.71, 46.68, 11], 'Asia/Dubai': [25.2, 55.27, 11], 'Europe/London': [51.507, -0.1276, 11], 'Europe/Paris': [48.857, 2.352, 11],
        'America/New_York': [40.71, -74.0, 11], 'Asia/Bahrain': [26.22, 50.58, 11], 'Asia/Qatar': [25.29, 51.53, 11], 'Asia/Kuwait': [29.37, 47.98, 11] };
      if (known[tz]) map.setView(known[tz].slice(0, 2), known[tz][2]);
    } catch (e) { /* the world */ }
  }
  setTimeout(() => setSnap('peek', true), 50);
  loadGuides();
})();
