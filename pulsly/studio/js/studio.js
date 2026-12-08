'use strict';

(function () {
  const $ = (id) => document.getElementById(id);

  const isPC = !(/Android|iPhone|iPad|Mobile/i.test(navigator.userAgent)) &&
    !(navigator.maxTouchPoints > 0 && matchMedia('(pointer: coarse)').matches);

  if (!isPC) {
    $('pc-block').classList.remove('hidden');
    return;
  }

  /* ---------- AUTH ---------- */
  const token = localStorage.getItem('pulsly.token');
  API.token = token;
  API.base = localStorage.getItem('pulsly.server') || '';

  $('lg-submit').onclick = async () => {
    try {
      const u = await API.login($('lg-user').value.trim(), $('lg-pass').value);
      localStorage.setItem('pulsly.server', API.base);
      start(u);
    } catch (e) {
      $('lg-error').textContent = e.message + ' — vérifie aussi l\'adresse du serveur (ouvre Studio depuis le jeu).';
    }
  };

  /* ---------- EDITOR STATE ---------- */
  let scene, camera, renderer, raycaster, groundPlane;
  let blocks = [];
  let meshes = [];
  let spawnMarker = null;
  let currentWorld = null;
  let tool = 'place';
  let blockColor = '#e74c3c';
  const PALETTE = ['#e74c3c', '#e67e22', '#f1c40f', '#7ec850', '#2ecc71', '#3498db', '#7b5cff', '#ec5cd8', '#95a5a6', '#ffffff', '#34495e', '#7a5230'];
  let cam = { yaw: 0.7, pitch: 0.5, dist: 40, target: new THREE.Vector3(0, 0, 0) };
  let drag = null;
  const worldLib = { baseplate: null };

  function start(user) {
    $('studio-login').classList.add('hidden');
    $('studio-app').classList.remove('hidden');
    initScene();
    bindToolbar();
    bindCanvas();
    loadWorldList();
    animate();
  }

  function initScene() {
    const canvas = $('editor-canvas');
    renderer = new THREE.WebGLRenderer({ canvas, antialias: true });
    renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
    scene = new THREE.Scene();
    scene.background = new THREE.Color('#87ceeb');
    scene.fog = new THREE.Fog('#87ceeb', 150, 500);
    camera = new THREE.PerspectiveCamera(60, 1, 0.1, 1000);
    raycaster = new THREE.Raycaster();
    groundPlane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0);

    scene.add(new THREE.HemisphereLight('#ffffff', '#667788', 0.9));
    const sun = new THREE.DirectionalLight('#fff8e0', 0.9);
    sun.position.set(50, 90, 40);
    scene.add(sun);

    const grid = new THREE.GridHelper(200, 100, 0x3a3a5a, 0x2a2a44);
    scene.add(grid);

    const box = new THREE.Mesh(
      new THREE.BoxGeometry(1, 1.6, 0.6),
      new THREE.MeshBasicMaterial({ color: '#4ade80', transparent: true, opacity: 0.9 })
    );
    box.position.y = 0.8;
    spawnMarker = new THREE.Group();
    spawnMarker.add(box);
    const flag = new THREE.Mesh(
      new THREE.PlaneGeometry(1.2, 0.8),
      new THREE.MeshBasicMaterial({ color: '#4ade80', side: THREE.DoubleSide })
    );
    flag.position.set(0.6, 1.9, 0);
    spawnMarker.add(flag);
    scene.add(spawnMarker);

    resize();
    window.addEventListener('resize', resize);
  }

  function resize() {
    const w = innerWidth, h = innerHeight - 96;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
  }

  function rebuildMeshes() {
    for (const m of meshes) scene.remove(m);
    meshes = [];
    const mats = {};
    for (const b of blocks) {
      if (!mats[b.color]) mats[b.color] = new THREE.MeshLambertMaterial({ color: b.color });
      const mesh = new THREE.Mesh(new THREE.BoxGeometry(b.sx, b.sy, b.sz), mats[b.color]);
      mesh.position.set(b.x, b.y, b.z);
      mesh.userData.block = b;
      scene.add(mesh);
      meshes.push(mesh);
    }
    $('save-status').textContent = blocks.length + ' blocs (non enregistré)';
  }

  function updateSpawnMarker() {
    if (currentWorld && currentWorld.spawn) {
      spawnMarker.position.set(currentWorld.spawn.x, currentWorld.spawn.y - 0.1, currentWorld.spawn.z);
    }
  }

  async function loadWorldList() {
    const worlds = await API.worlds();
    const sel = $('world-select');
    sel.innerHTML = '';
    for (const w of worlds) {
      const opt = document.createElement('option');
      opt.value = w.id;
      opt.textContent = w.name + ' (' + w.owner + ')';
      sel.appendChild(opt);
    }
    if (worlds.length) loadWorld(worlds[0].id);
  }

  async function loadWorld(id) {
    currentWorld = await API.world(id);
    blocks = currentWorld.blocks.map(b => Object.assign({}, b));
    rebuildMeshes();
    updateSpawnMarker();
    $('save-status').textContent = blocks.length + ' blocs';
  }

  function pickBlock(ev) {
    const rect = renderer.domElement.getBoundingClientRect();
    const ndc = new THREE.Vector2(
      ((ev.clientX - rect.left) / rect.width) * 2 - 1,
      -((ev.clientY - rect.top) / rect.height) * 2 + 1
    );
    raycaster.setFromCamera(ndc, camera);
    const hits = raycaster.intersectObjects(meshes);
    return hits.length ? hits[0] : null;
  }

  function groundPoint(ev) {
    const rect = renderer.domElement.getBoundingClientRect();
    const ndc = new THREE.Vector2(
      ((ev.clientX - rect.left) / rect.width) * 2 - 1,
      -((ev.clientY - rect.top) / rect.height) * 2 + 1
    );
    raycaster.setFromCamera(ndc, camera);
    const p = new THREE.Vector3();
    return raycaster.ray.intersectPlane(groundPlane, p) ? p : null;
  }

  function onClick(ev) {
    if (ev.button !== 0) return;
    if (tool === 'spawn') {
      const hit = pickBlock(ev);
      let p;
      if (hit) {
        p = hit.point.clone().add(new THREE.Vector3(0, 0.1, 0));
      } else {
        p = groundPoint(ev);
        if (!p) return;
        p.y = 0.1;
      }
      currentWorld.spawn = { x: +p.x.toFixed(2), y: +(p.y + 0.5).toFixed(2), z: +p.z.toFixed(2) };
      updateSpawnMarker();
      $('save-status').textContent = 'Spawn déplacé (non enregistré)';
      return;
    }
    const hit = pickBlock(ev);
    if (tool === 'delete') {
      if (!hit) return;
      blocks = blocks.filter(b => b !== hit.object.userData.block);
      rebuildMeshes();
      return;
    }
    const size = Number($('block-size').value);
    let pos;
    if (hit) {
      const n = hit.face.normal.clone().transformDirection(hit.object.matrixWorld);
      const b = hit.object.userData.block;
      pos = new THREE.Vector3(
        b.x + n.x * (b.sx / 2 + size / 2),
        b.y + n.y * (b.sy / 2 + size / 2),
        b.z + n.z * (b.sz / 2 + size / 2)
      );
    } else {
      const g = groundPoint(ev);
      if (!g) return;
      pos = new THREE.Vector3(g.x, size / 2, g.z);
    }
    blocks.push({
      x: +pos.x.toFixed(2), y: +pos.y.toFixed(2), z: +pos.z.toFixed(2),
      sx: size, sy: size, sz: size, color: blockColor
    });
    rebuildMeshes();
  }

  function bindCanvas() {
    const el = renderer.domElement;
    el.addEventListener('contextmenu', (e) => e.preventDefault());
    el.addEventListener('pointerdown', (e) => {
      if (e.button === 2) {
        drag = { mode: e.shiftKey ? 'pan' : 'orbit', x: e.clientX, y: e.clientY };
        el.setPointerCapture(e.pointerId);
      } else if (e.button === 0) {
        onClick(e);
      }
    });
    el.addEventListener('pointermove', (e) => {
      if (!drag) return;
      const dx = e.clientX - drag.x, dy = e.clientY - drag.y;
      drag.x = e.clientX; drag.y = e.clientY;
      if (drag.mode === 'orbit') {
        cam.yaw -= dx * 0.006;
        cam.pitch = Math.max(0.05, Math.min(1.45, cam.pitch + dy * 0.005));
      } else {
        const right = new THREE.Vector3(Math.cos(cam.yaw), 0, -Math.sin(cam.yaw));
        const fwd = new THREE.Vector3(Math.sin(cam.yaw), 0, Math.cos(cam.yaw));
        cam.target.addScaledVector(right, -dx * cam.dist * 0.0015);
        cam.target.addScaledVector(fwd, dy * cam.dist * 0.0015);
      }
    });
    el.addEventListener('pointerup', () => { drag = null; });
    el.addEventListener('wheel', (e) => {
      cam.dist = Math.max(6, Math.min(220, cam.dist * (1 + e.deltaY * 0.001)));
      e.preventDefault();
    }, { passive: false });
  }

  function bindToolbar() {
    const palette = $('palette');
    for (const c of PALETTE) {
      const sw = document.createElement('div');
      sw.className = 'swatch' + (c === blockColor ? ' active' : '');
      sw.style.background = c;
      sw.onclick = () => {
        blockColor = c;
        palette.querySelectorAll('.swatch').forEach(s => s.classList.remove('active'));
        sw.classList.add('active');
        setTool('place');
      };
      palette.appendChild(sw);
    }
    function setTool(t) {
      tool = t;
      for (const id of ['tool-place', 'tool-delete', 'tool-spawn']) {
        $(id).classList.toggle('active', $(id).id === 'tool-' + t);
      }
    }
    window._setTool = setTool;
    $('tool-place').onclick = () => setTool('place');
    $('tool-delete').onclick = () => setTool('delete');
    $('tool-spawn').onclick = () => setTool('spawn');
    $('world-select').onchange = () => loadWorld($('world-select').value);
    $('btn-new-world').onclick = async () => {
      const name = prompt('Nom du nouveau monde :');
      if (!name) return;
      const id = 'world-' + Math.random().toString(36).slice(2, 8);
      await API.saveWorld(id, { name, blocks: [
        { x: 0, y: -1, z: 0, sx: 100, sy: 2, sz: 100, color: '#7ec850' }
      ], spawn: { x: 0, y: 3, z: 0 } });
      await loadWorldList();
      $('world-select').value = id;
      await loadWorld(id);
    };
    $('btn-save').onclick = async () => {
      try {
        await API.saveWorld(currentWorld.id, {
          name: currentWorld.name,
          blocks,
          spawn: currentWorld.spawn
        });
        $('save-status').textContent = '✔ Enregistré (' + blocks.length + ' blocs)';
      } catch (e) {
        $('save-status').textContent = 'Erreur : ' + e.message;
      }
    };
    $('btn-play').onclick = () => {
      const base = (API.base || location.origin).replace(/\/+$/, '');
      window.open(base + '/#world=' + encodeURIComponent(currentWorld.id), '_blank');
    };
    $('btn-ugc').onclick = () => $('ugc-modal').classList.remove('hidden');
    $('ugc-cancel').onclick = () => $('ugc-modal').classList.add('hidden');
    $('ugc-submit').onclick = async () => {
      try {
        await API.createUgc({
          name: $('ugc-name').value,
          type: $('ugc-type').value,
          shape: $('ugc-shape').value,
          color: $('ugc-color').value,
          price: Number($('ugc-price').value)
        });
        $('ugc-modal').classList.add('hidden');
        $('ugc-name').value = '';
        $('save-status').textContent = '✔ Item UGC publié !';
      } catch (e) {
        $('ugc-error').textContent = e.message;
      }
    };
    window.addEventListener('keydown', (e) => {
      if (e.target.tagName === 'INPUT' || e.target.tagName === 'SELECT') return;
      const k = e.key.toLowerCase();
      if (k === 'b') setTool('place');
      if (k === 'x') setTool('delete');
      if (k === 's') setTool('spawn');
      if (e.ctrlKey && k === 's') { e.preventDefault(); $('btn-save').click(); }
    });
  }

  function animate() {
    requestAnimationFrame(animate);
    if (!$('studio-app') || $('studio-app').classList.contains('hidden')) return;
    const cp = Math.cos(cam.pitch), sp = Math.sin(cam.pitch);
    camera.position.set(
      cam.target.x + Math.sin(cam.yaw) * cp * cam.dist,
      cam.target.y + sp * cam.dist,
      cam.target.z + Math.cos(cam.yaw) * cp * cam.dist
    );
    camera.lookAt(cam.target);
    renderer.render(scene, camera);
  }

  /* boot */
  if (API.token) {
    API.me().then(start).catch(() => $('studio-login').classList.remove('hidden'));
  } else {
    $('studio-login').classList.remove('hidden');
  }
})();
