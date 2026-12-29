import assert from 'node:assert/strict';
import test from 'node:test';
import { onRequestGet } from './releases/[[path]].js';

test('redirects a versioned CastBay Launcher APK to its matching GitHub release', async () => {
  const context = {
    params: { path: 'v1.1.0/castbay-launcher-1.1.0.apk' },
    request: new Request('https://launcher.weenas.com/releases/v1.1.0/castbay-launcher-1.1.0.apk'),
  };

  const response = await onRequestGet(context);
  assert.equal(response.status, 302);
  assert.equal(response.headers.get('location'),
    'https://github.com/weenas/castbay-launcher/releases/download/v1.1.0/castbay-launcher-1.1.0.apk');
});

test('does not serve a versioned APK under a different release version', async () => {
  const context = {
    params: { path: 'v1.1.0/castbay-launcher-1.1.1.apk' },
    request: new Request('https://launcher.weenas.com/releases/v1.1.0/castbay-launcher-1.1.1.apk'),
    env: { TV_STORAGE: { async head() { return null; }, async get() { return null; } } },
  };

  const response = await onRequestGet(context);
  assert.equal(response.status, 404);
});

test('returns the checksum for a versioned launcher asset', async () => {
  const keys = [];
  const digest = 'a'.repeat(64);
  const context = {
    params: { path: 'v1.1.0/castbay-launcher-1.1.0.apk.sha256' },
    request: new Request('https://launcher.weenas.com/releases/v1.1.0/castbay-launcher-1.1.0.apk.sha256'),
    env: {
      TV_STORAGE: {
        async head(key) { keys.push(key); return { customMetadata: { sha256: digest } }; },
      },
    },
  };

  const response = await onRequestGet(context);
  assert.equal(response.status, 200);
  assert.equal(await response.text(), `${digest}  castbay-launcher-1.1.0.apk\n`);
  assert.deepEqual(keys, ['releases/v1.1.0/castbay-launcher-1.1.0.apk']);
});

test('redirects a versioned guard CastBay Launcher APK to its matching GitHub release', async () => {
  const context = {
    params: { path: 'v1.3.0/castbay-launcher-guard-1.3.0.apk' },
    request: new Request('https://launcher.weenas.com/releases/v1.3.0/castbay-launcher-guard-1.3.0.apk'),
  };

  const response = await onRequestGet(context);
  assert.equal(response.status, 302);
  assert.equal(response.headers.get('location'),
    'https://github.com/weenas/castbay-launcher/releases/download/v1.3.0/castbay-launcher-guard-1.3.0.apk');
});
