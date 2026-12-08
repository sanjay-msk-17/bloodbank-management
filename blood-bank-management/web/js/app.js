/* =========================================================
   LifeDrop front end
   - talks to the Java back end through fetch() (/api/...)
   - renders tables, the cold-storage vials and the dialogs
   ========================================================= */
(() => {
  'use strict';

  // Not signed in? Back to the login page.
  if (!sessionStorage.getItem('token')) { location.replace('login.html'); return; }

  const GROUPS = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-'];
  const VIAL_CAPACITY = 40;   // units that fill a vial to the top
  const LOW_LEVEL = 10;       // below this: "Running low"
  const OK_LEVEL = 25;        // from this up: "Healthy"

  // ---------- small helpers ----------
  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
  const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pretty = g => String(g).replace('-', '−');
  const plural = (n, word) => `${n} ${word}${n === 1 ? '' : 's'}`;
  const fmtDate = iso => iso
    ? new Date(iso + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
    : 'Never';
  const todayISO = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  const emptyRow = (cols, msg) => `<tr class="empty"><td colspan="${cols}">${msg}</td></tr>`;

  function toast(message, type = 'ok') {
    const t = document.createElement('div');
    t.className = 'toast ' + (type === 'err' ? 'err' : '');
    t.textContent = message;
    $('#toasts').appendChild(t);
    setTimeout(() => t.classList.add('out'), 3200);
    setTimeout(() => t.remove(), 3700);
  }

  function logout() {
    sessionStorage.clear();
    location.replace('login.html');
  }

  /** Calls the Java API. GET/DELETE send data in the URL, POST sends it in the body. */
  async function api(path, { method = 'GET', data = null } = {}) {
    const opts = { method, headers: { 'X-Auth-Token': sessionStorage.getItem('token') || '' } };
    let url = '/api/' + path;
    if (data) {
      const qs = new URLSearchParams(data).toString();
      if (method === 'POST') {
        opts.body = qs;
        opts.headers['Content-Type'] = 'application/x-www-form-urlencoded';
      } else {
        url += '?' + qs;
      }
    }
    const res = await fetch(url, opts);
    let json = {};
    try { json = await res.json(); } catch (_) { /* empty body */ }
    if (res.status === 401) {
      logout();
      const e = new Error('Signed out'); e.silent = true; throw e;
    }
    if (!res.ok) throw new Error(json.error || 'Something went wrong. Try again.');
    return json;
  }

  const fail = e => { if (!e.silent) toast(e.message, 'err'); };

  function countUp(el, target) {
    if (matchMedia('(prefers-reduced-motion: reduce)').matches || target === 0) { el.textContent = target; return; }
    const start = performance.now(), duration = 900;
    const step = now => {
      const t = Math.min(1, (now - start) / duration);
      el.textContent = Math.round(target * (1 - Math.pow(1 - t, 3)));
      if (t < 1) requestAnimationFrame(step);
    };
    requestAnimationFrame(step);
  }

  function setPending(n) {
    const badge = $('#navPending');
    badge.textContent = n;
    badge.classList.toggle('hidden', !n);
  }

  // ---------- page routing (#dashboard, #donors, ...) ----------
  const pages = {
    dashboard: loadDashboard,
    donors: loadDonors,
    donations: loadDonations,
    requests: loadRequests
  };
  let current = 'dashboard';

  function route() {
    const key = location.hash.slice(1);
    current = pages[key] ? key : 'dashboard';
    $$('.page').forEach(p => p.classList.toggle('active', p.id === 'page-' + current));
    $$('.nav a').forEach(a => {
      const on = a.dataset.page === current;
      a.classList.toggle('active', on);
      if (on) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
    });
    document.body.classList.remove('nav-open');
    window.scrollTo(0, 0);
    pages[current]();
    if (current !== 'dashboard') api('stats').then(r => setPending(r[0].pending)).catch(() => {});
  }
  window.addEventListener('hashchange', route);

  // ---------- dashboard ----------
  async function loadDashboard() {
    $('#todayText').textContent = new Date().toLocaleDateString('en-IN',
      { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
    try {
      const [[s], stock, pending, donations] = await Promise.all([
        api('stats'), api('stock'), api('requests', { data: { status: 'Pending' } }), api('donations')
      ]);
      countUp($('#mDonors'), s.donors);
      countUp($('#mUnits'), s.total_units);
      countUp($('#mPending'), s.pending);
      countUp($('#mDone'), s.fulfilled);
      setPending(s.pending);
      renderVials(stock);
      $('#dashReqBody').innerHTML = pending.length
        ? pending.slice(0, 5).map(r => requestRow(r, 'dash')).join('')
        : emptyRow(5, 'No requests are waiting.');
      $('#dashDon').innerHTML = donations.length
        ? donations.slice(0, 6).map(d => `
            <li>
              <span class="grp">${pretty(d.blood_group)}</span>
              <div><strong>${esc(d.donor_name)}</strong>
              <span class="meta">${plural(d.units, 'unit')} on ${fmtDate(d.donation_date)}</span></div>
            </li>`).join('')
        : '<li><span class="meta">No donations recorded yet.</span></li>';
    } catch (e) { fail(e); }
  }

  function renderVials(rows) {
    const units = Object.fromEntries(rows.map(r => [r.blood_group, r.units]));
    const low = [];
    $('#vials').innerHTML = GROUPS.map((g, i) => {
      const u = units[g] ?? 0;
      const level = u < LOW_LEVEL ? 'low' : u < OK_LEVEL ? 'mid' : 'ok';
      if (level === 'low') low.push(g);
      const pct = u === 0 ? 0 : Math.max(6, Math.min(100, (u / VIAL_CAPACITY) * 100));
      const label = { low: 'Running low', mid: 'Moderate', ok: 'Healthy' }[level];
      return `
        <button class="vial ${level}" type="button" data-group="${g}" style="--i:${i}"
                aria-label="${g}, ${plural(u, 'unit')}, ${label}. Show donors with this group.">
          <span class="cap"></span>
          <span class="glass"><span class="liquid" data-h="${pct}"></span></span>
          <span class="ledge"></span>
          <span class="vial-group">${pretty(g)}</span>
          <span class="vial-units">${plural(u, 'unit')}</span>
          <span class="vial-state">${label}</span>
        </button>`;
    }).join('');

    const note = $('#rackNote');
    if (low.length) {
      note.textContent = `${low.map(pretty).join(', ')} ${low.length === 1 ? 'is' : 'are'} below ${LOW_LEVEL} units. Plan a donation drive.`;
      note.classList.add('warn');
    } else {
      note.textContent = `Every group is above the ${LOW_LEVEL}-unit minimum.`;
      note.classList.remove('warn');
    }
    // two frames later so the browser animates the liquid rising
    requestAnimationFrame(() => requestAnimationFrame(() =>
      $$('#vials .liquid').forEach(el => { el.style.height = el.dataset.h + '%'; })));
  }

  // clicking a vial opens the donor list filtered to that group
  $('#vials').addEventListener('click', e => {
    const v = e.target.closest('.vial');
    if (!v) return;
    donorGroup = v.dataset.group;
    syncChips();
    location.hash = '#donors';
  });

  // ---------- donors ----------
  let donorGroup = '';
  const chipBox = $('#donorChips');
  chipBox.innerHTML = ['', ...GROUPS].map(g =>
    `<button class="chip" type="button" data-group="${g}">${g ? pretty(g) : 'All'}</button>`).join('');
  function syncChips() {
    $$('.chip', chipBox).forEach(c => c.classList.toggle('on', c.dataset.group === donorGroup));
  }
  chipBox.addEventListener('click', e => {
    const c = e.target.closest('.chip');
    if (!c) return;
    donorGroup = c.dataset.group;
    syncChips();
    loadDonors();
  });
  let searchTimer;
  $('#donorSearch').addEventListener('input', () => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(loadDonors, 250);
  });

  async function loadDonors() {
    syncChips();
    const search = $('#donorSearch').value.trim();
    try {
      const rows = await api('donors', { data: { search, group: donorGroup } });
      $('#donorCount').textContent = plural(rows.length, 'donor') + (donorGroup || search ? ' match' + (rows.length === 1 ? 'es' : '') : ' registered');
      $('#donorBody').innerHTML = rows.length
        ? rows.map(d => `
          <tr>
            <td><strong>${esc(d.name)}</strong></td>
            <td class="sub">${d.age}, ${esc(d.gender)}</td>
            <td><span class="grp">${pretty(d.blood_group)}</span></td>
            <td>${esc(d.phone)}</td>
            <td>${esc(d.city)}</td>
            <td>${fmtDate(d.last_donation)}</td>
            <td class="actions"><button class="link-btn danger" type="button" data-del="${d.id}" data-name="${esc(d.name)}">Delete</button></td>
          </tr>`).join('')
        : emptyRow(7, 'No donors match. Clear the filters or register a new donor.');
    } catch (e) { fail(e); }
  }

  $('#donorBody').addEventListener('click', async e => {
    const b = e.target.closest('[data-del]');
    if (!b) return;
    if (!confirm(`Delete ${b.dataset.name}? Their donation history is deleted too.`)) return;
    try {
      const r = await api('donors', { method: 'DELETE', data: { id: b.dataset.del } });
      toast(r.message);
      loadDonors();
    } catch (err) { fail(err); }
  });

  // ---------- donations ----------
  async function loadDonations() {
    try {
      const rows = await api('donations');
      $('#donationBody').innerHTML = rows.length
        ? rows.map(d => `
          <tr>
            <td><strong>${esc(d.donor_name)}</strong></td>
            <td><span class="grp">${pretty(d.blood_group)}</span></td>
            <td>${plural(d.units, 'unit')}</td>
            <td>${fmtDate(d.donation_date)}</td>
          </tr>`).join('')
        : emptyRow(4, 'No donations yet. Record the first one.');
    } catch (e) { fail(e); }
  }

  // ---------- requests ----------
  let reqStatus = '';
  $('#reqTabs').addEventListener('click', e => {
    const t = e.target.closest('.tab');
    if (!t) return;
    reqStatus = t.dataset.status;
    $$('.tab', $('#reqTabs')).forEach(x => x.classList.toggle('on', x === t));
    loadRequests();
  });

  function requestRow(r, where) {
    const actions = r.status === 'Pending'
      ? `<button class="link-btn" type="button" data-act="approve" data-id="${r.id}">Approve</button>
         <button class="link-btn danger" type="button" data-act="reject" data-id="${r.id}">Reject</button>`
      : '';
    const urgency = `<span class="urg-${r.urgency.toLowerCase()}">${esc(r.urgency)}</span>`;
    if (where === 'dash') {
      return `
        <tr>
          <td><strong>${esc(r.patient_name)}</strong><br><span class="sub" style="font-size:.85rem">${esc(r.hospital)}</span></td>
          <td><span class="grp">${pretty(r.blood_group)}</span></td>
          <td>${r.units}</td>
          <td>${urgency}</td>
          <td class="actions">${actions}</td>
        </tr>`;
    }
    return `
      <tr>
        <td><strong>${esc(r.patient_name)}</strong><br><span class="sub" style="font-size:.85rem">${esc(r.contact)}</span></td>
        <td>${esc(r.hospital)}</td>
        <td><span class="grp">${pretty(r.blood_group)}</span></td>
        <td>${r.units}</td>
        <td>${urgency}</td>
        <td class="sub">${esc(r.requested_on)}</td>
        <td><span class="state ${r.status.toLowerCase()}">${esc(r.status)}</span></td>
        <td class="actions">${actions}</td>
      </tr>`;
  }

  async function loadRequests() {
    try {
      const rows = await api('requests', { data: { status: reqStatus } });
      $('#reqBody').innerHTML = rows.length
        ? rows.map(r => requestRow(r, 'full')).join('')
        : emptyRow(8, reqStatus ? `No ${reqStatus.toLowerCase()} requests.` : 'No requests yet.');
    } catch (e) { fail(e); }
  }

  // Approve / Reject buttons (dashboard and requests page)
  document.addEventListener('click', async e => {
    const b = e.target.closest('[data-act]');
    if (!b) return;
    b.disabled = true;
    try {
      const r = await api('requests/' + b.dataset.act, { method: 'POST', data: { id: b.dataset.id } });
      toast(r.message);
      pages[current]();
      api('stats').then(s => setPending(s[0].pending)).catch(() => {});
    } catch (err) {
      fail(err);
      b.disabled = false;
    }
  });

  // ---------- dialogs and forms ----------
  $$('select[data-groups]').forEach(sel => {
    sel.innerHTML = '<option value="">Choose</option>' +
      GROUPS.map(g => `<option value="${g}">${pretty(g)}</option>`).join('');
  });

  // what to prepare before a dialog opens
  const beforeOpen = {
    async donationDlg() {
      $('#donationDate').value = todayISO();
      $('#donationDate').max = todayISO();
      const sel = $('#donationDonor');
      try {
        const donors = await api('donors');
        sel.innerHTML = donors.length
          ? '<option value="">Choose a donor</option>' +
            donors.map(d => `<option value="${d.id}">${esc(d.name)} (${pretty(d.blood_group)})</option>`).join('')
          : '<option value="">Register a donor first</option>';
      } catch (e) { fail(e); }
    }
  };

  document.addEventListener('click', async e => {
    const opener = e.target.closest('[data-open]');
    if (opener) {
      const dlg = $('#' + opener.dataset.open);
      $('.form-error', dlg).textContent = '';
      if (beforeOpen[dlg.id]) await beforeOpen[dlg.id]();
      dlg.showModal();
    }
    const closer = e.target.closest('[data-close]');
    if (closer) closer.closest('dialog').close();
  });
  // clicking the dark backdrop closes a dialog
  $$('dialog').forEach(d => d.addEventListener('click', e => { if (e.target === d) d.close(); }));

  function bindForm(formId, dialogId, path, afterSave) {
    const form = $('#' + formId);
    form.addEventListener('submit', async e => {
      e.preventDefault();
      const submit = $('button[type=submit]', form);
      const errBox = $('.form-error', form);
      errBox.textContent = '';
      submit.disabled = true;
      try {
        const r = await api(path, { method: 'POST', data: Object.fromEntries(new FormData(form)) });
        form.reset();
        $('#' + dialogId).close();
        toast(r.message);
        afterSave();
      } catch (err) {
        if (!err.silent) errBox.textContent = err.message;   // shown inside the dialog
      } finally {
        submit.disabled = false;
      }
    });
  }
  bindForm('donorForm', 'donorDlg', 'donors', () => pages[current]());
  bindForm('donationForm', 'donationDlg', 'donations', () => pages[current]());
  bindForm('requestForm', 'requestDlg', 'requests', () => pages[current]());

  // ---------- shell ----------
  $('#logoutBtn').addEventListener('click', logout);
  $('#menuBtn').addEventListener('click', () => document.body.classList.add('nav-open'));
  $('#scrim').addEventListener('click', () => document.body.classList.remove('nav-open'));

  route();
})();
