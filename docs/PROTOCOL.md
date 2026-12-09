# Fultos Link Protocol v1

```text
=========== FULTOS LINK PROTOCOL v1 (PC agent <-> phone app; local network only) ===========
Transport: WebSocket `ws://<PC_IP>:<PORT>/link`, default PORT 8766, one controller at a time. Text frames = JSON `{"t":"<type>",...}`; binary frames = media. UTF-8, integers little-endian.

1) Pairing key: 12 chars from the Crockford base32 alphabet 0123456789ABCDEFGHJKMNPQRSTVWXYZ (CSPRNG), displayed XXXX-XXXX-XXXX. Normalize before use: uppercase, strip spaces and dashes, O->0, I/L->1. The key is never sent over the network.

2) Handshake
 C->S {"t":"hello","v":1,"device":"Pixel 7","dev_id":"<uuid kept on phone>","app":"0.1.0"}
 S->C {"t":"challenge","v":1,"nonce":"<32 hex chars = 16 random bytes>","server":"FultosAgent","ver":"0.5.0"}
 C->S {"t":"auth","mac":"<hex lowercase of HMAC-SHA256(key=utf8(normalized_key), msg=utf8(nonce + ":" + dev_id))>"}
 S->C {"t":"ready","session":"<uuid>","features":{"view":true,"audio":true,"stt":"local|cloud|none","pc_mic":false,"confirm":false},"monitors":[{"id":1,"w":1920,"h":1080,"primary":true}]}
 or {"t":"error","code":"BAD_KEY|BUSY|DISABLED|BAD_VERSION|RATE_LIMITED","msg":"..."} then close.
 Nothing except hello/auth is accepted before `ready` (close 1008). Handshake timeout 10 s. Same dev_id reconnecting replaces its old socket (no BUSY); a different device while one is connected gets BUSY.
 TEST VECTOR: key "K7QM92XD4T8Z" (typed as "k7qm-92xd-4t8z"), nonce "00112233445566778899aabbccddeeff", dev_id "device-1" -> mac "0c93d62486a09e3b4e5b2ab998f75a0b78f304279675b9fc557efab7ccc2b3a4".

3) JSON messages after ready
 Phone -> PC
  {"t":"ping","ts":<ms>}  -> PC replies {"t":"pong","ts":<same>}
  {"t":"view.set","on":true,"fps":8,"quality":55,"max_w":1280,"monitor":1}   (on:false stops frames)
  {"t":"audio.start","utt":"<id>","rate":16000,"ch":1,"fmt":"s16le","mode":"hold|toggle|auto","lang":"auto|hi|en"}
  {"t":"audio.stop","utt":"<id>","reason":"released|toggled|vad|cancel"}   (cancel = discard)
  {"t":"text","text":"...","lang":"hi|en"}    (typed command or phone-side STT result; handled like a Telegram/voice message)
  {"t":"control","action":"stop_task|pause|resume"}
 PC -> phone
  {"t":"status","state":"idle|listening|transcribing|thinking|working|paused|offline","task":"short title","step":"2/4","detail":"..."}  (on change, max 5/s)
  {"t":"transcript","utt":"<id>","text":"...","final":true,"lang":"hi","source":"phone|pc"}
  {"t":"reply","text":"...","kind":"info|done|error|question"}
  {"t":"plan","items":[{"id":1,"goal":"Open Notepad","status":"done|doing|pending|failed"}]}
  {"t":"monitors","items":[{"id":1,"w":1920,"h":1080,"primary":true}]}   (when displays change)
  {"t":"error","code":"STT_FAILED|NO_MIC|NO_PROVIDER|...","msg":"..."}   (non-fatal)
 Reserved, do NOT implement in v1: confirm.request/confirm.answer, tts audio, remote mouse/keyboard.

4) Binary frames: header = u8 kind, u8 flags, u32 seq, then payload.
 kind 1 = screen frame PC->phone: header + u16 width + u16 height + JPEG bytes (flags bit0 = full frame).
 kind 2 = audio chunk phone->PC: header + raw PCM s16le mono 16 kHz; 100 ms = 3200 bytes per chunk (last one may be smaller; flags bit1 = last chunk).
 Limits: audio chunk <= 64 KB, one utterance <= 60 s, JSON message <= 64 KB; violation -> error + close. The phone treats screen frames as latest-wins (drop old frames, never queue).

5) Liveness: phone pings every 5 s; PC drops sessions silent for 20 s; phone auto-reconnects with backoff 1,2,4,8,15 s and re-runs the handshake.
6) Optional later (v1.1, not required): UDP discovery on port 8767 ("FULTOS?" -> JSON {name,ip,port,ver}); AES-GCM payload encryption.

7) Pairing QR / link
 URI: fultos://pair?v=1&host=<ipv4>&port=<1-65535>&key=<XXXX-XXXX-XXXX>&name=<url-encoded PC name>[&alt=<ipv4>[,<ipv4>...]]
 Example: fultos://pair?v=1&host=192.168.1.20&port=8766&key=K7QM-92XD-4T8Z&name=My%20PC&alt=10.23.38.230
 Phone: accept only v=1; host/alt must be IPv4; port 1-65535; key must normalize to 12 Crockford-base32 chars; try host then each alt (2.5 s connect timeout each). The URI contains the secret key: never log it, never show it in the events list (log "Scanned PC <name>" only).
=========== END OF PROTOCOL ===========
```

