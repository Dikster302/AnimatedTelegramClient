const MAX_TEXT = 4096;
const MAX_CONNECTIONS_PER_USER = 4;
const RATE_WINDOW_MS = 1000;
const RATE_MAX = 24;
const PREVIEW_TTL_MS = 12_000;
const encoder = new TextEncoder();

function decodeBase64Url(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized + "=".repeat((4 - normalized.length % 4) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

async function verifyToken(token, secret) {
  const parts = String(token || "").split(".");
  if (parts.length !== 3 || !secret || secret.length < 32) throw new Error("unauthorized");
  const header = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[0])));
  const claims = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[1])));
  if (header.alg !== "HS256" || header.typ && header.typ !== "JWT") throw new Error("unauthorized");
  const key = await crypto.subtle.importKey(
    "raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["verify"]
  );
  const valid = await crypto.subtle.verify(
    "HMAC", key, decodeBase64Url(parts[2]), encoder.encode(parts[0] + "." + parts[1])
  );
  const now = Math.floor(Date.now() / 1000);
  if (!valid || claims.iss !== "specialgram-live-typing"
      || claims.aud !== "specialgram-live-typing"
      || !Number.isSafeInteger(claims.exp) || claims.exp <= now
      || claims.exp > now + 15 * 60
      || !Number.isSafeInteger(claims.sub) || !Number.isSafeInteger(claims.peer)
      || !Number.isSafeInteger(claims.chat) || claims.sub <= 0 || claims.peer <= 0
      || claims.chat <= 0 || claims.sub === claims.peer || claims.liveTyping !== true) {
    throw new Error("unauthorized");
  }
  return claims;
}

function roomKey(claims) {
  const pair = [claims.sub, claims.peer].sort((a, b) => a - b);
  return claims.chat + ":" + pair[0] + ":" + pair[1];
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return Response.json(
        { ok: true, mode: "ephemeral-websocket", persistedDrafts: false },
        { headers: { "cache-control": "no-store" } }
      );
    }
    if (url.pathname !== "/live-typing" || request.method !== "GET") {
      return new Response("Not found", { status: 404 });
    }
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket upgrade required", { status: 426 });
    }
    const authorization = request.headers.get("Authorization") || "";
    const token = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
    let claims;
    try {
      claims = await verifyToken(token, env.LIVE_TYPING_JWT_SECRET);
    } catch {
      return new Response("Unauthorized", { status: 401 });
    }
    const id = env.LIVE_TYPING_ROOM.idFromName(roomKey(claims));
    const stub = env.LIVE_TYPING_ROOM.get(id);
    const headers = new Headers(request.headers);
    headers.set("x-specialgram-verified-claims", JSON.stringify(claims));
    return stub.fetch(new Request(request, { headers }));
  }
};

export class LiveTypingRoom {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
  }

  async fetch(request) {
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket upgrade required", { status: 426 });
    }
    let claims;
    try {
      claims = JSON.parse(request.headers.get("x-specialgram-verified-claims") || "null");
      if (!claims || claims.liveTyping !== true) throw new Error("invalid claims");
    } catch {
      return new Response("Unauthorized", { status: 401 });
    }

    const active = this.ctx.getWebSockets();
    const sameUser = active.filter(ws => {
      const metadata = ws.deserializeAttachment();
      return metadata && metadata.sub === claims.sub;
    });
    if (sameUser.length >= MAX_CONNECTIONS_PER_USER) {
      return new Response("Too many connections", { status: 429 });
    }

    const [client, server] = Object.values(new WebSocketPair());
    this.ctx.acceptWebSocket(server);
    server.serializeAttachment({
      sub: claims.sub,
      peer: claims.peer,
      chat: claims.chat,
      rateWindowStartedAt: Date.now(),
      rateCount: 0
    });
    return new Response(null, { status: 101, webSocket: client });
  }

  webSocketMessage(socket, message) {
    const metadata = socket.deserializeAttachment();
    if (!metadata || typeof message !== "string" || message.length > MAX_TEXT + 128) {
      socket.close(1008, "invalid packet");
      return;
    }
    const now = Date.now();
    if (now - metadata.rateWindowStartedAt >= RATE_WINDOW_MS) {
      metadata.rateWindowStartedAt = now;
      metadata.rateCount = 0;
    }
    metadata.rateCount += 1;
    socket.serializeAttachment(metadata);
    if (metadata.rateCount > RATE_MAX) {
      socket.close(1008, "rate limit");
      return;
    }

    let packet;
    try { packet = JSON.parse(message); } catch {
      socket.close(1007, "invalid packet");
      return;
    }
    if (packet.type === "clear") {
      this.broadcastClear(socket, metadata);
      return;
    }
    if (packet.type !== "draft" || typeof packet.text !== "string"
        || packet.text.length === 0 || encoder.encode(packet.text).byteLength > MAX_TEXT) {
      socket.close(1008, "invalid draft");
      return;
    }
    const outgoing = JSON.stringify({
      type: "draft", text: packet.text, expiresInMs: PREVIEW_TTL_MS
    });
    for (const peerSocket of this.ctx.getWebSockets()) {
      if (peerSocket === socket) continue;
      const peer = peerSocket.deserializeAttachment();
      if (peer && peer.sub === metadata.peer && peer.peer === metadata.sub
          && peer.chat === metadata.chat) {
        try { peerSocket.send(outgoing); } catch { }
      }
    }
  }

  webSocketClose(socket, code, reason) {
    const metadata = socket.deserializeAttachment();
    if (metadata) this.broadcastClear(socket, metadata);
    if (code >= 1000 && code < 5000 && ![1004, 1005, 1006, 1015].includes(code)) {
      try { socket.close(code, reason); } catch { }
    } else {
      try { socket.close(); } catch { }
    }
  }

  webSocketError(socket) {
    const metadata = socket.deserializeAttachment();
    if (metadata) this.broadcastClear(socket, metadata);
  }

  broadcastClear(source, metadata) {
    const packet = JSON.stringify({ type: "clear" });
    for (const peerSocket of this.ctx.getWebSockets()) {
      if (peerSocket === source) continue;
      const peer = peerSocket.deserializeAttachment();
      if (peer && peer.sub === metadata.peer && peer.peer === metadata.sub
          && peer.chat === metadata.chat) {
        try { peerSocket.send(packet); } catch { }
      }
    }
  }
}
