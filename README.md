# Fultos (FultosAgent Mobile)

**Fultos** is a local-only Android companion app for your PC agent (**FultosAgent**). It connects directly over your local Wi-Fi or phone hotspot to your PC (`ws://<PC_IP>:<PORT>/link`) — no cloud, no accounts, no analytics, and no internet access beyond the local LAN socket.

- **Live PC Screen View**: Full-bleed canvas with fit-to-width, 1x–4x pinch-zoom, pan, double-tap reset, and fullscreen keep-awake mode.
- **Voice Control**: Hold-to-Talk, Tap-to-Toggle, and **Auto (VAD)** hands-free voice mode streaming 16 kHz mono s16le PCM in 100 ms chunks to FultosAgent, showing live level metering, agent status/steps, transcript history, and the plan checklist.
- **Protocol**: Implements [Fultos Link Protocol v1](docs/PROTOCOL.md) with `XXXX-XXXX-XXXX` Crockford pairing keys and HMAC-SHA256 handshake authentication.

## Screenshots

| Home (Disconnected) | Scan & Connect (QR) | Home (Live View & Mic) | Error & Status Toasts | Settings |
| :---: | :---: | :---: | :---: | :---: |
| ![Home Disconnected](docs/screens/home_disconnected.png) | ![Scan & Connect](docs/screens/scanner_screen.png) | ![Home Connected](docs/screens/home_connected.png) | ![Error Toasts](docs/screens/home_connected_toast.png) | ![Settings](docs/screens/settings_screen.png) |

## Download

Direct APK files are stored right in the [`apk/`](apk/) folder of this repository so you can download them directly without needing a separate Release page:

<!-- DOWNLOAD_TABLE_START -->
| Version | Date | Size | SHA-256 | Download | What's new |
| --- | --- | --- | --- | --- | --- |
| v0.3.0 | 2026-12-09 | 14.34 MB | `646bb1a45e87…` | [FultosAgent-v0.3.0.apk](https://github.com/mr-daaku/FultosAgentMicApp/raw/main/apk/FultosAgent-v0.3.0.apk) | PCM16 audio framing fix, 20s timeout & error toasts, offline QR Scan & Connect |
| v0.2.1 | 2026-12-09 | 12.40 MB | `36eba077a1c4…` | [FultosAgent-v0.2.1.apk](https://github.com/mr-daaku/FultosAgentMicApp/raw/main/apk/FultosAgent-v0.2.1.apk) | PC Link-style Settings (Link/Voice/Screen/About tabs, IP:Port paste, Scan LAN, Test button) |
| v0.2.0 | 2026-12-08 | 12.38 MB | `1af25c73f744…` | [FultosAgent-v0.2.0.apk](https://github.com/mr-daaku/FultosAgentMicApp/raw/main/apk/FultosAgent-v0.2.0.apk) | Voice Auto (VAD) hands-free mode, live standby meter, direct `apk/` repo download |
<!-- DOWNLOAD_TABLE_END -->

## Install Steps (Android Sideload)

1. Open the [`apk/`](apk/) folder above or tap the latest download link in the table (`FultosAgent-v0.3.0.apk`) on your phone.
2. When prompted, allow **Install unknown apps** for your browser or file manager.
3. If Google Play Protect shows a warning, tap **More details -> Install anyway** (expected for personal sideloaded APKs).
4. All versions are signed with the same dedicated sideload key (`keystore/fultos-sideload.jks`) so future updates install directly over older versions.

## Pairing Steps

1. **On your PC**: Open **FultosAgent > Settings > Link**, enable **Link**, and open **Show QR** (or note the Server IP, Port `8766`, and 12-character Pairing Key `XXXX-XXXX-XXXX`).
2. **Fastest — Scan & Connect**: On your phone, tap **Scan & Connect** on Home or Settings > Link, grant **Camera** permission, and scan the PC's QR code (`fultos://pair?v=1…`) — Fultos automatically tries the primary host and fallback LAN addresses and connects.
3. **Manual pairing**: Or open **Fultos > Settings > Link**, enter the LAN IP, Port, and Pairing Key (or tap **Paste**), then tap **Connect**.
4. Grant **Microphone** permission when prompted on first mic press or Mic Test.

## Firewall & Hotspot Troubleshooting

- **Same network**: Phone aur PC same Wi-Fi ya phone hotspot par hone chahiye.
- **Windows Firewall**: Ensure TCP port `8766` (or your configured port) is allowed on **Private** networks for `FultosAgent`, or click **Allow LAN access** inside PC Link settings.
- **Phone Hotspot**: If connecting over mobile hotspot, use the PC's hotspot-assigned IPv4 address (usually `192.168.x.x` or `172.20.x.x`).
- **Errors**:
  - `BAD_KEY`: Re-check the 12-char key on the PC status bar.
  - `DISABLED`: Turn **Link** on inside FultosAgent PC settings.
  - `BUSY`: Disconnect the other paired device first.
  - `RATE_LIMITED`: Wait a few seconds after failed key attempts.
  - `NO_PROVIDER`: Set a speech-to-text provider inside FultosAgent PC settings.
  - `BAD_MEDIA` / `STT_FAILED` / `NO_SPEECH`: Shown immediately as a toast on Home so the mic never stays stuck on `transcribing`.

## Protocol & Documentation

- Full wire contract: [docs/PROTOCOL.md](docs/PROTOCOL.md)
- Release history: [CHANGELOG.md](CHANGELOG.md)
