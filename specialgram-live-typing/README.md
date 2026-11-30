# Specialgram Live Typing relay

This relay forwards unsent text only between two authenticated Specialgram clients.
It deliberately has no database, draft cache, message queue, file storage, or payload logging.

## Runtime

- Node.js 20+
- HTTPS/WSS termination in front of this process (for example, Caddy or a managed TLS proxy)
- `LIVE_TYPING_JWT_SECRET`: random secret of at least 32 characters
- `PORT`: optional, defaults to 8080

Install and run:

```sh
npm install --omit=dev
LIVE_TYPING_JWT_SECRET="$(openssl rand -base64 48)" npm start
```

Expose `wss://your-host/live-typing`; the health endpoint is `GET /health`.

## Authentication contract

The app must obtain a short-lived HS256 JWT from a trusted token issuer. The issuer must
authenticate the Telegram account and verify that the two users are allowed to exchange
Live Typing in the specified private chat before signing it. Never put the signing secret
inside the Android APK.

Required claims:

- `iss` and `aud`: `specialgram-live-typing`
- `sub`: authenticated sender Telegram user ID
- `peer`: the other participant Telegram user ID
- `chat`: the private chat ID
- `exp`: expiry within 15 minutes
- `liveTyping`: boolean `true`, present only after this account explicitly enables the feature and allows this peer/chat

The relay checks that both connected clients have reciprocal `sub`/`peer` claims for the
same chat. It does not accept a client-selected recipient outside the signed token.

## Wire protocol

Connect to `/live-typing` with `Authorization: Bearer <JWT>`.

- Sender: `{"type":"draft","text":"currently typed text"}`
- Sender: `{"type":"clear"}`
- Receiver: `{"type":"draft","text":"...","expiresInMs":12000}`
- Receiver: `{"type":"clear"}`

The app must debounce draft updates, clear on send, clear on local deletion, clear on chat
switch/background/disconnect, and independently expire the visible preview after 12 seconds.
The relay clears the peer preview when a socket closes. Payloads are limited to 4 KiB and
24 updates per second per connection. Compression is disabled to reduce attack surface.

## Important deployment boundary

This repository contains the relay, not a deployed public service or token issuer.
The Android client must be wired to a deployed WSS endpoint and a trusted token issuer
before the feature can exchange drafts between devices. The app must remain OFF by default.
