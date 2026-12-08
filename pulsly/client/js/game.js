'use strict';

const Game = (() => {
  let renderer, scene, camera, clock;
  let local = null;
  let remotes = new Map();
  let colliders = [];
  let worldBlocksGroup = null;
  let socket = null;
  let currentWorld = null;
  let running = false;
  let camYaw = 0, camPitch = 0.35, camDist = 14;
  let lastSend = 0;
  const keys = {};
  const touch = { active: false, dx: 0, dz: 0, jump: false };
  let camDrag = null;

  const GRAVITY = -32, JUMP_V = 13, WALK = 9, SPRINT = 13.5;
  const P_W = 0.9, P_H = 4.6;

  function isTouch() {
    return ('ontouchstart' in window) || (navigator.maxTouchPoints > 0 && /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent));
  }

  function initCanvas() {
    const canvas = document.getElementById('game-canvas');
    renderer = new THREE.WebGLRenderer({ canvas, antialias: true });
    renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
    scene = new THREE.Scene();
    scene.background = new THREE.Color('#87ceeb');
    scene.fog = new THREE.Fog('#87ceeb', 90, 260);
    camera = new THREE.PerspectiveCamera(70, 1, 0.1, 600);
    clock = new THREE.Clock();

    const hemi = new THREE.HemisphereLight('#ffffff', '#667788', 0.9);
    scene.add(hemi);
    const sun = new THREE.DirectionalLight('#fff8e0', 0.9);
    sun.position.set(40, 80, 30);
    scene.add(sun);

    resize();
    window.addEventListener('resize', resize);
    return canvas;
  }

  function resize() {
    if (!renderer) return;
    const w = innerWidth, h = innerHeight;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  }

  function buildWorld(world) {
    if (worldBlocksGroup) scene.remove(worldBlocksGroup);
    worldBlocksGroup = new THREE.Group();
    colliders = [];
    const blocks = (world && world.blocks && world.blocks.length) ? world.blocks : [
      { x: 0, y: -1, z: 0, sx: 100, sy: 2, sz: 100, color: '#7ec850' }
    ];
    const materials = {};
    for (const b of blocks) {
      if (!materials[b.color]) materials[b.color] = new THREE.MeshLambertMaterial({ color: b.color });
      const mesh = new THREE.Mesh(new THREE.BoxGeometry(b.sx, b.sy, b.sz), materials[b.color]);
      mesh.position.set(b.x, b.y, b.z);
      worldBlocksGroup.add(mesh);
      colliders.push({
        minX: b.x - b.sx / 2, maxX: b.x + b.sx / 2,
        minY: b.y - b.sy / 2, maxY: b.y + b.sy / 2,
        minZ: b.z - b.sz / 2, maxZ: b.z + b.sz / 2
      });
    }
    scene.add(worldBlocksGroup);
  }

  function collides(px, py, pz) {
    for (const c of colliders) {
      if (px + P_W > c.minX && px - P_W < c.maxX &&
          py + P_H > c.minY && py < c.maxY &&
          pz + P_W > c.minZ && pz - P_W < c.maxZ) return c;
    }
    return null;
  }

  function spawnLocal(world) {
    if (local) { scene.remove(local.group); }
    const cfg = Object.assign({}, API.user.avatar);
    const hatItem = cfg.hat ? GameCatalog.get(cfg.hat) : null;
    if (hatItem) cfg._hatItem = { shape: hatItem.shape, color: hatItem.color };
    const group = buildAvatar(cfg);
    group.add(makeNametag(API.user.username));
    const s = world.spawn || { x: 0, y: 6, z: 0 };
    local = { group, vel: new THREE.Vector3(), pos: new THREE.Vector3(s.x, s.y, s.z), yaw: 0, onGround: false, moving: false };
    group.position.copy(local.pos);
    scene.add(group);
    camYaw = 0;
  }

  function addRemote(info) {
    if (remotes.has(info.id)) return;
    const cfg = Object.assign({}, info.avatar);
    const group = buildAvatar(cfg);
    group.add(makeNametag(info.name));
    group.position.set(0, 6, 0);
    scene.add(group);
    remotes.set(info.id, {
      group, name: info.name,
      target: new THREE.Vector3(0, 6, 0), ry: 0, moving: false,
      lastAnim: 0, group2: null
    });
    updatePlayerCount();
  }

  function removeRemote(id) {
    const r = remotes.get(id);
    if (r) { scene.remove(r.group); remotes.delete(id); updatePlayerCount(); }
  }

  function updatePlayerCount() {
    document.getElementById('hud-players').textContent = '👥 ' + (remotes.size + 1);
  }

  function connectWS(worldId, onReady) {
    disconnectWS();
    const base = (API.base || location.origin).replace(/^http/, 'ws');
    socket = new WebSocket(base + '/ws');
    socket.onopen = () => {
      socket.send(JSON.stringify({ type: 'join', token: API.token, world: worldId }));
    };
    socket.onmessage = (ev) => {
      let msg; try { msg = JSON.parse(ev.data); } catch (e) { return; }
      if (msg.type === 'welcome') {
        msg.players.forEach(addRemote);
        onReady && onReady();
      } else if (msg.type === 'join') addRemote(msg.player);
      else if (msg.type === 'leave') removeRemote(msg.id);
      else if (msg.type === 'state') {
        const r = remotes.get(msg.id);
        if (r) {
          r.target.set(msg.p[0], msg.p[1], msg.p[2]);
          r.ry = msg.ry;
          r.moving = !!msg.m;
        }
      } else if (msg.type === 'chat') {
        UI.addChatLine(msg.from, msg.text);
      } else if (msg.type === 'error') {
        UI.toast(msg.message || 'Erreur réseau');
      }
    };
    socket.onclose = () => { if (running) UI.toast('Déconnecté du serveur'); };
  }

  function disconnectWS() {
    if (socket) { try { socket.close(); } catch (e) {} socket = null; }
    for (const id of Array.from(remotes.keys())) removeRemote(id);
  }

  function physicsStep(dt) {
    if (!local) return;
    let ix = 0, iz = 0;
    if (keys['w'] || keys['arrowup']) iz -= 1;
    if (keys['s'] || keys['arrowdown']) iz += 1;
    if (keys['a'] || keys['arrowleft']) ix -= 1;
    if (keys['d'] || keys['arrowright']) ix += 1;
    if (touch.active) { ix += touch.dx; iz += touch.dz; }
    const len = Math.hypot(ix, iz);
    if (len > 1) { ix /= len; iz /= len; }

    const sprint = keys['shift'] ? SPRINT : WALK;
    const speed = sprint * Math.min(len, 1);
    const sin = Math.sin(camYaw), cos = Math.cos(camYaw);
    const vx = (ix * cos - iz * sin) * speed;
    const vz = (ix * sin + iz * cos) * speed;

    if (len > 0.01) local.yaw = Math.atan2(ix * cos - iz * sin, iz * cos + ix * sin) + Math.PI;
    if ((keys[' '] || touch.jump) && local.onGround) {
      local.vel.y = JUMP_V;
      local.onGround = false;
    }
    touch.jump = false;
    local.vel.y += GRAVITY * dt;

    const p = local.pos;
    let nx = p.x + vx * dt;
    if (!collides(nx, p.y, p.z)) p.x = nx;
    let nz = p.z + vz * dt;
    if (!collides(p.x, p.y, nz)) p.z = nz;
    let ny = p.y + local.vel.y * dt;
    if (!collides(p.x, ny, p.z)) {
      p.y = ny;
      local.onGround = false;
    } else {
      if (local.vel.y < 0) local.onGround = true;
      local.vel.y = 0;
    }
    if (p.y < -60) { p.set(0, 20, 0); local.vel.set(0, 0, 0); }
    local.moving = len > 0.01;
  }

  function updateVisuals(dt, t) {
    if (local) {
      local.group.position.copy(local.pos);
      local.group.rotation.y += (local.yaw - local.group.rotation.y) * Math.min(1, dt * 12);
      local.group.userData.animate(t, local.moving);
      const camX = local.pos.x + Math.sin(camYaw) * Math.cos(camPitch) * camDist;
      const camZ = local.pos.z + Math.cos(camYaw) * Math.cos(camPitch) * camDist;
      const camY = local.pos.y + 4 + Math.sin(camPitch) * camDist;
      camera.position.lerp(new THREE.Vector3(camX, camY, camZ), Math.min(1, dt * 10));
      camera.lookAt(local.pos.x, local.pos.y + 3.5, local.pos.z);
    }
    for (const r of remotes.values()) {
      r.group.position.lerp(r.target, Math.min(1, dt * 12));
      r.group.rotation.y += (r.ry - r.group.rotation.y) * Math.min(1, dt * 12);
      r.group.userData.animate(t, r.moving);
    }
  }

  function sendState() {
    if (!socket || socket.readyState !== 1 || !local) return;
    socket.send(JSON.stringify({
      type: 'state',
      p: [+local.pos.x.toFixed(2), +local.pos.y.toFixed(2), +local.pos.z.toFixed(2)],
      ry: +local.group.rotation.y.toFixed(2),
      m: local.moving
    }));
  }

  function loop() {
    if (!running) return;
    requestAnimationFrame(loop);
    const dt = Math.min(clock.getDelta(), 0.05);
    const t = clock.elapsedTime;
    physicsStep(dt);
    updateVisuals(dt, t);
    const now = performance.now();
    if (now - lastSend > 100) { lastSend = now; sendState(); }
    renderer.render(scene, camera);
  }

  function bindInput(canvas) {
    window.addEventListener('keydown', (e) => {
      const k = e.key.toLowerCase();
      keys[k] = true;
      if (document.getElementById('screen-game').classList.contains('active') && k === 'enter') {
        UI.focusChat();
      }
      if ([' ', 'arrowup', 'arrowdown', 'arrowleft', 'arrowright'].includes(k)) e.preventDefault();
    });
    window.addEventListener('keyup', (e) => { keys[e.key.toLowerCase()] = false; });

    canvas.addEventListener('pointerdown', (e) => {
      if (e.target.closest('.joystick') || e.target.closest('.jump-btn')) return;
      camDrag = { x: e.clientX, y: e.clientY };
      canvas.setPointerCapture(e.pointerId);
    });
    canvas.addEventListener('pointermove', (e) => {
      if (!camDrag) return;
      camYaw -= (e.clientX - camDrag.x) * 0.006;
      camPitch = Math.max(-0.2, Math.min(1.2, camPitch + (e.clientY - camDrag.y) * 0.004));
      camDrag = { x: e.clientX, y: e.clientY };
    });
    canvas.addEventListener('pointerup', () => { camDrag = null; });
    canvas.addEventListener('wheel', (e) => {
      camDist = Math.max(6, Math.min(40, camDist + e.deltaY * 0.02));
      e.preventDefault();
    }, { passive: false });

    const joy = document.getElementById('joystick');
    const knob = document.getElementById('joystick-knob');
    let joyId = null, joyCenter = null;
    joy.addEventListener('pointerdown', (e) => {
      joyId = e.pointerId;
      joyCenter = joy.getBoundingClientRect();
      joyCenter = { x: joyCenter.left + joyCenter.width / 2, y: joyCenter.top + joyCenter.height / 2 };
      touch.active = true;
      joy.setPointerCapture(e.pointerId);
    });
    joy.addEventListener('pointermove', (e) => {
      if (e.pointerId !== joyId || !joyCenter) return;
      let dx = (e.clientX - joyCenter.x) / 50, dy = (e.clientY - joyCenter.y) / 50;
      const l = Math.hypot(dx, dy);
      if (l > 1) { dx /= l; dy /= l; }
      touch.dx = dx; touch.dz = dy;
      knob.style.left = (35 + dx * 35) + 'px';
      knob.style.top = (35 + dy * 35) + 'px';
    });
    const joyEnd = (e) => {
      if (e.pointerId !== joyId) return;
      joyId = null; touch.active = false; touch.dx = 0; touch.dz = 0;
      knob.style.left = '35px'; knob.style.top = '35px';
    };
    joy.addEventListener('pointerup', joyEnd);
    joy.addEventListener('pointercancel', joyEnd);

    const jumpBtn = document.getElementById('btn-jump');
    jumpBtn.addEventListener('pointerdown', (e) => { touch.jump = true; e.preventDefault(); });

    if (isTouch()) document.getElementById('touch-controls').classList.remove('hidden');
  }

  async function join(worldId) {
    UI.show('screen-game');
    document.getElementById('game-loading').classList.remove('hidden');
    document.getElementById('chat-log').innerHTML = '';
    try {
      currentWorld = await API.world(worldId);
    } catch (e) {
      UI.toast('Monde introuvable');
      UI.show('screen-menu');
      return;
    }
    if (!renderer) {
      const canvas = initCanvas();
      bindInput(canvas);
    }
    buildWorld(currentWorld);
    spawnLocal(currentWorld);
    connectWS(worldId, () => {
      document.getElementById('game-loading').classList.add('hidden');
      UI.addChatLine('Pulsly', 'Bienvenue dans "' + (currentWorld.name || worldId) + '" !');
    });
    running = true;
    clock.start();
    loop();
  }

  function sendChat(text) {
    if (socket && socket.readyState === 1) {
      socket.send(JSON.stringify({ type: 'chat', text }));
    }
  }

  function leave() {
    running = false;
    disconnectWS();
    UI.show('screen-menu');
    UI.refreshMenu();
  }

  return { join, leave, sendChat, isTouch };
})();
