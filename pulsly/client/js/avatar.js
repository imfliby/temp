'use strict';

const AVATAR_HAT_SHAPES = {
  box: (c) => new THREE.Mesh(new THREE.BoxGeometry(1.5, 0.5, 1.5), new THREE.MeshLambertMaterial({ color: c })),
  cylinder: (c) => new THREE.Mesh(new THREE.CylinderGeometry(0.9, 0.9, 0.45, 20), new THREE.MeshLambertMaterial({ color: c })),
  cone: (c) => new THREE.Mesh(new THREE.ConeGeometry(0.85, 1.1, 20), new THREE.MeshLambertMaterial({ color: c })),
  sphere: (c) => new THREE.Mesh(new THREE.SphereGeometry(0.8, 18, 14), new THREE.MeshLambertMaterial({ color: c }))
};

function makeFaceTexture() {
  const cv = document.createElement('canvas');
  cv.width = 128; cv.height = 128;
  const g = cv.getContext('2d');
  g.fillStyle = '#00000000';
  g.clearRect(0, 0, 128, 128);
  g.fillStyle = '#1c1c1c';
  g.beginPath(); g.arc(44, 52, 9, 0, Math.PI * 2); g.fill();
  g.beginPath(); g.arc(84, 52, 9, 0, Math.PI * 2); g.fill();
  g.lineWidth = 7; g.strokeStyle = '#1c1c1c'; g.lineCap = 'round';
  g.beginPath(); g.arc(64, 74, 20, 0.25 * Math.PI, 0.75 * Math.PI); g.stroke();
  const tex = new THREE.CanvasTexture(cv);
  return tex;
}

function buildAvatar(cfg, opts = {}) {
  const group = new THREE.Group();
  const skin = new THREE.MeshLambertMaterial({ color: cfg.skin || '#f5c542' });
  const shirt = new THREE.MeshLambertMaterial({ color: cfg.shirt || '#3498db' });
  const pants = new THREE.MeshLambertMaterial({ color: cfg.pants || '#2c3e50' });

  const torso = new THREE.Mesh(new THREE.BoxGeometry(2, 2, 1), shirt);
  torso.position.y = 2.4;
  group.add(torso);

  const head = new THREE.Mesh(new THREE.BoxGeometry(1.4, 1.4, 1.4), skin);
  head.position.y = 4.2;
  const faceMat = new THREE.MeshBasicMaterial({ map: makeFaceTexture(), transparent: true });
  const facePlane = new THREE.Mesh(new THREE.PlaneGeometry(1.1, 1.1), faceMat);
  facePlane.position.z = 0.71;
  head.add(facePlane);
  group.add(head);

  function limb(mat, w, h, d, x, y) {
    const pivot = new THREE.Group();
    pivot.position.set(x, y, 0);
    const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat);
    mesh.position.y = -h / 2;
    pivot.add(mesh);
    group.add(pivot);
    return pivot;
  }
  const armL = limb(shirt, 0.8, 2, 0.8, -1.42, 3.35);
  const armR = limb(shirt, 0.8, 2, 0.8, 1.42, 3.35);
  const legL = limb(pants, 0.9, 1.9, 0.9, -0.55, 1.45);
  const legR = limb(pants, 0.9, 1.9, 0.9, 0.55, 1.45);

  let hat = null;
  function applyHat(hatItem) {
    if (hat) { group.remove(hat); hat = null; }
    if (!hatItem) return;
    const maker = AVATAR_HAT_SHAPES[hatItem.shape] || AVATAR_HAT_SHAPES.box;
    hat = maker(hatItem.color || (cfg.hatColor || '#e74c3c'));
    hat.position.y = hatItem.shape === 'cone' ? 5.4 : 5.25;
    group.add(hat);
  }
  if (cfg._hatItem) applyHat(cfg._hatItem);
  else if (cfg.hatColor) applyHat({ shape: 'cylinder', color: cfg.hatColor });

  function animate(t, moving) {
    const swing = moving ? Math.sin(t * 10) * 0.7 : Math.sin(t * 2) * 0.05;
    armL.rotation.x = swing;
    armR.rotation.x = -swing;
    legL.rotation.x = -swing;
    legR.rotation.x = swing;
  }

  group.userData = { parts: { head, torso, armL, armR, legL, legR }, animate, applyHat, cfg };
  return group;
}

function makeNametag(name) {
  const cv = document.createElement('canvas');
  cv.width = 256; cv.height = 64;
  const g = cv.getContext('2d');
  g.fillStyle = 'rgba(10, 8, 24, 0.65)';
  g.beginPath();
  const r = 14;
  g.roundRect ? g.roundRect(4, 4, 248, 56, r) : g.rect(4, 4, 248, 56);
  g.fill();
  g.fillStyle = '#fff';
  g.font = 'bold 30px Arial';
  g.textAlign = 'center';
  g.textBaseline = 'middle';
  g.fillText(String(name).slice(0, 16), 128, 34);
  const tex = new THREE.CanvasTexture(cv);
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({ map: tex, transparent: true, depthWrite: false }));
  sprite.scale.set(4, 1, 1);
  sprite.position.y = 5.9;
  return sprite;
}
