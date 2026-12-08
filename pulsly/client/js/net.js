'use strict';
const API = {
  base: localStorage.getItem('pulsly.server') || '',
  token: localStorage.getItem('pulsly.token') || null,
  user: null,

  url(path) { return (this.base || location.origin).replace(/\/+$/, '') + path; },

  async req(path, method = 'GET', body) {
    const res = await fetch(this.url(path), {
      method,
      headers: Object.assign(
        { 'Content-Type': 'application/json' },
        this.token ? { Authorization: 'Bearer ' + this.token } : {}
      ),
      body: body ? JSON.stringify(body) : undefined
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.error || 'Erreur ' + res.status);
    return data;
  },

  async register(username, password) {
    const d = await this.req('/api/register', 'POST', { username, password });
    this.token = d.token; this.user = d.user;
    localStorage.setItem('pulsly.token', d.token);
    return d.user;
  },
  async login(username, password) {
    const d = await this.req('/api/login', 'POST', { username, password });
    this.token = d.token; this.user = d.user;
    localStorage.setItem('pulsly.token', d.token);
    return d.user;
  },
  async me() {
    const d = await this.req('/api/me');
    this.user = d.user;
    return d.user;
  },
  logout() {
    this.token = null; this.user = null;
    localStorage.removeItem('pulsly.token');
  },

  async updateAvatar(patch) {
    const d = await this.req('/api/avatar', 'POST', patch);
    this.user = d.user;
    return d.user;
  },
  async worlds() { return (await this.req('/api/worlds')).worlds; },
  async world(id) { return (await this.req('/api/worlds/' + encodeURIComponent(id))).world; },
  async saveWorld(id, patch) { return (await this.req('/api/worlds/' + encodeURIComponent(id), 'POST', patch)).world; },
  async ugc() { return (await this.req('/api/ugc')).items; },
  async createUgc(item) { return (await this.req('/api/ugc', 'POST', item)).item; },
  async buy(id) { this.user = (await this.req('/api/ugc/buy', 'POST', { id })).user; return this.user; }
};
