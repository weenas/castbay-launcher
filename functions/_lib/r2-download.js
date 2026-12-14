export async function serveApk({request,env},key) {
  const object=await env.TV_STORAGE.get(key,{range:request.headers,onlyIf:request.headers});
  if(!object) return new Response('Not found',{status:404});
  const headers=new Headers({'Content-Type':'application/vnd.android.package-archive','ETag':object.httpEtag,'Cache-Control':'private, no-store, no-transform','Accept-Ranges':'bytes'});
  if(!object.body) return new Response(null,{status:304,headers});
  let status=200;
  if(request.headers.has('Range') && object.range && 'offset' in object.range) {
    const {offset,length}=object.range;
    headers.set('Content-Range',`bytes ${offset}-${offset+length-1}/${object.size}`);
    headers.set('Content-Length',String(length)); status=206;
  } else headers.set('Content-Length',String(object.size));
  return new Response(object.body,{status,headers});
}
