// Diagnostics are private and must never be served by the public site.
export function onRequest() { return new Response('Not found', {status:404}); }
