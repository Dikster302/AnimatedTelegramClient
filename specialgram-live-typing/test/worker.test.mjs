import test from "node:test";
import assert from "node:assert/strict";
import worker from "../worker.mjs";

test("health endpoint declares ephemeral mode and no persisted drafts", async () => {
  const response = await worker.fetch(new Request("https://unit.test/health"), {});
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), {
    ok: true,
    mode: "ephemeral-websocket",
    persistedDrafts: false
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
