// Short throughput and latency check for Q1. It runs 20 reads per second and
// 1 write per second for LOAD_SECONDS (default 60) against the local stack.
// The 5 MB write target of D71 is measured separately by the UI e2e test.
const API = process.env.API_URL ?? 'http://localhost:8196/v1';
const TOKEN_URL =
  process.env.TOKEN_URL ?? 'http://localhost:8193/realms/simpl/protocol/openid-connect/token';
const SECONDS = Number(process.env.LOAD_SECONDS ?? '60');
const RUN_ID = Date.now().toString().slice(-8);
const NAME = `LoadCheck${RUN_ID}`;

async function token() {
  const response = await fetch(TOKEN_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'password',
      client_id: 'vocabulary-tests',
      username: 'ga-admin',
      password: 'Password1!',
      scope: 'openid',
    }),
  });
  if (!response.ok) throw new Error(`token HTTP ${response.status}`);
  return (await response.json()).access_token;
}

function turtle(padding) {
  const head = '@prefix ex: <http://example.org/load#> .\nex:Scheme a ex:Scheme .\n';
  const pad = `#${'x'.repeat(Math.max(0, padding - head.length - 2))}\n`;
  return head + pad;
}

function percentile(values, p) {
  if (values.length === 0) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  const index = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1);
  return sorted[Math.max(0, index)];
}

const auth = await token();
const headers = { Authorization: `Bearer ${auth}` };
const latencies = { list: [], details: [], versions: [], search: [], download: [], write: [] };
const errors = [];
let reads = 0;
let writes = 0;

async function timed(kind, fn) {
  const started = performance.now();
  try {
    const response = await fn();
    const elapsed = performance.now() - started;
    if (!response.ok) {
      errors.push(`${kind} HTTP ${response.status}`);
    } else {
      latencies[kind].push(elapsed);
    }
    return response;
  } catch (error) {
    errors.push(`${kind} ${error.message}`);
    return null;
  }
}

async function read(sequence) {
  const kind = ['list', 'details', 'versions', 'search', 'download'][sequence % 5];
  if (kind === 'list') {
    return timed(kind, () =>
      fetch(`${API}/vocabularies?page=1&pageSize=20&sort=name`, { headers }),
    );
  }
  if (kind === 'details') {
    return timed(kind, () => fetch(`${API}/vocabularies/${NAME}`, { headers }));
  }
  if (kind === 'versions') {
    return timed(kind, () =>
      fetch(`${API}/vocabularies/${NAME}/versions?page=1&pageSize=100`, { headers }),
    );
  }
  if (kind === 'search') {
    return timed(kind, () =>
      fetch(`${API}/vocabularies/searches`, {
        method: 'POST',
        headers: { ...headers, 'Content-Type': 'application/json' },
        body: JSON.stringify({ items: [{ name: NAME }] }),
      }),
    );
  }
  return timed(kind, () =>
    fetch(`${API}/content/${NAME}`, { headers: { ...headers, Accept: 'text/turtle' } }),
  );
}

async function write(sequence) {
  const form = new FormData();
  form.append('description', `Load check version ${sequence}`);
  form.append('changelog', `Load check change ${sequence}`);
  form.append(
    'vocabularyFile',
    new Blob([turtle(10_000 + (sequence % 100))], { type: 'text/turtle' }),
    'load.ttl',
  );
  return timed('write', () => fetch(`${API}/vocabularies/${NAME}/versions`, { method: 'POST', headers, body: form }));
}

// Create the load vocabulary with version 1.
{
  const form = new FormData();
  form.append('name', NAME);
  form.append('description', 'Load check vocabulary');
  form.append('changelog', 'Initial version.');
  form.append('vocabularyFile', new Blob([turtle(10_000)], { type: 'text/turtle' }), 'load.ttl');
  const response = await fetch(`${API}/vocabularies`, { method: 'POST', headers, body: form });
  if (response.status !== 201) {
    throw new Error(`could not create load vocabulary: HTTP ${response.status} ${await response.text()}`);
  }
}

// Warm up.
for (let i = 0; i < 25; i += 1) {
  await read(i);
  latencies[Object.keys(latencies).at(-1)] = [];
  latencies.write = [];
}
for (const key of Object.keys(latencies)) latencies[key] = [];

const started = performance.now();
const endAt = started + SECONDS * 1000;
let sequence = 0;
let nextWrite = started;
let writeSequence = 1;

const readLoop = (async () => {
  while (performance.now() < endAt) {
    const target = started + reads * 50;
    const wait = target - performance.now();
    if (wait > 0) await new Promise((resolve) => setTimeout(resolve, wait));
    if (performance.now() >= endAt) break;
    await read(sequence);
    reads += 1;
    sequence += 1;
  }
})();

const writeLoop = (async () => {
  while (performance.now() < endAt) {
    const wait = nextWrite - performance.now();
    if (wait > 0) await new Promise((resolve) => setTimeout(resolve, wait));
    if (performance.now() >= endAt) break;
    await write(writeSequence);
    writeSequence += 1;
    writes += 1;
    nextWrite += 1000;
  }
})();

await Promise.all([readLoop, writeLoop]);
const elapsedSeconds = (performance.now() - started) / 1000;
const readLatencies = ['list', 'details', 'versions', 'search', 'download'].flatMap(
  (key) => latencies[key],
);
const summary = {
  seconds: Number(elapsedSeconds.toFixed(1)),
  readRate: Number((reads / elapsedSeconds).toFixed(2)),
  writeRate: Number((writes / elapsedSeconds).toFixed(2)),
  errors: errors.length,
  p95ReadMs: Number(percentile(readLatencies, 95).toFixed(1)),
  p95WriteMs: Number(percentile(latencies.write, 95).toFixed(1)),
  perOperationP95Ms: Object.fromEntries(
    Object.entries(latencies).map(([key, values]) => [key, Number(percentile(values, 95).toFixed(1))]),
  ),
  samples: { reads, writes, readLatencies: readLatencies.length, writeLatencies: latencies.write.length },
  vocabulary: NAME,
};
console.log(JSON.stringify(summary, null, 2));
if (errors.length > 0) {
  console.error(errors.slice(0, 10).join('\n'));
  process.exitCode = 1;
}
