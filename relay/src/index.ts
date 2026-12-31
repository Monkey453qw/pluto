import { DurableObject } from "cloudflare:workers";

export interface Env {
  ROOMS: DurableObjectNamespace<WatchRoom>;
}

type Role = "host" | "admin" | "guest";

interface RoomPlaybackState {
  videoId: string;
  positionMs: number;
  speed: number;
  playing: boolean;
  updatedAt: number;
}

interface RoomMeta {
  code: string;
  expiresAt: number;
  state: RoomPlaybackState;
  pendingSeeks: Record<string, { from: string; positionMs: number; expiresAt: number }>;
  nextGuestNum: number;
  /** label -> videoId each member has loaded and is ready to play. */
  ready: Record<string, string>;
  /** True while playback is held until every member is ready. */
  holding: boolean;
  resumePlaying: boolean;
}

interface SocketAttachment {
  role: Role;
  label: string;
  windowStart: number;
  count: number;
  strikes: number;
}

const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const CODE_LENGTH = 6;
const CODE_REGEX = /^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$/;
const VIDEO_ID_REGEX = /^[A-Za-z0-9_-]{11}$/;
const MAX_CREATE_ATTEMPTS = 8;
const MAX_MEMBERS = 16;
const MAX_MESSAGE_BYTES = 2048;
const MAX_PENDING_SEEKS = 5;
const SEEK_TTL_MS = 30_000;
const ROOM_TTL_MS = 6 * 60 * 60 * 1000;
const MAX_POSITION_MS = 86_400_000;
const MIN_SPEED = 0.25;
const MAX_SPEED = 2.0;
const RATE_WINDOW_MS = 2_000;
const RATE_MAX_MESSAGES = 12;
const RATE_MAX_STRIKES = 3;
const STORAGE_KEY = "room";
const encoder = new TextEncoder();

function generateCode(): string {
  const bytes = new Uint8Array(CODE_LENGTH);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < CODE_LENGTH; i++) {
    out += CODE_ALPHABET[bytes[i] % CODE_ALPHABET.length];
  }
  return out;
}

function clampPosition(value: unknown): number {
  const n = typeof value === "number" ? value : Number(value);
  if (!Number.isFinite(n)) return 0;
  return Math.max(0, Math.min(MAX_POSITION_MS, Math.round(n)));
}

function clampSpeed(value: unknown): number {
  const n = typeof value === "number" ? value : Number(value);
  if (!Number.isFinite(n)) return 1;
  return Math.max(MIN_SPEED, Math.min(MAX_SPEED, Math.round(n * 100) / 100));
}

function isWebSocketUpgrade(request: Request): boolean {
  return (request.headers.get("Upgrade") ?? "").toLowerCase() === "websocket";
}

function jsonResponse(body: Record<string, unknown>, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

function safeCloseCode(code: number): number {
  return code === 1000 || (code >= 3000 && code <= 4999) ? code : 1000;
}

/** The state at [now], paused: its position moved forward by the time it played. */
function freezeState(state: RoomPlaybackState, now: number): RoomPlaybackState {
  if (!state.playing) return { ...state, playing: false, updatedAt: now };
  const elapsed = Math.max(0, now - state.updatedAt);
  const positionMs = clampPosition(state.positionMs + elapsed * state.speed);
  return { ...state, positionMs, playing: false, updatedAt: now };
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/health") {
      return jsonResponse({ ok: true }, 200);
    }
    if (url.pathname === "/create") {
      if (!isWebSocketUpgrade(request)) {
        return jsonResponse({ error: "upgrade_required" }, 426);
      }
      const videoId = url.searchParams.get("videoId") ?? "";
      if (!VIDEO_ID_REGEX.test(videoId)) {
        return jsonResponse({ error: "invalid_video_id" }, 400);
      }
      const pos = clampPosition(url.searchParams.get("pos") ?? 0);
      const speed = clampSpeed(url.searchParams.get("speed") ?? 1);
      const playing = url.searchParams.get("playing") === "1";
      for (let attempt = 0; attempt < MAX_CREATE_ATTEMPTS; attempt++) {
        const code = generateCode();
        const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
        const forward = new URL("https://room/create");
        forward.searchParams.set("code", code);
        forward.searchParams.set("videoId", videoId);
        forward.searchParams.set("pos", String(pos));
        forward.searchParams.set("speed", String(speed));
        forward.searchParams.set("playing", playing ? "1" : "0");
        const res = await stub.fetch(new Request(forward.toString(), { headers: request.headers }));
        if (res.status !== 409) {
          return res;
        }
      }
      return jsonResponse({ error: "code_collision" }, 503);
    }
    const roomMatch = /^\/room\/([^/]+)$/.exec(url.pathname);
    if (roomMatch) {
      if (!isWebSocketUpgrade(request)) {
        return jsonResponse({ error: "upgrade_required" }, 426);
      }
      const code = roomMatch[1].toUpperCase();
      if (!CODE_REGEX.test(code)) {
        return jsonResponse({ error: "invalid_code" }, 400);
      }
      const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
      const forward = new URL("https://room/join");
      forward.searchParams.set("code", code);
      return stub.fetch(new Request(forward.toString(), { headers: request.headers }));
    }
    return jsonResponse({ error: "not_found" }, 404);
  },
} satisfies ExportedHandler<Env>;

export class WatchRoom extends DurableObject<Env> {
  private meta: RoomMeta | null = null;

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
  }

  private async loadMeta(): Promise<RoomMeta | null> {
    if (!this.meta) {
      this.meta = (await this.ctx.storage.get<RoomMeta>(STORAGE_KEY)) ?? null;
    }
    if (this.meta && this.meta.expiresAt <= Date.now()) {
      await this.destroyRoom("expired", 4001);
      return null;
    }
    return this.meta;
  }

  private async saveMeta(meta: RoomMeta): Promise<void> {
    this.meta = meta;
    await this.ctx.storage.put(STORAGE_KEY, meta);
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/create") return this.handleCreate(url);
    if (url.pathname === "/join") return this.handleJoin();
    return jsonResponse({ error: "not_found" }, 404);
  }

  private async handleCreate(url: URL): Promise<Response> {
    const existing = await this.loadMeta();
    const hasHost = this.ctx.getWebSockets("host").length > 0;
    if (existing && hasHost) {
      return jsonResponse({ error: "room_exists" }, 409);
    }
    const code = url.searchParams.get("code") ?? "";
    const videoId = url.searchParams.get("videoId") ?? "";
    if (!CODE_REGEX.test(code) || !VIDEO_ID_REGEX.test(videoId)) {
      return jsonResponse({ error: "invalid_params" }, 400);
    }
    const now = Date.now();
    const meta: RoomMeta = {
      code,
      expiresAt: now + ROOM_TTL_MS,
      state: {
        videoId,
        positionMs: clampPosition(url.searchParams.get("pos") ?? 0),
        speed: clampSpeed(url.searchParams.get("speed") ?? 1),
        playing: url.searchParams.get("playing") === "1",
        updatedAt: now,
      },
      pendingSeeks: {},
      nextGuestNum: 1,
      ready: {},
      holding: false,
      resumePlaying: false,
    };
    await this.saveMeta(meta);
    await this.ctx.storage.setAlarm(meta.expiresAt);
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    const attachment: SocketAttachment = {
      role: "host",
      label: "host",
      windowStart: now,
      count: 0,
      strikes: 0,
    };
    this.ctx.acceptWebSocket(server, ["host"]);
    server.serializeAttachment(attachment);
    this.sendJson(server, {
      type: "welcome",
      code: meta.code,
      role: "host",
      label: "host",
      members: this.ctx.getWebSockets().length,
      roster: this.roster(),
      state: meta.state,
      serverTime: now,
    });
    return new Response(null, { status: 101, webSocket: client });
  }

  private async handleJoin(): Promise<Response> {
    const meta = await this.loadMeta();
    if (!meta || this.ctx.getWebSockets("host").length === 0) {
      return jsonResponse({ error: "room_not_found" }, 404);
    }
    if (this.ctx.getWebSockets().length >= MAX_MEMBERS) {
      return jsonResponse({ error: "room_full" }, 403);
    }
    const now = Date.now();
    const guestLabel = `guest-${meta.nextGuestNum++}`;
    // Hold playback where it is until the new person has their first frame ready,
    // then start it for everyone so nobody stays paused after the wait.
    meta.state = freezeState(meta.state, now);
    meta.resumePlaying = true;
    meta.holding = true;
    meta.ready = {};
    for (const socket of this.ctx.getWebSockets()) {
      const att = socket.deserializeAttachment() as SocketAttachment | null;
      if (att) meta.ready[att.label] = meta.state.videoId;
    }
    await this.saveMeta(meta);
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    const attachment: SocketAttachment = {
      role: "guest",
      label: guestLabel,
      windowStart: now,
      count: 0,
      strikes: 0,
    };
    this.ctx.acceptWebSocket(server, ["guest"]);
    server.serializeAttachment(attachment);
    const members = this.ctx.getWebSockets().length;
    this.sendJson(server, {
      type: "welcome",
      code: meta.code,
      role: "guest",
      label: guestLabel,
      members,
      roster: this.roster(),
      state: meta.state,
      serverTime: now,
    });
    this.broadcastMembers(server);
    this.broadcast({ type: "hold", pending: this.pendingLabels(meta), state: meta.state });
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    const raw = typeof message === "string" ? message : new TextDecoder().decode(message);
    if (encoder.encode(raw).byteLength > MAX_MESSAGE_BYTES) {
      this.sendJson(ws, { type: "error", code: "message_too_large" });
      ws.close(1009, "message_too_large");
      return;
    }
    const attachment = ws.deserializeAttachment() as SocketAttachment | null;
    if (!attachment) {
      ws.close(1008, "missing_role");
      return;
    }
    if (!this.allowMessage(ws, attachment)) {
      return;
    }
    const meta = await this.loadMeta();
    if (!meta) {
      ws.close(4001, "expired");
      return;
    }
    let parsed: Record<string, unknown>;
    try {
      const value = JSON.parse(raw);
      if (typeof value !== "object" || value === null || Array.isArray(value)) {
        this.sendJson(ws, { type: "error", code: "invalid_json" });
        return;
      }
      parsed = value as Record<string, unknown>;
    } catch {
      this.sendJson(ws, { type: "error", code: "invalid_json" });
      return;
    }
    this.pruneExpiredSeeks(meta);
    const type = parsed.type;
    if (type === "ping") {
      this.sendJson(ws, { type: "pong", now: Date.now() });
      return;
    }
    if (type === "state") {
      await this.onState(ws, attachment, meta, parsed);
      return;
    }
    if (type === "seek_request") {
      await this.onSeekRequest(ws, attachment, meta, parsed);
      return;
    }
    if (type === "seek_response") {
      await this.onSeekResponse(ws, attachment, meta, parsed);
      return;
    }
    if (type === "set_admin") {
      await this.onSetAdmin(ws, attachment, parsed);
      return;
    }
    if (type === "ready") {
      await this.onReady(ws, attachment, meta, parsed);
      return;
    }
    if (type === "end_room") {
      if (attachment.role !== "host") {
        this.sendJson(ws, { type: "error", code: "forbidden" });
        return;
      }
      await this.destroyRoom("ended", 4002);
      return;
    }
    this.sendJson(ws, { type: "error", code: "unknown_type" });
  }

  private async onState(
    ws: WebSocket,
    attachment: SocketAttachment,
    meta: RoomMeta,
    parsed: Record<string, unknown>,
  ): Promise<void> {
    if (!this.canControl(attachment)) {
      this.sendJson(ws, { type: "error", code: "forbidden" });
      return;
    }
    const videoId = typeof parsed.videoId === "string" ? parsed.videoId : meta.state.videoId;
    if (!VIDEO_ID_REGEX.test(videoId)) {
      this.sendJson(ws, { type: "error", code: "invalid_video_id" });
      return;
    }
    const now = Date.now();
    const videoChanged = videoId !== meta.state.videoId;
    const state: RoomPlaybackState = {
      videoId,
      positionMs: clampPosition(parsed.positionMs),
      speed: clampSpeed(parsed.speed),
      playing: Boolean(parsed.playing),
      updatedAt: now,
    };
    if (videoChanged) {
      // A new video starts for everyone: hold at its start until all have loaded it.
      meta.state = { ...state, playing: false };
      meta.resumePlaying = state.playing;
      meta.holding = true;
      meta.ready = {};
      await this.saveMeta(meta);
      this.broadcast({ type: "hold", pending: this.pendingLabels(meta), state: meta.state });
      return;
    }
    if (meta.holding) {
      this.broadcast({ type: "hold", pending: this.pendingLabels(meta), state: meta.state });
      return;
    }
    meta.state = state;
    await this.saveMeta(meta);
    this.broadcast({ type: "state", state: meta.state }, ws);
  }

  private async onReady(
    ws: WebSocket,
    attachment: SocketAttachment,
    meta: RoomMeta,
    parsed: Record<string, unknown>,
  ): Promise<void> {
    const videoId = typeof parsed.videoId === "string" ? parsed.videoId : "";
    if (videoId !== meta.state.videoId) return;
    meta.ready[attachment.label] = videoId;
    await this.saveMeta(meta);
    const pending = this.pendingLabels(meta);
    if (pending.length > 0) {
      if (meta.holding) this.broadcast({ type: "hold", pending, state: meta.state });
      return;
    }
    if (meta.holding) {
      meta.holding = false;
      meta.state = { ...meta.state, playing: meta.resumePlaying, updatedAt: Date.now() };
      await this.saveMeta(meta);
      this.broadcast({ type: "hold", pending: [], state: meta.state });
    }
    void ws;
  }

  private pendingLabels(meta: RoomMeta): string[] {
    return this.ctx.getWebSockets().flatMap((socket) => {
      const att = socket.deserializeAttachment() as SocketAttachment | null;
      if (!att) return [];
      return meta.ready[att.label] === meta.state.videoId ? [] : [att.label];
    });
  }

  private async onSeekRequest(
    ws: WebSocket,
    attachment: SocketAttachment,
    meta: RoomMeta,
    parsed: Record<string, unknown>,
  ): Promise<void> {
    if (attachment.role !== "guest") {
      this.sendJson(ws, { type: "error", code: "forbidden" });
      return;
    }
    const requestId = typeof parsed.requestId === "string" ? parsed.requestId.trim() : "";
    if (!requestId || requestId.length > 64) {
      this.sendJson(ws, { type: "error", code: "invalid_request_id" });
      return;
    }
    const positionMs = clampPosition(parsed.positionMs);
    const pendingKeys = Object.keys(meta.pendingSeeks);
    if (!meta.pendingSeeks[requestId] && pendingKeys.length >= MAX_PENDING_SEEKS) {
      delete meta.pendingSeeks[pendingKeys[0]];
    }
    meta.pendingSeeks[requestId] = {
      from: attachment.label,
      positionMs,
      expiresAt: Date.now() + SEEK_TTL_MS,
    };
    await this.saveMeta(meta);
    for (const socket of this.ctx.getWebSockets()) {
      const target = socket.deserializeAttachment() as SocketAttachment | null;
      if (target && this.canControl(target)) {
        this.sendJson(socket, { type: "seek_request", requestId, from: attachment.label, positionMs });
      }
    }
    this.sendJson(ws, { type: "seek_queued", requestId, positionMs });
  }

  private async onSeekResponse(
    ws: WebSocket,
    attachment: SocketAttachment,
    meta: RoomMeta,
    parsed: Record<string, unknown>,
  ): Promise<void> {
    if (!this.canControl(attachment)) {
      this.sendJson(ws, { type: "error", code: "forbidden" });
      return;
    }
    const requestId = typeof parsed.requestId === "string" ? parsed.requestId.trim() : "";
    const pending = meta.pendingSeeks[requestId];
    if (!pending) {
      this.sendJson(ws, { type: "error", code: "unknown_seek_request" });
      return;
    }
    delete meta.pendingSeeks[requestId];
    const accepted = Boolean(parsed.accepted);
    const positionMs = parsed.positionMs !== undefined ? clampPosition(parsed.positionMs) : pending.positionMs;
    if (accepted) {
      meta.state = { ...meta.state, positionMs, updatedAt: Date.now() };
    }
    await this.saveMeta(meta);
    if (accepted) {
      this.broadcast({ type: "state", state: meta.state });
    }
    this.broadcast({ type: "seek_result", requestId, accepted, positionMs });
  }

  private async onSetAdmin(
    ws: WebSocket,
    attachment: SocketAttachment,
    parsed: Record<string, unknown>,
  ): Promise<void> {
    if (attachment.role !== "host") {
      this.sendJson(ws, { type: "error", code: "forbidden" });
      return;
    }
    const label = typeof parsed.label === "string" ? parsed.label : "";
    const admin = Boolean(parsed.admin);
    if (!label || label === "host") {
      this.sendJson(ws, { type: "error", code: "invalid_label" });
      return;
    }
    let target: WebSocket | null = null;
    let targetAttachment: SocketAttachment | null = null;
    for (const socket of this.ctx.getWebSockets()) {
      const att = socket.deserializeAttachment() as SocketAttachment | null;
      if (att && att.label === label && att.role !== "host") {
        target = socket;
        targetAttachment = att;
        break;
      }
    }
    if (!target || !targetAttachment) {
      this.sendJson(ws, { type: "error", code: "member_not_found" });
      return;
    }
    targetAttachment.role = admin ? "admin" : "guest";
    target.serializeAttachment(targetAttachment);
    this.sendJson(target, { type: "role", role: targetAttachment.role });
    this.broadcastMembers();
  }

  private canControl(attachment: SocketAttachment): boolean {
    return attachment.role === "host" || attachment.role === "admin";
  }

  private roster(): Array<{ label: string; role: Role }> {
    return this.ctx.getWebSockets().flatMap((socket) => {
      const att = socket.deserializeAttachment() as SocketAttachment | null;
      return att ? [{ label: att.label, role: att.role }] : [];
    });
  }

  private broadcastMembers(except?: WebSocket): void {
    const sockets = this.ctx.getWebSockets();
    this.broadcast({ type: "members", count: sockets.length, roster: this.roster() }, except);
  }

  async webSocketClose(ws: WebSocket, code: number, reason: string): Promise<void> {
    const attachment = ws.deserializeAttachment() as SocketAttachment | null;
    if (attachment?.role === "host") {
      await this.destroyRoom("host_left", 4000);
      return;
    }
    const meta = this.meta ?? (await this.loadMeta());
    if (attachment && meta) delete meta.ready[attachment.label];
    if (meta?.holding) {
      const pending = this.pendingLabels(meta);
      if (pending.length === 0) {
        meta.holding = false;
        meta.state = { ...meta.state, playing: meta.resumePlaying, updatedAt: Date.now() };
        await this.saveMeta(meta);
        this.broadcast({ type: "hold", pending: [], state: meta.state });
      }
    }
    this.broadcastMembers(ws);
    try {
      ws.close(safeCloseCode(code), reason);
    } catch {
      // Already closed.
    }
  }

  async webSocketError(ws: WebSocket): Promise<void> {
    await this.webSocketClose(ws, 1011, "socket_error");
  }

  async alarm(): Promise<void> {
    await this.destroyRoom("expired", 4001);
  }

  private allowMessage(ws: WebSocket, attachment: SocketAttachment): boolean {
    const now = Date.now();
    if (now - attachment.windowStart >= RATE_WINDOW_MS) {
      attachment.windowStart = now;
      attachment.count = 0;
    }
    attachment.count += 1;
    if (attachment.count > RATE_MAX_MESSAGES) {
      attachment.strikes += 1;
      ws.serializeAttachment(attachment);
      this.sendJson(ws, { type: "error", code: "rate_limited" });
      if (attachment.strikes >= RATE_MAX_STRIKES) {
        ws.close(4008, "rate_limited");
      }
      return false;
    }
    ws.serializeAttachment(attachment);
    return true;
  }

  private pruneExpiredSeeks(meta: RoomMeta): void {
    const now = Date.now();
    for (const [id, req] of Object.entries(meta.pendingSeeks)) {
      if (req.expiresAt <= now) {
        delete meta.pendingSeeks[id];
      }
    }
  }

  private async destroyRoom(reason: string, closeCode: number): Promise<void> {
    for (const socket of this.ctx.getWebSockets()) {
      this.sendJson(socket, { type: "room_closed", reason });
      try {
        socket.close(closeCode, reason);
      } catch {
        // Already closed.
      }
    }
    this.meta = null;
    await this.ctx.storage.deleteAll();
  }

  private sendJson(ws: WebSocket, payload: Record<string, unknown>): void {
    try {
      ws.send(JSON.stringify(payload));
    } catch {
      // Socket is closing or closed.
    }
  }

  private broadcast(payload: Record<string, unknown>, except?: WebSocket): void {
    const text = JSON.stringify(payload);
    for (const socket of this.ctx.getWebSockets()) {
      if (socket === except) continue;
      try {
        socket.send(text);
      } catch {
        // Socket is closing or closed.
      }
    }
  }
}
