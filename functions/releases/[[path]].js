export async function onRequestGet(context) {
  const path=Array.isArray(context.params.path)?context.params.path.join('/'):context.params.path;
  const versioned=path?.match(/^(v?\d+(?:\.\d+)+)\/(castbay-launcher(?:-guard)?-\d+(?:\.\d+)+\.apk)$/);
  if(versioned && versioned[1].replace(/^v/, '') === versioned[2].replace(/^castbay-launcher(?:-guard)?-/, '').slice(0, -'.apk'.length)) {
    return Response.redirect(`https://github.com/weenas/castbay-launcher/releases/download/${versioned[1].startsWith('v') ? versioned[1] : `v${versioned[1]}`}/${versioned[2]}`, 302);
  }
  const versionedChecksum=path?.match(/^(v?\d+(?:\.\d+)+)\/(castbay-launcher(?:-guard)?-(\d+(?:\.\d+)+)\.apk)\.sha256$/);
  const legacyChecksum=path?.match(/^(v?\d+(?:\.\d+)+)\/(castbay-tv(?:-guard)?\.apk)\.sha256$/);
  const checksum=versionedChecksum && versionedChecksum[1].replace(/^v/, '') === versionedChecksum[3]
    ? {key: `${versionedChecksum[1]}/${versionedChecksum[2]}`, name: versionedChecksum[2]}
    : legacyChecksum ? {key: `${legacyChecksum[1]}/${legacyChecksum[2]}`, name: legacyChecksum[2]} : null;
  if(checksum) {
    const object=await context.env.TV_STORAGE.head(`releases/${checksum.key}`);
    const digest=object?.customMetadata?.sha256;
    if(!/^[a-f0-9]{64}$/i.test(digest||'')) return new Response('Checksum unavailable',{status:404});
    return new Response(`${digest.toLowerCase()}  ${checksum.name}\n`,{headers:{'Content-Type':'text/plain; charset=utf-8','Cache-Control':'public, max-age=31536000, immutable','X-Content-Type-Options':'nosniff'}});
  }
  return new Response('Not found',{status:404});
}
