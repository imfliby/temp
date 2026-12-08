'use strict';
const fs = require('fs');
const path = require('path');

const DEFAULT_WORLD = {
  id: 'baseplate',
  name: 'Baseplate',
  owner: 'Pulsly',
  spawn: { x: 0, y: 6, z: 0 },
  blocks: [
    { x: 0, y: -1, z: 0, sx: 100, sy: 2, sz: 100, color: '#7ec850' },
    { x: 0, y: 0.5, z: -14, sx: 8, sy: 5, sz: 2, color: '#e74c3c' },
    { x: 10, y: 1.5, z: -8, sx: 4, sy: 7, sz: 4, color: '#3498db' },
    { x: -12, y: 2.5, z: -6, sx: 6, sy: 9, sz: 6, color: '#f39c12' }
  ],
  updated: Date.now()
};

const DEFAULT_UGC = [
  { id: 'hat-classic', name: 'Casquette classique', type: 'hat', creator: 'Pulsly',
    shape: 'cylinder', color: '#e74c3c', price: 0, created: Date.now() },
  { id: 'hat-crown', name: 'Couronne Pulsly', type: 'hat', creator: 'Pulsly',
    shape: 'cone', color: '#f1c40f', price: 50, created: Date.now() }
];

class DB {
  constructor(dataDir) {
    this.dataDir = dataDir;
    this.file = path.join(dataDir, 'db.json');
    this.data = { users: {}, ugc: DEFAULT_UGC.slice(), worlds: [DEFAULT_WORLD] };
    this.load();
    if (!fs.existsSync(this.file)) this.save();
  }

  load() {
    try {
      if (fs.existsSync(this.file)) {
        this.data = JSON.parse(fs.readFileSync(this.file, 'utf8'));
      }
    } catch (e) {
      console.error('[pulsly] DB load failed, starting fresh:', e.message);
    }
  }

  save() {
    fs.mkdirSync(this.dataDir, { recursive: true });
    const tmp = this.file + '.tmp';
    fs.writeFileSync(tmp, JSON.stringify(this.data));
    fs.renameSync(tmp, this.file);
  }

  getUser(name) {
    return this.data.users[String(name || '').toLowerCase()] || null;
  }

  createUser(name, hash, salt) {
    const user = {
      username: name,
      passHash: hash,
      salt,
      coins: 100,
      created: Date.now(),
      avatar: {
        skin: '#f5c542', shirt: '#3498db', pants: '#2c3e50',
        hat: null, hatColor: '#e74c3c'
      },
      inventory: ['hat-classic'],
      owned: []
    };
    this.data.users[name.toLowerCase()] = user;
    this.save();
    return user;
  }

  saveUser(user) {
    this.data.users[user.username.toLowerCase()] = user;
    this.save();
  }

  getWorld(id) {
    return this.data.worlds.find(w => w.id === id) || null;
  }

  listWorlds() {
    return this.data.worlds.map(w => ({
      id: w.id, name: w.name, owner: w.owner, blocks: w.blocks.length, updated: w.updated
    }));
  }

  saveWorld(id, patch, actor) {
    let world = this.getWorld(id);
    if (!world) {
      world = { id, name: id, owner: actor, spawn: { x: 0, y: 6, z: 0 }, blocks: [], updated: Date.now() };
      this.data.worlds.push(world);
    }
    if (patch.name) world.name = String(patch.name).slice(0, 60);
    if (Array.isArray(patch.blocks)) world.blocks = patch.blocks.slice(0, 5000);
    if (patch.spawn) world.spawn = patch.spawn;
    world.updated = Date.now();
    this.save();
    return world;
  }

  listUgc() { return this.data.ugc; }

  getUgc(id) { return this.data.ugc.find(i => i.id === id) || null; }

  createUgc(item) {
    this.data.ugc.push(item);
    this.save();
    return item;
  }
}

module.exports = { DB };
