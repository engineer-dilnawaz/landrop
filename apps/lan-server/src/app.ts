import { createHash, randomBytes } from "node:crypto";
import { hostname, networkInterfaces, type NetworkInterfaceInfo } from "node:os";
import type { Socket } from "node:net";
import { PassThrough, Readable } from "node:stream";
import { createGunzip } from "node:zlib";
import cors from "@fastify/cors";
import fastifyStatic from "@fastify/static";
import websocket from "@fastify/websocket";
import Fastify, { type FastifyReply, type FastifyRequest } from "fastify";
import type { WebSocket } from "ws";
import type { z } from "zod";
import {
  ClientMessageSchema,
  GROUP_CHAT_ID,
  CreateGroupRequestSchema,
  CreateMessageRequestSchema,
  ForwardMessageRequestSchema,
  HISTORY_LIMIT,
  MAX_AVATAR_BYTES,
  MAX_FOLDER_LIST_BYTES,
  MAX_TEXT_LENGTH,
  MarkReadRequestSchema,
  PROTOCOL_VERSION,
  SubmitChecksumRequestSchema,
  UpdateChatMetaRequestSchema,
  MergeDevicesRequestSchema,
  HandoverRequestSchema,
  HandoverClaimSchema,
  type HandoverClaimed,
  PasskeyChallengeRequestSchema,
  NotificationsReadRequestSchema,
  describeNotification,
  type AppNotification,
  PasskeyRegisterRequestSchema,
  PasskeyRestoreRequestSchema,
  RenameNetworkDeviceRequestSchema,
  InviteRequestSchema,
  IncomingInviteSchema,
  InviteAnswerSchema,
  PeerEventSchema,
  type ClipCopy,
  type PeerEvent,
  FeedbackRequestSchema,
  type Feedback,
  UpdateGroupRequestSchema,
  MAX_ZIP_ITEMS,
  previewKind,
  privateChatId,
  routes,
  type Attachment,
  type Device,
  type FolderFile,
  type Message,
  type NetworkDevice,
  type ServerEvent,
} from "@landrop/protocol";
import { ChatStore, HttpError, platformOf, type GuestPlatform, type OutboxEvent, type Peer, type StorageProblem } from "./chat.js";
export type { StorageProblem } from "./chat.js";
import { LiveFiles, type TabKey } from "./live.js";
import { hardwareAddressOf, inSubnet, neighboursReadable as hostNeighboursReadable, routerAddress, scanNetwork as scanHostNetwork, type ScannedDevice } from "./network.js";
import { FolderIndex } from "./folder.js";
import { zipFolder } from "./zip.js";
import { isAllowedOrigin } from "./origin.js";
import { verifyAssertion, verifyRegistration } from "./passkey.js";

export interface AppOptions {
  dataDir: string;
  logger?: boolean;
  heartbeatMs?: number;
  /** Decides whether a remote address is the host machine; tests substitute their own. */
  isHost?: (address: string | undefined) => boolean;
  /** How long a disconnected tab's live files wait for it to reconnect before leaving the chat. */
  liveGraceMs?: number;
  /** The LANDrop app's version, reported on routes.health so every device can show it. */
  appVersion?: string;
  /**
   * Which network this history belongs to (startHost's folder name for it), reported on routes.health so the
   * Android app keeps a separate space for each Wi-Fi it meets.
   */
  networkId?: string;
  /** The built web app. Served at "/", so devices open one address for both the app and the API. */
  webDir?: string;
  /** Lists the other devices on the host's network, checking each for LANDrop on this port; tests substitute their own. */
  scanNetwork?: (port: number) => Promise<ScannedDevice[]>;
  /** Whether the system lets this app see the network's devices (macOS Local Network access); tests substitute their own. */
  neighboursReadable?: () => Promise<boolean>;
  /**
   * What identifies the phone or computer at an address, shared by all its browsers: by default its
   * Wi-Fi hardware address, or "host" for this machine. Tests substitute their own.
   */
  machineOf?: (address: string) => Promise<string | undefined>;
  /**
   * Called for each message a device other than the host sends to a chat the host takes part in,
   * so the host app can tell its user about it. `groupName` is set when the chat is a group. `again` is
   * set when it's a streamed file that went offline and is being shared again.
   */
  onMessage?: (event: { message: Message; groupName?: string; again?: true }) => void;
  /**
   * Passes a device's feedback on to the developer; true if it was sent. Without it (tests, a development build),
   * the feedback route answers that it is not available.
   */
  onFeedback?: (feedback: Feedback & { platform: string }) => Promise<boolean>;
  /**
   * Another LANDrop on the Wi-Fi asks this computer to join it (its Devices → Join). Resolves true if the
   * user accepts; the two then chat from their own chat lists. Without it (tests, the terminal server) invites are refused.
   */
  onInvite?: (from: { name: string; url: string }) => Promise<boolean>;
  /** The history file couldn't be saved to (disk full, access refused) or had vanished; the host app tells its user. */
  onStorageProblem?: (problem: StorageProblem) => void;
  /** Something new in the Notifications tab of this computer's own LANDrop, worded, so the host app can show an alert. */
  onNotification?: (notification: { text: string; link: string }) => void;
}

interface Session {
  device: Device;
  token: string;
  tab: TabKey;
  /** Where the device connects from, so network scans can leave out devices already using LANDrop. */
  address: string;
  /** This computer's own LANDrop window rather than a guest. */
  host: boolean;
  /** The Android app's background connection, only for notifications: not shown as online, never sent typing. */
  background: boolean;
  /** Shows and shares live drafts. */
  liveTyping: boolean;
}

/**
 * Live files are fetched from the sender in pieces that start small, because players often read a
 * few KB and hang up, and double up to the maximum for sustained playback and downloads.
 * A viewer holds at most one piece in host memory.
 */
const LIVE_FIRST_PIECE_BYTES = 128 * 1024;
const LIVE_MAX_PIECE_BYTES = 2 * 1024 * 1024;

/** Network scans are reused this long, so everyone opening "Available devices" at once costs one scan. */
const NETWORK_SCAN_TTL_MS = 15_000;
/** How often news waiting for a joined computer is tried again, and how long one try may take. */
const PEER_RETRY_MS = 15_000;
const PEER_TIMEOUT_MS = 10_000;
/** Typing that can't reach a joined computer in this long is dropped: it would be out of date by then. */
const TYPING_TIMEOUT_MS = 3_000;
/** How long an address is taken to still belong to the same phone. */
const SAME_ADDRESS_MS = 24 * 60 * 60 * 1000;
/** How long a fresh browser's first hello waits for its phone's hardware address before joining as a new device. */
const RESTORE_LOOKUP_MS = 2000;

type MessageParams = { id: string };

export async function buildApp({
  dataDir,
  logger = false,
  heartbeatMs = 15_000,
  isHost = isHostAddress,
  liveGraceMs = 10_000,
  appVersion,
  networkId,
  webDir,
  scanNetwork = scanHostNetwork,
  neighboursReadable = hostNeighboursReadable,
  machineOf = async (address) => (isHost(address) ? "host" : hardwareAddressOf(address)),
  onMessage,
  onNotification,
  onFeedback,
  onInvite,
  onStorageProblem,
}: AppOptions) {
  const app = Fastify({
    // Shutdown must not wait on a client that never finishes reading a response (e.g. a sleeping phone).
    forceCloseConnections: true,
    logger: logger && {
      // Download URLs carry the session token in the query string; keep it out of logs.
      serializers: {
        req: (req: FastifyRequest) => ({ method: req.method, url: req.url.split("?")[0], from: req.ip }),
      },
    },
  });

  /** One entry per open socket; a device may have several tabs open. */
  const sessions = new Map<WebSocket, Session>();
  const sessionByToken = new Map<string, Session>();
  /** Devices that have connected from the host machine itself, i.e. the host app's own chat window. */
  const hostDeviceIds = new Set<string>();

  const online = (): Device[] => [...new Map([...sessions.values()].filter((s) => !s.background).map((s) => [s.device.id, s.device])).values()];
  const sendToDevice = (deviceId: string, event: ServerEvent) => {
    const data = JSON.stringify(event);
    for (const [socket, s] of sessions) if (s.device.id === deviceId && socket.readyState === socket.OPEN) socket.send(data);
  };
  /** Adds to a device's Notifications tab, tells its open tabs, and the host app when it's this computer's own. */
  const notifyDevice = (deviceId: string, n: Pick<AppNotification, "kind" | "deviceId" | "excerpt" | "link">) => {
    const notification = store.notify(deviceId, n);
    sendToDevice(deviceId, { type: "notification:created", notification });
    if (hostDeviceIds.has(deviceId)) {
      onNotification?.({ text: describeNotification(n, (id) => store.deviceName(id) ?? "A device"), link: n.link });
    }
  };
  /** Sends to every connected device, or only to the members of a private chat or group (plus any devices in `alsoTo`). */
  const broadcast = (event: ServerEvent, chatId: string = GROUP_CHAT_ID, alsoTo: string[] = []) => {
    const members = store.members(chatId) ?? [];
    const data = JSON.stringify(event);
    for (const [socket, session] of sessions) {
      if (members !== "everyone" && !members.includes(session.device.id) && !alsoTo.includes(session.device.id)) continue;
      if (socket.readyState === socket.OPEN) socket.send(data);
    }
  };

  /**
   * Tells a chat's members on this computer that `from` is typing there, or stopped. A draft reaches only devices
   * that have live typing on; the caller passes one only when the typist has it on too.
   */
  const deliverTyping = (chatId: string, from: string, typing: boolean, draft: string | undefined, attachments: string | undefined) => {
    const members = store.members(chatId);
    if (!members) return;
    for (const [socket, s] of sessions) {
      if (s.background || s.device.id === from || socket.readyState !== socket.OPEN) continue;
      if (members !== "everyone" && !members.includes(s.device.id)) continue;
      const shown = draft !== undefined && s.liveTyping ? draft : undefined;
      socket.send(JSON.stringify({ type: "typing", chatId, deviceId: from, typing, ...(shown !== undefined ? { draft: shown } : {}), ...(attachments ? { attachments } : {}) } satisfies ServerEvent));
    }
  };

  // A browser that never sends a readable HTTP request never reaches a route. The usual cause is one
  // insisting on HTTPS (Chrome's "Always use secure connections"); log it so "the page won't load on
  // that phone" can be traced. Resets are just phones dropping idle connections, so they're skipped.
  // Runs before Fastify's own handler, which closes the socket and loses its address.
  app.server.prependListener("clientError", (err: NodeJS.ErrnoException, socket: Socket) => {
    if (err.code === "ECONNRESET") return;
    app.log.warn(
      { from: socket.remoteAddress, code: err.code },
      "unreadable request: is that browser forcing HTTPS? LANDrop serves plain HTTP on the local network",
    );
  });

  const store = await ChatStore.open(dataDir, broadcast, onStorageProblem);
  const sendToTab = (tab: TabKey, event: ServerEvent) => {
    for (const [socket, session] of sessions) {
      if (session.tab !== tab || socket.readyState !== socket.OPEN) continue;
      socket.send(JSON.stringify(event));
      return true;
    }
    return false;
  };
  const live = new LiveFiles(
    sendToTab,
    (id) => {
      // A joined computer showing it hears it's gone too.
      const message = store.takeOffline(id);
      if (message) tellPeer(message.chatId, { type: "offline", messageId: id });
    },
    (id) => {
      const message = store.bringBack(id);
      if (message) sharedAgain(message, [...sessions.values()].some((s) => s.host && s.device.id === message.senderId));
    },
    liveGraceMs,
  );
  // Sockets finish closing after shutdown starts; by then the store must no longer be written to.
  let shuttingDown = false;
  app.addHook("preClose", async () => {
    shuttingDown = true;
  });
  app.addHook("onClose", async () => {
    live.close();
    store.close();
  });

  const authenticate = (request: FastifyRequest, allowQueryToken = false): Session => {
    const header = request.headers.authorization;
    const token = header?.startsWith("Bearer ")
      ? header.slice("Bearer ".length)
      : allowQueryToken
        ? (request.query as { token?: string }).token
        : undefined;
    const session = token ? sessionByToken.get(token) : undefined;
    if (!session) throw new HttpError(401, "Missing or invalid session token");
    return session;
  };

  /**
   * Phones and other computers keep shared files for an hour, so scrolling back doesn't fetch them over the
   * Wi-Fi again. This computer already has them on disk: a browser copy would only fill it twice.
   */
  const cacheFor = (request: FastifyRequest) => (isHost(request.socket.remoteAddress) ? "no-store" : "private, max-age=3600");

  const parse = <S extends z.ZodType>(schema: S, data: unknown): z.infer<S> => {
    const result = schema.safeParse(data);
    if (!result.success) throw new HttpError(400, result.error.issues[0]?.message ?? "Invalid request");
    return result.data;
  };

  await app.register(cors, {
    origin: true,
    methods: ["GET", "POST", "PUT", "PATCH", "DELETE"],
    // content-encoding: big folders' lists of files are sent gzipped.
    allowedHeaders: ["authorization", "content-type", "content-encoding"],
  });
  await app.register(websocket, { options: { maxPayload: MAX_TEXT_LENGTH * 2 } });
  // Registered after the websocket plugin so its hooks still close rejected upgrade sockets.
  app.addHook("onRequest", async (request) => {
    if (!isAllowedOrigin(request.headers.origin)) throw new HttpError(403, "Origin not allowed");
  });

  if (webDir) {
    await app.register(fastifyStatic, {
      root: webDir,
      cacheControl: false, // set per file below
      preCompressed: true, // the web build ships .gz copies of its text files
      setHeaders: (res, path) => {
        // Build assets have content hashes in their names and never change; pages must be rechecked
        // so an updated LANDrop reaches phones on their next visit.
        const immutable = /[\\/]_next[\\/]static[\\/]/.test(path);
        res.setHeader("cache-control", immutable ? "public, max-age=31536000, immutable" : "no-cache");
      },
    });
  }

  // Attachment bodies are streamed by the route itself, never buffered by a parser.
  app.addContentTypeParser("application/octet-stream", (_request, _payload, done) => done(null));
  // Profile photos: read from the raw request by their route, which checks what the bytes really are.
  app.addContentTypeParser(/^image\//, (_request, _payload, done) => done(null));

  // ---------- Control plane ----------

  app.get(routes.health, async () => ({
    ok: true,
    protocolVersion: PROTOCOL_VERSION,
    host: hostname(),
    ...(appVersion && { version: appVersion }),
    ...(networkId && { network: networkId }),
  }));

  // ---------- Joining another LANDrop ----------

  /** How long the other computer's user has to answer. */
  const INVITE_ANSWER_MS = 90_000;
  let inviteShowing = false;

  /** Only this computer's own devices hear about joined computers: guests can't chat with them. */
  const tellHostDevices = (event: ServerEvent) => {
    const data = JSON.stringify(event);
    for (const [socket, session] of sessions) if (session.host && socket.readyState === socket.OPEN) socket.send(data);
  };

  // This computer's user pressed Join on another LANDrop: ask it to chat, and say which device to chat with there.
  app.post(routes.invite, async (request) => {
    const { device } = authenticate(request);
    if (!isHost(request.socket.remoteAddress)) throw new HttpError(403, "Only this computer's own LANDrop can invite");
    const { url } = parse(InviteRequestSchema, request.body);
    let target: URL;
    try {
      target = new URL(url);
    } catch {
      throw new HttpError(400, "That isn't a LANDrop address");
    }
    if (target.protocol !== "http:" || !isAllowedOrigin(target.origin)) throw new HttpError(400, "That isn't a LANDrop address on this Wi-Fi");
    const port = (app.server.address() as { port: number }).port;
    // Both computers present this on everything they send each other from now on.
    const key = randomBytes(32).toString("base64url");
    let answer: unknown;
    try {
      const res = await fetch(target.origin + routes.inviteIncoming, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ port, name: device.name, deviceId: device.id, key }),
        signal: AbortSignal.timeout(INVITE_ANSWER_MS),
      });
      if (res.status === 409) throw new HttpError(409, "That computer is already answering another request. Try again in a moment.");
      if (res.status === 503) throw new HttpError(503, ((await res.json()) as { message?: string }).message ?? "That computer can't answer yet.");
      if (!res.ok) throw new HttpError(502, "That LANDrop can't accept requests. Updating it to the latest version fixes this.");
      answer = await res.json();
    } catch (err) {
      if (err instanceof HttpError) throw err;
      throw new HttpError(504, "No answer from that computer. Check LANDrop is open there and try again.");
    }
    const parsed = InviteAnswerSchema.safeParse(answer);
    // An older LANDrop says yes without saying who to chat with.
    if (!parsed.success) throw new HttpError(502, "That computer's LANDrop is out of date. Update it there, then Join again.");
    if (!parsed.data.accepted) throw new HttpError(403, "They declined.");
    const peer = store.addPeer({ id: parsed.data.deviceId, name: parsed.data.name, url: target.origin, key, self: device.id });
    tellHostDevices({ type: "device:updated", device: peer });
    shareClipsWith({ id: peer.id, name: peer.name, url: target.origin, key, self: device.id });
    return { deviceId: peer.id };
  });

  // Another LANDrop asks this computer's user to join it; only the desktop app can ask them.
  app.post(routes.inviteIncoming, async (request, reply) => {
    if (!onInvite) throw new HttpError(404, "This LANDrop can't accept requests");
    const parsed = IncomingInviteSchema.safeParse(request.body);
    if (!parsed.success) throw new HttpError(400, "That computer's LANDrop is out of date. Update it there, then Join again.");
    const { port, name, deviceId, key } = parsed.data;
    // The address is where the request came from, never one it names, so nobody can send this computer elsewhere.
    const url = `http://${normalizeAddress(request.socket.remoteAddress)}:${port}`;
    if (isHost(request.socket.remoteAddress) || !isAllowedOrigin(url)) throw new HttpError(400, "Not a computer on this Wi-Fi");
    // Who chats with them here: this computer's LANDrop window, open now or used last.
    const self = [...sessions.values()].find((s) => s.host)?.device.id ?? store.latestOn(machineId("host"));
    if (!self) return reply.code(503).send({ message: "LANDrop on that computer hasn't been opened yet. Open it there, then Join again." });
    if (inviteShowing) return reply.code(409).send({ message: "Already answering a request" });
    inviteShowing = true;
    try {
      if (!(await onInvite({ name, url }))) return { accepted: false };
    } finally {
      inviteShowing = false;
    }
    const peer = store.addPeer({ id: deviceId, name, url, key, self });
    tellHostDevices({ type: "device:updated", device: peer });
    shareClipsWith({ id: peer.id, name: peer.name, url, key, self });
    const selfName = store.directory().find((d) => d.id === self)?.name ?? hostname();
    return { accepted: true, deviceId: self, name: selfName };
  });

  // ---------- Chatting with joined computers ----------

  /** The joined computer a request is from, by the key it presents; it's there now, at the address it wrote from. */
  const peerOfRequest = (request: FastifyRequest): Peer => {
    const header = request.headers.authorization;
    const peer = header?.startsWith("Peer ") ? store.peerByKey(header.slice("Peer ".length)) : undefined;
    if (!peer) throw new HttpError(401, "This computer isn't joined here. Join again.");
    const address = normalizeAddress(request.socket.remoteAddress);
    const url = new URL(peer.url);
    // Its router may have given it a new address; IPv6 addresses aren't LANDrop addresses, so they're left alone.
    if (!address.includes(":")) url.hostname = address;
    store.peerSeen(peer.id, url.origin);
    return { ...peer, url: url.origin };
  };

  /** Tells a joined computer something, kept until it hears it. */
  const queueForPeer = (peer: Peer, event: OutboxEvent) => {
    store.enqueuePeer(peer.id, event);
    void sendToPeer(peer);
    return true;
  };

  /** Its sharer hears a device copied their entry: on screen, and in their Notifications tab. */
  const tellClipCopied = (id: string, copied: { sharer: string; copy: ClipCopy }) => {
    sendToDevice(copied.sharer, { type: "clip:copied", id, copy: copied.copy });
    const clip = store.sharedClip(id);
    notifyDevice(copied.sharer, { kind: "clip-copied", deviceId: copied.copy.deviceId, excerpt: clip && excerptOf(clip.text), link: "#/clipboard" });
  };

  /** A joined computer's newly joined: it gets the entries this computer's user shares now. */
  const shareClipsWith = (peer: { id: string; url: string; key: string; self: string; name: string }) => {
    for (const clip of store.clipsSharedBy(peer.self)) queueForPeer(peer, { type: "clip:share", clip: { id: clip.id, text: clip.text, at: clip.at } });
  };

  /**
   * Typing goes to a joined computer as it happens, never queued: stale news of typing is wrong news. While one is
   * on its way, only the latest waits behind it.
   */
  const typingSends = new Map<string, { busy: boolean; next?: PeerEvent }>();
  const typingToPeer = (peer: Peer, event: PeerEvent) => {
    const slot = typingSends.get(peer.id) ?? { busy: false };
    typingSends.set(peer.id, slot);
    slot.next = event;
    if (slot.busy) return;
    slot.busy = true;
    void (async () => {
      try {
        for (let next = slot.next; next && !shuttingDown; next = slot.next) {
          slot.next = undefined;
          await fetch(peer.url + routes.peerEvents, {
            method: "POST",
            headers: { authorization: `Peer ${peer.key}`, "content-type": "application/json" },
            body: JSON.stringify(next),
            signal: AbortSignal.timeout(TYPING_TIMEOUT_MS),
          }).catch(() => undefined);
        }
      } finally {
        slot.busy = false;
      }
    })();
  };

  /** Tells the joined computer a chat is with, if it's with one: kept until it hears it. */
  const tellPeer = (chatId: string, event: OutboxEvent) => {
    const peer = store.peerOf(chatId);
    if (!peer) return;
    store.enqueuePeer(peer.id, event);
    void sendToPeer(peer);
  };

  /** Sends a joined computer what's waiting for it, in order, until it's all heard or it can't be reached. */
  const sending = new Set<string>();
  const sendToPeer = async (peer: Peer) => {
    if (sending.has(peer.id) || shuttingDown) return;
    sending.add(peer.id);
    try {
      for (let next = store.nextForPeer(peer.id); next && !shuttingDown; next = store.nextForPeer(peer.id)) {
        if (next.event) {
          const res = await fetch(peer.url + routes.peerEvents, {
            method: "POST",
            headers: { authorization: `Peer ${peer.key}`, "content-type": "application/json" },
            body: JSON.stringify(next.event),
            signal: AbortSignal.timeout(PEER_TIMEOUT_MS),
          });
          // Busy or failing there: try again later, in the same order.
          if (res.status >= 500) return;
          // Refused for good (it no longer knows this computer, or can't take it): telling it again wouldn't help.
          if (!res.ok) app.log.warn({ status: res.status, peer: peer.id }, "a joined computer refused a message");
        }
        store.sentToPeer(next.seq);
      }
    } catch (err) {
      // Asleep, off the Wi-Fi or closed: kept for the next try.
      app.log.debug(err, "a joined computer couldn't be reached");
    } finally {
      sending.delete(peer.id);
    }
  };
  const peerRetry = setInterval(() => {
    try {
      for (const peer of store.peersWithNews()) void sendToPeer(peer);
    } catch (err) {
      app.log.error(err, "reading news for joined computers failed");
    }
  }, PEER_RETRY_MS);
  peerRetry.unref();
  app.addHook("onClose", async () => clearInterval(peerRetry));

  /** Bytes [start, end] of a file a joined computer streams, read through it as they're wanted. */
  const relayFromPeer = async (peer: Peer, id: string, start: number, end: number): Promise<AsyncIterable<Buffer>> => {
    if (end < start) return Readable.from([]);
    const res = await fetch(peer.url + routes.peerFile(id), {
      headers: { authorization: `Peer ${peer.key}`, range: `bytes=${start}-${end}` },
    }).catch(() => undefined);
    if (!res?.ok || !res.body) throw new HttpError(502, "That computer isn't sharing this file right now. It may be offline.");
    return Readable.fromWeb(res.body as never);
  };

  /** Fetches the bytes of a file a joined computer sent, keeping them only if they match the checksum it gave. */
  const fetchFromPeer = async (peer: Peer, id: string, sha256: string) => {
    try {
      const res = await fetch(peer.url + routes.peerFile(id), { headers: { authorization: `Peer ${peer.key}` } });
      if (!res.ok || !res.body) throw new Error(`The other computer answered ${res.status}`);
      const length = res.headers.get("content-length");
      await store.receive(id, peer.id, Readable.fromWeb(res.body as never), length === null ? undefined : Number(length));
      await store.verify(id, peer.id, sha256);
    } catch (err) {
      app.log.warn(err, "couldn't fetch a file from a joined computer");
      await store.failUpload(id).catch(() => {});
    }
  };

  app.post(routes.peerEvents, { bodyLimit: MAX_FOLDER_LIST_BYTES }, async (request, reply) => {
    const peer = peerOfRequest(request);
    const event = parse(PeerEventSchema, request.body);
    if (event.type === "message") {
      const message = store.receivePeerMessage(peer, event.message);
      if (message) {
        onMessage?.({ message });
        const sha256 = event.message.attachment?.sha256;
        if (sha256) void fetchFromPeer(peer, message.id, sha256);
      }
    } else if (event.type === "offline") {
      store.takeOffline(event.messageId, peer.id);
    } else if (event.type === "rehosted") {
      const message = store.bringBack(event.messageId, peer.id);
      if (message) onMessage?.({ message, again: true });
    } else if (event.type === "delete") {
      try {
        await store.remove(event.messageId, peer.id, false);
      } catch (err) {
        // Already gone here.
        if (!(err instanceof HttpError && err.statusCode === 404)) throw err;
      }
    } else if (event.type === "read") {
      if (event.chatId !== privateChatId(peer.id, peer.self)) throw new HttpError(403, "That chat isn't with this computer");
      const read = store.markRead(event.chatId, peer.id, event.upTo);
      if (read) broadcast({ type: "chat:read", read }, read.chatId);
    } else if (event.type === "typing") {
      deliverTyping(privateChatId(peer.id, peer.self), peer.id, event.typing, event.typing ? event.draft : undefined, event.attachments);
    } else if (event.type === "clip:share") {
      const clip = store.receivePeerClip(peer, event.clip);
      if (clip) broadcast({ type: "clip:shared", clip });
    } else if (event.type === "clip:unshare") {
      if (store.unsharePeerClip(peer, event.id)) broadcast({ type: "clip:unshared", id: event.id });
    } else {
      // Only an entry this computer's user shared with them.
      if (store.sharedClip(event.id)?.deviceId !== peer.self) return reply.code(204).send();
      const copied = store.copiedClip(event.id, peer.id);
      if (copied) tellClipCopied(event.id, copied);
    }
    return reply.code(204).send();
  });

  app.get<{ Params: MessageParams }>(routes.peerFile(":id"), async (request, reply) => {
    const peer = peerOfRequest(request);
    const attachment = store.fileForPeer(request.params.id, peer);
    reply.header("content-type", "application/octet-stream");
    return sendFile(request, reply, request.params.id, attachment);
  });

  // Read on each request: the host may have changed networks since it started.
  app.get(routes.join, async () => ({ urls: joinUrls((app.server.address() as { port: number }).port) }));
  // Only this computer's own app may ask; guests' browsers get nothing.
  app.get(routes.usage, async (request, reply) => {
    if (!isHost(request.socket.remoteAddress)) return reply.code(403).send({ message: "Only the host can read this" });
    return store.usageSince(Date.now() - 24 * 60 * 60 * 1000);
  });

  /**
   * When the hardware address can't be read (macOS without Local Network access), browsers of one kind
   * on one address are one phone: the router gives each device its own address and keeps it for days.
   * Only within a day, since the address may since have gone to another phone; never for unknown kinds.
   */
  function machineByAddress(deviceId: string, address: string, platform: GuestPlatform): string | undefined {
    if (platform === "other") return undefined;
    return store.machineAt(address, platform, deviceId, Date.now() - SAME_ADDRESS_MS) ?? machineId(`address:${address}:${deviceId}`);
  }

  /**
   * The device last used on the phone at this address, found by its hardware address. Only a real hardware
   * address counts, never the address alone, which the router may since have given to another phone. Waits
   * briefly: past that, the browser joins as a new device.
   */
  async function restorableAt(address: string): Promise<{ id: string; name: string } | undefined> {
    const timeout = new Promise<undefined>((resolve) => setTimeout(resolve, RESTORE_LOOKUP_MS));
    const key = await Promise.race([machineOf(address), timeout]);
    if (!key || key === "host") return undefined;
    const id = store.latestOn(machineId(key));
    const known = id ? store.directory().find((d) => d.id === id) : undefined;
    return known && { id: known.id, name: known.name };
  }

  let networkScan: { at: number; devices: Promise<ScannedDevice[]> } | undefined;
  app.get(routes.network, async (request) => {
    authenticate(request);
    // "Scan again" asks for a fresh scan; opening the picker reuses a recent one.
    const fresh = (request.query as { fresh?: string }).fresh === "1";
    if (fresh || !networkScan || Date.now() - networkScan.at > NETWORK_SCAN_TTL_MS) {
      const devices = scanNetwork((app.server.address() as { port: number }).port);
      networkScan = { at: Date.now(), devices };
      devices.catch(() => (networkScan = undefined)); // try again next time
    }
    // Anything already on LANDrop is in its own list: open now (by address), or joined before (by machine).
    const usingLanDrop = new Set([...sessions.values()].map((s) => s.address));
    const knownMachines = new Set(store.directory().map((d) => d.machine));
    const devices = (await networkScan.devices).filter(
      (d) => !usingLanDrop.has(d.address) && !(d.mac && knownMachines.has(machineId(d.mac))),
    );
    // Only worth a word when nothing at all was found: the scan asks devices directly when the table is hidden.
    const blocked = devices.length === 0 && !(await neighboursReadable());
    const names = store.networkNames();
    return {
      devices: devices.map(({ mac, ...device }) => {
        const name = names.get(networkKey(device.address, mac));
        return name ? { ...device, name } : device;
      }),
      ...(blocked && { localNetworkBlocked: true }),
    };
  });

  app.post(routes.networkName, async (request, reply) => {
    authenticate(request);
    if (!isHost(request.socket.remoteAddress)) return reply.code(403).send({ message: "Only the host can name devices" });
    const { address, name } = parse(RenameNetworkDeviceRequestSchema, request.body);
    const found = (await networkScan?.devices.catch(() => undefined))?.find((d) => d.address === address);
    if (!found) throw new HttpError(404, "That device isn't on the Wi-Fi now");
    store.setNetworkName(networkKey(address, found.mac), name);
    return { ok: true };
  });

  app.get(routes.ws, { websocket: true }, (socket, request) => {
    let session: Session | undefined;
    // Set while a fresh browser's hello waits for the host to recognise its phone.
    let restoring = false;
    let alive = true;
    socket.on("pong", () => (alive = true));
    const heartbeat = setInterval(() => {
      if (!alive) return socket.terminate();
      alive = false;
      socket.ping();
    }, heartbeatMs);

    const reply = (event: ServerEvent) => socket.send(JSON.stringify(event));

    const onMessage = (raw: { toString(): string }) => {
      let json: unknown;
      try {
        json = JSON.parse(raw.toString());
      } catch {
        return reply({ type: "error", message: "Malformed message" });
      }
      // Checked before the schema: an older page's hello doesn't match today's, and must still learn to reload.
      const hello = json as { type?: unknown; protocolVersion?: unknown } | null;
      if (!session && hello?.type === "hello" && hello.protocolVersion !== PROTOCOL_VERSION) {
        reply({ type: "error", message: "This page is out of date. Reload to update LANDrop." });
        return socket.close(1008, "Unsupported protocol version");
      }
      const parsed = ClientMessageSchema.safeParse(json);
      if (!parsed.success) return reply({ type: "error", message: "Invalid message" });
      const message = parsed.data;

      if (message.type === "hello") {
        if (session || restoring) return reply({ type: "error", message: "Already joined" });
        const join = () => {
          const isNew = !store.hasDevice(message.deviceId);
          if (!store.authenticateDevice(message.deviceId, message.deviceSecret, message.name)) {
            reply({ type: "error", message: "This device identity is already used by another device." });
            return socket.close(1008, "Device identity mismatch");
          }
          session = {
            device: { id: message.deviceId, name: message.name },
            token: randomBytes(32).toString("base64url"),
            // Scoped to the device so another device can't claim this tab's live files.
            tab: `${message.deviceId}:${message.tabId}`,
            address: normalizeAddress(request.socket.remoteAddress),
            host: isHost(request.socket.remoteAddress),
            background: !!message.background,
            liveTyping: !!message.liveTyping,
          };
          const platform = platformOf(request.headers["user-agent"]);
          store.setConnection(message.deviceId, platform, session.address);
          if (!session.background) live.tabConnected(session.tab);
          for (const other of sessions.values()) {
            if (other.device.id === session.device.id) other.device.name = session.device.name;
          }
          sessions.set(socket, session);
          sessionByToken.set(session.token, session);
          const { device, address } = session;
          const qrScans = message.viaQr && !session.background ? store.recordQrScan(device.id) : store.qrScans();
          // Worked out after joining, so a slow lookup never delays it; lists group browsers once it's known.
          machineOf(address)
            .then((key) => {
              if (!sessions.has(socket)) return;
              const found = key ? machineId(key) : machineByAddress(device.id, address, platform);
              if (!found) return;
              const machine = store.setMachine(device.id, found);
              for (const s of sessions.values()) if (s.device.id === device.id) s.device.machine = machine;
              broadcast({ type: "presence:update", online: online() });
            })
            .catch((err) => app.log.warn(err, "couldn't identify the device's machine"));
          reply({
            type: "session:welcome",
            self: session.device,
            token: session.token,
            online: online(),
            // Joined computers are this computer's user's contacts alone.
            directory: store.directory().filter((d) => session!.host || !d.computer),
            // The background connection only needs names, for its notifications: no history.
            messages: session.background ? [] : store.history(session.device.id, HISTORY_LIMIT),
            groups: store.groupsOf(session.device.id),
            reads: store.readsFor(session.device.id),
            chatMeta: store.metaFor(session.device.id),
            isHost: isHost(request.socket.remoteAddress),
            qrScans,
            clips: session.background ? [] : store.clips(session.device.id),
            notifications: session.background ? [] : store.notificationsFor(session.device.id),
          });
          if (session.background) return;
          if (isHost(request.socket.remoteAddress)) hostDeviceIds.add(session.device.id);
          if (message.viaQr) broadcast({ type: "qr:scanned", scans: qrScans });
          if (isNew) {
            for (const other of store.directory()) {
              if (other.computer || other.id === device.id) continue;
              notifyDevice(other.id, { kind: "joined", deviceId: device.id, link: `#/chat/${encodeURIComponent(privateChatId(other.id, device.id))}` });
            }
          }
          return broadcast({ type: "presence:update", online: online() });
        };
        if (!message.fresh || isHost(request.socket.remoteAddress)) return join();
        // A fresh identity the host already knows is the Android app's fixed one, back after a reinstall that lost the
        // device's name: give the name back rather than taking the one the app guessed.
        if (store.hasDevice(message.deviceId)) {
          const known = store.directory().find((d) => d.id === message.deviceId);
          if (!known || !store.authenticateDevice(message.deviceId, message.deviceSecret, known.name)) return join();
          reply({ type: "session:restore", deviceId: known.id, deviceSecret: message.deviceSecret, name: known.name });
          return socket.close(1000, "Restored");
        }
        // A browser that has just made up its identity may be on a phone the host knows: if so it gets that device back.
        restoring = true;
        restorableAt(normalizeAddress(request.socket.remoteAddress))
          .catch(() => undefined)
          .then((known) => {
            restoring = false;
            if (socket.readyState !== socket.OPEN) return;
            if (!known) return join();
            reply({ type: "session:restore", deviceId: known.id, deviceSecret: store.addDeviceKey(known.id), name: known.name });
            socket.close(1000, "Restored");
          });
        return;
      }

      if (!session) return reply({ type: "error", message: "Send hello first" });

      if (message.type === "ping") return reply({ type: "pong" });

      if (message.type === "liveTyping") {
        session.liveTyping = message.on;
        return;
      }

      if (message.type === "typing") {
        if (session.background) return;
        const members = store.members(message.chatId);
        if (!members || (members !== "everyone" && !members.includes(session.device.id))) return;
        const { chatId, typing, attachments } = message;
        // Drafts only between two devices that both chose live typing.
        const draft = session.liveTyping && typing ? message.draft : undefined;
        deliverTyping(chatId, session.device.id, typing, draft, attachments);
        // In the chat with a joined computer, its user sees it there too.
        const peer = store.peerOf(chatId);
        if (peer && peer.self === session.device.id) {
          typingToPeer(peer, { type: "typing", typing, ...(draft !== undefined ? { draft } : {}), ...(attachments ? { attachments } : {}) });
        }
        return;
      }

      if (message.type === "clip:share") {
        const clip = store.shareClip(session.device.id, message.text);
        if (!clip) return;
        broadcast({ type: "clip:shared", clip });
        for (const peer of store.peersOf(session.device.id)) queueForPeer(peer, { type: "clip:share", clip: { id: clip.id, text: clip.text, at: clip.at } });
        return;
      }

      if (message.type === "clip:copied") {
        const copied = store.copiedClip(message.id, session.device.id);
        if (!copied) return;
        // Shared from a joined computer: its sharer is told there.
        const sharerPeer = store.peerById(copied.sharer);
        if (sharerPeer) return sharerPeer.self === session.device.id && queueForPeer(sharerPeer, { type: "clip:copied", id: message.id, at: copied.copy.at });
        tellClipCopied(message.id, copied);
        return;
      }

      if (message.type === "clip:unshare") {
        const clip = store.sharedClip(message.id);
        const result = store.unshareClip(message.id, session.device.id, session.host);
        if (result === "denied") return reply({ type: "error", message: "Only whoever shared this can stop sharing it" });
        if (result !== "removed") return;
        broadcast({ type: "clip:unshared", id: message.id });
        if (clip) for (const peer of store.peersOf(clip.deviceId)) queueForPeer(peer, { type: "clip:unshare", id: message.id });
        // Everyone who could see it hears it's gone, including its sharer when the host took it back.
        for (const other of store.directory()) {
          if (other.computer || other.id === session.device.id) continue;
          notifyDevice(other.id, { kind: "clip-unshared", deviceId: session.device.id, excerpt: clip && excerptOf(clip.text), link: "#/clipboard" });
        }
        return;
      }

      if (message.type === "profile:update") {
        store.rename(session.device.id, message.name);
        for (const s of sessions.values()) if (s.device.id === session.device.id) s.device.name = message.name;
        broadcast({ type: "presence:update", online: online() });
      }
    };
    // A failing database call must cost this socket, not the whole app: thrown here, it would be uncaught.
    socket.on("message", (raw) => {
      try {
        onMessage(raw);
      } catch (err) {
        app.log.error(err, "handling a socket message failed");
        reply({ type: "error", message: err instanceof HttpError ? err.message : "LANDrop couldn't do that. Try again." });
        socket.close(1011, "Server error");
      }
    });

    socket.on("close", () => {
      clearInterval(heartbeat);
      if (!session) return;
      sessions.delete(socket);
      sessionByToken.delete(session.token);
      const { id } = session.device;
      // Gone once its last page is: the Android app's background connection doesn't keep it here.
      if (!shuttingDown && !session.background && ![...sessions.values()].some((s) => s.device.id === id && !s.background)) {
        try {
          store.touch(id);
        } catch (err) {
          app.log.error(err, "recording when a device left failed");
        }
        store.failUploadsFrom(id).catch((err) => app.log.error(err, "failing uploads failed"));
      }
      if (session.background) return;
      if (!shuttingDown) live.tabDisconnected(session.tab);
      broadcast({ type: "presence:update", online: online() });
    });
  });

  // Room for a folder's list of files, which can run to tens of megabytes; senders gzip big ones.
  /** Lets the host app know about a message from another device, if the host is in that chat. */
  const tellHost = (message: Message, request: FastifyRequest) => tellHostOf({ message }, isHost(request.socket.remoteAddress));
  const tellHostOf = (event: { message: Message; again?: true }, fromHostMachine: boolean) => {
    if (!onMessage || fromHostMachine) return;
    const members = store.members(event.message.chatId);
    if (members === "everyone" || (members && members.some((id) => hostDeviceIds.has(id)))) {
      onMessage({ ...event, groupName: store.groupName(event.message.chatId) });
    }
  };
  /** A streamed file that went offline is shared again: whoever it's with hears so. */
  const sharedAgain = (message: Message, fromHostMachine: boolean) => {
    tellPeer(message.chatId, { type: "rehosted", messageId: message.id });
    tellHostOf({ message, again: true }, fromHostMachine);
  };

  app.post(routes.messages, { bodyLimit: MAX_FOLDER_LIST_BYTES, preParsing: gunzipBody }, async (request, reply) => {
    const { device, tab } = authenticate(request);
    const body = parse(CreateMessageRequestSchema, request.body);
    const message =
      "text" in body
        ? store.createText(device, body.chatId, body.text, body.replyToId)
        : store.createAttachment(device, body.chatId, body.attachment, body.replyToId);
    // A stored file goes to a joined computer once it's all here (see the checksum route); a streamed one at once.
    if ("text" in body || message.attachment?.status === "live") tellPeer(message.chatId, { type: "message", id: message.id });
    // A folder's sender also serves it while it uploads, so it can be opened straight away.
    if (message.attachment?.status === "live" || message.attachment?.folder) live.own(message.id, tab);
    // Indexed now, while its list is in hand, so the first person to open it doesn't wait.
    if ("attachment" in body && body.attachment.folder) indexOf(message.id, body.attachment.folder.files);
    tellHost(message, request);
    return reply.code(201).send(message);
  });

  app.post(routes.forward, async (request, reply) => {
    const { device } = authenticate(request);
    const body = parse(ForwardMessageRequestSchema, request.body);
    const message = await store.forward(device, body.messageId, body.chatId);
    tellPeer(message.chatId, { type: "message", id: message.id });
    tellHost(message, request);
    return reply.code(201).send(message);
  });

  app.delete<{ Params: MessageParams }>(routes.message(":id"), async (request, reply) => {
    const { device } = authenticate(request);
    const chatId = await store.remove(request.params.id, device.id, isHost(request.socket.remoteAddress));
    tellPeer(chatId, { type: "delete", messageId: request.params.id });
    return reply.code(204).send();
  });

  app.delete<{ Params: MessageParams }>(routes.chat(":id"), async (request, reply) => {
    const { device } = authenticate(request);
    const before = store.clearChat(request.params.id, device.id);
    // Every open tab of this device drops the messages; nobody else's copy changes.
    for (const [socket, s] of sessions) {
      if (s.device.id === device.id) socket.send(JSON.stringify({ type: "chat:cleared", chatId: request.params.id, before } satisfies ServerEvent));
    }
    return reply.code(204).send();
  });

  app.post<{ Params: MessageParams }>(routes.chatRead(":id"), async (request, reply) => {
    const { device } = authenticate(request);
    const { upTo } = parse(MarkReadRequestSchema, request.body);
    const read = store.markRead(request.params.id, device.id, upTo);
    // Everyone in the chat updates their ticks, including this device's other tabs.
    if (read) broadcast({ type: "chat:read", read }, read.chatId);
    if (read) tellPeer(read.chatId, { type: "read", chatId: read.chatId, upTo: read.upTo });
    return reply.code(204).send();
  });

  app.get<{ Params: MessageParams }>(routes.messageInfo(":id"), async (request) => {
    const { device } = authenticate(request);
    return store.messageInfo(request.params.id, device.id);
  });

  app.post(routes.groups, async (request, reply) => {
    const { device } = authenticate(request);
    const { name, members } = parse(CreateGroupRequestSchema, request.body);
    return reply.code(201).send(store.createGroup(device.id, name, members));
  });

  // A device may send a few a day; that is plenty for feedback and stops a stuck button flooding the developer.
  const feedbackSent = new Map<string, number[]>();
  app.post(routes.feedback, async (request, reply) => {
    const { device } = authenticate(request);
    const input = parse(FeedbackRequestSchema, request.body);
    if (!onFeedback) throw new HttpError(503, "Feedback is not available in this build");
    const recent = (feedbackSent.get(device.id) ?? []).filter((at) => Date.now() - at < 60 * 60 * 1000);
    if (recent.length >= 5) throw new HttpError(429, "You have sent a few already. Try again in a while.");
    const sent = await onFeedback({ ...input, platform: isHost(request.socket.remoteAddress) ? "desktop" : platformOf(request.headers["user-agent"]) });
    if (!sent) throw new HttpError(502, "Could not send that. Check this computer's internet and try again.");
    feedbackSent.set(device.id, [...recent, Date.now()]);
    return reply.code(204).send();
  });

  app.patch<{ Params: MessageParams }>(routes.group(":id"), async (request) => {
    const { device } = authenticate(request);
    return store.updateGroup(request.params.id, device.id, parse(UpdateGroupRequestSchema, request.body));
  });

  app.patch<{ Params: { chatId: string } }>(routes.chatMeta(":chatId"), async (request) => {
    const { device } = authenticate(request);
    return store.updateMeta(request.params.chatId, device.id, parse(UpdateChatMetaRequestSchema, request.body));
  });

  app.post<{ Params: MessageParams }>(routes.leaveGroup(":id"), async (request, reply) => {
    const { device } = authenticate(request);
    await store.leaveGroup(request.params.id, device.id);
    return reply.code(204).send();
  });

  // ---------- Profile photos ----------

  app.put<{ Params: MessageParams }>(routes.deviceAvatar(":id"), async (request) => {
    const { device } = authenticate(request);
    if (request.params.id !== device.id) throw new HttpError(403, "You can only change your own photo");
    const chunks: Buffer[] = [];
    let size = 0;
    for await (const chunk of request.raw as AsyncIterable<Buffer>) {
      size += chunk.length;
      // Stop reading early rather than buffer an oversized body.
      if (size > MAX_AVATAR_BYTES) throw new HttpError(413, "That photo is too large");
      chunks.push(chunk);
    }
    const updated = await store.setAvatar(device.id, Buffer.concat(chunks));
    broadcast({ type: "device:updated", device: updated });
    return updated;
  });

  app.delete<{ Params: MessageParams }>(routes.deviceAvatar(":id"), async (request) => {
    const { device } = authenticate(request);
    if (request.params.id !== device.id) throw new HttpError(403, "You can only change your own photo");
    const updated = await store.removeAvatar(device.id);
    broadcast({ type: "device:updated", device: updated });
    return updated;
  });

  app.post(routes.mergeDevices, async (request, reply) => {
    authenticate(request);
    if (!isHost(request.socket.remoteAddress)) return reply.code(403).send({ message: "Only the host can merge devices" });
    const merged = store.mergeDevices(parse(MergeDevicesRequestSchema, request.body).deviceIds);
    for (const device of merged) {
      for (const s of sessions.values()) if (s.device.id === device.id) s.device.machine = device.machine;
      broadcast({ type: "device:updated", device });
    }
    broadcast({ type: "presence:update", online: online() });
    return { devices: merged };
  });

  // ---------- Moving a device to another address of this LANDrop ----------

  /**
   * The page at one of this computer's addresses (its IP) hands its device to the page at another (its
   * .local name, which survives the router giving the computer a new IP). Browsers keep a page's saved data
   * per address, so the identity and settings travel through here, once, within a minute.
   */
  const handovers = new Map<string, { deviceId: string; storage: Record<string, string>; until: number }>();
  const HANDOVER_MS = 60_000;

  app.post(routes.handover, async (request) => {
    const session = authenticate(request);
    const { storage } = parse(HandoverRequestSchema, request.body);
    const now = Date.now();
    for (const [code, h] of handovers) if (h.until < now) handovers.delete(code);
    const code = randomBytes(24).toString("base64url");
    handovers.set(code, { deviceId: session.device.id, storage, until: now + HANDOVER_MS });
    return { code };
  });

  app.post(routes.handoverClaim, async (request): Promise<HandoverClaimed> => {
    const { code } = parse(HandoverClaimSchema, request.body);
    const found = handovers.get(code);
    handovers.delete(code);
    const name = found && found.until >= Date.now() ? store.deviceName(found.deviceId) : undefined;
    if (!found || !name) throw new HttpError(404, "That link has expired. Open LANDrop again from the QR code.");
    return { deviceId: found.deviceId, deviceSecret: store.addDeviceKey(found.deviceId), name, storage: found.storage };
  });

  // ---------- Face ID restore ----------

  /** What each passkey request must sign, kept until used or a few minutes pass. */
  const passkeyChallenges = new Map<string, { purpose: "create" | "get"; deviceId: string; until: number }>();
  const PASSKEY_CHALLENGE_MS = 5 * 60_000;
  /** The challenge, once only and only for its purpose; a "create" one also only for the device that asked. */
  const takeChallenge = (challenge: string, purpose: "create" | "get", deviceId: string) => {
    const found = passkeyChallenges.get(challenge);
    passkeyChallenges.delete(challenge);
    if (!found || found.until < Date.now() || found.purpose !== purpose || (purpose === "create" && found.deviceId !== deviceId)) {
      throw new HttpError(400, "That Face ID request has expired. Try again.");
    }
  };

  app.get(routes.passkey, async (request) => ({ enabled: store.hasPasskey(authenticate(request).device.id) }));

  app.post(routes.notificationsRead, async (request, reply) => {
    const { device } = authenticate(request);
    const { upTo } = parse(NotificationsReadRequestSchema, request.body);
    store.readNotifications(device.id, upTo);
    sendToDevice(device.id, { type: "notifications:read", upTo });
    return reply.code(204).send();
  });

  app.post(routes.passkeyChallenge, async (request) => {
    const session = authenticate(request);
    const { purpose } = parse(PasskeyChallengeRequestSchema, request.body);
    const now = Date.now();
    for (const [c, v] of passkeyChallenges) if (v.until < now) passkeyChallenges.delete(c);
    const challenge = randomBytes(32).toString("base64url");
    passkeyChallenges.set(challenge, { purpose, deviceId: session.device.id, until: now + PASSKEY_CHALLENGE_MS });
    return { challenge, host: hostname().replace(/\.local$/, "") };
  });

  app.post(routes.passkeyRegister, async (request, reply) => {
    const session = authenticate(request);
    const body = parse(PasskeyRegisterRequestSchema, request.body);
    takeChallenge(body.challenge, "create", session.device.id);
    let publicKey: string;
    try {
      publicKey = verifyRegistration(body, body.challenge);
    } catch (err) {
      throw new HttpError(400, (err as Error).message);
    }
    store.addPasskey(body.credentialId, session.device.id, publicKey);
    return reply.code(204).send();
  });

  app.post(routes.passkeyRestore, async (request) => {
    const session = authenticate(request);
    const body = parse(PasskeyRestoreRequestSchema, request.body);
    takeChallenge(body.challenge, "get", session.device.id);
    const passkey = store.passkey(body.credentialId);
    const name = passkey && store.deviceName(passkey.deviceId);
    if (!passkey || !name) throw new HttpError(404, "That Face ID isn't set up on this computer's LANDrop for this Wi-Fi.");
    try {
      verifyAssertion(body, body.challenge, passkey.publicKey);
    } catch (err) {
      throw new HttpError(403, (err as Error).message);
    }
    return { deviceId: passkey.deviceId, deviceSecret: store.addDeviceKey(passkey.deviceId), name };
  });

  app.get<{ Params: MessageParams }>(routes.deviceAvatar(":id"), async (request, reply) => {
    authenticate(request, true);
    const avatar = await store.avatar(request.params.id);
    if (!avatar) throw new HttpError(404, "No photo");
    // The URL carries the photo's version, so it can be cached until it changes.
    return reply
      .header("content-type", avatar.type)
      .header("x-content-type-options", "nosniff")
      .header("content-security-policy", "default-src 'none'; sandbox")
      .header("cache-control", "private, max-age=31536000, immutable")
      .send(avatar.data);
  });

  // ---------- Data plane ----------

  app.put<{ Params: MessageParams }>(routes.attachmentData(":id"), async (request) => {
    const { device } = authenticate(request);
    const length = request.headers["content-length"];
    return store.receive(request.params.id, device.id, request.raw, length === undefined ? undefined : Number(length));
  });

  app.put<{ Params: MessageParams }>(routes.streamData(":id"), async (request, reply) => {
    const { tab } = authenticate(request);
    await live.deliver(request.params.id, tab, request.raw, Number(request.headers["content-length"]));
    return reply.code(204).send();
  });

  // The sender picked an offline file again: this tab serves it from now on.
  app.post<{ Params: MessageParams }>(routes.rehost(":id"), async (request, reply) => {
    const { device, tab } = authenticate(request);
    const { message, again } = store.rehost(request.params.id, device.id);
    live.own(message.id, tab);
    if (again) sharedAgain(message, isHost(request.socket.remoteAddress));
    return reply.code(204).send();
  });

  app.post<{ Params: MessageParams }>(routes.attachmentChecksum(":id"), async (request) => {
    const { device } = authenticate(request);
    const { sha256 } = parse(SubmitChecksumRequestSchema, request.body);
    const message = await store.verify(request.params.id, device.id, sha256);
    tellPeer(message.chatId, { type: "message", id: message.id });
    return message;
  });

  app.get<{ Params: MessageParams }>(routes.attachment(":id"), async (request, reply) => {
    const { device } = authenticate(request, true);
    const attachment = store.availableAttachment(request.params.id, device.id);
    // A neutral type and "attachment" disposition: downloads are saved, never rendered or executed.
    reply
      .header("content-type", "application/octet-stream")
      .header("content-disposition", contentDisposition(attachment.name));
    // This computer has the file on disk already: don't let its browser keep a second copy.
    if (isHost(request.socket.remoteAddress)) reply.header("cache-control", "no-store");
    if (attachment.folder) return sendFolderZip(reply, request.params.id, attachment);
    return sendFile(request, reply, request.params.id, attachment);
  });

  app.get<{ Querystring: { ids?: string; name?: string } }>(routes.zip, async (request, reply) => {
    const { device } = authenticate(request, true);
    const ids = [...new Set((request.query.ids ?? "").split(",").filter(Boolean))];
    if (!ids.length || ids.length > MAX_ZIP_ITEMS) throw new HttpError(400, `Choose 1 to ${MAX_ZIP_ITEMS} files`);
    // Every file must be readable now: one left out silently would make a zip that looks complete but isn't.
    const chosen = ids.map((id) => ({ id, attachment: store.availableAttachment(id, device.id) }));
    // A folder's bytes are its files back to back: as one entry they'd be one unusable file. Folders are saved from their own bubble.
    if (chosen.some(({ attachment }) => attachment.folder)) throw new HttpError(415, "Folders are saved from their own message");
    const folder = zipName(request.query.name ?? "");
    const taken = new Set<string>();
    const files = chosen.map(({ attachment }) => {
      const name = uniqueName(zipName(attachment.name) || "file", taken);
      return { path: folder ? `${folder}/${name}` : name, size: attachment.size };
    });
    // The chosen files back to back, as zipFolder reads a folder's bytes.
    async function* everything() {
      for (const { id, attachment } of chosen) yield* await readBytes(id, attachment, 0, attachment.size - 1);
    }
    const { size, stream } = zipFolder(files, async () => everything());
    reply
      .header("content-type", "application/zip")
      .header("content-disposition", contentDisposition(`${folder || "LANDrop"}.zip`))
      .header("x-content-type-options", "nosniff")
      .header("content-length", size);
    if (isHost(request.socket.remoteAddress)) reply.header("cache-control", "no-store");
    return reply.send(stream);
  });

  app.get<{ Params: MessageParams }>(routes.attachmentPreview(":id"), async (request, reply) => {
    const { device } = authenticate(request, true);
    const attachment = store.availableAttachment(request.params.id, device.id);
    if (!previewKind(attachment)) throw new HttpError(415, "This attachment has no preview");
    // Only allow-listed image, video and audio types reach here. The sandboxing CSP means that even a
    // file mislabelled by its sender can't run script if someone opens this URL directly.
    reply
      .header("content-type", attachment.mimeType.toLowerCase())
      .header("content-disposition", contentDisposition(attachment.name).replace(/^attachment/, "inline"))
      .header("content-security-policy", "default-src 'none'; sandbox")
      .header("cache-control", cacheFor(request));
    return sendFile(request, reply, request.params.id, attachment);
  });

  /**
   * Sends an attachment, honouring a single Range request so videos can stream and seek (required by
   * iOS Safari). Stored files come from disk; live files from their sender's tab.
   */
  const sendFile = (request: FastifyRequest, reply: FastifyReply, id: string, attachment: Attachment) =>
    sendSlice(request, reply, id, attachment, 0, attachment.size);

  /** Sends `length` bytes of an attachment from `base` as if they were a whole file: one file inside a folder's zip. */
  const sendSlice = async (request: FastifyRequest, reply: FastifyReply, id: string, attachment: Attachment, base: number, length: number) => {
    reply.header("x-content-type-options", "nosniff").header("accept-ranges", "bytes");
    const range = parseRange(request.headers.range, length);
    if (range === "unsatisfiable") {
      return reply.code(416).header("content-range", `bytes */${length}`).send();
    }
    const { start, end } = range ?? { start: 0, end: length - 1 };
    const body = await readBytes(id, attachment, base + start, base + end);
    if (range) reply.code(206).header("content-range", `bytes ${start}-${end}/${length}`);
    return reply.header("content-length", end - start + 1).send(body);
  };

  /**
   * Bytes [start, end] of an attachment: from disk once it's stored, until then from its sender's tab, or
   * through the joined computer it was streamed from.
   */
  const readBytes = async (id: string, attachment: Attachment, start: number, end: number): Promise<AsyncIterable<Buffer>> => {
    if (attachment.status !== "ready") {
      const peer = store.liveFromPeer(id);
      return peer ? relayFromPeer(peer, id, start, end) : streamLive(id, start, end);
    }
    return end < start ? Readable.from([]) : store.openFile(id, { start, end });
  };

  // ---------- Shared folders ----------

  /**
   * Indexes of recently opened folders: a folder never changes. Kept to about two million files in
   * all, so a few huge folders can't use up the host's memory.
   */
  const folderIndexes = new Map<string, FolderIndex>();
  const indexOf = (id: string, files?: FolderFile[]) => {
    let index = folderIndexes.get(id);
    if (index) folderIndexes.delete(id); // re-added below as the most recent
    else index = new FolderIndex(files ?? store.folderFiles(id));
    folderIndexes.set(id, index);
    let cached = [...folderIndexes.values()].reduce((sum, i) => sum + i.files.length, 0);
    for (const [key, old] of folderIndexes) {
      if (cached <= FOLDER_INDEX_BUDGET || key === id) break;
      folderIndexes.delete(key);
      cached -= old.files.length;
    }
    return index;
  };
  const folderAttachment = (id: string, deviceId: string) => {
    const attachment = store.availableAttachment(id, deviceId);
    if (!attachment.folder) throw new HttpError(415, "This attachment isn't a folder");
    return attachment;
  };

  app.get<{ Params: MessageParams; Querystring: { dir?: string } }>(routes.folderFiles(":id"), async (request) => {
    const { device } = authenticate(request);
    folderAttachment(request.params.id, device.id);
    return indexOf(request.params.id).list(request.query.dir ?? "");
  });

  app.get<{ Params: MessageParams; Querystring: { path?: string; preview?: string } }>(routes.folderFile(":id"), async (request, reply) => {
    const { device } = authenticate(request, true);
    const { id } = request.params;
    const attachment = folderAttachment(id, device.id);
    const found = indexOf(id).find(request.query.path ?? "");
    if (!found) throw new HttpError(404, "That file isn't in this folder");
    const { file, start } = found;
    const name = file.path.split("/").pop()!;
    const mimeType = typeFromName(name);
    // Same rules as attachments: only allow-listed photos, videos and audio show inline, sandboxed.
    if (request.query.preview && mimeType && previewKind({ mimeType, size: file.size })) {
      reply
        .header("content-type", mimeType)
        .header("content-disposition", contentDisposition(name).replace(/^attachment/, "inline"))
        .header("content-security-policy", "default-src 'none'; sandbox")
        .header("cache-control", cacheFor(request));
    } else {
      reply.header("content-type", "application/octet-stream").header("content-disposition", contentDisposition(name));
    }
    return sendSlice(request, reply, id, attachment, start, file.size);
  });

  /** The whole folder as a zip, built as it downloads. It can't resume part-way, so ranges aren't offered. */
  const sendFolderZip = (reply: FastifyReply, id: string, attachment: Attachment) => {
    const { size, stream } = zipFolder(indexOf(id).files, () => readBytes(id, attachment, 0, attachment.size - 1));
    return reply.header("x-content-type-options", "nosniff").header("content-length", size).send(stream);
  };

  /**
   * Relays bytes [start, end] of a live file piece by piece. The next piece is only requested once
   * the viewer has taken the current one: players open many ranges and read a little of each, and
   * fetching ahead would make the sender read far more than anyone watches. The first piece is
   * awaited before responding, so an offline sender is a clean error status; a sender lost mid-way
   * aborts the response, so the viewer's download fails instead of silently ending short.
   */
  const streamLive = async (id: string, start: number, end: number) => {
    const out = new PassThrough();
    if (end < start) return out.end();
    let size = LIVE_FIRST_PIECE_BYTES;
    const fetchPiece = (at: number) => {
      const piece = live.request(id, at, Math.min(end, at + size - 1));
      size = Math.min(size * 2, LIVE_MAX_PIECE_BYTES);
      return piece;
    };
    // Resolves when the viewer wants more, or has gone (a destroyed stream never drains).
    const writable = () =>
      new Promise<void>((resolve) => {
        const done = () => {
          out.off("drain", done).off("close", done);
          resolve();
        };
        out.on("drain", done).on("close", done);
      });
    const first = await fetchPiece(start);
    void (async () => {
      for (let at = start, piece = first; ; piece = await fetchPiece(at)) {
        at += piece.length;
        if (!out.write(piece)) await writable();
        if (out.destroyed) return;
        if (at > end) return out.end();
      }
    })().catch((err: Error) => out.destroy(err));
    return out;
  };

  return app;
}

/** How many files' worth of folder indexes the host keeps in memory. */
const FOLDER_INDEX_BUDGET = 2_000_000;

/**
 * Unpacks a gzipped request body. The route's body limit then applies to the unpacked bytes, so a
 * small compressed body can't expand without bound.
 */
async function gunzipBody(request: FastifyRequest, _reply: FastifyReply, payload: Readable) {
  if (request.headers["content-encoding"] !== "gzip") return payload;
  // The length on the wire is the compressed one; the unpacked body is measured against the limit instead.
  delete request.headers["content-length"];
  return payload.pipe(createGunzip());
}

/** Parses a single "bytes=" range. Multi-range requests are answered with the whole file. */
export function parseRange(
  header: string | undefined,
  size: number,
): { start: number; end: number } | "unsatisfiable" | undefined {
  const match = header && /^bytes=(\d*)-(\d*)$/.exec(header.trim());
  if (!match || (match[1] === "" && match[2] === "")) return undefined;
  const [start, end] =
    match[1] === ""
      ? [Math.max(0, size - Number(match[2])), size - 1] // suffix range: the last N bytes
      : [Number(match[1]), match[2] === "" ? size - 1 : Math.min(Number(match[2]), size - 1)];
  return start > end || start >= size ? "unsatisfiable" : { start, end };
}

/** What the host's name for a network device is kept under: its hardware address (hashed) when known, so it follows the device to a new address. */
const networkKey = (address: string, mac: string | undefined) => (mac ? `mac:${machineId(mac)}` : `address:${address}`);

/** Hashed: other devices only need to compare machines, not learn hardware addresses. */
const machineId = (key: string) => createHash("sha256").update(key).digest("hex").slice(0, 16);

/** The addresses other devices on this machine's networks can open to reach LANDrop, the likeliest first (the QR code uses it). */
export function joinUrls(port: number): string[] {
  return orderJoinAddresses(networkInterfaces(), routerAddress()).map((address) => `http://${address}:${port}`);
}

/** Adapters other devices can't reach: virtual machines, containers, VPN tunnels, hotspots for nearby Apple devices. */
const VIRTUAL_ADAPTER = /vethernet|hyper-v|wsl|virtualbox|vboxnet|vmware|vmnet|docker|bridge|utun|tun\d|tap|ppp|ipsec|zerotier|tailscale|wireguard|vpn|bluetooth|awdl|llw|anpi/i;

/**
 * This machine's IPv4 addresses in the order to offer them: the one on the router's network first (the
 * Wi-Fi everyone else is on), then real adapters, then virtual ones. Self-assigned 169.254 addresses,
 * which mean an adapter got no network, are left out.
 */
export function orderJoinAddresses(interfaces: NodeJS.Dict<NetworkInterfaceInfo[]>, gateway: string | undefined): string[] {
  const rank = (name: string, net: NetworkInterfaceInfo) => (gateway && inSubnet(gateway, net) ? 0 : VIRTUAL_ADAPTER.test(name) ? 2 : 1);
  return Object.entries(interfaces)
    .flatMap(([name, nets]) => (nets ?? []).map((net) => ({ name, net })))
    .filter(({ net }) => net.family === "IPv4" && !net.internal && !net.address.startsWith("169.254."))
    .map((entry, order) => ({ ...entry, order, rank: rank(entry.name, entry.net) }))
    .sort((a, b) => a.rank - b.rank || a.order - b.order)
    .map(({ net }) => net.address);
}

/** True when the request comes from the machine running this server. */
/** The start of a clipboard entry, on one line, for a notification. */
function excerptOf(text: string): string {
  const line = text.replace(/\s+/g, " ").trim();
  return line.length > 60 ? `${line.slice(0, 59)}…` : line;
}

function isHostAddress(address: string | undefined): boolean {
  if (!address) return false;
  const normalized = normalizeAddress(address);
  if (normalized === "127.0.0.1" || normalized === "::1") return true;
  return Object.values(networkInterfaces()).some((nets) => nets?.some((n) => n.address === normalized));
}

/** IPv4 clients of a dual-stack server appear as "::ffff:192.168.0.5". */
function normalizeAddress(address: string | undefined): string {
  return (address ?? "").replace(/^::ffff:/, "");
}

/** Builds an attachment header that can't smuggle paths, quotes or header breaks. */
/** A name usable as one part of a path inside a zip: no folders, no climbing out, no control characters. */
function zipName(name: string): string {
  const safe = name.replace(/[\\/]/g, "_").replace(/[\u0000-\u001f\u007f]/g, "").trim();
  return safe === "." || safe === ".." ? "" : safe;
}

/** `name`, or `name (2)`, `name (3)`… before its extension if already taken (ignoring case); records the one returned. */
function uniqueName(name: string, taken: Set<string>): string {
  const dot = name.lastIndexOf(".");
  const [stem, ext] = dot > 0 ? [name.slice(0, dot), name.slice(dot)] : [name, ""];
  let candidate = name;
  for (let n = 2; taken.has(candidate.toLowerCase()); n++) candidate = `${stem} (${n})${ext}`;
  taken.add(candidate.toLowerCase());
  return candidate;
}

export function contentDisposition(name: string): string {
  const safe = name.replace(/[\\/]/g, "_").replace(/[\u0000-\u001f\u007f]/g, "").trim() || "download";
  const ascii = safe.replace(/[^\x20-\x7e]/g, "_").replace(/["%]/g, "_");
  return `attachment; filename="${ascii}"; filename*=UTF-8''${encodeURIComponent(safe)}`;
}

/** Types for files inside a folder, which carry only their names. Only ones LANDrop can preview. */
const TYPES_BY_EXTENSION: Record<string, string> = {
  jpg: "image/jpeg",
  jpeg: "image/jpeg",
  png: "image/png",
  gif: "image/gif",
  webp: "image/webp",
  avif: "image/avif",
  heic: "image/heic",
  mp4: "video/mp4",
  m4v: "video/mp4",
  mov: "video/quicktime",
  webm: "video/webm",
  mp3: "audio/mpeg",
  m4a: "audio/mp4",
  wav: "audio/wav",
  ogg: "audio/ogg",
  aac: "audio/aac",
};

export function typeFromName(name: string): string | undefined {
  return TYPES_BY_EXTENSION[name.split(".").pop()!.toLowerCase()];
}
