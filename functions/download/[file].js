import { serveApk } from '../_lib/r2-download.js';
export async function onRequestGet(context) {
  const aliases={'castbay-tv.apk':'castbay-tv.apk','aerial-standard.apk':'castbay-tv.apk'};
  const name=aliases[context.params.file];
  if(!name && !["version.txt", "notes.json"].includes(context.params.file)) return context.next();
  const latest=await context.env.TV_STORAGE.get('releases/latest.json');
  if(!latest) {
    if(context.params.file === "version.txt") return new Response('0',{headers:{'Content-Type':'text/plain; charset=utf-8','Cache-Control':'no-cache'}});
    if(context.params.file === "notes.json") return new Response(JSON.stringify({releases:[]}),{headers:{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'}});
    return new Response('Release unavailable',{status:503});
  }
  const {tag,notes_key}=await latest.json();
  if(!/^v?\d+(?:\.\d+)+$/.test(tag)) return new Response('Release unavailable',{status:503});
  if(context.params.file === "version.txt") return new Response(tag,{headers:{'Content-Type':'text/plain; charset=utf-8','Cache-Control':'no-cache'}});
  if(context.params.file === "notes.json") {
    // Older pointers predate R2 notes; keep their existing static notes until backfilled.
    if(!notes_key) return context.next();
    if(notes_key !== `releases/${tag}/notes.json`) return new Response('Release unavailable',{status:503});
    const notes=await context.env.TV_STORAGE.get(notes_key);
    if(!notes) return new Response('Release notes unavailable',{status:503});
    return new Response(notes.body,{headers:{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store'}});
  }
  return serveApk(context,`releases/${tag}/${name}`);
}
