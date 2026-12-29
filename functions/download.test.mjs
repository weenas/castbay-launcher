import assert from 'node:assert/strict';
import test from 'node:test';
import { onRequestGet } from './download/[file].js';

function request(file) {
  const context = {
    params: { file },
    request: new Request(`https://launcher.weenas.com/download/${file}`),
    next() { return new Response(`static:${file}`, { status: 200 }); },
  };
  return onRequestGet(context);
}

test('serves the Pages-generated version tag', async () => {
  const response = await request('version.txt');
  assert.equal(response.status, 200);
  assert.equal(await response.text(), 'static:version.txt');
});

test('serves the Pages-generated bilingual release notes', async () => {
  const response = await request('notes.json');
  assert.equal(response.status, 200);
  assert.equal(await response.text(), 'static:notes.json');
});

test('redirects the stable launcher asset to GitHub Releases', async () => {
  const response = await request('castbay-launcher.apk');
  assert.equal(response.status, 302);
  assert.equal(response.headers.get('location'),
    'https://github.com/weenas/castbay-launcher/releases/latest/download/castbay-launcher.apk');
});

test('keeps the 1.1.0 legacy APK alias on its release asset', async () => {
  const response = await request('castbay-tv.apk');
  assert.equal(response.status, 302);
  assert.equal(response.headers.get('location'),
    'https://github.com/weenas/castbay-launcher/releases/latest/download/castbay-tv.apk');
});

test('redirects the guard launcher asset to GitHub Releases', async () => {
  const response = await request('castbay-launcher-guard.apk');
  assert.equal(response.status, 302);
  assert.equal(response.headers.get('location'),
    'https://github.com/weenas/castbay-launcher/releases/latest/download/castbay-launcher-guard.apk');
});
