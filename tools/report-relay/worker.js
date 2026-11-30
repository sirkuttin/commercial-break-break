// Commercial Break² report relay: a Cloudflare Worker that turns a report sent from the app's
// "Report a bug" screen (or its crash prompt) into a GitHub issue on this repository.
//
// The app only sends a report when the user presses Send, with a log already redacted on the
// device (see ReportLog.kt). This worker holds the GitHub token, so the app never does: a
// fine-grained token limited to this one repository with "Issues: read and write" and nothing else.
//
// Settings (Cloudflare dashboard → the worker → Settings → Variables and secrets):
//   GITHUB_TOKEN  secret   the fine-grained token
//   GITHUB_REPO   text     sirkuttin/commercial-break-break
//
// Request: POST / with JSON
//   { "app": "commercial-break-break", "version": "0.9.0", "kind": "bug" | "crash",
//     "title": "...", "body": "...", "labels": ["tv", "pluto", ...], "log": "..." }
// Answer: 201 { "issue": <number>, "url": "<html url>" }, or 4xx/5xx { "error": "..." }.

const MAX_TITLE = 120;
const MAX_BODY = 8000;           // the user's description and the device summary
const MAX_LOG = 600000;          // about 30 minutes of the app's own log lines
const CHUNK = 60000;             // GitHub allows 65,536 characters per issue body or comment
const MAX_PER_HOUR = 5;          // reports per sender (IP) per hour
const ALLOWED_LABELS = new Set([
  "report", "crash", "tv", "phone",
  "youtube", "tubi", "pluto", "paramount", "soundcloud", "spotify", "ytmusic", "x", "bluesky",
]);

export default {
  async fetch(request, env, ctx) {
    if (request.method !== "POST") return json({ error: "POST a report" }, 405);
    if (!env.GITHUB_TOKEN || !env.GITHUB_REPO) return json({ error: "relay not configured" }, 503);

    const length = Number(request.headers.get("content-length") || 0);
    if (length > MAX_LOG + MAX_BODY + 10000) return json({ error: "report too large" }, 413);

    let report;
    try {
      report = await request.json();
    } catch (e) {
      return json({ error: "not JSON" }, 400);
    }
    if (report.app !== "commercial-break-break") return json({ error: "unknown app" }, 400);
    const kind = report.kind === "crash" ? "crash" : "bug";
    const version = String(report.version || "").replace(/[^0-9.]/g, "").slice(0, 16);
    const title = clean(report.title, MAX_TITLE) || (kind === "crash" ? "Crash report" : "Bug report");
    const body = clean(report.body, MAX_BODY);
    const log = typeof report.log === "string" ? report.log.slice(-MAX_LOG) : "";
    if (!body && !log) return json({ error: "empty report" }, 400);

    if (await tooMany(request, ctx)) return json({ error: "too many reports, try again later" }, 429);

    const labels = ["report"];
    if (kind === "crash") labels.push("crash");
    for (const l of Array.isArray(report.labels) ? report.labels : []) {
      if (ALLOWED_LABELS.has(l) && !labels.includes(l)) labels.push(l);
    }
    if (version) labels.push(`v${version}`);

    const chunks = splitLog(log);
    const issueBody = [
      body || "_No description._",
      "",
      `<sub>Sent from the app's ${kind === "crash" ? "crash prompt" : "Report a bug screen"}` +
        `${version ? ` · v${version}` : ""}. The log was redacted on the device before sending.</sub>`,
      "",
      chunks.length ? logBlock(chunks[0], 1, chunks.length) : "_No log attached._",
    ].join("\n");

    const issue = await github(env, `/repos/${env.GITHUB_REPO}/issues`, {
      title: `[${kind}] ${title}`,
      body: issueBody,
      labels,
    });
    if (!issue.ok) {
      // A version label that doesn't exist yet makes GitHub refuse the issue: retry without it.
      const retry = await github(env, `/repos/${env.GITHUB_REPO}/issues`, {
        title: `[${kind}] ${title}`,
        body: issueBody,
        labels: labels.filter((l) => !l.startsWith("v")),
      });
      if (!retry.ok) return json({ error: "GitHub refused the issue" }, 502);
      return finish(env, await retry.json(), chunks);
    }
    return finish(env, await issue.json(), chunks);
  },
};

async function finish(env, issue, chunks) {
  for (let i = 1; i < chunks.length; i++) {
    await github(env, `/repos/${env.GITHUB_REPO}/issues/${issue.number}/comments`, {
      body: logBlock(chunks[i], i + 1, chunks.length),
    });
  }
  return json({ issue: issue.number, url: issue.html_url }, 201);
}

function github(env, path, payload) {
  return fetch(`https://api.github.com${path}`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${env.GITHUB_TOKEN}`,
      accept: "application/vnd.github+json",
      "content-type": "application/json",
      "user-agent": "cb2-report-relay",
      "x-github-api-version": "2022-11-28",
    },
    body: JSON.stringify(payload),
  });
}

/** Plain text only: no HTML or mentions, so a report can't ping people or inject markup. */
function clean(value, max) {
  if (typeof value !== "string") return "";
  return value
    .replace(/[<>]/g, "")
    .replace(/@(?=\w)/g, "@​")
    .trim()
    .slice(0, max);
}

/** The log in pieces small enough for one issue body or comment each, split on line ends. */
function splitLog(log) {
  const text = log.replace(/`{3,}/g, "``").trim();
  if (!text) return [];
  const chunks = [];
  let start = 0;
  while (start < text.length) {
    let end = Math.min(start + CHUNK, text.length);
    if (end < text.length) {
      const newline = text.lastIndexOf("\n", end);
      if (newline > start) end = newline + 1;
    }
    chunks.push(text.slice(start, end));
    start = end;
  }
  return chunks;
}

function logBlock(text, part, parts) {
  const label = parts > 1 ? `Log (part ${part} of ${parts})` : "Log (last 30 minutes)";
  return `<details><summary>${label}</summary>\n\n\`\`\`\n${text}\n\`\`\`\n</details>`;
}

/** At most MAX_PER_HOUR reports per IP per hour, counted in this data centre's cache. */
async function tooMany(request, ctx) {
  const ip = request.headers.get("cf-connecting-ip") || "unknown";
  const hour = Math.floor(Date.now() / 3600000);
  const key = new Request(`https://relay.internal/rate/${encodeURIComponent(ip)}/${hour}`);
  const cache = caches.default;
  const hit = await cache.match(key);
  const count = hit ? Number(await hit.text()) : 0;
  if (count >= MAX_PER_HOUR) return true;
  ctx.waitUntil(cache.put(key, new Response(String(count + 1), { headers: { "cache-control": "max-age=3600" } })));
  return false;
}

function json(value, status) {
  return new Response(JSON.stringify(value), { status, headers: { "content-type": "application/json" } });
}
