import test from "node:test";
import assert from "node:assert/strict";
import { createHmac, webcrypto } from "node:crypto";
import worker, { LiveTypingRoom } from "../worker.mjs";

globalThis.crypto ??= webcrypto;

function makeToken(secret, overrides = {}) {
  const encode = value => Buffer.from(JSON.stringify(value)).toString("base64url");
  const header = encode({ alg: "HS256", typ: "JWT" });
  const now = Math.floor(Date.now() / 1000);
  const claims = encode({
    iss: "specialgram-live-typing", aud: "specialgram-live-typing",
    sub: 200, peer: 100, chat: 123, exp: now + 300, liveTyping: true,
    ...overrides
  });
  const input = header + "." + claims;
  return input + "." + createHmac("sha256", secret).update(input).digest("base64url");
}

test("health endpoint declares ephemeral mode and no persisted drafts", async () => {
  const response = await worker.fetch(new Request("https://unit.test/health"), {});
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), {
    ok: true,
    mode: "ephemeral-websocket",
    persistedDrafts: false,
    persistedConnectionMetadata: true
  });
});

test("unknown paths are not exposed", async () => {
  const response = await worker.fetch(new Request("https://unit.test/other"), {});
  assert.equal(response.status, 404);
});

test("live endpoint rejects ordinary HTTP requests", async () => {
  const response = await worker.fetch(new Request("https://unit.test/live-typing"), {});
  assert.equal(response.status, 426);
});

test("live endpoint rejects missing bearer token before opening a room", async () => {
  const request = new Request("https://unit.test/live-typing", {
    headers: { Upgrade: "websocket" }
  });
  const response = await worker.fetch(request, {
    LIVE_TYPING_JWT_SECRET: "a".repeat(48),
    LIVE_TYPING_ROOM: { idFromName() { throw new Error("room must not be accessed"); } }
  });
  assert.equal(response.status, 401);
});


test("valid opted-in JWT is checked before routing to the deterministic chat room", async () => {
  const secret = "s".repeat(48);
  let roomName = "";
  let forwarded = false;
  const env = {
    LIVE_TYPING_JWT_SECRET: secret,
    LIVE_TYPING_ROOM: {
      idFromName(value) { roomName = value; return "room-id"; },
      get(id) {
        assert.equal(id, "room-id");
        return { async fetch(request) {
          forwarded = true;
          assert.equal(request.headers.get("authorization"), "Bearer " + token);
          return new Response("room accepted", { status: 200 });
        } };
      }
    }
  };
  const token = makeToken(secret);
  const request = new Request("https://unit.test/live-typing", {
    headers: { Upgrade: "websocket", Authorization: "Bearer " + token }
  });
  const response = await worker.fetch(request, env);
  assert.equal(response.status, 200);
  assert.equal(roomName, "123:100:200");
  assert.equal(forwarded, true);
});

test("JWT without explicit Live Typing consent is rejected", async () => {
  const secret = "s".repeat(48);
  const token = makeToken(secret, { liveTyping: false });
  const request = new Request("https://unit.test/live-typing", {
    headers: { Upgrade: "websocket", Authorization: "Bearer " + token }
  });
  const env = {
    LIVE_TYPING_JWT_SECRET: secret,
    LIVE_TYPING_ROOM: { idFromName() { throw new Error("invalid token reached room"); } }
  };
  const response = await worker.fetch(request, env);
  assert.equal(response.status, 401);
});

test("expired and overlong JWT lifetimes are rejected", async () => {
  const secret = "e".repeat(48);
  for (const claims of [
    { exp: Math.floor(Date.now() / 1000) - 1 },
    { exp: Math.floor(Date.now() / 1000) + 16 * 60 }
  ]) {
    const token = makeToken(secret, claims);
    const request = new Request("https://unit.test/live-typing", {
      headers: { Upgrade: "websocket", Authorization: "Bearer " + token }
    });
    const env = {
      LIVE_TYPING_JWT_SECRET: secret,
      LIVE_TYPING_ROOM: { idFromName() { throw new Error("invalid token reached room"); } }
    };
    const response = await worker.fetch(request, env);
    assert.equal(response.status, 401);
  }
});

test("JWTs cannot choose another issuer, audience, or invalid participant pair", async () => {
  const secret = "c".repeat(48);
  const invalidClaims = [
    { iss: "untrusted-issuer" },
    { aud: "another-service" },
    { sub: 0 },
    { peer: 0 },
    { sub: 100, peer: 100 }
  ];
  for (const claims of invalidClaims) {
    const token = makeToken(secret, claims);
    const request = new Request("https://unit.test/live-typing", {
      headers: { Upgrade: "websocket", Authorization: "Bearer " + token }
    });
    const env = {
      LIVE_TYPING_JWT_SECRET: secret,
      LIVE_TYPING_ROOM: { idFromName() { throw new Error("invalid token reached room"); } }
    };
    const response = await worker.fetch(request, env);
    assert.equal(response.status, 401);
  }
});

test("tampered JWT signatures are rejected", async () => {
  const secret = "t".repeat(48);
  const parts = makeToken(secret).split(".");
  parts[2] = (parts[2][0] === "A" ? "B" : "A") + parts[2].slice(1);
  const token = parts.join(".");
  const request = new Request("https://unit.test/live-typing", {
    headers: { Upgrade: "websocket", Authorization: "Bearer " + token }
  });
  const env = {
    LIVE_TYPING_JWT_SECRET: secret,
    LIVE_TYPING_ROOM: { idFromName() { throw new Error("tampered token reached room"); } }
  };
  const response = await worker.fetch(request, env);
  assert.equal(response.status, 401);
});

test("room forwards drafts only to the reciprocal participant in the same chat", () => {
  const sent = [];
  const sender = new MockSocket({ sub: 100, peer: 200, chat: 123 });
  const intendedPeer = new MockSocket({ sub: 200, peer: 100, chat: 123 });
  const wrongPeer = new MockSocket({ sub: 200, peer: 100, chat: 999 });
  const oneWayPeer = new MockSocket({ sub: 200, peer: 300, chat: 123 });
  const room = new LiveTypingRoom({ getWebSockets: () =>
    [sender, intendedPeer, wrongPeer, oneWayPeer] }, {});
  room.webSocketMessage(sender, JSON.stringify({ type: "draft", text: "hello" }));
  assert.equal(intendedPeer.sent.length, 1);
  assert.deepEqual(JSON.parse(intendedPeer.sent[0]), {
    type: "draft", text: "hello", expiresInMs: 12000
  });
  assert.equal(wrongPeer.sent.length, 0);
  assert.equal(oneWayPeer.sent.length, 0);
});

test("room clears only the reciprocal peer preview", () => {
  const sender = new MockSocket({ sub: 100, peer: 200, chat: 123 });
  const intendedPeer = new MockSocket({ sub: 200, peer: 100, chat: 123 });
  const unrelated = new MockSocket({ sub: 300, peer: 100, chat: 123 });
  const room = new LiveTypingRoom({ getWebSockets: () =>
    [sender, intendedPeer, unrelated] }, {});
  room.webSocketMessage(sender, JSON.stringify({ type: "clear" }));
  assert.deepEqual(intendedPeer.sent.map(value => JSON.parse(value)), [{ type: "clear" }]);
  assert.equal(unrelated.sent.length, 0);
});

test("room rejects oversized drafts and closes the offending socket", () => {
  const sender = new MockSocket({ sub: 100, peer: 200, chat: 123 });
  const room = new LiveTypingRoom({ getWebSockets: () => [sender] }, {});
  room.webSocketMessage(sender, JSON.stringify({ type: "draft", text: "x".repeat(4097) }));
  assert.equal(sender.closed.code, 1008);
});

class MockSocket {
  constructor(metadata) {
    this.metadata = { ...metadata, rateWindowStartedAt: Date.now(), rateCount: 0 };
    this.sent = [];
    this.closed = null;
  }
  deserializeAttachment() { return this.metadata; }
  serializeAttachment(metadata) { this.metadata = { ...metadata }; }
  send(packet) { this.sent.push(packet); }
  close(code, reason) { this.closed = { code, reason }; }
}
