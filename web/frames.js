/* Рендер кадров в PNG без зависимостей (для проверки глазами).
   node web/frames.js → web/frame1.png … frame3.png */
"use strict";
const zlib = require("zlib");
const fs = require("fs");
const path = require("path");
const G = require("./game.js");

class SoftCtx {
  constructor(w, h) {
    this.w = w; this.h = h;
    this.data = Buffer.alloc(w * h * 4, 0);
    this.globalAlpha = 1;
    this._style = [255, 255, 255, 255];
    this._path = [];
    this._clipCircle = null;
  }
  set fillStyle(v) { this._style = parseStyle(v); }
  get fillStyle() { return "#fff"; }
  fillRect(x, y, w, h) {
    const x0 = Math.max(0, Math.round(x)), y0 = Math.max(0, Math.round(y));
    const x1 = Math.min(this.w, Math.round(x + w)), y1 = Math.min(this.h, Math.round(y + h));
    const [r, g, b, a] = this._style;
    const A = (a / 255) * this.globalAlpha;
    for (let yy = y0; yy < y1; yy++) {
      for (let xx = x0; xx < x1; xx++) this._blend(xx, yy, r, g, b, A);
    }
  }
  beginPath() { this._path = []; }
  arc(x, y, r) { this._path.push({ x, y, r }); }
  fill() {
    for (const c of this._path) {
      const x0 = Math.max(0, Math.floor(c.x - c.r)), x1 = Math.min(this.w, Math.ceil(c.x + c.r));
      const y0 = Math.max(0, Math.floor(c.y - c.r)), y1 = Math.min(this.h, Math.ceil(c.y + c.r));
      const [r, g, b, a] = this._style;
      const A = (a / 255) * this.globalAlpha;
      for (let yy = y0; yy < y1; yy++) {
        for (let xx = x0; xx < x1; xx++) {
          const dx = xx + 0.5 - c.x, dy = yy + 0.5 - c.y;
          if (dx * dx + dy * dy <= c.r * c.r) this._blend(xx, yy, r, g, b, A);
        }
      }
    }
    this._path = [];
  }
  _blend(x, y, r, g, b, a) {
    const i = (y * this.w + x) * 4;
    const d = this.data;
    d[i] = Math.round(r * a + d[i] * (1 - a));
    d[i + 1] = Math.round(g * a + d[i + 1] * (1 - a));
    d[i + 2] = Math.round(b * a + d[i + 2] * (1 - a));
    d[i + 3] = 255;
  }
}

function parseStyle(v) {
  if (typeof v !== "string") return [255, 255, 255, 255];
  let m = v.match(/^#([0-9a-fA-F]{6})$/);
  if (m) {
    const n = parseInt(m[1], 16);
    return [(n >> 16) & 255, (n >> 8) & 255, n & 255, 255];
  }
  m = v.match(/^rgba?\(([^)]+)\)$/);
  if (m) {
    const p = m[1].split(",").map((s) => parseFloat(s));
    return [p[0] | 0, p[1] | 0, p[2] | 0, Math.round((p.length > 3 ? p[3] : 1) * 255)];
  }
  return [255, 255, 255, 255];
}

function crc32(buf) {
  let c, table = crc32.table;
  if (!table) {
    table = crc32.table = new Int32Array(256);
    for (let n = 0; n < 256; n++) {
      c = n;
      for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
      table[n] = c;
    }
  }
  c = -1;
  for (let i = 0; i < buf.length; i++) c = table[(c ^ buf[i]) & 255] ^ (c >>> 8);
  return (c ^ -1) >>> 0;
}

function pngEncode(ctx) {
  const W = ctx.w, H = ctx.h;
  const raw = Buffer.alloc(H * (W * 4 + 1));
  for (let y = 0; y < H; y++) {
    raw[y * (W * 4 + 1)] = 0;
    ctx.data.copy(raw, y * (W * 4 + 1) + 1, y * W * 4, (y + 1) * W * 4);
  }
  const chunks = [];
  const chunk = (type, data) => {
    const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
    const td = Buffer.concat([Buffer.from(type, "ascii"), data]);
    const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td));
    chunks.push(len, td, crc);
  };
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(H, 4);
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  chunk("IHDR", ihdr);
  chunk("IDAT", zlib.deflateSync(raw, { level: 6 }));
  chunk("IEND", Buffer.alloc(0));
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), ...chunks]);
}

function renderFrame(game, file, w, h) {
  const ctx = new SoftCtx(w, h);
  const cam = { w, h, s: Math.min(w, h) / (G.ARENA_R * 2.25), shake: false };
  G.draw(ctx, game, cam);
  fs.writeFileSync(file, pngEncode(ctx));
  console.log("frame ->", file);
}

const W = 1280, H = 720;

// Кадр 1: бой — волна 4, куча врагов, стрельба
const g1 = G.createGame("waves", "fork");
G.applyUpgrade(g1, 0); G.applyUpgrade(g1, 18); G.applyUpgrade(g1, 8);
g1.wave = 4; g1.waveQuota = 13; g1.spawned = 13; g1.breakT = 0;
for (let i = 0; i < 14; i++) G.spawnEnemy(g1);
g1.runCoins = 46; g1.kills = 12;
for (let i = 0; i < 900; i++) {
  G.step(g1, 1 / 60, { mx: 0.4, mz: -0.3, aimX: 8, aimZ: -6, firing: true });
}
renderFrame(g1, path.join(__dirname, "frame1.png"), W, H);

// Кадр 2: босс-волна
const g2 = G.createGame("waves", "samsagun");
g2.wave = 5; g2.waveQuota = 4; g2.spawned = 4; g2.breakT = 0; g2.level = 6;
G.applyUpgrade(g2, 12); G.applyUpgrade(g2, 20); G.applyUpgrade(g2, 4);
for (let i = 0; i < 4; i++) G.spawnEnemy(g2);
for (let i = 0; i < 600; i++) {
  G.step(g2, 1 / 60, { mx: -0.5, mz: 0.5, aimX: -10, aimZ: 8, firing: true });
}
renderFrame(g2, path.join(__dirname, "frame2.png"), W, H);

// Кадр 3: левел-ап поверх боя (для проверки офферов глазами — рисуем бой, UI в DOM)
const g3 = G.createGame("survival", "minigun");
G.applyUpgrade(g3, 27); G.applyUpgrade(g3, 9); G.applyUpgrade(g3, 6);
g3.wave = 9; g3.waveQuota = 35; g3.spawned = 35; g3.breakT = 0;
for (let i = 0; i < 16; i++) G.spawnEnemy(g3);
g3.runCoins = 120; g3.kills = 55; g3.level = 8;
for (let i = 0; i < 500; i++) {
  G.step(g3, 1 / 60, { mx: 0.2, mz: 0.9, aimX: -6, aimZ: -8, firing: true });
}
renderFrame(g3, path.join(__dirname, "frame3.png"), W, H);
console.log("frames done");
