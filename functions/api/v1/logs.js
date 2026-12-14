const MAX_BYTES = 2 * 1024 * 1024;
const reply = (body, status=200) => Response.json(body, {status, headers:{'Cache-Control':'no-store'}});

// User-initiated diagnostics only. No embedded APK secret and no public log reads.
export async function onRequestPost({request, env}) {
  if (!env.TV_STORAGE || !env.TV_STATS) return reply({error:'storage_unavailable'},503);
  if (!request.headers.get('Content-Type')?.startsWith('text/plain')) return reply({error:'invalid_content_type'},415);
  const id = request.headers.get('X-Report-ID');
  if (!/^TV-[0-9a-f-]{36}$/.test(id || '')) return reply({error:'invalid_report_id'},400);
  const day = new Date().toISOString().slice(0,10);
  const raw = `${day}:${request.headers.get('CF-Connecting-IP') || 'unknown'}`;
  const digest = await crypto.subtle.digest('SHA-256',new TextEncoder().encode(raw));
  const source = Array.from(new Uint8Array(digest),v=>v.toString(16).padStart(2,'0')).join('');
  const key = `logs/${day}/${id}.txt`;
  try {
    // Reserve atomically before reading the payload. Duplicate retry IDs reuse their slot.
    await env.TV_STATS.prepare(`INSERT OR IGNORE INTO log_uploads (id, day, source) SELECT ?, ?, ? WHERE (SELECT count(*) FROM log_uploads WHERE day=? AND source=?) < 10 AND (SELECT count(*) FROM log_uploads WHERE day=?) < 500`).bind(id,day,source,day,source,day).run();
    const reservation=await env.TV_STATS.prepare('SELECT source FROM log_uploads WHERE id=? AND day=?').bind(id,day).first();
    if(reservation?.source !== source) return reply({error:'rate_limited'},429);
    if(await env.TV_STORAGE.head(key)) return reply({id},200);
    const reader=request.body?.getReader();
    if(!reader) return reply({error:'empty_log'},400);
    const chunks=[]; let size=0;
    while(true) {
      const {value,done}=await reader.read(); if(done) break;
      size+=value.byteLength;
      if(size>MAX_BYTES) { await reader.cancel(); return reply({error:'payload_too_large'},413); }
      chunks.push(value);
    }
    if(!size) return reply({error:'empty_log'},400);
    const data=new Uint8Array(size); let offset=0;
    for(const chunk of chunks) { data.set(chunk,offset); offset+=chunk.length; }
    await env.TV_STORAGE.put(key,data,{httpMetadata:{contentType:'text/plain; charset=utf-8'}});
    return reply({id},201);
  } catch { return reply({error:'upload_unavailable'},503); }
}
