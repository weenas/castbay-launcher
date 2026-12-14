const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const LOCAL_DAY = /^\d{4}-\d{2}-\d{2}$/;
const REASONS = new Set(["first_run", "version_change", "daily"]);

export async function onRequestPost({ request, env }) {
  if (!env.TV_STATS) return json({ error: "telemetry_unavailable" }, 503);

  let body;
  try {
    body = JSON.parse(await readLimitedBody(request, 2048));
  } catch (error) {
    if (error instanceof RangeError) return json({ error: "payload_too_large" }, 413);
    return json({ error: "invalid_json" }, 400);
  }

  const data = validate(body);
  if (!data) return json({ error: "invalid_payload" }, 400);

  const eventId = data.reason === "first_run"
    ? `${data.installation_id}:first`
    : data.reason === "version_change"
      ? `${data.installation_id}:version:${data.version_code}`
      : `${data.installation_id}:daily:${data.local_day}`;

  try {
    await env.TV_STATS.batch([
      env.TV_STATS.prepare(`
        INSERT INTO installations (
          installation_id, app_version, version_code, android_version, api_level,
          manufacturer, model, screen_class, language, region, first_seen_at, last_seen_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        ON CONFLICT(installation_id) DO UPDATE SET
          app_version = excluded.app_version,
          version_code = excluded.version_code,
          android_version = excluded.android_version,
          api_level = excluded.api_level,
          manufacturer = excluded.manufacturer,
          model = excluded.model,
          screen_class = excluded.screen_class,
          language = excluded.language,
          region = excluded.region,
          last_seen_at = CURRENT_TIMESTAMP
      `).bind(
        data.installation_id, data.app_version, data.version_code, data.android_version,
        data.api_level, data.manufacturer, data.model, data.screen_class,
        data.language, data.region,
      ),
      env.TV_STATS.prepare(`
        INSERT OR IGNORE INTO telemetry_events (
          event_id, installation_id, event_type, app_version, version_code, local_day
        ) VALUES (?, ?, ?, ?, ?, ?)
      `).bind(eventId, data.installation_id, data.reason, data.app_version, data.version_code, data.local_day),
      env.TV_STATS.prepare(`
        INSERT INTO daily_activity (installation_id, active_day, app_version, version_code)
        VALUES (?, ?, ?, ?)
        ON CONFLICT(installation_id, active_day) DO UPDATE SET
          app_version = excluded.app_version,
          version_code = excluded.version_code
      `).bind(data.installation_id, data.local_day, data.app_version, data.version_code),
    ]);
    return new Response(null, { status: 204, headers: { "Cache-Control": "no-store" } });
  } catch {
    return json({ error: "telemetry_write_failed" }, 503);
  }
}

async function readLimitedBody(request, limit) {
  const declaredLength = Number(request.headers.get("content-length") || 0);
  if (declaredLength > limit) throw new RangeError("payload too large");
  if (!request.body) return "";

  const reader = request.body.getReader();
  const chunks = [];
  let length = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    length += value.byteLength;
    if (length > limit) {
      await reader.cancel();
      throw new RangeError("payload too large");
    }
    chunks.push(value);
  }
  const bytes = new Uint8Array(length);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
}

export async function onRequest(context) {
  if (context.request.method !== "POST") {
    return new Response(null, { status: 405, headers: { Allow: "POST", "Cache-Control": "no-store" } });
  }
  return onRequestPost(context);
}

function validate(value) {
  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  const str = (key, max, pattern = null) => {
    const field = valueString(value[key], max);
    return field !== null && (!pattern || pattern.test(field)) ? field : null;
  };
  const installationId = str("installation_id", 36, UUID);
  const reason = str("reason", 32);
  const appVersion = str("app_version", 64);
  const versionCode = value.version_code;
  const androidVersion = str("android_version", 32);
  const apiLevel = value.api_level;
  const manufacturer = str("manufacturer", 64);
  const model = str("model", 96);
  const screenClass = str("screen_class", 16);
  const language = str("language", 16, /^[a-zA-Z]{2,3}([_-][a-zA-Z0-9]{2,8})?$/);
  const rawRegion = str("region", 2);
  const region = rawRegion === "" ? "" : rawRegion && /^[A-Z]{2}$/.test(rawRegion) ? rawRegion : null;
  const localDay = str("local_day", 10, LOCAL_DAY);
  if (!installationId || !REASONS.has(reason) || !appVersion || !Number.isInteger(versionCode) || versionCode < 1 ||
      !androidVersion || !Number.isInteger(apiLevel) || apiLevel < 1 || !manufacturer || !model ||
      !["4k_class", "1080p_class", "720p_class", "other"].includes(screenClass) ||
      !language || region === null || !localDay || !validDate(localDay)) return null;
  return {
    installation_id: installationId,
    reason,
    app_version: appVersion,
    version_code: versionCode,
    android_version: androidVersion,
    api_level: apiLevel,
    manufacturer,
    model,
    screen_class: screenClass,
    language: language.toLowerCase(),
    region,
    local_day: localDay,
  };
}

function valueString(value, max) {
  if (typeof value !== "string" || value.length > max || value.trim() !== value) return null;
  return value;
}

function validDate(value) {
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.valueOf()) && date.toISOString().slice(0, 10) === value;
}

function json(value, status) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });
}
