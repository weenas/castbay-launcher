const ENDPOINTS = Object.freeze({
  telemetry: "https://cast.weenas.com/api/launcher/telemetry",
  logs: "https://cast.weenas.com/api/launcher/logs",
});

export async function forwardLegacyReport({ request }, kind, fetchImpl = fetch) {
  if (request.method !== "POST") {
    return new Response(null, {
      status: 405,
      headers: { Allow: "POST", "Cache-Control": "no-store" },
    });
  }

  const endpoint = ENDPOINTS[kind];
  if (!endpoint) return new Response(null, { status: 404 });

  const headers = new Headers(request.headers);
  headers.delete("host");
  headers.delete("cf-connecting-ip");

  try {
    return await fetchImpl(endpoint, {
      method: "POST",
      headers,
      body: request.body,
      redirect: "manual",
    });
  } catch {
    return Response.json({ error: "report_forwarding_unavailable" }, {
      status: 502,
      headers: { "Cache-Control": "no-store" },
    });
  }
}
