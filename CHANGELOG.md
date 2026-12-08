# Changelog

## v0.1.0 (2026-12-08)
- Initial release of Fultos Android companion for FultosAgent.
- Implemented Fultos Link Protocol v1 (`ws://<PC_IP>:<PORT>/link`) with Crockford key normalization (`XXXX-XXXX-XXXX`) and HMAC-SHA256 challenge-response authentication.
- Live full-bleed PC screen viewer (`Canvas`) with fit-to-width, 1x–4x pinch-zoom, pan, double-tap reset, and `#240A12` letterbox.
- 16 kHz mono s16le PCM audio capture in 100 ms (3200-byte) chunks with Hold-to-Talk, Tap-to-Toggle, pulsing ring, live level meter, and Stop (`control.stop_task`).
- Auto-hiding top HUD, fullscreen keep-awake mode, transcript + plan checklist bottom sheet, and automatic reconnect backoff (`1, 2, 4, 8, 15 s`).
- Settings cards for Connection, Voice (including Mic Test), Screen (quality/FPS/width/monitor picker/background pause), and About.
