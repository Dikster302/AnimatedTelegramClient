import { createHmac, timingSafeEqual } from "node:crypto";
import { createServer } from "node:http";
import { WebSocketServer, WebSocket } from "ws";

const PORT = Number(process.env.PORT || 8080);
const JWT_SECRET = process.env.LIVE_TYPING_JWT_SECRET || "";
const MAX_TEXT = 4096;
const MAX_CONNECTIONS_PER_USER = 4;
const RATE_WINDOW_MS = 1000;
const RATE_MAX = 24;
const IDLE_TTL_MS = 12_000;
const connections = new Map();

if (JWT_SECRET.length < 32) {
  throw new Error("LIVE_TYPING_JWT_SECRET must contain at least 32 characters");
}

function b64urlDecode(value) {
  return Buffer.from(value.replace(/-/g, "+").replace(/_/g, "/"), "base64");
}

function verifyToken(token) {
  const parts = String(token || "").split(".");
  if (parts.length !== 3) throw new Error("invalid token");
  const input = parts[0] + "." + parts[1];
  const expected = createHmac("sha256", JWT_SECRET).update(input).digest();
  const actual = b64urlDecode(parts[2]);
  if (actual.length !== expected.length || !timingSafeEqual(actual, expected)) {
    throw new Error("invalid signature");
  }
  const header = JSON.parse(b64urlDecode(parts[0]).toString("utf8"));
  const claims = JSON.parse(b64urlDecode(parts[1]).toString("utf8"));
  const now = Math.floor(Date.now() / 1000);
  if (header.alg !== "HS256" || claims.iss !== "specialgram-live-typing"
      || claims.aud !== "specialgram-live-typing" || !Number.isInteger(claims.exp)
      || claims.exp <= now || claims.exp > now + 15 * 60
      || !Number.isSafeInteger(claims.sub) || !Number.isSafeInteger(claims.peer)
      || !Number.isSafeInteger(claims.chat) || claims.sub <= 0 || claims.peer <= 0
      || claims.chat <= 0 || claims.sub === claims.peer
      || claims.liveTyping !== true) {
    throw new Error("invalid claims");
  }
  return claims;
}

function roomKey(c) {
  const pair = [c.sub, c.peer].sort((a, b) => a - b);
  return c.chat + ":" + pair[0] + ":" + pair[1];
}

function send(ws, value) {
  if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify(value));
}

const server = createServer((req, res) => {
  if (req.url === "/health") {
    res.writeHead(200, { "content-type": "application/json", "cache-control": "no-store" });
    res.end(JSON.stringify({ ok: true, mode: "ephemeral", persistedDrafts: false }));
    return;
  }
  res.writeHead(404);
  res.end();
});

const wss = new WebSocketServer({
  noServer: true,
  maxPayload: MAX_TEXT + 512,
  perMessageDeflate: false,
  clientTracking: true
});

server.on("upgrade", (req, socket, head) => {
  if (req.url !== "/live-typing") {
    socket.destroy();
    return;
  }
  const auth = req.headers.authorization || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
  let claims;
  try {
    claims = verifyToken(token);
  } catch {
    socket.write("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n");
    socket.destroy();
    return;
  }
  const key = roomKey(claims);
  const existing = connections.get(key) || new Set();
  const sameUser = [...existing].filter(ws => ws.claims.sub === claims.sub && ws.readyState === WebSocket.OPEN);
  if (sameUser.length >= MAX_CONNECTIONS_PER_USER) {
    socket.write("HTTP/1.1 429 Too Many Requests\r\nConnection: close\r\n\r\n");
    socket.destroy();
    return;
  }
  wss.handleUpgrade(req, socket, head, ws => {
    ws.claims = claims;
    ws.roomKey = key;
    ws.rate = [];
    existing.add(ws);
    connections.set(key, existing);
    wss.emit("connection", ws);
  });
});

wss.on("connection", ws => {
  ws.on("message", raw => {
    let packet;
    try { packet = JSON.parse(raw.toString("utf8")); } catch { ws.close(1007, "invalid packet"); return; }
    const now = Date.now();
    ws.rate = ws.rate.filter(t => now - t < RATE_WINDOW_MS);
    if (ws.rate.length >= RATE_MAX) { ws.close(1008, "rate limit"); return; }
    ws.rate.push(now);

    if (packet.type === "clear") {
      const peers = connections.get(ws.roomKey);
      if (peers) for (const peer of peers) if (peer !== ws) send(peer, { type: "clear" });
      return;
    }
    if (packet.type !== "draft" || typeof packet.text !== "string"
        || packet.text.length === 0 || packet.text.length > MAX_TEXT) {
      ws.close(1008, "invalid draft");
      return;
    }
    // Relay only. No draft is cached, queued, logged, or written to disk.
    const peers = connections.get(ws.roomKey);
    if (peers) for (const peer of peers) {
      if (peer !== ws && peer.claims.liveTyping === true
          && peer.claims.sub === ws.claims.peer
          && peer.claims.peer === ws.claims.sub) {
        send(peer, { type: "draft", text: packet.text, expiresInMs: IDLE_TTL_MS });
      }
    }
  });

  ws.on("close", () => {
    const peers = connections.get(ws.roomKey);
    if (!peers) return;
    peers.delete(ws);
    for (const peer of peers) send(peer, { type: "clear" });
    if (peers.size === 0) connections.delete(ws.roomKey);
  });
  ws.on("error", () => {});
});

server.listen(PORT, "0.0.0.0", () => {
  process.stdout.write("Specialgram Live Typing relay listening on " + PORT + "\n");
});
