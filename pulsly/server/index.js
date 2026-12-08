'use strict';
const http = require('http');
const fs = require('fs');
const path = require('path');
const { WebSocketServer } = require('ws');
const { DB } = require('./db');
const {
  scryptHash, makeSalt, verifyPassword, loadOrCreateSecret,
  signToken, verifyToken, newId
} = require('./util');

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon', '.apk': 'application/vnd.android.package-archive',
  '.exe': 'application/octet-stream', '.zip': 'application/zip'
};

function createPulslyServer(options = {}) {
  const port = options.port || process.env.PULSLY_PORT || 3000;
  const dataDir = options.dataDir || path.join(__dirname, 'data');
  const db = new DB(dataDir);
  const secret = loadOrCreateSecret(dataDir);

  function send(res, code, body, type) {
    const payload = type ? body : JSON.stringify(body);
    res.writeHead(code, {
      'Content-Type': type || 'application/json; charset=utf-8',
      'Cache-Control': 'no-store'
    });
    res.end(payload);
  }

  function readBody(req, limit = 2 * 1024 * 1024) {
    return new Promise((resolve, reject) => {
      let size = 0;
      const chunks = [];
      req.on('data', c => {
        size += c.length;
        if (size > limit) { reject(new Error('body too large')); req.destroy(); return; }
        chunks.push(c);
      });
      req.on('end', () => {
        try { resolve(chunks.length ? JSON.parse(Buffer.concat(chunks).toString('utf8')) : {}); }
        catch (e) { reject(new Error('invalid json')); }
      });
      req.on('error', reject);
    });
  }

  function authUser(req) {
    const header = req.headers['authorization'] || '';
    const token = header.startsWith('Bearer ') ? header.slice(7) : null;
    const name = verifyToken(secret, token);
    return name ? db.getUser(name) : null;
  }

  function publicUser(u) {
    return {
      username: u.username, coins: u.coins, avatar: u.avatar,
      inventory: u.inventory, owned: u.owned
    };
  }

  const api = {
    'POST /api/register': async (req, res, body) => {
      const name = String(body.username || '').trim();
      const pass = String(body.password || '');
      if (!/^[A-Za-z0-9_]{3,20}$/.test(name)) return send(res, 400, { error: 'Pseudo invalide (3-20, lettres/chiffres/_)' });
      if (pass.length < 4) return send(res, 400, { error: 'Mot de passe trop court (4 min)' });
      if (db.getUser(name)) return send(res, 409, { error: 'Pseudo deja pris' });
      const salt = makeSalt();
      const user = db.createUser(name, scryptHash(pass, salt), salt);
      send(res, 200, { token: signToken(secret, user.username), user: publicUser(user) });
    },
    'POST /api/login': async (req, res, body) => {
      const user = db.getUser(String(body.username || '').trim());
      if (!user || !verifyPassword(user, String(body.password || ''))) {
        return send(res, 401, { error: 'Pseudo ou mot de passe incorrect' });
      }
      send(res, 200, { token: signToken(secret, user.username), user: publicUser(user) });
    },
    'GET /api/me': async (req, res) => {
      const user = authUser(req);
      if (!user) return send(res, 401, { error: 'Non authentifie' });
      send(res, 200, { user: publicUser(user) });
    },
    'POST /api/avatar': async (req, res, body) => {
      const user = authUser(req);
      if (!user) return send(res, 401, { error: 'Non authentifie' });
      const a = user.avatar;
      for (const key of ['skin', 'shirt', 'pants', 'hatColor']) {
        if (body[key] && /^#[0-9a-fA-F]{6}$/.test(body[key])) a[key] = body[key];
      }
      if ('hat' in body) {
        if (body.hat === null) a.hat = null;
        else if (user.inventory.includes(body.hat)) a.hat = body.hat;
      }
      db.saveUser(user);
      send(res, 200, { user: publicUser(user) });
    },
    'GET /api/ugc': async (req, res) => send(res, 200, { items: db.listUgc() }),
    'POST /api/ugc': async (req, res, body) => {
      const user = authUser(req);
      if (!user) return send(res, 401, { error: 'Non authentifie' });
      const type = ['hat', 'shirt', 'pants'].includes(body.type) ? body.type : 'hat';
      const shape = ['box', 'cylinder', 'cone', 'sphere'].includes(body.shape) ? body.shape : 'box';
      const color = /^#[0-9a-fA-F]{6}$/.test(body.color || '') ? body.color : '#888888';
      const name = String(body.name || '').trim().slice(0, 40) || 'Item sans nom';
      const price = Math.max(0, Math.min(10000, Math.floor(Number(body.price) || 0)));
      const item = { id: newId('ugc'), name, type, shape, color, price, creator: user.username, created: Date.now() };
      db.createUgc(item);
      send(res, 200, { item });
    },
    'POST /api/ugc/buy': async (req, res, body) => {
      const user = authUser(req);
      if (!user) return send(res, 401, { error: 'Non authentifie' });
      const item = db.getUgc(String(body.id || ''));
      if (!item) return send(res, 404, { error: 'Item introuvable' });
      if (user.inventory.includes(item.id) || user.owned.includes(item.id)) {
        return send(res, 409, { error: 'Deja possede' });
      }
      if (item.price > user.coins) return send(res, 402, { error: 'Pas assez de Puls (monnaie)' });
      user.coins -= item.price;
      user.inventory.push(item.id);
      db.saveUser(user);
      send(res, 200, { user: publicUser(user) });
    },
    'GET /api/worlds': async (req, res) => send(res, 200, { worlds: db.listWorlds() }),
    'GET /api/worlds/:id': async (req, res, body, params) => {
      const world = db.getWorld(params.id);
      if (!world) return send(res, 404, { error: 'Monde introuvable' });
      send(res, 200, { world });
    },
    'POST /api/worlds/:id': async (req, res, body, params) => {
      const user = authUser(req);
      if (!user) return send(res, 401, { error: 'Non authentifie' });
      const existing = db.getWorld(params.id);
      if (existing && existing.owner !== user.username && existing.owner !== 'Pulsly') {
        return send(res, 403, { error: 'Ce monde ne t appartient pas' });
      }
      const world = db.saveWorld(params.id, body, user.username);
      send(res, 200, { world });
    }
  };

  function matchApi(method, pathname) {
    for (const key of Object.keys(api)) {
      const [m, pattern] = key.split(' ');
      if (m !== method) continue;
      const pParts = pattern.split('/');
      const uParts = pathname.split('/');
      if (pParts.length !== uParts.length) continue;
      const params = {};
      let ok = true;
      for (let i = 0; i < pParts.length; i++) {
        if (pParts[i].startsWith(':')) params[pParts[i].slice(1)] = decodeURIComponent(uParts[i]);
        else if (pParts[i] !== uParts[i]) { ok = false; break; }
      }
      if (ok) return { handler: api[key], params };
    }
    return null;
  }

  function serveStatic(res, rootDir, urlPath, fallback) {
    let rel = urlPath === '/' ? (fallback || '/index.html') : urlPath;
    const file = path.normalize(path.join(rootDir, rel));
    if (!file.startsWith(rootDir)) return send(res, 403, { error: 'forbidden' });
    fs.readFile(file, (err, data) => {
      if (err) {
        if (fallback && rel !== fallback) return serveStatic(res, rootDir, fallback);
        return send(res, 404, { error: 'not found' });
      }
      const ext = path.extname(file).toLowerCase();
      res.writeHead(200, { 'Content-Type': MIME[ext] || 'application/octet-stream' });
      res.end(data);
    });
  }

  const server = http.createServer(async (req, res) => {
    const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
    const pathname = url.pathname.replace(/\/+$/, '') || '/';
    const match = matchApi(req.method, pathname);
    if (match) {
      try {
        const body = (req.method === 'POST') ? await readBody(req) : {};
        await match.handler(req, res, body, match.params);
      } catch (e) {
        send(res, 400, { error: e.message || 'bad request' });
      }
      return;
    }
    if (pathname === '/health') return send(res, 200, { ok: true, name: 'Pulsly', version: '0.1.0' });
    if (pathname.startsWith('/client/')) {
      return serveStatic(res, path.join(__dirname, '..', 'client'), pathname.replace(/^\/client/, ''), '/index.html');
    }
    if (pathname.startsWith('/studio')) {
      return serveStatic(res, path.join(__dirname, '..', 'studio'), pathname.replace(/^\/studio/, '') || '/', '/index.html');
    }
    return serveStatic(res, path.join(__dirname, '..', 'client'), pathname, '/index.html');
  });

  const wss = new WebSocketServer({ server, path: '/ws' });
  const rooms = new Map();

  function roomBroadcast(roomId, obj, exceptWs) {
    const room = rooms.get(roomId);
    if (!room) return;
    const data = JSON.stringify(obj);
    for (const client of room.values()) {
      if (client !== exceptWs && client.readyState === 1) client.send(data);
    }
  }

  wss.on('connection', (ws) => {
    ws.player = null;
    ws.on('message', (raw) => {
      let msg;
      try { msg = JSON.parse(raw.toString()); } catch (e) { return; }
      if (!ws.player) {
        if (msg.type !== 'join') return;
        const name = verifyToken(secret, msg.token);
        if (!name) { ws.send(JSON.stringify({ type: 'error', message: 'token invalide' })); ws.close(); return; }
        const user = db.getUser(name);
        const roomId = String(msg.world || 'baseplate').slice(0, 60);
        if (!rooms.has(roomId)) rooms.set(roomId, new Map());
        ws.player = {
          id: newId('p'), name: user.username,
          avatar: user.avatar, world: roomId,
          lastState: 0
        };
        rooms.get(roomId).set(ws.player.id, ws);
        const others = [];
        for (const client of rooms.get(roomId).values()) {
          if (client !== ws) others.push({ id: client.player.id, name: client.player.name, avatar: client.player.avatar });
        }
        ws.send(JSON.stringify({ type: 'welcome', id: ws.player.id, world: roomId, players: others }));
        roomBroadcast(roomId, { type: 'join', player: { id: ws.player.id, name: ws.player.name, avatar: ws.player.avatar } }, ws);
        return;
      }
      const p = ws.player;
      if (msg.type === 'state') {
        const now = Date.now();
        if (now - p.lastState < 50) return;
        p.lastState = now;
        roomBroadcast(p.world, {
          type: 'state', id: p.id,
          p: [Number(msg.p[0]) || 0, Number(msg.p[1]) || 0, Number(msg.p[2]) || 0],
          ry: Number(msg.ry) || 0,
          m: msg.m ? 1 : 0
        }, ws);
      } else if (msg.type === 'chat') {
        const text = String(msg.text || '').slice(0, 200);
        if (!text.trim()) return;
        roomBroadcast(p.world, { type: 'chat', from: p.name, text });
      }
    });
    ws.on('close', () => {
      if (!ws.player) return;
      const room = rooms.get(ws.player.world);
      if (room) {
        room.delete(ws.player.id);
        if (room.size === 0) rooms.delete(ws.player.world);
      }
      roomBroadcast(ws.player.world, { type: 'leave', id: ws.player.id });
    });
  });

  return { server, db, wss, rooms, port };
}

module.exports = { createPulslyServer };

if (require.main === module) {
  const { server, port } = createPulslyServer();
  server.listen(port, () => {
    console.log(`[Pulsly] Serveur en ligne sur http://localhost:${port}`);
    console.log(`[Pulsly] Studio (PC) : http://localhost:${port}/studio`);
  });
}
