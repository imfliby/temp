'use strict';
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

function scryptHash(password, salt) {
  return crypto.scryptSync(String(password), salt, 32).toString('hex');
}

function makeSalt() {
  return crypto.randomBytes(16).toString('hex');
}

function verifyPassword(user, password) {
  const hash = scryptHash(password, user.salt);
  const a = Buffer.from(hash, 'hex');
  const b = Buffer.from(user.passHash, 'hex');
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

function loadOrCreateSecret(dataDir) {
  const file = path.join(dataDir, 'secret.key');
  try {
    return fs.readFileSync(file, 'utf8').trim();
  } catch (e) {
    const secret = crypto.randomBytes(32).toString('hex');
    fs.mkdirSync(dataDir, { recursive: true });
    fs.writeFileSync(file, secret);
    return secret;
  }
}

function signToken(secret, username, ttlMs) {
  const exp = Date.now() + (ttlMs || 7 * 24 * 3600 * 1000);
  const payload = `${username}.${exp}`;
  const sig = crypto.createHmac('sha256', secret).update(payload).digest('hex');
  return `${payload}.${sig}`;
}

function verifyToken(secret, token) {
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  const [username, exp, sig] = parts;
  const expected = crypto.createHmac('sha256', secret).update(`${username}.${exp}`).digest('hex');
  const a = Buffer.from(sig);
  const b = Buffer.from(expected);
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return null;
  if (Number(exp) < Date.now()) return null;
  return username;
}

function newId(prefix) {
  return `${prefix}-${crypto.randomBytes(5).toString('hex')}`;
}

module.exports = { scryptHash, makeSalt, verifyPassword, loadOrCreateSecret, signToken, verifyToken, newId };
