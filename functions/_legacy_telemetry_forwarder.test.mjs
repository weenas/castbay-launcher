import test from "node:test";
import assert from "node:assert/strict";
import { forwardLegacyReport } from "./_legacy_telemetry_forwarder.mjs";

test("legacy telemetry rejects non-POST requests without forwarding", async () => {
  let called = false;
  const response = await forwardLegacyReport({ request: new Request("https://launcher.castbay.app/api/v1/telemetry") }, "telemetry", async () => { called = true; });
  assert.equal(response.status, 405);
  assert.equal(response.headers.get("allow"), "POST");
  assert.equal(called, false);
});

test("legacy telemetry forwards the original body to the fixed endpoint", async () => {
  const body = "{\"invalid\":true}";
  let target;
  const response = await forwardLegacyReport({ request: new Request("https://launcher.castbay.app/api/v1/telemetry", { method: "POST", body }) }, "telemetry", async (url, init) => {
    target = [url, init];
    return new Response(null, { status: 400 });
  });
  assert.equal(response.status, 400);
  assert.equal(target[0], "https://cast.weenas.com/api/launcher/telemetry");
  assert.equal(await new Response(target[1].body).text(), body);
});

test("legacy logs forwards report headers and body to the fixed endpoint", async () => {
  const reportId = "TV-123e4567-e89b-42d3-a456-426614174000";
  const request = new Request("https://tv.weenas.com/api/v1/logs", {
    method: "POST",
    headers: { "Content-Type": "text/plain", "X-Report-ID": reportId },
    body: "diagnostic payload",
  });
  let target;
  const response = await forwardLegacyReport({ request }, "logs", async (url, init) => {
    target = [url, init];
    return new Response(null, { status: 400 });
  });
  assert.equal(response.status, 400);
  assert.equal(target[0], "https://cast.weenas.com/api/launcher/logs");
  assert.equal(target[1].headers.get("x-report-id"), reportId);
  assert.equal(await new Response(target[1].body).text(), "diagnostic payload");
});
