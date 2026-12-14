# Apple Remote feature

This isolated feature embeds the Companion/Bonjour receiver from [`corvofeng/atv-core`](https://github.com/corvofeng/atv-core), pinned to commit `8a4ada29bb7cad31e0315c3387b277eb9ab8c988`, and uses `dev.mobile:dadb` for the explicitly user-authorized loopback ADB transport.

The feature is disabled by default. It starts only after the user enables it in Personalization settings. It connects to `127.0.0.1:5555`, relies on Android's ADB trust confirmation, and sends a strict allowlist of Android key events. The native server uses a fresh four-digit pairing code per start, exposes no debug web UI, and does not log or emit the code through diagnostics.

The upstream Cargo workspace declares MIT licensing. See `native/licenses/MIT.txt`.
