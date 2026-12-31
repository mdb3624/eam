// Replays the SCADA-PILOT mock feed (JSON lines) to the ingest endpoint, one event per request.
//
//   EAM_SCADA_KEY=... node scripts/fixtures/send-scada-mock.mjs [base url] [feed file]
//
// Lines are sent exactly as they are in the file.
import { readFileSync } from "node:fs";

const base = process.argv[2] ?? "http://localhost:8180";
const file = process.argv[3] ?? "docs/fixtures/scada-pilot/scada-pilot-sample.jsonl";
const key = process.env.EAM_SCADA_KEY;
if (!key) {
  console.error("Set EAM_SCADA_KEY to the source key.");
  process.exit(2);
}

const counts = {};
for (const line of readFileSync(file, "utf8").split("\n").filter(Boolean)) {
  const response = await fetch(`${base}/api/v1/ingest/events`, {
    method: "POST",
    headers: { "X-Source-Key": key, "Content-Type": "application/json" },
    body: line,
  });
  const body = await response.json().catch(() => ({}));
  const outcome = body.status ?? `HTTP ${response.status}`;
  counts[outcome] = (counts[outcome] ?? 0) + 1;
}
console.log(counts);
