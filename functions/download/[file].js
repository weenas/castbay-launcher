export async function onRequestGet(context) {
  const file = context.params.file;
  if (file === 'version.txt' || file === 'notes.json') return context.next();

  const name =
    file === 'castbay-tv.apk' ||
    file === 'castbay-launcher.apk' ||
    file === 'castbay-tv-guard.apk' ||
    file === 'castbay-launcher-guard.apk'
      ? file
      : /^castbay-launcher(?:-guard)?-\d+(?:\.\d+)+\.apk$/.test(file)
        ? file
        : null;
  if (!name) return context.next();

  const target = new URL(`https://github.com/weenas/castbay-launcher/releases/latest/download/${encodeURIComponent(name)}`);
  return Response.redirect(target, 302);
}
