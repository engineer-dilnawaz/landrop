import { randomUUID } from "node:crypto";
import type { FastifyInstance, FastifyRequest } from "fastify";
import { pairChatId, PeerEventSchema, routes, type Message, type PeerEvent, type ServerEvent } from "@landrop/protocol";
import { HttpError } from "./chat.js";
import type { ContactsStore, PairedDevice } from "./contacts.js";
import { signedHeaders, verify } from "./pair-crypto.js";

/** Requests between paired laptops carry their exact bytes, so the signature can be checked over them. */
export const PEER_CONTENT_TYPE = "application/landrop-peer+json";
/** A signed request older (or newer) than this is refused: its nonce may have been forgotten by then. */
const MAX_CLOCK_SKEW_MS = 2 * 60 * 1000;
/** How often news waiting for a paired device is tried again, and how long one try may take. */
const RETRY_MS = 15_000;
const SEND_TIMEOUT_MS = 10_000;
/** Typing that can't reach the other laptop in this long is dropped: stale news of typing is wrong news. */
const TYPING_TIMEOUT_MS = 3_000;

/** This laptop's own window, as the chat sees it on this Wi-Fi. */
export interface WindowSession {
  device: { id: string; name: string };
  liveTyping: boolean;
}

export interface PairedContext {
  contacts: ContactsStore;
  /** The Wi-Fi this laptop is on, which tags each message as it reaches this laptop's copy. */
  networkId: string;
  /** Sends to each tab of this laptop's own window what `event` makes for it; undefined sends nothing. */
  tellWindow(event: (window: WindowSession) => ServerEvent | undefined): void;
  /** A paired device's message arrived, for the host app's notification. */
  onMessage(message: Message): void;
}

/**
 * Chatting with paired laptops. Each side keeps its own copy in its contacts store, with this laptop's own
 * messages stored as sent by "self" and shown to the window as its device on this Wi-Fi. What the other laptop
 * must hear waits in the outbox and goes in order, once, whenever it's reachable.
 */
export function registerPaired(app: FastifyInstance, ctx: PairedContext) {
  const { contacts } = ctx;
  const self = contacts.identity();
  const otherOf = (chatId: string): PairedDevice => {
    const device = contacts.byId(chatId.slice("pair:".length));
    if (!device) throw new HttpError(404, "Unknown chat");
    return device;
  };

  /** A stored message as one window tab sees it: "self" is that window's device. */
  const shown = (m: Message, window: { id: string; name: string } | undefined): Message => {
    if (!window) return m;
    const mine = (id: string | undefined) => (id === "self" ? window.id : id);
    return {
      ...m,
      senderId: mine(m.senderId)!,
      ...(m.senderId === "self" && { senderName: window.name }),
      ...(m.replyTo && { replyTo: { ...m.replyTo, senderId: mine(m.replyTo.senderId) } }),
    };
  };

  // ---------- Sending ----------

  const flushing = new Set<string>();
  /** Sends a paired device what's waiting for it, in order, until it's all heard or it can't be reached. */
  async function flush(id: string): Promise<void> {
    if (flushing.has(id)) return;
    flushing.add(id);
    try {
      for (;;) {
        const device = contacts.byId(id);
        const next = contacts.next(id);
        if (!device?.url || device.unpaired || !next) return;
        const body = JSON.stringify(next.event);
        const res = await fetch(device.url + routes.peerEvents, {
          method: "POST",
          headers: { ...signedHeaders(self, "POST", routes.peerEvents, body), "content-type": PEER_CONTENT_TYPE },
          body,
          signal: AbortSignal.timeout(SEND_TIMEOUT_MS),
        });
        // Refused for what it says (not who sent it): dropping it lets the rest through rather than blocking forever.
        if (res.ok || res.status === 400) contacts.done(next.seq);
        else return;
      }
    } catch (err) {
      app.log.debug(err, "a paired device couldn't be reached");
    } finally {
      flushing.delete(id);
    }
  }
  const tell = (id: string, event: PeerEvent) => {
    contacts.enqueue(id, event);
    void flush(id);
  };
  const retry = setInterval(() => {
    for (const device of contacts.withNews()) void flush(device.id);
  }, RETRY_MS);
  retry.unref();

  /** Typing goes as it happens, never queued. */
  const typingTo = (device: PairedDevice, event: PeerEvent) => {
    if (!device.url || device.unpaired) return;
    const body = JSON.stringify(event);
    void fetch(device.url + routes.peerEvents, {
      method: "POST",
      headers: { ...signedHeaders(self, "POST", routes.peerEvents, body), "content-type": PEER_CONTENT_TYPE },
      body,
      signal: AbortSignal.timeout(TYPING_TIMEOUT_MS),
    }).catch(() => {});
  };

  // ---------- Receiving ----------

  /** The paired device a request comes from, proven by its signature over this exact request, heard only once. */
  function fromPaired(request: FastifyRequest): PairedDevice {
    const header = request.headers.authorization;
    const id = header?.startsWith("Peer ") ? header.slice("Peer ".length) : undefined;
    const device = id ? contacts.byId(id) : undefined;
    const at = Number(request.headers["x-landrop-at"]);
    const nonce = String(request.headers["x-landrop-nonce"] ?? "");
    const signature = String(request.headers["x-landrop-sig"] ?? "");
    const body = typeof request.body === "string" ? request.body : "";
    const path = request.url.split("?")[0]!;
    if (
      !device ||
      device.unpaired ||
      !Number.isFinite(at) ||
      Math.abs(Date.now() - at) > MAX_CLOCK_SKEW_MS ||
      !nonce ||
      !verify(device.publicKey, { method: request.method, path, body, at, nonce }, signature) ||
      !contacts.rememberNonce(nonce, at)
    ) {
      throw new HttpError(401, "Not a paired device");
    }
    // It's there now, at the address it wrote from.
    const url = new URL(device.url ?? "http://0.0.0.0");
    const address = request.socket.remoteAddress?.replace(/^::ffff:/, "");
    if (address && device.url && url.hostname !== address) contacts.seen(device.id, `http://${address}:${url.port}`);
    return device;
  }

  app.post(routes.peerEvents, async (request, reply) => {
    const device = fromPaired(request);
    let parsed: unknown;
    try {
      parsed = JSON.parse(request.body as string);
    } catch {
      throw new HttpError(400, "Not JSON");
    }
    const result = PeerEventSchema.safeParse(parsed);
    if (!result.success) throw new HttpError(400, "Unknown news");
    const event = result.data;
    const chatId = pairChatId(device.id);
    switch (event.type) {
      case "message": {
        const m = event.message;
        const message: Message = {
          id: m.id,
          chatId,
          senderId: device.id,
          senderName: device.name,
          createdAt: m.createdAt,
          ...(m.text && { text: m.text }),
          ...(m.replyTo && { replyTo: { ...m.replyTo, senderId: m.replyTo.senderId === self.id ? "self" : m.replyTo.senderId } }),
        };
        if (contacts.addMessage(message, ctx.networkId)) {
          ctx.tellWindow((w) => ({ type: "message:created", message: shown(message, w.device) }));
          ctx.onMessage(message);
        }
        break;
      }
      case "delete": {
        const message = contacts.message(event.messageId);
        if (message?.chatId === chatId && message.senderId === device.id) {
          contacts.deleteMessage(message.id);
          ctx.tellWindow(() => ({ type: "message:deleted", messageId: message.id, chatId }));
        }
        break;
      }
      case "read": {
        contacts.markRead(chatId, device.id, event.upTo);
        ctx.tellWindow(() => ({ type: "chat:read", read: { chatId, deviceId: device.id, upTo: event.upTo } }));
        break;
      }
      case "typing": {
        const { typing, draft, attachments } = event;
        ctx.tellWindow((w) => ({
          type: "typing",
          chatId,
          deviceId: device.id,
          typing,
          ...(draft !== undefined && w.liveTyping && { draft }),
          ...(attachments && { attachments }),
        }));
        break;
      }
      default:
        // Clipboard, unpairing and history come in later steps; older news is simply heard.
        break;
    }
    return reply.code(204).send();
  });

  // ---------- From this laptop's window ----------

  return {
    /** A paired device was heard on the Wi-Fi, or was just paired: send it what's waiting. */
    reachable(id: string) {
      void flush(id);
    },

    sendText(window: { id: string; name: string }, chatId: string, text: string, replyToId?: string): Message {
      const device = otherOf(chatId);
      if (device.unpaired) throw new HttpError(403, "You're no longer paired with that device. Pair again to send.");
      const original = replyToId ? contacts.message(replyToId) : undefined;
      if (replyToId && original?.chatId !== chatId) throw new HttpError(400, "The message you replied to no longer exists");
      const message: Message = {
        id: randomUUID(),
        chatId,
        senderId: "self",
        senderName: window.name,
        createdAt: Date.now(),
        text,
        ...(original && {
          replyTo: {
            id: original.id,
            senderId: original.senderId,
            senderName: original.senderName,
            preview: (original.text ?? `📄 ${original.attachment?.name ?? "Attachment"}`).slice(0, 120),
          },
        }),
      };
      contacts.addMessage(message, ctx.networkId);
      ctx.tellWindow((w) => ({ type: "message:created", message: shown(message, w.device) }));
      // On the wire, "self" is this laptop's long-term id, which is who the other laptop knows.
      const wireReply = message.replyTo && { ...message.replyTo, senderId: message.replyTo.senderId === "self" ? self.id : message.replyTo.senderId };
      tell(device.id, {
        type: "message",
        message: { id: message.id, chatId: pairChatId(self.id), createdAt: message.createdAt, text, ...(wireReply && { replyTo: wireReply }) },
      });
      return shown(message, window);
    },

    /** Whether a message is in a paired chat, so its routes go here. */
    owns(messageId: string): boolean {
      return !!contacts.message(messageId);
    },

    deleteMessage(messageId: string) {
      const message = contacts.message(messageId)!;
      if (message.senderId !== "self") throw new HttpError(403, "Only messages you sent can be deleted for both");
      contacts.deleteMessage(messageId);
      ctx.tellWindow(() => ({ type: "message:deleted", messageId, chatId: message.chatId }));
      tell(otherOf(message.chatId).id, { type: "delete", messageId });
    },

    read(window: { id: string }, chatId: string, upTo: number) {
      const device = otherOf(chatId);
      contacts.markRead(chatId, "self", upTo);
      ctx.tellWindow(() => ({ type: "chat:read", read: { chatId, deviceId: window.id, upTo } }));
      if (!device.unpaired) tell(device.id, { type: "read", chatId: pairChatId(self.id), upTo });
    },

    clear(chatId: string) {
      otherOf(chatId);
      contacts.clearChat(chatId);
      const before = Date.now();
      ctx.tellWindow(() => ({ type: "chat:cleared", chatId, before }));
    },

    typing(chatId: string, typing: boolean, draft: string | undefined, attachments: string | undefined) {
      const device = contacts.byId(chatId.slice("pair:".length));
      if (device) typingTo(device, { type: "typing", typing, ...(draft !== undefined && { draft }), ...(attachments && { attachments }) });
    },

    /** This laptop's paired chats as one window tab sees them. */
    history(window: { id: string; name: string }): Message[] {
      return contacts.paired().flatMap((d) => contacts.messages(pairChatId(d.id)).map((m) => shown(m, window)));
    },

    close() {
      clearInterval(retry);
    },
  };
}
