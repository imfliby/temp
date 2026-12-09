'use strict';

const canvas = document.getElementById('game');
const ctx = canvas.getContext('2d');
const W = 1280, H = 720;

const FLOOR = 636, CEIL = 44, WALL_L = 60, WALL_R = 1220;
const GOAL_H = 196, GOAL_DEPTH = 62, POST_R = 7;
const GRAV = 1900;
const BALL_R = 23;
const MATCH_TIME = 120;
const CAR_HW = 38, CAR_HH = 13;

const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

const TEAM_COLORS = [
  { main: '#ff8c1a', dark: '#a34e05', glow: '#ffb257' },
  { main: '#2fa8ff', dark: '#0b5aa0', glow: '#8fd0ff' }
];

const state = {
  mode: 'ai',
  difficulty: 1,
  phase: 'menu',
  prevPhase: 'play',
  time: MATCH_TIME,
  overtime: false,
  score: [0, 0],
  lastScorer: 0,
  countdown: 0,
  goalTimer: 0,
  banner: '',
  bannerColor: '#fff',
  shake: 0
};

const keys = {};

class Car {
  constructor(idx) {
    this.idx = idx;
    this.hw = CAR_HW;
    this.hh = CAR_HH;
    this.reset();
  }

  reset() {
    this.x = this.idx === 0 ? WALL_L + 230 : WALL_R - 230;
    this.y = FLOOR - this.hh;
    this.vx = 0;
    this.vy = 0;
    this.angle = 0;
    this.angVel = 0;
    this.grounded = true;
    this.jumps = 2;
    this.jumpHeld = false;
    this.fuel = 100;
    this.boosting = false;
    this.flipTimer = 0;
  }

  corners() {
    const c = Math.cos(this.angle), s = Math.sin(this.angle);
    const pts = [];
    for (const [sx, sy] of [[1, 1], [1, -1], [-1, 1], [-1, -1]]) {
      pts.push({
        x: this.x + c * this.hw * sx - s * this.hh * sy,
        y: this.y + s * this.hw * sx + c * this.hh * sy
      });
    }
    return pts;
  }

  update(dt, input) {
    const drive = (input.right ? 1 : 0) - (input.left ? 1 : 0);
    this.boosting = input.boost && this.fuel > 0;
    const fx = Math.cos(this.angle), fy = Math.sin(this.angle);

    if (input.jump && !this.jumpHeld) {
      this.jumpHeld = true;
      if (this.grounded) {
        this.vy = -640;
        this.grounded = false;
        this.jumps = 1;
        sfx('jump');
      } else if (this.jumps > 0) {
        this.jumps = 0;
        this.vy -= 300;
        this.vx += fx * 300;
        this.vy += fy * 300;
        this.angVel = (fx >= 0 ? 1 : -1) * 12;
        this.flipTimer = 0.5;
        sfx('flip');
      }
    }
    if (!input.jump) this.jumpHeld = false;

    if (this.grounded) {
      this.angle *= Math.max(0, 1 - 14 * dt);
      this.angVel = 0;
      if (drive !== 0) {
        const target = drive * 560;
        this.vx += clamp(target - this.vx, -2800 * dt, 2800 * dt);
      } else {
        this.vx *= Math.max(0, 1 - 6 * dt);
      }
    } else {
      this.angVel += drive * 17 * dt;
    }

    if (this.boosting) {
      this.vx += fx * 1050 * dt;
      this.vy += fy * 1050 * dt;
      this.fuel = Math.max(0, this.fuel - 34 * dt);
      this.spawnFlame();
    } else {
      this.fuel = Math.min(100, this.fuel + 15 * dt);
    }

    if (this.flipTimer > 0) this.flipTimer -= dt;
    else this.angVel *= Math.max(0, 1 - 4 * dt);

    this.angVel = clamp(this.angVel, -12, 12);
    this.vx = clamp(this.vx, -1050, 1050);
    this.vy = clamp(this.vy, -1400, 1400);

    this.grounded = false;
    this.vy += GRAV * dt;
    this.x += this.vx * dt;
    this.y += this.vy * dt;
    this.angle += this.angVel * dt;
    this.collideWalls();
  }

  collideWalls() {
    const pts = this.corners();
    let maxFloor = 0, maxCeil = 0, maxLeft = 0, maxRight = 0;
    for (const p of pts) {
      if (p.y > FLOOR) maxFloor = Math.max(maxFloor, p.y - FLOOR);
      if (p.y < CEIL) maxCeil = Math.max(maxCeil, CEIL - p.y);
      const limitL = p.y > FLOOR - GOAL_H ? WALL_L - GOAL_DEPTH : WALL_L;
      if (p.x < limitL) maxLeft = Math.max(maxLeft, limitL - p.x);
      const limitR = p.y > FLOOR - GOAL_H ? WALL_R + GOAL_DEPTH : WALL_R;
      if (p.x > limitR) maxRight = Math.max(maxRight, p.x - limitR);
    }
    if (maxFloor > 0) {
      this.y -= maxFloor;
      if (this.vy > 0) this.vy = 0;
      this.grounded = true;
      this.jumps = 2;
    }
    if (maxCeil > 0) {
      this.y += maxCeil;
      if (this.vy < 0) this.vy = 0;
    }
    if (maxLeft > 0) {
      this.x += maxLeft;
      if (this.vx < 0) this.vx = 0;
    }
    if (maxRight > 0) {
      this.x -= maxRight;
      if (this.vx > 0) this.vx = 0;
    }
  }

  spawnFlame() {
    if (Math.random() > 0.55) return;
    const fx = Math.cos(this.angle), fy = Math.sin(this.angle);
    spawn(
      this.x - fx * (this.hw + 6), this.y - fy * (this.hw + 6),
      -fx * 220 + (Math.random() - 0.5) * 90,
      -fy * 220 + (Math.random() - 0.5) * 90,
      0.3, TEAM_COLORS[this.idx].glow, 3 + Math.random() * 4
    );
  }
}

const ball = {
  x: W / 2, y: FLOOR - BALL_R, vx: 0, vy: 0, rot: 0, trail: [],
  reset() {
    this.x = W / 2;
    this.y = FLOOR - BALL_R;
    this.vx = 0;
    this.vy = 0;
    this.rot = 0;
    this.trail = [];
  },
  update(dt) {
    this.vy += GRAV * dt;
    this.vx = clamp(this.vx, -1600, 1600);
    this.vy = clamp(this.vy, -1800, 1800);
    this.x += this.vx * dt;
    this.y += this.vy * dt;
    this.rot += (this.vx / BALL_R) * dt;
    this.collideWalls();
    this.trail.push({ x: this.x, y: this.y });
    if (this.trail.length > 12) this.trail.shift();
  },
  collideWalls() {
    const rest = 0.78;
    if (this.y + BALL_R > FLOOR) {
      this.y = FLOOR - BALL_R;
      if (this.vy > 0) {
        if (Math.abs(this.vy) < 70) this.vy = 0;
        else {
          if (this.vy > 250) sfx('bounce');
          this.vy *= -rest;
          this.vx *= 0.985;
        }
      }
    }
    if (this.y - BALL_R < CEIL) {
      this.y = CEIL + BALL_R;
      if (this.vy < 0) this.vy *= -rest;
    }
    const inMouthL = this.y > FLOOR - GOAL_H;
    const inMouthR = this.y > FLOOR - GOAL_H;
    if (this.x - BALL_R < (inMouthL ? WALL_L - GOAL_DEPTH : WALL_L)) {
      if (inMouthL) {
        const back = WALL_L - GOAL_DEPTH + BALL_R;
        if (this.x < back) { this.x = back; if (this.vx < 0) this.vx *= -rest; }
      } else {
        this.x = WALL_L + BALL_R;
        if (this.vx < 0) { this.vx *= -rest; sfx('bounce'); }
      }
    }
    if (this.x + BALL_R > (inMouthR ? WALL_R + GOAL_DEPTH : WALL_R)) {
      if (inMouthR) {
        const back = WALL_R + GOAL_DEPTH - BALL_R;
        if (this.x > back) { this.x = back; if (this.vx > 0) this.vx *= -rest; }
      } else {
        this.x = WALL_R - BALL_R;
        if (this.vx > 0) { this.vx *= -rest; sfx('bounce'); }
      }
    }
    for (const px of [WALL_L, WALL_R]) {
      const py = FLOOR - GOAL_H;
      const dx = this.x - px, dy = this.y - py;
      const d = Math.hypot(dx, dy), min = BALL_R + POST_R;
      if (d < min && d > 0.001) {
        const nx = dx / d, ny = dy / d;
        this.x = px + nx * min;
        this.y = py + ny * min;
        const vn = this.vx * nx + this.vy * ny;
        if (vn < 0) {
          this.vx -= (1 + rest) * vn * nx;
          this.vy -= (1 + rest) * vn * ny;
          sfx('post');
        }
      }
    }
  }
};

const cars = [new Car(0), new Car(1)];

const P1_KEYS = { left: 'KeyA', right: 'KeyD', jump: 'KeyW', boost: 'ShiftLeft' };
const P2_KEYS = { left: 'ArrowLeft', right: 'ArrowRight', jump: 'ArrowUp', boost: 'ArrowDown' };

const ai = { timer: 0, jitter: 0, prevJump: false };

function aiInput(car, dt) {
  const input = { left: false, right: false, jump: false, boost: false };
  const diff = state.difficulty;
  ai.timer -= dt;
  if (ai.timer <= 0) {
    ai.timer = [0.30, 0.17, 0.09][diff];
    ai.jitter = (Math.random() - 0.5) * [240, 110, 40][diff];
  }

  const diffX = (ball.x + 55 + ai.jitter) - car.x;
  if (!car.grounded) {
    const desired = Math.atan2(ball.y - car.y, ball.x - car.x);
    let dAng = desired - car.angle;
    while (dAng > Math.PI) dAng -= 2 * Math.PI;
    while (dAng < -Math.PI) dAng += 2 * Math.PI;
    if (dAng > 0.15) input.right = true;
    else if (dAng < -0.15) input.left = true;
  } else {
    if (diffX > 20) input.right = true;
    else if (diffX < -40) input.left = true;
  }

  const dxBall = ball.x - car.x;
  const jumpCond = ball.y < car.y - 46 && Math.abs(dxBall) < 95 && ball.y < FLOOR - 90;
  input.jump = jumpCond && !ai.prevJump;
  ai.prevJump = jumpCond;

  const chaseSign = Math.sign(diffX || 1);
  const groundedBoost = car.grounded && Math.abs(diffX) > 240 &&
    Math.sign(car.vx || chaseSign) === chaseSign && car.fuel > 20;
  const airBoost = !car.grounded && car.fuel > 30 && Math.abs(dxBall) < 340 &&
    ball.y < car.y - 20 && Math.cos(car.angle) * chaseSign > 0.4;
  input.boost = groundedBoost || airBoost;
  return input;
}

function readInput(map) {
  return {
    left: !!keys[map.left],
    right: !!keys[map.right],
    jump: !!keys[map.jump],
    boost: !!keys[map.boost]
  };
}

function closestPointOnCar(car, px, py) {
  const c = Math.cos(-car.angle), s = Math.sin(-car.angle);
  const dx = px - car.x, dy = py - car.y;
  let lx = c * dx - s * dy;
  let ly = s * dx + c * dy;
  lx = clamp(lx, -car.hw, car.hw);
  ly = clamp(ly, -car.hh, car.hh);
  const c2 = Math.cos(car.angle), s2 = Math.sin(car.angle);
  return { x: car.x + c2 * lx - s2 * ly, y: car.y + s2 * lx + c2 * ly };
}

function collideCarBall(car) {
  const cp = closestPointOnCar(car, ball.x, ball.y);
  const dx = ball.x - cp.x, dy = ball.y - cp.y;
  const d = Math.hypot(dx, dy);
  if (d >= BALL_R || d < 0.0001) return;
  const nx = dx / d, ny = dy / d;
  const push = BALL_R - d;
  ball.x += nx * push * 0.9;
  ball.y += ny * push * 0.9;
  car.x -= nx * push * 0.1;
  car.y -= ny * push * 0.1;
  const rx = cp.x - car.x, ry = cp.y - car.y;
  const surfVx = car.vx - car.angVel * ry;
  const surfVy = car.vy + car.angVel * rx;
  const rvx = ball.vx - surfVx, rvy = ball.vy - surfVy;
  const vn = rvx * nx + rvy * ny;
  if (vn < 0) {
    const j = -(1 + 0.72) * vn;
    ball.vx += j * nx;
    ball.vy += j * ny;
    if (car.flipTimer > 0) {
      ball.vx += nx * 260;
      ball.vy += ny * 260;
    }
    sfx('hit', Math.min(1, -vn / 900));
    const n = Math.min(10, 2 + Math.floor(-vn / 200));
    for (let i = 0; i < n; i++) {
      spawn(cp.x, cp.y, nx * 200 + (Math.random() - 0.5) * 260,
        ny * 200 + (Math.random() - 0.5) * 260 - 80,
        0.35, TEAM_COLORS[car.idx].glow, 2 + Math.random() * 3);
    }
  }
}

function collideCars(a, b) {
  const dx = b.x - a.x, dy = b.y - a.y;
  const d = Math.hypot(dx, dy) || 0.001;
  const min = 54;
  if (d < min) {
    const nx = dx / d, ny = dy / d;
    const push = (min - d) / 2;
    a.x -= nx * push; a.y -= ny * push;
    b.x += nx * push; b.y += ny * push;
    const rvn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
    if (rvn < 0) {
      const j = -(1 + 0.3) * rvn / 2;
      a.vx -= j * nx; a.vy -= j * ny;
      b.vx += j * nx; b.vy += j * ny;
    }
  }
}

const particles = [];

function spawn(x, y, vx, vy, life, color, size) {
  particles.push({ x, y, vx, vy, life, maxLife: life, color, size });
}

function updateParticles(dt) {
  for (let i = particles.length - 1; i >= 0; i--) {
    const p = particles[i];
    p.life -= dt;
    if (p.life <= 0) { particles.splice(i, 1); continue; }
    p.x += p.vx * dt;
    p.y += p.vy * dt;
    p.vy += 500 * dt;
  }
}

let audioCtx = null;
let muted = false;

function ac() {
  if (!audioCtx) {
    const AC = window.AudioContext || window.webkitAudioContext;
    if (AC) audioCtx = new AC();
  }
  return audioCtx;
}

function tone(freq, dur, type, vol, delay) {
  if (muted) return;
  const a = ac();
  if (!a) return;
  const o = a.createOscillator();
  const g = a.createGain();
  o.type = type;
  o.frequency.value = freq;
  const t0 = a.currentTime + (delay || 0);
  g.gain.setValueAtTime(vol, t0);
  g.gain.exponentialRampToValueAtTime(0.001, t0 + dur);
  o.connect(g);
  g.connect(a.destination);
  o.start(t0);
  o.stop(t0 + dur + 0.05);
}

function sfx(name, intensity) {
  switch (name) {
    case 'hit':
      tone(140 + Math.random() * 60 + (intensity || 0) * 120, 0.09, 'square', 0.10 + (intensity || 0) * 0.1);
      break;
    case 'bounce':
      tone(110, 0.06, 'triangle', 0.06);
      break;
    case 'post':
      tone(880, 0.15, 'sine', 0.12);
      tone(1320, 0.2, 'sine', 0.08, 0.02);
      break;
    case 'jump':
      tone(300, 0.08, 'square', 0.05);
      break;
    case 'flip':
      tone(420, 0.1, 'sawtooth', 0.06);
      break;
    case 'goal':
      tone(523, 0.14, 'square', 0.12);
      tone(659, 0.14, 'square', 0.12, 0.12);
      tone(784, 0.3, 'square', 0.14, 0.24);
      break;
    case 'whistle':
      tone(1100, 0.25, 'sine', 0.1);
      tone(1100, 0.4, 'sine', 0.1, 0.3);
      break;
    case 'blip':
      tone(600, 0.08, 'square', 0.08);
      break;
    case 'go':
      tone(900, 0.25, 'square', 0.1);
      break;
  }
}

function startMatch() {
  state.score = [0, 0];
  state.time = MATCH_TIME;
  state.overtime = false;
  hideOverlays();
  resetKickoff();
}

function resetKickoff() {
  cars[0].reset();
  cars[1].reset();
  ball.reset();
  particles.length = 0;
  ai.timer = 0;
  state.phase = 'countdown';
  state.countdown = 2.4;
}

function scoreGoal(team) {
  state.score[team]++;
  state.lastScorer = team;
  state.phase = 'goal';
  state.goalTimer = 2.4;
  state.banner = 'BUT !';
  state.bannerColor = TEAM_COLORS[team].glow;
  state.shake = 16;
  sfx('goal');
  for (let i = 0; i < 60; i++) {
    const a = Math.random() * Math.PI * 2;
    const sp = 120 + Math.random() * 420;
    spawn(ball.x, ball.y, Math.cos(a) * sp, Math.sin(a) * sp,
      0.6 + Math.random() * 0.6, TEAM_COLORS[team].glow, 2 + Math.random() * 5);
  }
}

function endMatch() {
  state.phase = 'over';
  sfx('whistle');
  const winnerTxt = document.getElementById('winnerTxt');
  const finalScore = document.getElementById('finalScore');
  if (state.score[0] === state.score[1]) {
    winnerTxt.textContent = 'MATCH NUL';
    winnerTxt.style.color = '#e8ecf5';
  } else {
    const w = state.score[0] > state.score[1] ? 0 : 1;
    const label = state.mode === 'ai' ? (w === 0 ? 'VICTOIRE !' : 'DÉFAITE…') : `JOUEUR ${w + 1} GAGNE !`;
    winnerTxt.textContent = label;
    winnerTxt.style.color = TEAM_COLORS[w].glow;
  }
  finalScore.textContent = `${state.score[0]} — ${state.score[1]}`;
  show('overOv');
}

function afterGoalBanner() {
  if (state.overtime) { endMatch(); return; }
  if (state.time <= 0) {
    if (state.score[0] !== state.score[1]) { endMatch(); return; }
    state.overtime = true;
  }
  resetKickoff();
}

function update(dt) {
  state.shake = Math.max(0, state.shake - 40 * dt);

  if (state.phase === 'countdown') {
    const prev = Math.ceil(state.countdown);
    state.countdown -= dt;
    const now = Math.ceil(state.countdown);
    if (now !== prev && now > 0) sfx('blip');
    if (state.countdown <= 0) {
      state.phase = 'play';
      sfx('go');
    }
    return;
  }

  if (state.phase === 'goal') {
    state.goalTimer -= dt;
    ball.update(dt);
    updateParticles(dt);
    if (state.goalTimer <= 0) afterGoalBanner();
    return;
  }

  if (state.phase !== 'play') {
    updateParticles(dt);
    return;
  }

  if (!state.overtime) {
    state.time -= dt;
    if (state.time <= 0) {
      state.time = 0;
      if (state.score[0] !== state.score[1]) { endMatch(); return; }
      state.overtime = true;
      state.banner = 'PROLONGATION';
      state.bannerColor = '#ffd54a';
      state.goalTimer = 1.6;
      state.phase = 'goal';
      sfx('whistle');
      return;
    }
  }

  cars[0].update(dt, readInput(P1_KEYS));
  cars[1].update(dt, state.mode === 'ai' ? aiInput(cars[1], dt) : readInput(P2_KEYS));
  ball.update(dt);
  collideCarBall(cars[0]);
  collideCarBall(cars[1]);
  collideCars(cars[0], cars[1]);
  updateParticles(dt);

  if (ball.y > FLOOR - GOAL_H - 2) {
    if (ball.x < WALL_L - 10) { scoreGoal(1); return; }
    if (ball.x > WALL_R + 10) { scoreGoal(0); return; }
  }
}

function drawArena() {
  const bg = ctx.createLinearGradient(0, 0, 0, H);
  bg.addColorStop(0, '#0d1226');
  bg.addColorStop(1, '#151d36');
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, W, H);

  ctx.strokeStyle = 'rgba(255,255,255,0.035)';
  ctx.lineWidth = 1;
  for (let x = 0; x < W; x += 80) {
    ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, FLOOR); ctx.stroke();
  }
  for (let y = CEIL; y < FLOOR; y += 80) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke();
  }

  ctx.fillStyle = '#1c2540';
  ctx.fillRect(0, FLOOR, W, H - FLOOR);
  ctx.fillStyle = '#2c3a63';
  ctx.fillRect(0, FLOOR, W, 4);
  ctx.strokeStyle = 'rgba(255,255,255,0.05)';
  ctx.beginPath(); ctx.moveTo(W / 2, CEIL); ctx.lineTo(W / 2, FLOOR); ctx.stroke();

  ctx.fillStyle = '#39466e';
  ctx.fillRect(0, 0, WALL_L, FLOOR);
  ctx.fillRect(WALL_R, 0, W - WALL_R, FLOOR);
  ctx.fillRect(0, 0, W, CEIL);
  ctx.fillStyle = '#4a5c8f';
  ctx.fillRect(WALL_L - 4, 0, 4, FLOOR);
  ctx.fillRect(WALL_R, 0, 4, FLOOR);
  ctx.fillRect(0, CEIL - 4, W, 4);

  for (const side of [-1, 1]) {
    const outer = side === -1 ? WALL_L - GOAL_DEPTH : WALL_R;
    const line = side === -1 ? WALL_L : WALL_R;
    const gy = FLOOR - GOAL_H;
    ctx.fillStyle = '#080b14';
    ctx.fillRect(outer, gy, GOAL_DEPTH, GOAL_H);
    ctx.strokeStyle = 'rgba(140,170,220,0.16)';
    ctx.lineWidth = 1;
    for (let x = outer + 8; x < outer + GOAL_DEPTH; x += 12) {
      ctx.beginPath(); ctx.moveTo(x, gy); ctx.lineTo(x, FLOOR); ctx.stroke();
    }
    for (let y = gy + 10; y < FLOOR; y += 12) {
      ctx.beginPath(); ctx.moveTo(outer, y); ctx.lineTo(outer + GOAL_DEPTH, y); ctx.stroke();
    }
    ctx.fillStyle = '#6d81b8';
    ctx.fillRect(line - 2, gy - 2, 4, 3);
    ctx.beginPath();
    ctx.arc(line, gy, POST_R, 0, Math.PI * 2);
    ctx.fillStyle = '#aebfe8';
    ctx.fill();
    ctx.fillStyle = '#39466e';
    ctx.fillRect(outer, FLOOR, GOAL_DEPTH, H - FLOOR);
  }
}

function roundRect(x, y, w, h, r) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function drawCar(car) {
  const col = TEAM_COLORS[car.idx];
  ctx.save();
  ctx.translate(car.x, car.y);
  ctx.rotate(car.angle);

  if (car.boosting) {
    ctx.save();
    ctx.globalAlpha = 0.9;
    const fl = 20 + Math.random() * 16;
    const grad = ctx.createLinearGradient(-CAR_HW, 0, -CAR_HW - fl, 0);
    grad.addColorStop(0, '#fff5cc');
    grad.addColorStop(0.4, col.glow);
    grad.addColorStop(1, 'rgba(255,120,0,0)');
    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.moveTo(-CAR_HW + 2, -7);
    ctx.lineTo(-CAR_HW - fl, 0);
    ctx.lineTo(-CAR_HW + 2, 7);
    ctx.closePath();
    ctx.fill();
    ctx.restore();
  }

  const bodyGrad = ctx.createLinearGradient(0, -CAR_HH, 0, CAR_HH);
  bodyGrad.addColorStop(0, col.main);
  bodyGrad.addColorStop(1, col.dark);
  ctx.fillStyle = bodyGrad;
  roundRect(-CAR_HW, -CAR_HH, CAR_HW * 2, CAR_HH * 2, 8);
  ctx.fill();
  ctx.strokeStyle = 'rgba(0,0,0,0.4)';
  ctx.lineWidth = 2;
  ctx.stroke();

  ctx.fillStyle = '#0e1526';
  roundRect(-16, -CAR_HH - 10, 34, 12, 4);
  ctx.fill();
  ctx.fillStyle = 'rgba(160,220,255,0.5)';
  roundRect(-12, -CAR_HH - 8, 26, 8, 3);
  ctx.fill();

  ctx.fillStyle = col.dark;
  ctx.fillRect(-CAR_HW - 2, -CAR_HH - 8, 8, 8);

  for (const wx of [-23, 23]) {
    ctx.beginPath();
    ctx.arc(wx, CAR_HH, 9, 0, Math.PI * 2);
    ctx.fillStyle = '#10141f';
    ctx.fill();
    ctx.beginPath();
    ctx.arc(wx, CAR_HH, 4, 0, Math.PI * 2);
    ctx.fillStyle = '#7d8aa8';
    ctx.fill();
  }
  ctx.restore();
}

function drawBall() {
  for (let i = 0; i < ball.trail.length; i++) {
    const t = ball.trail[i];
    ctx.globalAlpha = (i / ball.trail.length) * 0.16;
    ctx.beginPath();
    ctx.arc(t.x, t.y, BALL_R * (0.5 + 0.5 * i / ball.trail.length), 0, Math.PI * 2);
    ctx.fillStyle = '#cfd6dd';
    ctx.fill();
  }
  ctx.globalAlpha = 1;

  ctx.save();
  ctx.shadowColor = 'rgba(200,220,255,0.55)';
  ctx.shadowBlur = 18;
  const g = ctx.createRadialGradient(ball.x - 8, ball.y - 8, 4, ball.x, ball.y, BALL_R);
  g.addColorStop(0, '#ffffff');
  g.addColorStop(1, '#9aa7b8');
  ctx.beginPath();
  ctx.arc(ball.x, ball.y, BALL_R, 0, Math.PI * 2);
  ctx.fillStyle = g;
  ctx.fill();
  ctx.shadowBlur = 0;
  ctx.clip();
  ctx.translate(ball.x, ball.y);
  ctx.rotate(ball.rot);
  ctx.strokeStyle = 'rgba(40,55,80,0.55)';
  ctx.lineWidth = 3;
  for (let k = 0; k < 3; k++) {
    ctx.beginPath();
    ctx.arc(0, 0, BALL_R * (0.35 + 0.28 * k), k * 2.1, k * 2.1 + Math.PI * 1.2);
    ctx.stroke();
  }
  ctx.restore();
  ctx.strokeStyle = 'rgba(20,28,44,0.8)';
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.arc(ball.x, ball.y, BALL_R, 0, Math.PI * 2);
  ctx.stroke();
}

function drawParticles() {
  for (const p of particles) {
    ctx.globalAlpha = Math.max(0, p.life / p.maxLife);
    ctx.beginPath();
    ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2);
    ctx.fillStyle = p.color;
    ctx.fill();
  }
  ctx.globalAlpha = 1;
}

function fmtTime(t) {
  const m = Math.floor(t / 60);
  const s = Math.floor(t % 60);
  return `${m}:${s.toString().padStart(2, '0')}`;
}

function drawScoreChip(x, team) {
  const col = TEAM_COLORS[team];
  const label = team === 0 ? 'P1' : (state.mode === 'ai' ? 'IA' : 'P2');
  ctx.save();
  ctx.fillStyle = 'rgba(10,14,26,0.8)';
  roundRect(x - 62, 14, 124, 56, 10);
  ctx.fill();
  ctx.strokeStyle = col.main;
  ctx.lineWidth = 3;
  roundRect(x - 62, 14, 124, 56, 10);
  ctx.stroke();
  ctx.fillStyle = col.main;
  ctx.font = '700 13px "Segoe UI", system-ui, sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText(label, x, 32);
  ctx.fillStyle = '#e8ecf5';
  ctx.font = '900 30px "Segoe UI", system-ui, sans-serif';
  ctx.fillText(state.score[team], x, 62);
  ctx.restore();
}

function drawHUD() {
  drawScoreChip(W / 2 - 92, 0);
  drawScoreChip(W / 2 + 92, 1);

  ctx.save();
  ctx.fillStyle = 'rgba(10,14,26,0.8)';
  roundRect(W / 2 - 56, 14, 112, 46, 10);
  ctx.fill();
  ctx.strokeStyle = '#33436e';
  ctx.lineWidth = 2;
  roundRect(W / 2 - 56, 14, 112, 46, 10);
  ctx.stroke();
  ctx.textAlign = 'center';
  if (state.overtime) {
    ctx.fillStyle = Math.floor(performance.now() / 400) % 2 ? '#ffd54a' : '#fff';
    ctx.font = '800 22px "Segoe UI", system-ui, sans-serif';
    ctx.fillText('PROLONG.', W / 2, 45);
  } else {
    ctx.fillStyle = state.time <= 15 ? '#ff5a4a' : '#e8ecf5';
    ctx.font = '900 26px "Segoe UI", system-ui, sans-serif';
    ctx.fillText(fmtTime(state.time), W / 2, 47);
  }
  ctx.restore();

  for (const car of cars) {
    const col = TEAM_COLORS[car.idx];
    const bx = car.idx === 0 ? 26 : W - 206;
    const by = H - 40;
    ctx.save();
    ctx.fillStyle = 'rgba(10,14,26,0.75)';
    roundRect(bx, by, 180, 24, 8);
    ctx.fill();
    ctx.fillStyle = 'rgba(255,255,255,0.08)';
    roundRect(bx + 4, by + 4, 172 * 0.99, 16, 5);
    ctx.fill();
    ctx.fillStyle = col.main;
    roundRect(bx + 4, by + 4, Math.max(6, 172 * car.fuel / 100), 16, 5);
    ctx.fill();
    ctx.fillStyle = '#e8ecf5';
    ctx.font = '700 11px "Segoe UI", system-ui, sans-serif';
    ctx.textAlign = 'left';
    ctx.fillText('BOOST', bx + 8, by + 17);
    ctx.restore();
  }
}

function drawBanners() {
  ctx.save();
  ctx.textAlign = 'center';
  if (state.phase === 'countdown') {
    const n = Math.ceil(state.countdown);
    const frac = state.countdown - Math.floor(state.countdown);
    ctx.globalAlpha = 0.4 + 0.6 * frac;
    ctx.fillStyle = '#fff';
    ctx.font = `900 ${90 + 30 * (1 - frac)}px "Segoe UI", system-ui, sans-serif`;
    ctx.fillText(n > 0 ? String(n) : 'GO !', W / 2, H / 2);
  } else if (state.phase === 'goal' && state.banner) {
    const frac = clamp(state.goalTimer / 2.4, 0, 1);
    ctx.globalAlpha = clamp(frac * 3, 0, 1);
    ctx.fillStyle = state.bannerColor;
    ctx.shadowColor = state.bannerColor;
    ctx.shadowBlur = 30;
    ctx.font = `900 ${96 + 40 * frac}px "Segoe UI", system-ui, sans-serif`;
    ctx.fillText(state.banner, W / 2, H / 2 - 20);
    const scorer = state.lastScorer ?? 0;
    if (state.banner === 'BUT !' && state.goalTimer < 2.0) {
      ctx.shadowBlur = 0;
      ctx.fillStyle = '#e8ecf5';
      ctx.font = '700 24px "Segoe UI", system-ui, sans-serif';
      const label = state.mode === 'ai'
        ? (scorer === 0 ? 'JOUEUR 1 MARQUE' : 'L\u2019IA MARQUE')
        : `JOUEUR ${scorer + 1} MARQUE`;
      ctx.fillText(label, W / 2, H / 2 + 40);
    }
  }
  ctx.restore();
}

function render() {
  ctx.save();
  drawArena();
  if (state.shake > 0) {
    ctx.translate((Math.random() - 0.5) * state.shake, (Math.random() - 0.5) * state.shake);
  }
  drawBall();
  drawCar(cars[0]);
  drawCar(cars[1]);
  drawParticles();
  drawHUD();
  drawBanners();
  ctx.restore();
}

window.addEventListener('keydown', e => {
  keys[e.code] = true;
  if (['Space', 'ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(e.code)) e.preventDefault();
  if (e.code === 'Escape' || e.code === 'KeyP') togglePause();
  if (e.code === 'KeyM') toggleMute();
});
window.addEventListener('keyup', e => { keys[e.code] = false; });

function show(id) { document.getElementById(id).classList.remove('hidden'); }
function hide(id) { document.getElementById(id).classList.add('hidden'); }
function hideOverlays() {
  hide('menu'); hide('pauseOv'); hide('overOv');
}

function togglePause() {
  if (state.phase === 'play') {
    state.phase = 'pause';
    show('pauseOv');
  } else if (state.phase === 'pause') {
    state.phase = 'play';
    hide('pauseOv');
  }
}

function toggleMute() {
  muted = !muted;
  document.getElementById('btnMute').textContent = muted ? '🔇' : '🔊';
}

document.getElementById('btn1p').addEventListener('click', () => {
  state.mode = 'ai';
  ac();
  startMatch();
});
document.getElementById('btn2p').addEventListener('click', () => {
  state.mode = '2p';
  ac();
  startMatch();
});
document.querySelectorAll('.diff').forEach(btn => {
  btn.addEventListener('click', () => {
    state.difficulty = Number(btn.dataset.d);
    document.querySelectorAll('.diff').forEach(b => b.classList.remove('sel'));
    btn.classList.add('sel');
  });
});
document.getElementById('btnResume').addEventListener('click', togglePause);
document.getElementById('btnQuit').addEventListener('click', backToMenu);
document.getElementById('btnMenu2').addEventListener('click', backToMenu);
document.getElementById('btnRematch').addEventListener('click', startMatch);
document.getElementById('btnMute').addEventListener('click', toggleMute);

function backToMenu() {
  state.phase = 'menu';
  hideOverlays();
  show('menu');
}

function fit() {
  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  canvas.width = W * dpr;
  canvas.height = H * dpr;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
}
window.addEventListener('resize', fit);
fit();

let last = performance.now();
function frame(now) {
  const dt = Math.min((now - last) / 1000, 1 / 30);
  last = now;
  update(dt);
  render();
  requestAnimationFrame(frame);
}
requestAnimationFrame(frame);
