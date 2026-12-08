'use strict';

const GameCatalog = {
  items: [],
  loaded: false,
  async load() {
    try { this.items = await API.ugc(); this.loaded = true; } catch (e) { this.items = []; }
  },
  get(id) { return this.items.find(i => i.id === id) || null; }
};

const UI = (() => {
  const $ = (id) => document.getElementById(id);

  function show(id) {
    document.querySelectorAll('.screen').forEach(s => s.classList.remove('active'));
    $(id).classList.add('active');
  }

  function toast(text) {
    const t = $('toast');
    t.textContent = text;
    t.classList.add('show');
    clearTimeout(t._h);
    t._h = setTimeout(() => t.classList.remove('show'), 2600);
  }

  function addChatLine(from, text) {
    const log = $('chat-log');
    const line = document.createElement('div');
    line.className = 'chat-line';
    const b = document.createElement('b');
    b.textContent = from + ' : ';
    line.appendChild(b);
    line.appendChild(document.createTextNode(text));
    log.appendChild(line);
    while (log.children.length > 40) log.removeChild(log.firstChild);
    log.scrollTop = log.scrollHeight;
  }

  function focusChat() {
    const input = $('chat-input');
    if (document.activeElement !== input) { input.focus(); }
  }

  /* ---------- AUTH ---------- */
  let authMode = 'login';
  function bindAuth() {
    $('tab-login').onclick = () => setAuthMode('login');
    $('tab-register').onclick = () => setAuthMode('register');
    $('server-url').value = localStorage.getItem('pulsly.server') || '';
    $('server-url').onchange = () => {
      let v = $('server-url').value.trim().replace(/\/+$/, '');
      if (v && !/^https?:\/\//.test(v)) v = 'http://' + v;
      localStorage.setItem('pulsly.server', v);
      API.base = v;
    };
    $('auth-submit').onclick = async () => {
      $('auth-error').textContent = '';
      try {
        if (authMode === 'login') await API.login($('auth-username').value.trim(), $('auth-password').value);
        else await API.register($('auth-username').value.trim(), $('auth-password').value);
        enterMenu();
      } catch (e) {
        $('auth-error').textContent = e.message;
      }
    };
    $('auth-password').addEventListener('keydown', e => { if (e.key === 'Enter') $('auth-submit').click(); });
  }

  function setAuthMode(mode) {
    authMode = mode;
    $('tab-login').classList.toggle('active', mode === 'login');
    $('tab-register').classList.toggle('active', mode === 'register');
    $('auth-submit').textContent = mode === 'login' ? "C'est parti !" : 'Créer mon compte';
  }

  /* ---------- MENU ---------- */
  async function enterMenu() {
    show('screen-menu');
    refreshMenu();
    GameCatalog.load();
  }

  async function refreshMenu() {
    try { await API.me(); } catch (e) { logout(); return; }
    $('menu-username').textContent = API.user.username;
    $('menu-coins').textContent = '◎ ' + API.user.coins + ' Puls';
  }

  function logout() {
    API.logout();
    show('screen-auth');
  }

  /* ---------- WORLDS ---------- */
  async function renderWorlds() {
    show('screen-worlds');
    const list = $('worlds-list');
    list.innerHTML = '<div class="list-item">Chargement...</div>';
    try {
      const worlds = await API.worlds();
      list.innerHTML = '';
      if (!worlds.length) list.innerHTML = '<div class="list-item">Aucun monde. Crée-en un dans le Studio (PC) !</div>';
      for (const w of worlds) {
        const el = document.createElement('div');
        el.className = 'list-item';
        el.innerHTML = `<div class="grow"><b>${escapeHtml(w.name)}</b><small>par ${escapeHtml(w.owner)} — ${w.blocks} blocs</small></div>`;
        const btn = document.createElement('button');
        btn.className = 'btn primary';
        btn.textContent = 'Jouer';
        btn.onclick = () => Game.join(w.id);
        el.appendChild(btn);
        list.appendChild(el);
      }
    } catch (e) {
      list.innerHTML = '<div class="list-item">Impossible de charger les mondes</div>';
    }
  }

  /* ---------- AVATAR ---------- */
  let previewRaf = null;
  function initAvatarPreview() {
    const canvas = $('avatar-preview');
    const r = new THREE.WebGLRenderer({ canvas, antialias: true });
    r.setSize(360, 420, false);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#1b1730');
    const cam = new THREE.PerspectiveCamera(40, 360 / 420, 0.1, 100);
    cam.position.set(0, 4, 13);
    cam.lookAt(0, 2.6, 0);
    scene.add(new THREE.HemisphereLight('#ffffff', '#554466', 1));
    const d = new THREE.DirectionalLight('#fff', 0.7);
    d.position.set(5, 10, 7);
    scene.add(d);

    const preview = { avatar: null, t: 0 };
    function rebuild() {
      if (preview.avatar) scene.remove(preview.avatar);
      const cfg = {
        skin: $('av-skin').value, shirt: $('av-shirt').value,
        pants: $('av-pants').value, hatColor: $('av-hatcolor').value
      };
      const hatId = window._previewHat;
      if (hatId) {
        const item = GameCatalog.get(hatId);
        if (item) cfg._hatItem = { shape: item.shape, color: item.color };
      } else {
        cfg._hatItem = { shape: 'cylinder', color: cfg.hatColor };
      }
      preview.avatar = buildAvatar(cfg);
      scene.add(preview.avatar);
    }
    window._rebuildAvatarPreview = rebuild;
    rebuild();

    (function loopAnim() {
      previewRaf = requestAnimationFrame(loopAnim);
      if (!$('screen-avatar').classList.contains('active')) return;
      preview.t += 0.016;
      if (preview.avatar) preview.avatar.userData.animate(preview.t, false);
      preview.avatar.rotation.y = Math.sin(preview.t * 0.5) * 0.6;
      r.render(scene, cam);
    })();

    for (const id of ['av-skin', 'av-shirt', 'av-pants', 'av-hatcolor']) {
      $(id).oninput = () => { window._previewHat = null; rebuild(); };
    }
  }

  async function renderAvatar() {
    show('screen-avatar');
    if (!GameCatalog.loaded) await GameCatalog.load();
    $('av-skin').value = API.user.avatar.skin;
    $('av-shirt').value = API.user.avatar.shirt;
    $('av-pants').value = API.user.avatar.pants;
    $('av-hatcolor').value = API.user.avatar.hatColor || '#e74c3c';
    window._previewHat = API.user.avatar.hat;
    if (!window._rebuildAvatarPreview) initAvatarPreview();
    renderAvatarItems();
    window._rebuildAvatarPreview();
  }

  function renderAvatarItems() {
    const list = $('avatar-items');
    list.innerHTML = '';
    for (const id of API.user.inventory) {
      const item = GameCatalog.get(id);
      if (!item || item.type !== 'hat') continue;
      const el = document.createElement('div');
      el.className = 'list-item';
      const sw = document.createElement('div');
      sw.className = 'swatch';
      sw.style.background = item.color;
      el.appendChild(sw);
      const g = document.createElement('div');
      g.className = 'grow';
      g.innerHTML = `<b>${escapeHtml(item.name)}</b><small>${item.shape}</small>`;
      el.appendChild(g);
      const btn = document.createElement('button');
      btn.className = 'btn';
      btn.textContent = API.user.avatar.hat === id ? 'Retirer' : 'Porter';
      btn.onclick = async () => {
        const next = API.user.avatar.hat === id ? null : id;
        await applyAvatar({ hat: next });
        window._previewHat = next;
        renderAvatarItems();
        window._rebuildAvatarPreview();
      };
      el.appendChild(btn);
      list.appendChild(el);
    }
    if (!list.children.length) list.innerHTML = '<div class="list-item">Aucun chapeau. Va au Catalogue !</div>';
  }

  async function applyAvatar(patch) {
    try {
      await API.updateAvatar(patch);
      toast('Avatar mis à jour !');
    } catch (e) { toast(e.message); }
  }

  /* ---------- CATALOG ---------- */
  async function renderCatalog() {
    show('screen-catalog');
    if (!GameCatalog.loaded) await GameCatalog.load();
    const list = $('catalog-list');
    list.innerHTML = '';
    for (const item of GameCatalog.items) {
      const el = document.createElement('div');
      el.className = 'list-item';
      const sw = document.createElement('div');
      sw.className = 'swatch';
      sw.style.background = item.color;
      el.appendChild(sw);
      const g = document.createElement('div');
      g.className = 'grow';
      g.innerHTML = `<b>${escapeHtml(item.name)}</b><small>${item.type} — par ${escapeHtml(item.creator)}</small>`;
      el.appendChild(g);
      const price = document.createElement('span');
      price.textContent = item.price === 0 ? 'Gratuit' : '◎ ' + item.price;
      price.style.color = '#4ade80';
      price.style.marginRight = '8px';
      el.appendChild(price);
      const btn = document.createElement('button');
      const owned = API.user.inventory.includes(item.id);
      btn.className = owned ? 'btn ghost' : 'btn primary';
      btn.textContent = owned ? 'Possédé' : 'Acheter';
      btn.disabled = owned;
      btn.onclick = async () => {
        try {
          await API.buy(item.id);
          toast('Item acheté !');
          refreshMenu();
          renderCatalog();
        } catch (e) { toast(e.message); }
      };
      el.appendChild(btn);
      list.appendChild(el);
    }
  }

  /* ---------- UGC CREATOR ---------- */
  function bindUgc() {
    $('ugc-submit').onclick = async () => {
      $('ugc-error').textContent = '';
      try {
        await API.createUgc({
          name: $('ugc-name').value,
          type: $('ugc-type').value,
          shape: $('ugc-shape').value,
          color: $('ugc-color').value,
          price: Number($('ugc-price').value)
        });
        toast('Item publié au catalogue !');
        $('ugc-name').value = '';
        GameCatalog.loaded = false;
      } catch (e) {
        $('ugc-error').textContent = e.message;
      }
    };
  }

  /* ---------- CHAT ---------- */
  function bindChat() {
    const input = $('chat-input');
    input.addEventListener('keydown', (e) => {
      e.stopPropagation();
      if (e.key === 'Escape') input.blur();
      if (e.key === 'Enter' && input.value.trim()) {
        Game.sendChat && Game.sendChat(input.value.trim());
        input.value = '';
        input.blur();
      }
    });
  }

  /* ---------- BINDINGS ---------- */
  function isMobileDevice() {
    return /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent) ||
      (navigator.maxTouchPoints > 0 && matchMedia('(pointer: coarse)').matches);
  }

  function bindAll() {
    bindAuth();
    bindUgc();
    bindChat();
    document.querySelectorAll('[data-back]').forEach(b => {
      b.onclick = () => { show(b.dataset.back); refreshMenu(); };
    });
    $('btn-logout').onclick = logout;
    $('btn-play').onclick = renderWorlds;
    $('btn-avatar').onclick = renderAvatar;
    $('btn-catalog').onclick = renderCatalog;
    $('btn-ugc').onclick = () => show('screen-ugc');
    $('btn-studio').onclick = () => {
      if (isMobileDevice()) {
        toast('Le Studio est disponible uniquement sur PC 🖥️');
        return;
      }
      window.open((API.base || location.origin) + '/studio/', '_blank');
    };
    $('btn-leave').onclick = () => Game.leave();
    $('av-save').onclick = () => applyAvatar({
      skin: $('av-skin').value,
      shirt: $('av-shirt').value,
      pants: $('av-pants').value,
      hatColor: $('av-hatcolor').value
    });
  }

  function escapeHtml(s) {
    return String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }

  function boot() {
    bindAll();
    const deepWorld = (location.hash.match(/world=([\w-]+)/) || [])[1];
    if (API.token) {
      API.me().then(() => {
        enterMenu();
        if (deepWorld) Game.join(deepWorld);
      }).catch(() => show('screen-auth'));
    } else {
      show('screen-auth');
    }
  }

  document.addEventListener('DOMContentLoaded', boot);

  return { show, toast, addChatLine, focusChat, refreshMenu };
})();
