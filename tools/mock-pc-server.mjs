#!/usr/bin/env node
/**
 * FultosAgent Mock PC Server (FULTOS LINK PROTOCOL v1)
 * Usage:
 *   node tools/mock-pc-server.mjs --host 0.0.0.0 --port 8766 --key K7QM92XD4T8Z
 *   Optional test modes: --drop-after-chunks 3 --error-on-stop NO_PROVIDER --disabled true
 */
import crypto from "node:crypto";
import { WebSocketServer } from "ws";

const args = process.argv.slice(2);
const arg = (name, def) => {
  const idx = args.indexOf(`--${name}`);
  return idx >= 0 && args[idx + 1] ? args[idx + 1] : def;
};

const HOST = arg("host", "0.0.0.0");
const PORT = Number(arg("port", "8766"));
const PAIRING_KEY = normalizeKey(arg("key", "K7QM92XD4T8Z"));
const DISABLED = arg("disabled", "false") === "true";
const DROP_AFTER_CHUNKS = Number(arg("drop-after-chunks", "0"));
const ERROR_ON_STOP = arg("error-on-stop", "");

function normalizeKey(raw) {
  return raw.toUpperCase().replace(/[\s-]/g, "").replace(/O/g, "0").replace(/[IL]/g, "1");
}

function makeSyntheticJpeg(width = 640, height = 360, frameSeq = 1) {
  const comment = Buffer.from(`FULTOS_FRAME_${frameSeq}_${width}x${height}`);
  return Buffer.concat([
    Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00]),
    Buffer.from([0xff, 0xfe, 0x00, comment.length + 2]),
    comment,
    Buffer.from([0xff, 0xd9]),
  ]);
}

function buildScreenFrame(seq, width, height, jpegBuf) {
  const out = Buffer.allocUnsafe(10 + jpegBuf.length);
  out.writeUInt8(1, 0);
  out.writeUInt8(1, 1);
  out.writeUInt32LE(seq >>> 0, 2);
  out.writeUInt16LE(width, 6);
  out.writeUInt16LE(height, 8);
  jpegBuf.copy(out, 10);
  return out;
}

const wss = new WebSocketServer({ host: HOST, port: PORT, path: "/link" });
let activeDevId = null;
let activeWs = null;
const badAttempts = new Map();

console.log(`Fultos mock PC server listening on ws://${HOST}:${PORT}/link (key=${PAIRING_KEY})`);

wss.on("connection", (ws, req) => {
  const remoteIp = req.socket.remoteAddress || "local";
  let devId = null;
  let nonce = null;
  let ready = false;
  let frameSeq = 0;
  let frameTimer = null;
  let audioChunks = 0;
  let audioBytes = 0;

  const handshakeTimer = setTimeout(() => {
    if (!ready) ws.close(1000, "handshake timeout");
  }, 10_000);

  ws.on("message", (data, isBinary) => {
    if (isBinary) {
      if (!ready) return ws.close(1008, "not ready");
      const buf = Buffer.from(data);
      if (buf.length < 6) {
        ws.send(JSON.stringify({ t: "error", code: "BAD_MEDIA", msg: "Frame too short." }));
        return ws.close(1008, "BAD_MEDIA");
      }
      const kind = buf.readUInt8(0);
      if (kind === 2) {
        const pcmLen = buf.length - 6;
        if (pcmLen === 0 || pcmLen % 2 !== 0 || pcmLen > 65536) {
          ws.send(JSON.stringify({ t: "error", code: "BAD_MEDIA", msg: "Invalid PCM16 sample length." }));
          return ws.close(1008, "BAD_MEDIA");
        }
        audioChunks++;
        audioBytes += pcmLen;
        if (DROP_AFTER_CHUNKS > 0 && audioChunks >= DROP_AFTER_CHUNKS) {
          ws.terminate();
        }
      }
      return;
    }

    let msg;
    try {
      msg = JSON.parse(data.toString("utf8"));
    } catch {
      return ws.close(1008, "bad json");
    }

    if (!ready) {
      if (msg.t === "hello") {
        if (DISABLED) {
          ws.send(JSON.stringify({ t: "error", code: "DISABLED", msg: "Link is disabled" }));
          return ws.close(1000, "DISABLED");
        }
        if (msg.v !== 1) {
          ws.send(JSON.stringify({ t: "error", code: "BAD_VERSION", msg: "Unsupported version" }));
          return ws.close(1000, "BAD_VERSION");
        }
        const fails = badAttempts.get(remoteIp) || 0;
        if (fails >= 5) {
          ws.send(JSON.stringify({ t: "error", code: "RATE_LIMITED", msg: "Too many bad attempts" }));
          return ws.close(1000, "RATE_LIMITED");
        }
        devId = String(msg.dev_id || "");
        nonce = crypto.randomBytes(16).toString("hex");
        ws.send(JSON.stringify({ t: "challenge", v: 1, nonce, server: "FultosAgent", ver: "0.5.0" }));
      } else if (msg.t === "auth" && nonce) {
        const expected = crypto.createHmac("sha256", Buffer.from(PAIRING_KEY, "utf8"))
          .update(`${nonce}:${devId}`)
          .digest("hex");
        if (msg.mac !== expected) {
          badAttempts.set(remoteIp, (badAttempts.get(remoteIp) || 0) + 1);
          ws.send(JSON.stringify({ t: "error", code: "BAD_KEY", msg: "Invalid key" }));
          return ws.close(1000, "BAD_KEY");
        }
        if (activeWs && activeDevId && activeDevId !== devId) {
          ws.send(JSON.stringify({ t: "error", code: "BUSY", msg: "Another device connected" }));
          return ws.close(1000, "BUSY");
        }
        if (activeWs && activeDevId === devId) activeWs.close(1000, "replaced");
        badAttempts.delete(remoteIp);
        ready = true;
        clearTimeout(handshakeTimer);
        activeDevId = devId;
        activeWs = ws;
        ws.send(JSON.stringify({
          t: "ready",
          session: crypto.randomUUID(),
          features: { view: true, audio: true, stt: "local", pc_mic: false, confirm: false },
          monitors: [
            { id: 1, w: 1920, h: 1080, primary: true },
            { id: 2, w: 2560, h: 1440, primary: false },
          ],
        }));
        ws.send(JSON.stringify({ t: "status", state: "idle", task: "Ready", step: "0/0", detail: "Listening" }));
        frameTimer = setInterval(() => {
          if (ready && ws.readyState === 1) {
            frameSeq++;
            ws.send(buildScreenFrame(frameSeq, 640, 360, makeSyntheticJpeg(640, 360, frameSeq)));
          }
        }, 250);
      } else {
        ws.close(1008, "invalid handshake message");
      }
      return;
    }

    switch (msg.t) {
      case "ping":
        ws.send(JSON.stringify({ t: "pong", ts: msg.ts }));
        break;
      case "view.set":
        if (msg.on === false && frameTimer) {
          clearInterval(frameTimer);
          frameTimer = null;
        }
        break;
      case "audio.start":
        audioChunks = 0;
        audioBytes = 0;
        ws.send(JSON.stringify({ t: "status", state: "listening", task: "Voice command", step: "1/3", detail: "Listening..." }));
        break;
      case "audio.stop":
        if (msg.reason === "cancel") {
          ws.send(JSON.stringify({ t: "status", state: "idle", task: "Cancelled", step: "0/0", detail: "" }));
        } else if (ERROR_ON_STOP) {
          ws.send(JSON.stringify({ t: "error", code: ERROR_ON_STOP, msg: `Simulated ${ERROR_ON_STOP}` }));
          ws.send(JSON.stringify({ t: "status", state: "idle", task: "Ready", step: "0/0", detail: "" }));
        } else {
          ws.send(JSON.stringify({ t: "status", state: "transcribing", task: "Voice command", step: "2/3", detail: `Received ${audioChunks} chunks (${audioBytes} bytes)` }));
          ws.send(JSON.stringify({ t: "transcript", utt: msg.utt, text: "Chrome kholo aur GitHub check karo", final: true, lang: "hi", source: "phone" }));
          ws.send(JSON.stringify({
            t: "plan",
            items: [
              { id: 1, goal: "Transcribe voice command", status: "done" },
              { id: 2, goal: "Open Chrome window", status: "doing" },
              { id: 3, goal: "Check GitHub notifications", status: "pending" },
            ],
          }));
          ws.send(JSON.stringify({ t: "status", state: "working", task: "Opening Chrome", step: "2/3", detail: "Launching browser" }));
          ws.send(JSON.stringify({ t: "reply", text: "Chrome khol diya hai, GitHub check kar raha hoon.", kind: "done" }));
        }
        break;
      case "text":
        ws.send(JSON.stringify({ t: "reply", text: `Command mila: ${msg.text}`, kind: "done" }));
        break;
      case "control":
        if (msg.action === "stop_task") {
          ws.send(JSON.stringify({ t: "status", state: "idle", task: "Stopped", step: "0/0", detail: "Stopped by user" }));
          ws.send(JSON.stringify({ t: "reply", text: "Task rok diya gaya.", kind: "info" }));
        }
        break;
    }
  });

  ws.on("close", () => {
    clearTimeout(handshakeTimer);
    if (frameTimer) clearInterval(frameTimer);
    if (activeWs === ws) {
      activeWs = null;
      activeDevId = null;
    }
  });
});
