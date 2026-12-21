// OTB stats. Each box sends POST /ping {id, v} at most once a day. "id" is a random number the app made up
// on first run; the country comes from Cloudflare. No names, logins or IP addresses are kept.
// GET /stats?key=YOUR_PASSWORD shows the dashboard.
import { DurableObject } from "cloudflare:workers";

const DAY = 86_400_000;

export class Stats extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.sql = ctx.storage.sql;
    this.sql.exec(`CREATE TABLE IF NOT EXISTS boxes (
      id TEXT PRIMARY KEY, first INTEGER NOT NULL, last INTEGER NOT NULL,
      country TEXT, version TEXT, opens INTEGER NOT NULL DEFAULT 0)`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS seen (day INTEGER NOT NULL, id TEXT NOT NULL, PRIMARY KEY (day, id))`);
  }
  ping(id, country, version) {
    const now = Date.now();
    this.sql.exec(
      `INSERT INTO boxes (id, first, last, country, version, opens) VALUES (?, ?, ?, ?, ?, 1)
       ON CONFLICT(id) DO UPDATE SET last = excluded.last, country = excluded.country, version = excluded.version, opens = opens + 1`,
      id, now, now, country, version);
    const day = Math.floor(now / DAY) * DAY;
    this.sql.exec(`INSERT OR IGNORE INTO seen (day, id) VALUES (?, ?)`, day, id);
    this.sql.exec(`DELETE FROM seen WHERE day < ?`, day - 120 * DAY);
  }
  summary() {
    const now = Date.now();
    const one = (q, ...a) => this.sql.exec(q, ...a).one().n;
    const all = (q, ...a) => [...this.sql.exec(q, ...a)];
    const days = [];
    for (let i = 29; i >= 0; i--) {
      const start = Math.floor((now - i * DAY) / DAY) * DAY;
      days.push({ day: start, installs: one(`SELECT COUNT(*) AS n FROM boxes WHERE first >= ? AND first < ?`, start, start + DAY),
                  active: one(`SELECT COUNT(*) AS n FROM seen WHERE day = ?`, start) });
    }
    return {
      total: one(`SELECT COUNT(*) AS n FROM boxes`),
      today: one(`SELECT COUNT(*) AS n FROM boxes WHERE last >= ?`, now - DAY),
      week: one(`SELECT COUNT(*) AS n FROM boxes WHERE last >= ?`, now - 7 * DAY),
      month: one(`SELECT COUNT(*) AS n FROM boxes WHERE last >= ?`, now - 30 * DAY),
      newWeek: one(`SELECT COUNT(*) AS n FROM boxes WHERE first >= ?`, now - 7 * DAY),
      countries: all(`SELECT country, COUNT(*) AS n, SUM(last >= ?) AS active FROM boxes GROUP BY country ORDER BY n DESC`, now - 30 * DAY),
      versions: all(`SELECT version, COUNT(*) AS n FROM boxes WHERE last >= ? GROUP BY version ORDER BY n DESC`, now - 30 * DAY),
      days,
    };
  }
}

const json = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json" } });

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    const stats = env.STATS.get(env.STATS.idFromName("all"));
    if (url.pathname === "/ping" && req.method === "POST") {
      let body = {};
      try { body = await req.json(); } catch { return json({ ok: false }, 400); }
      const id = String(body.id || "");
      if (!/^[0-9a-f-]{36}$/.test(id)) return json({ ok: false }, 400);
      const version = String(body.v || "").slice(0, 12).replace(/[^0-9A-Za-z.\-]/g, "");
      await stats.ping(id, req.cf?.country || "??", version);
      return json({ ok: true });
    }
    if (url.pathname === "/stats") {
      if (!env.STATS_KEY || url.searchParams.get("key") !== env.STATS_KEY) return new Response("Not here.", { status: 404 });
      const s = await stats.summary();
      if (url.searchParams.has("json")) return json(s);
      return new Response(page(s), { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } });
    }
    return new Response("OTB", { status: 200 });
  },
};

function page(s) {
  const esc = (t) => String(t).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const max = Math.max(1, ...s.days.map((d) => d.active));
  const bars = s.days.map((d) => {
    const h = Math.round((d.active / max) * 100);
    const label = new Date(d.day).toLocaleDateString("en-IE", { day: "numeric", month: "short" });
    return `<div class="bar" title="${label}: ${d.active} active, ${d.installs} new"><i style="height:${h}%"></i>${d.installs ? `<b style="height:${Math.round((d.installs / max) * 100)}%"></b>` : ""}</div>`;
  }).join("");
  const cmax = Math.max(1, ...s.countries.map((c) => c.n));
  const countries = s.countries.map((c) => `<tr><td class="cc" data-cc="${esc(c.country)}">${esc(c.country)}</td><td class="meter"><span style="width:${(c.n / cmax) * 100}%"></span></td><td>${c.n}</td><td class="dim">${c.active} active</td></tr>`).join("") || `<tr><td class="dim">No boxes yet</td></tr>`;
  const versions = s.versions.map((v) => `<li><span>${esc(v.version || "?")}</span><b>${v.n}</b></li>`).join("") || `<li class="dim">None yet</li>`;
  return `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>OTB stats</title><style>
:root{--bg:#0A0A0D;--card:#15151C;--text:#F5F5F7;--dim:#8E8E99;--tango:#FF5A1F}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);font:15px/1.5 -apple-system,system-ui,Inter,sans-serif;padding:28px 20px 60px;max-width:980px;margin:auto}
h1{font-size:28px;margin:0 0 4px}h1 em{color:var(--tango);font-style:normal}.sub{color:var(--dim);margin:0 0 24px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px;margin-bottom:16px}
.card{background:var(--card);border-radius:18px;padding:18px 20px}.n{font-size:34px;font-weight:800;line-height:1.1}.l{color:var(--dim);font-size:13px}
h2{font-size:15px;margin:0 0 14px}.chart{display:flex;align-items:flex-end;gap:4px;height:140px}
.bar{flex:1;height:100%;display:flex;align-items:flex-end;position:relative}.bar i{display:block;width:100%;background:#2E2E3A;border-radius:4px}
.bar b{position:absolute;left:0;right:0;bottom:0;background:var(--tango);border-radius:4px}
.key{display:flex;gap:16px;color:var(--dim);font-size:12px;margin-top:10px}.key span::before{content:"";display:inline-block;width:10px;height:10px;border-radius:3px;margin-right:6px;background:#2E2E3A}.key span.t::before{background:var(--tango)}
table{width:100%;border-collapse:collapse}td{padding:7px 6px}td:nth-child(3){text-align:right;font-weight:700;width:40px}
.meter{width:45%}.meter span{display:block;height:8px;border-radius:4px;background:var(--tango)}.dim{color:var(--dim)}
ul{list-style:none;margin:0;padding:0}li{display:flex;justify-content:space-between;padding:6px 0;border-bottom:1px solid #22222B}
.two{display:grid;grid-template-columns:2fr 1fr;gap:12px}@media(max-width:700px){.two{grid-template-columns:1fr}}
</style></head><body>
<h1>OT<em>B</em> stats</h1><p class="sub">Anonymous counts from OTB boxes. Updated live.</p>
<div class="grid">
<div class="card"><div class="n">${s.total}</div><div class="l">Boxes ever</div></div>
<div class="card"><div class="n">${s.today}</div><div class="l">Used in the last day</div></div>
<div class="card"><div class="n">${s.week}</div><div class="l">Used this week</div></div>
<div class="card"><div class="n">${s.month}</div><div class="l">Used this month</div></div>
<div class="card"><div class="n">${s.newWeek}</div><div class="l">New this week</div></div>
</div>
<div class="card" style="margin-bottom:12px"><h2>Last 30 days</h2><div class="chart">${bars}</div><div class="key"><span>Boxes used</span><span class="t">New installs</span></div></div>
<div class="two">
<div class="card"><h2>Countries</h2><table>${countries}</table></div>
<div class="card"><h2>Versions in use</h2><ul>${versions}</ul></div>
</div>
<script>
try{const n=new Intl.DisplayNames(["en"],{type:"region"});document.querySelectorAll("[data-cc]").forEach(e=>{const c=e.dataset.cc;if(/^[A-Z]{2}$/.test(c))e.textContent=n.of(c)})}catch(e){}
</script></body></html>`;
}
