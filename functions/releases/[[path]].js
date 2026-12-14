import { serveApk } from '../_lib/r2-download.js';
export async function onRequestGet(context) {
  const path=Array.isArray(context.params.path)?context.params.path.join('/'):context.params.path;
  const checksum=path?.match(/^(v?\d+(?:\.\d+)+\/(castbay-tv(?:-guard)?\.apk))\.sha256$/);
  if(checksum) {
    const object=await context.env.TV_STORAGE.head(`releases/${checksum[1]}`);
    const digest=object?.customMetadata?.sha256;
    if(!/^[a-f0-9]{64}$/i.test(digest||'')) return new Response('Checksum unavailable',{status:404});
    return new Response(`${digest.toLowerCase()}  ${checksum[2]}\n`,{headers:{'Content-Type':'text/plain; charset=utf-8','Cache-Control':'public, max-age=31536000, immutable','X-Content-Type-Options':'nosniff'}});
  }
  if(!/^v?\d+(?:\.\d+)+\/castbay-tv(?:-guard)?\.apk$/.test(path||'')) return new Response('Not found',{status:404});
  return serveApk(context,`releases/${path}`);
}
