# Changelog

## v0.2.1 (2026-12-09)
- Updated Settings to match PC **Fultos Settings > Link** workflow: quick section pills (**Link · Voice · Screen · About**), live link status pill (`Waiting for PC`), `IP:Port` paste auto-split (`10.23.38.230:8766`), **Scan LAN** (`UDP 8767`) button, visible **Pairing key** toggle, and **Test** TCP reachability check with Windows hotspot hint.

## v0.2.0 (2026-12-08)
- Added **Auto (VAD)** hands-free voice mode: continuous 16 kHz monitoring with pre-roll buffer, automatic speech-onset `audio.start(mode="auto")`, trailing-silence `audio.stop(reason="vad")`, and Auto-standby live level indicator.
- Updated repository download links to `mr-daaku/FultosAgentMicApp`.

## v0.1.0 (2026-12-08)
- Initial release of Fultos Android companion for FultosAgent.
- Implemented Fultos Link Protocol v1 (`ws://<PC_IP>:<PORT>/link`) with Crockford key normalization (`XXXX-XXXX-XXXX`) and HMAC-SHA256 challenge-response authentication.
- Live full-bleed PC screen viewer (`Canvas`) with fit-to-width, 1x–4x pinch-zoom, pan, double-tap reset, and `#240A12` letterbox.
- 16 kHz mono s16le PCM audio capture in 100 ms (3200-byte) chunks with Hold-to-Talk, Tap-to-Toggle, pulsing ring, live level meter, and Stop (`control.stop_task`).
- Auto-hiding top HUD, fullscreen keep-awake mode, transcript + plan checklist bottom sheet, and automatic reconnect backoff (`1, 2, 4, 8, 15 s`).
- Settings cards for Connection, Voice (including Mic Test), Screen (quality/FPS/width/monitor picker/background pause), and About.
