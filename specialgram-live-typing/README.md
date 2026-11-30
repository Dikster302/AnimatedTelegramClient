# Specialgram Live Typing — Cloudflare Free deployment

This is an ephemeral WebSocket relay for unsent text between two opted-in Specialgram
clients. It forwards draft updates in real time and **never writes draft text to storage**.
It does persist small WebSocket attachment metadata (participant/chat IDs and rate-limit
counters) through the Durable Object hibernation API; no draft payload is included in those
attachments. There are no draft database rows, queue entries, disk files, or payload logs.

## Free-tier deployment

The relay is designed for the Cloudflare Workers Free plan, using a SQLite-backed Durable
Object only to hold active WebSocket connections for one private chat. Current published
free limits include 100,000 Workers requests/day, 100,000 Durable Object requests/day and
13,000 GB-s/day of Durable Object duration. Incoming WebSocket messages count toward the
Durable Object request quota at Cloudflare's documented 20:1 billing ratio. These are finite
limits, not unlimited hosting. On Workers Free, exceeding a free Durable Object quota causes
further operations of that type to fail rather than being billed as overage. No paid Workers
plan is required by this repository's config.

1. Create a Cloudflare account and install Node.js 20+ locally.
2. From this directory run:

   ```sh
   npm install
   npx wrangler login
   npx wrangler secret put LIVE_TYPING_JWT_SECRET
   ```

   Use a randomly generated secret of at least 32 characters. Keep it private; never put
   it in the Android app or commit it to Git.
3. Deploy:

   ```sh
   npm run typecheck
   npm run deploy
   ```

4. The Worker URL will be shown by Wrangler. Use:
   - WebSocket endpoint: `wss://<worker-host>/live-typing`
   - Health check: `https://<worker-host>/health`

For local development, run `npm run dev`. The Worker needs the
`LIVE_TYPING_JWT_SECRET` secret in its local Wrangler environment as well.

## Authentication — mandatory before public use

The Android app must obtain a short-lived HS256 JWT from a trusted token issuer.
The issuer must authenticate the Telegram account and verify that both participants
have explicitly enabled Live Typing and allowed this peer/chat before signing a token.
The signing secret must remain server-side.

Required claims:

- `iss` and `aud`: `specialgram-live-typing`
- `sub`: authenticated sender Telegram user ID
- `peer`: other participant Telegram user ID
- `chat`: private chat ID
- `exp`: expiry no more than 15 minutes in the future
- `liveTyping`: boolean `true`, only after explicit user consent

The relay requires reciprocal `sub`/`peer` claims from both connected clients in the same
chat. It does not trust a recipient ID supplied in a draft packet. **Do not deploy this
publicly until the trusted token issuer and Android token acquisition are implemented.**
A relay secret alone is not proof of Telegram account ownership.

## Ephemeral data handling

- Draft text exists only in the sending app, the active WebSocket frame, and the receiving
  app's visible preview.
- The Durable Object stores no draft payloads. WebSocket attachment metadata is persisted
  for connection hibernation and contains only participant/chat IDs and rate-limit counters.
- There is no draft history, queue, retry store, or server-side preview cache.
- Android clears the preview on clear/send/chat switch/disconnect and expires it after
  12 seconds.
- Relay limits: 4 KiB per draft, 24 updates per second per connection, up to 4 active
  connections per user per room. WebSocket compression is not enabled.

## Protocol

Connect to `/live-typing` with `Authorization: Bearer <JWT>`.

- Sender: `{"type":"draft","text":"currently typed text"}`
- Sender: `{"type":"clear"}`
- Receiver: `{"type":"draft","text":"...","expiresInMs":12000}`
- Receiver: `{"type":"clear"}`

## Cost and limits

The deployment targets the Cloudflare Workers Free plan. Cloudflare controls quotas,
eligibility, account verification, and plan terms; those can change. Keep the account on the
Workers Free plan and do not upgrade it. If free quotas are exceeded, Cloudflare rejects
further free-tier operations rather than charging overage. No hosting provider can guarantee
unlimited service forever at zero cost.
