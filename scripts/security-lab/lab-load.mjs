#!/usr/bin/env node
// Breathing Room security lab: a small, capped, LOCAL-ONLY request flood for a classroom demo.
// It talks only to the pretend resource /api/lab/work on this computer (never real pages, never another host).
// Usage:  node scripts/security-lab/lab-load.mjs [--requests 600] [--concurrency 30] [--seconds 10]
// Needs the backend started with LAB_MODE=vulnerable (or protected) in backend/.env. See docs/SECURITY_LAB.md.

const HARD = { requests: 600, concurrency: 40, seconds: 30 };
const BASE = "http://localhost:8080";

function arg(name, fallback) {
  const i = process.argv.indexOf(`--${name}`);
  if (i === -1) return fallback;
  const n = Number(process.argv[i + 1]);
  return Number.isFinite(n) && n > 0 ? Math.floor(n) : fallback;
}

const requests = Math.min(arg("requests", 600), HARD.requests);
const concurrency = Math.min(arg("concurrency", 30), HARD.concurrency);
const seconds = Math.min(arg("seconds", 10), HARD.seconds);

if (new URL(BASE).hostname !== "localhost") {
  console.error("Refusing to run: this tool only targets localhost.");
  process.exit(1);
}

async function call(path, client) {
  const started = performance.now();
  try {
    const res = await fetch(BASE + path, { headers: { "X-Lab-Client": client }, signal: AbortSignal.timeout(8000) });
    return { status: res.status, ms: performance.now() - started };
  } catch {
    return { status: 0, ms: performance.now() - started }; // timeout or connection refused
  }
}

const pct = (list, p) => (list.length ? [...list].sort((a, b) => a - b)[Math.min(list.length - 1, Math.floor(list.length * p))] : 0);
const tally = (rs) => rs.reduce((t, r) => ({ ...t, [r.status || "fail"]: (t[r.status || "fail"] || 0) + 1 }), {});

const first = await call("/api/lab/status", "check");
if (first.status === 0) { console.error("Cannot reach the backend on port 8080. Start it first."); process.exit(1); }
if (first.status === 404) { console.error("The security lab is OFF. Set LAB_MODE=vulnerable in backend/.env and restart the backend."); process.exit(1); }
if (first.status !== 200) { console.error(`The lab answered ${first.status}. It only answers requests from this computer.`); process.exit(1); }

console.log(`Lab flood: up to ${requests} requests, ${concurrency} at a time, at most ${seconds} s. Target: ${BASE}/api/lab/work (pretend resource).`);
const deadline = Date.now() + seconds * 1000;
let sent = 0;
const attacker = [];
const legit = [];

// The flood is spread over the time window (about requests / seconds per second in total), like a bot that keeps hammering.
const interval = (concurrency * seconds * 1000) / requests;
async function worker() {
  while (sent < requests && Date.now() < deadline) {
    sent++;
    const t = performance.now();
    attacker.push(await call("/api/lab/work?ms=150", "attacker"));
    const wait = interval - (performance.now() - t);
    if (wait > 0) await new Promise((r) => setTimeout(r, wait));
  }
}

// One "normal user" makes a quick request every 500 ms while the flood runs.
const probe = (async () => {
  while (Date.now() < deadline) {
    legit.push(await call("/api/lab/probe", "legit-user"));
    await new Promise((r) => setTimeout(r, 500));
  }
})();

await Promise.all([...Array.from({ length: concurrency }, worker), probe]);

const show = (name, rs) =>
  console.log(`${name.padEnd(12)} sent ${String(rs.length).padStart(4)}  results ${JSON.stringify(tally(rs))}  median ${pct(rs.map((r) => r.ms), 0.5).toFixed(0)} ms  p95 ${pct(rs.map((r) => r.ms), 0.95).toFixed(0)} ms`);
console.log("");
show("attacker", attacker);
show("legit-user", legit);
const mode = (await (await fetch(BASE + "/api/lab/status", { headers: { "X-Lab-Client": "check" } })).json()).mode;
console.log(`\nServer mode: ${mode}`);
console.log(mode === "VULNERABLE"
  ? "Vulnerable: the flood took the pretend workers, so the normal user waited or got 503 (gave up)."
  : "Protected: the flood was answered with 429 (slow down) and short-queue 503, so the normal user stayed quick.");
