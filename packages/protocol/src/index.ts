import { z } from "zod";

/**
 * LANDrop wire protocol. Shared by every client and the LAN server.
 * Bump PROTOCOL_VERSION on any incompatible change; the server refuses
 * clients that speak a different version instead of misinterpreting them.
 */
export const PROTOCOL_VERSION = 9;
export const DEFAULT_LAN_PORT = 4545;

/**
 * The address of a LANDrop someone pasted or typed ("192.168.0.42", "…:4600", the full link, a
 * ".local" name), as "http://host:port"; undefined for anything not on the local network.
 */
export function joinLinkFrom(input: string): string | undefined {
  const text = input.trim();
  if (!text) return undefined;
  let url: URL;
  try {
    url = new URL(/^[a-z]+:\/\//i.test(text) ? text : `http://${text}`);
  } catch {
    return undefined;
  }
  if (url.protocol !== "http:") return undefined;
  const host = url.hostname.toLowerCase();
  const octets = host.split(".").map(Number);
  const isIpv4 = octets.length === 4 && host.split(".").every((o) => /^\d{1,3}$/.test(o)) && octets.every((o) => o <= 255);
  const [a, b] = octets;
  const local = isIpv4 ? a === 10 || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168) : host.endsWith(".local");
  if (!local) return undefined;
  return `http://${host}:${url.port || DEFAULT_LAN_PORT}`;
}
export const API_PREFIX = "/api/v1";

export const MAX_TEXT_LENGTH = 64 * 1024;
/** Files up to this size are uploaded to the host and stay available; larger ones are streamed live from the sender. */
export const MAX_ATTACHMENT_BYTES = 500 * 1024 * 1024;
/** Folders up to this size are uploaded to the host; bigger ones are shared live from the sender. */
export const MAX_FOLDER_UPLOAD_BYTES = 2 * 1024 * 1024 * 1024;
/** The most files one zip of chosen messages may hold: their ids must fit in one download link. */
export const MAX_ZIP_ITEMS = 300;
/**
 * Folders can hold any number of files. This only bounds the size of their list of files (about
 * 130 bytes a file, so millions of files) so one request can't exhaust the host's memory.
 */
export const MAX_FOLDER_LIST_BYTES = 256 * 1024 * 1024;
/** Longest "/"-separated path of a file inside a shared folder. */
export const MAX_FOLDER_PATH_LENGTH = 1024;
export const MAX_FILE_NAME_LENGTH = 255;
export const MAX_DEVICE_NAME_LENGTH = 64;
/** How many recent messages per chat a device receives when it joins. */
export const HISTORY_LIMIT = 500;

// ---------- Devices ----------

/** A device is a chat participant. Its id and secret are created by the client and kept across reloads. */
export interface Device {
  id: string;
  name: string;
  /**
   * The same for every browser on one phone or computer, so lists can show it once. Opaque; set
   * once the host has worked it out, and missing for devices it couldn't (e.g. behind a VPN).
   */
  machine?: string;
}

/** A device as listed in the directory: every device that has ever joined. */
export interface KnownDevice extends Device {
  /** When the device was last connected (ms since epoch). */
  lastSeen: number;
  /** When its profile photo was last set, if it has one: fetch it from routes.deviceAvatar. */
  avatarAt?: number;
  /**
   * Another computer's LANDrop, joined with Devices → Join: only this computer's own user chats with it,
   * and only this computer's own devices are told about it.
   */
  computer?: true;
}

/** Profile photos are small squares made in the browser; anything bigger is refused. */
export const MAX_AVATAR_BYTES = 512 * 1024;

/** Something else on the host's network (a phone, TV, the router) that isn't using LANDrop. */
export interface NetworkDevice {
  address: string;
  /** Only when the device or the router gives one out; many phones don't. */
  name?: string;
  /** A best guess from its name and hardware address; absent when there's nothing to go on. */
  kind?: NetworkDeviceKind;
  /** Set when this device is itself running LANDrop: another computer's LANDrop to join. */
  landrop?: { name: string; url: string };
}

export type NetworkDeviceKind = "router" | "phone" | "computer";

const DeviceNameSchema = z.string().trim().min(1).max(MAX_DEVICE_NAME_LENGTH);

// ---------- Chats ----------

/** The chat every device is in ("LANDrop group"). Groups of chosen devices are `Group`s. */
export const GROUP_CHAT_ID = "group";

/** A private chat between two devices has one id, whichever of them asks for it. */
export function privateChatId(a: string, b: string): string {
  const [first, second] = [a, b].sort();
  return `dm:${first}:${second}`;
}

/** "everyone" for the group, the two device ids for a private chat, undefined for anything malformed. */
export function chatMembers(chatId: string): "everyone" | [string, string] | undefined {
  if (chatId === GROUP_CHAT_ID) return "everyone";
  const match = /^dm:([0-9a-f]{32}):([0-9a-f]{32})$/.exec(chatId);
  return match && match[1] < match[2] ? [match[1], match[2]] : undefined;
}

/** A group's id is also its chat id. Its members aren't in the id: only the host knows them. */
export const isGroupId = (id: string) => /^grp:[0-9a-f]{32}$/.test(id);

const ChatIdSchema = z.string().refine((id) => chatMembers(id) !== undefined || isGroupId(id), "Unknown chat");

// ---------- Groups ----------

export const MAX_GROUP_NAME_LENGTH = 64;
export const MAX_GROUP_MEMBERS = 32;

/** A chat between chosen devices. Only its members see it, its messages and its files. */
export interface Group {
  id: string;
  name: string;
  /** Device ids, including whoever created it. */
  members: string[];
  createdBy: string;
  createdAt: number;
}

const DeviceIdSchema = z.string().regex(/^[0-9a-f]{32}$/);
const GroupNameSchema = z.string().trim().min(1).max(MAX_GROUP_NAME_LENGTH);

/** The creator joins automatically; `members` are the others. */
export const CreateGroupRequestSchema = z.object({
  name: GroupNameSchema,
  members: z.array(DeviceIdSchema).min(1).max(MAX_GROUP_MEMBERS - 1),
});
export type CreateGroupRequest = z.input<typeof CreateGroupRequestSchema>;

/** Any member can rename a group or add devices to it. */
export const UpdateGroupRequestSchema = z
  .object({ name: GroupNameSchema.optional(), addMembers: z.array(DeviceIdSchema).min(1).max(MAX_GROUP_MEMBERS).optional() })
  .refine((r) => r.name !== undefined || r.addMembers !== undefined, "Nothing to change");
export type UpdateGroupRequest = z.input<typeof UpdateGroupRequestSchema>;

// ---------- Chat details everyone in a chat shares ----------

/** The host says these devices are one phone or computer (its browsers), when LANDrop can't tell on its own. */
export const MergeDevicesRequestSchema = z.object({ deviceIds: z.array(z.string().min(1).max(64)).min(2).max(MAX_GROUP_MEMBERS) });
export type MergeDevicesRequest = z.input<typeof MergeDevicesRequestSchema>;

/** A device's identity and saved settings, handed from the page at one address to the page at another. */
export const HandoverRequestSchema = z.object({ storage: z.record(z.string().max(200), z.string().max(200_000)) });
export type HandoverRequest = z.input<typeof HandoverRequestSchema>;
export const HandoverClaimSchema = z.object({ code: z.string().regex(/^[A-Za-z0-9_-]{20,64}$/) });
/** The identity to take on, made for the claiming page, and the settings the other page had. */
export interface HandoverClaimed {
  deviceId: string;
  deviceSecret: string;
  name: string;
  storage: Record<string, string>;
}

const Base64Url = z.string().regex(/^[A-Za-z0-9_-]+$/).max(4096);
/** "create" sets Face ID restore up for this device; "get" restores a device on this phone. */
export const NotificationsReadRequestSchema = z.object({ upTo: z.number().int().nonnegative() });
export const PasskeyChallengeRequestSchema = z.object({ purpose: z.enum(["create", "get"]) });
export const PasskeyRegisterRequestSchema = z.object({ challenge: Base64Url, credentialId: Base64Url, publicKey: Base64Url, clientDataJSON: Base64Url });
export const PasskeyRestoreRequestSchema = z.object({
  challenge: Base64Url,
  credentialId: Base64Url,
  clientDataJSON: Base64Url,
  authenticatorData: Base64Url,
  signature: Base64Url,
});
export type PasskeyRegisterRequest = z.input<typeof PasskeyRegisterRequestSchema>;
export type PasskeyRestoreRequest = z.input<typeof PasskeyRestoreRequestSchema>;

/** The host's own name for something on the Wi-Fi that isn't on LANDrop; an empty name clears it. */
export const RenameNetworkDeviceRequestSchema = z.object({ address: z.string().max(45), name: z.string().trim().max(MAX_DEVICE_NAME_LENGTH) });
export type RenameNetworkDeviceRequest = z.input<typeof RenameNetworkDeviceRequestSchema>;

/** Asks another computer's LANDrop to join this one. */
export const InviteRequestSchema = z.object({ url: z.string().max(200) });
export type InviteRequest = z.input<typeof InviteRequestSchema>;
/**
 * What one LANDrop sends another when inviting it: its port (the address is where the request comes from), its
 * user's name and device, and the key both will present on every message between them from now on.
 */
export const IncomingInviteSchema = z.object({
  port: z.number().int().min(1).max(65535),
  name: z.string().trim().min(1).max(60),
  deviceId: z.string().regex(/^[0-9a-f]{32}$/),
  key: z.string().regex(/^[A-Za-z0-9_-]{43}$/),
});
/** The invited computer's answer: on yes, its user's device and name, which the inviter chats with. */
export const InviteAnswerSchema = z.union([
  z.object({ accepted: z.literal(true), deviceId: z.string().regex(/^[0-9a-f]{32}$/), name: z.string().trim().min(1).max(60) }),
  z.object({ accepted: z.literal(false) }),
]);

export const MAX_LOUNGE_NAME_LENGTH = 40;

/** What the members of a chat share: its one pinned message and, for the LANDrop group, its name. */
export interface ChatMeta {
  chatId: string;
  pinnedMessageId?: string;
  /** Only the LANDrop group has one; other groups are renamed through their own route. */
  name?: string;
}

/** Pin a message (or `null` to unpin), or name the LANDrop group (or `null` for its default name). */
export const UpdateChatMetaRequestSchema = z
  .object({
    pinnedMessageId: z.string().min(1).max(64).nullable().optional(),
    name: z.string().trim().max(MAX_LOUNGE_NAME_LENGTH).nullable().optional(),
  })
  .refine((r) => r.pinnedMessageId !== undefined || r.name !== undefined, "Nothing to change");
export type UpdateChatMetaRequest = z.input<typeof UpdateChatMetaRequestSchema>;

// ---------- Feedback ----------

export const FEEDBACK_KINDS = ["problem", "idea", "other"] as const;
export type FeedbackKind = (typeof FEEDBACK_KINDS)[number];
/** Which part of LANDrop it is about, picked from a list so people type less. */
export const FEEDBACK_AREAS = ["joining", "sending", "chat", "folders", "install", "other"] as const;
export type FeedbackArea = (typeof FEEDBACK_AREAS)[number];
export const FEEDBACK_FREQUENCIES = ["always", "sometimes", "once"] as const;
export type FeedbackFrequency = (typeof FEEDBACK_FREQUENCIES)[number];
/** What went wrong, ticked from a list (problems only). */
export const FEEDBACK_TAGS = ["wont-connect", "slow", "froze", "failed", "confusing", "looks-wrong"] as const;
export type FeedbackTag = (typeof FEEDBACK_TAGS)[number];
export const MAX_FEEDBACK_LENGTH = 2000;

/**
 * The device details shown to the person before they send, and sent with the feedback: the kind of device, its system, the
 * browser, screen size and language. Never a name, an address or anything about the network.
 */
export const FeedbackDeviceSchema = z.object({
  device: z.string().trim().max(40).optional(),
  os: z.string().trim().max(40).optional(),
  browser: z.string().trim().max(40).optional(),
  screen: z.string().trim().max(16).optional(),
  language: z.string().trim().max(16).optional(),
});
export type FeedbackDevice = z.infer<typeof FeedbackDeviceSchema>;

/**
 * What someone fills in at Settings → Send feedback: mostly choices, and a few words only if they want. The host passes it
 * on to the developer; nothing else leaves with it. Either some ticks or a few words are needed, so it is never empty.
 */
export const FeedbackRequestSchema = z
  .object({
    kind: z.enum(FEEDBACK_KINDS),
    area: z.enum(FEEDBACK_AREAS).optional(),
    frequency: z.enum(FEEDBACK_FREQUENCIES).optional(),
    tags: z.array(z.enum(FEEDBACK_TAGS)).max(FEEDBACK_TAGS.length).optional(),
    message: z.string().trim().max(MAX_FEEDBACK_LENGTH).optional(),
    device: FeedbackDeviceSchema.optional(),
    email: z.string().trim().email("That email does not look right").max(120).optional().or(z.literal("").transform(() => undefined)),
  })
  .refine((f) => (f.message?.length ?? 0) >= 3 || (f.tags?.length ?? 0) > 0, "Tick what happened or write a few words");
export type FeedbackRequest = z.input<typeof FeedbackRequestSchema>;
export type Feedback = z.output<typeof FeedbackRequestSchema>;

// ---------- Read receipts ----------

/** A device has read a chat up to `upTo`: every message created at or before it. */
export interface ChatRead {
  chatId: string;
  deviceId: string;
  upTo: number;
}

export const MarkReadRequestSchema = z.object({ upTo: z.number().int().nonnegative() });
export type MarkReadRequest = z.input<typeof MarkReadRequestSchema>;

/** Who has read one message, and when they first did. */
export interface MessageInfo {
  reads: { deviceId: string; at: number }[];
}

// ---------- Messages ----------

/**
 * "live": never uploaded; the host fetches each requested byte range from the sender's open tab,
 * so it is only available while that tab is connected.
 * "offline": a live file whose sender left. It stays in the chat, unreadable, until they share it again.
 */
export type AttachmentStatus = "uploading" | "ready" | "failed" | "live" | "offline";

/**
 * Readable now: stored on the host, or live from a sender who is still connected. A folder is
 * readable while it uploads too: its sender serves it meanwhile, so it opens the moment it's sent.
 */
export const isAvailable = (attachment: Pick<Attachment, "status" | "folder">) =>
  attachment.status === "ready" || attachment.status === "live" || (!!attachment.folder && attachment.status === "uploading");

export interface Attachment {
  name: string;
  size: number;
  mimeType: string;
  status: AttachmentStatus;
  /** Set once the sender's checksum matched what the host received. */
  sha256?: string;
  /**
   * A shared folder: the attachment's bytes are its files back to back, in the order the sender
   * listed them, so it's ready to send the moment it's picked. The host lists and serves it file by
   * file and downloads it whole as a zip (its name ends in ".zip"). `files` is how many files it holds.
   */
  folder?: { files: number };
}

/** One file inside a shared folder. */
export interface FolderFile {
  /** "/"-separated path inside the folder. */
  path: string;
  size: number;
}

/** What's directly inside one subfolder of a shared folder: its subfolders (with what they hold in total) and files. */
export interface FolderListing {
  folders: { name: string; files: number; size: number }[];
  files: FolderFile[];
}

/** A snapshot of the message being replied to, kept even if the original is later removed. */
export interface ReplyPreview {
  id: string;
  /** Absent on quotes saved before sender ids were recorded. */
  senderId?: string;
  senderName: string;
  preview: string;
}

export interface Message {
  id: string;
  chatId: string;
  senderId: string;
  /** The sender's name when the message was sent. Clients show the current name from the directory instead. */
  senderName: string;
  createdAt: number;
  text?: string;
  attachment?: Attachment;
  replyTo?: ReplyPreview;
}

const ReplyToIdSchema = z.string().uuid().optional();

/** A relative path that can't climb out of the folder when it's unzipped. */
const FolderFileSchema = z.object({
  path: z
    .string()
    .min(1)
    .max(MAX_FOLDER_PATH_LENGTH)
    .refine((p) => !/[\\\u0000-\u001f\u007f]/.test(p) && p.split("/").every((part) => part && part !== "." && part !== ".."), "Invalid path"),
  size: z.number().int().nonnegative().max(Number.MAX_SAFE_INTEGER),
});

export const CreateMessageRequestSchema = z.union([
  z.object({ chatId: ChatIdSchema, text: z.string().trim().min(1).max(MAX_TEXT_LENGTH), replyToId: ReplyToIdSchema }),
  z.object({
    chatId: ChatIdSchema,
    replyToId: ReplyToIdSchema,
    attachment: z
      .object({
        name: z.string().min(1).max(MAX_FILE_NAME_LENGTH),
        size: z.number().int().nonnegative().max(Number.MAX_SAFE_INTEGER),
        mimeType: z.string().max(255).default("application/octet-stream"),
        /** Streamed from the sender instead of uploaded; the only way to share a file over the upload cap. */
        live: z.boolean().default(false),
        /** What's in a folder, in the order its bytes are sent. */
        folder: z.object({ files: z.array(FolderFileSchema).min(1) }).optional(),
      })
      .refine(
        (a) => a.live || a.size <= (a.folder ? MAX_FOLDER_UPLOAD_BYTES : MAX_ATTACHMENT_BYTES),
        "Over the upload cap: share it live from the sender instead",
      )
      .refine((a) => !a.folder || a.folder.files.reduce((sum, f) => sum + f.size, 0) === a.size, "The folder's files don't add up to its size")
      .refine((a) => !a.folder || new Set(a.folder.files.map((f) => f.path)).size === a.folder.files.length, "The folder lists a file twice"),
  }),
]);
export type CreateMessageRequest = z.input<typeof CreateMessageRequestSchema>;

/** Live drafts are cut to their last this many characters. */
export const MAX_LIVE_DRAFT = 300;

/**
 * What one joined computer's LANDrop sends the other about the chat between their users, in the order it
 * happened. The sender is whoever's key the request carries, never a field in it. A stored file's bytes
 * are fetched afterwards from routes.peerFile and only kept if they match `sha256`; a streamed one is
 * fetched from there, a range at a time, each time someone opens it.
 */
export const PeerEventSchema = z.union([
  z.object({
    type: z.literal("message"),
    message: z.object({
      id: z.string().uuid(),
      chatId: z.string().max(200),
      createdAt: z.number().int().nonnegative(),
      text: z.string().min(1).max(MAX_TEXT_LENGTH).optional(),
      attachment: z
        .object({
          name: z.string().min(1).max(MAX_FILE_NAME_LENGTH),
          size: z.number().int().nonnegative().max(MAX_FOLDER_UPLOAD_BYTES),
          mimeType: z.string().max(255),
          /** Stored on the sender's computer: fetch it once and keep it if it matches. */
          sha256: z.string().regex(/^[0-9a-f]{64}$/).optional(),
          /** Streamed from the sender's device through its computer whenever it's opened; never stored here. */
          live: z.literal(true).optional(),
          folder: z.object({ files: z.array(FolderFileSchema).min(1) }).optional(),
        })
        .refine((a) => !!a.sha256 !== !!a.live, "A file is either stored or streamed")
        .optional(),
      replyTo: z
        .object({ id: z.string().uuid(), senderId: z.string().max(64).optional(), senderName: z.string().max(200), preview: z.string().max(200) })
        .optional(),
    }),
  }),
  z.object({ type: z.literal("delete"), messageId: z.string().uuid() }),
  /** A file streamed from the sender's device left with it, or came back when they shared it again. */
  z.object({ type: z.literal("offline"), messageId: z.string().uuid() }),
  z.object({ type: z.literal("rehosted"), messageId: z.string().uuid() }),
  z.object({ type: z.literal("read"), chatId: z.string().max(200), upTo: z.number().int().nonnegative() }),
  /**
   * Its user is typing in the chat with this computer, or stopped. Sent as it happens, never queued. `draft` only
   * when they have live typing on; this computer passes it on only to its own devices that have it on too.
   */
  z.object({ type: z.literal("typing"), typing: z.boolean(), draft: z.string().max(MAX_LIVE_DRAFT).optional(), attachments: z.string().max(200).optional() }),
  /** Its user shared a clipboard entry, kept here under the same id so copies and take-backs match. */
  z.object({ type: z.literal("clip:share"), clip: z.object({ id: z.string().uuid(), text: z.string().min(1).max(MAX_TEXT_LENGTH), at: z.number().int().nonnegative() }) }),
  /** Its user took back an entry they shared. */
  z.object({ type: z.literal("clip:unshare"), id: z.string().uuid() }),
  /** Its user copied an entry this computer's user shared. */
  z.object({ type: z.literal("clip:copied"), id: z.string().uuid(), at: z.number().int().nonnegative() }),
]);
export type PeerEvent = z.infer<typeof PeerEventSchema>;

/** Sends a copy of a message you can see to another chat. */
export const ForwardMessageRequestSchema = z.object({ messageId: z.string().uuid(), chatId: ChatIdSchema });

export const SubmitChecksumRequestSchema = z.object({
  sha256: z.string().regex(/^[0-9a-f]{64}$/),
});

// ---------- Previews ----------

/**
 * Only formats a browser displays or plays without running code are previewed. SVG is
 * excluded because it can carry scripts; everything else stays a download.
 */
const PREVIEWABLE_IMAGES = new Set(["image/jpeg", "image/png", "image/gif", "image/webp", "image/avif", "image/heic"]);
const PREVIEWABLE_VIDEOS = new Set(["video/mp4", "video/quicktime", "video/webm"]);
/** Voice messages and audio files play in the chat. Browsers record voice as WebM (Chrome, Firefox) or MP4 (Safari). */
const PLAYABLE_AUDIO = new Set(["audio/webm", "audio/mp4", "audio/x-m4a", "audio/mpeg", "audio/ogg", "audio/wav", "audio/aac"]);
/** Larger photos stay downloads so a phone isn't asked to decode a huge image inline. */
export const MAX_IMAGE_PREVIEW_BYTES = 30 * 1024 * 1024;

export function previewKind(attachment: Pick<Attachment, "mimeType" | "size">): "image" | "video" | "audio" | undefined {
  const type = attachment.mimeType.toLowerCase();
  if (PREVIEWABLE_IMAGES.has(type)) return attachment.size <= MAX_IMAGE_PREVIEW_BYTES ? "image" : undefined;
  if (PREVIEWABLE_VIDEOS.has(type)) return "video";
  if (PLAYABLE_AUDIO.has(type)) return "audio";
  return undefined;
}

// ---------- WebSocket: client -> server ----------


export const ClientMessageSchema = z.discriminatedUnion("type", [
  z.object({
    type: z.literal("hello"),
    protocolVersion: z.number().int(),
    deviceId: z.string().regex(/^[0-9a-f]{32}$/),
    deviceSecret: z.string().regex(/^[0-9a-f]{64}$/),
    /** New on every page load. Live files belong to the tab that holds them, not to the device. */
    tabId: z.string().regex(/^[0-9a-f]{32}$/),
    name: DeviceNameSchema,
    /** Set on the first hello of a page opened from the join QR code, so the host can count scans. */
    viaQr: z.literal(true).optional(),
    /** Set when this browser has just made up its identity, so the host may recognise the phone and give its old one back. */
    fresh: z.literal(true).optional(),
    /** This device shows and shares live drafts (Settings → Chats → Live typing). */
    liveTyping: z.boolean().optional(),
    /**
     * The Android app's background connection, there only to show notifications: it doesn't make the device look
     * online and gets no history.
     */
    background: z.literal(true).optional(),
  }),
  /**
   * Typing in a chat: sent every few seconds while typing, and with `typing: false` on sending, clearing the box or
   * leaving. The draft only reaches devices that also have live typing on; the host enforces it.
   */
  z.object({
    type: z.literal("typing"),
    chatId: z.string().max(200),
    typing: z.boolean(),
    draft: z.string().max(MAX_LIVE_DRAFT).optional(),
    /** What's picked to send, like "1 photo, 2 PDFs". */
    attachments: z.string().max(80).optional(),
  }),
  z.object({ type: z.literal("liveTyping"), on: z.boolean() }),
  z.object({ type: z.literal("profile:update"), name: DeviceNameSchema }),
  /** Are you still there? Phones check after waking, since a connection can die silently while they sleep. */
  z.object({ type: z.literal("ping") }),
  /** Shares one clipboard entry with every device. Nothing reaches other devices unless its owner shares it like this. */
  z.object({ type: z.literal("clip:share"), text: z.string().trim().min(1).max(MAX_TEXT_LENGTH) }),
  /** Takes a shared clipboard entry back. Its sharer, or the host, can. */
  z.object({ type: z.literal("clip:unshare"), id: z.string().uuid() }),
  /** This device copied someone's shared clipboard entry; only its sharer hears who. */
  z.object({ type: z.literal("clip:copied"), id: z.string().uuid() }),
]);
export type ClientMessage = z.infer<typeof ClientMessageSchema>;

/** A clipboard entry its owner chose to share with every device on the Wi-Fi. */
export interface SharedClip {
  id: string;
  text: string;
  /** The device that shared it. */
  deviceId: string;
  at: number;
  /** Who copied it, each device once with its latest copy, newest first. Only its sharer is told; empty for everyone else. */
  copies?: ClipCopy[];
}

/** A device copied a shared clipboard entry. */
export interface ClipCopy {
  deviceId: string;
  at: number;
}

/**
 * Something for one device's Notifications tab, kept by the host so a device that was away sees it later. Stored as
 * what happened and who did it, so it shows their name as it is now; describeNotification words it.
 */
export interface AppNotification {
  id: string;
  at: number;
  kind: "joined" | "clip-copied" | "clip-unshared";
  /** Who joined, copied or stopped sharing. */
  deviceId: string;
  /** The start of the clipboard entry it's about. */
  excerpt?: string;
  /** Where tapping it goes: an address in the app, like "#/clipboard" or "#/chat/<id>". */
  link: string;
  read: boolean;
}

/** A notification in words, with each device's current name. */
export function describeNotification(n: Pick<AppNotification, "kind" | "deviceId" | "excerpt">, nameOf: (deviceId: string) => string): string {
  const who = nameOf(n.deviceId);
  const quoted = n.excerpt ? ` “${n.excerpt}”` : " your shared entry";
  switch (n.kind) {
    case "joined":
      return `${who} joined LANDrop`;
    case "clip-copied":
      return `${who} copied${quoted}`;
    case "clip-unshared":
      return `${who} stopped sharing${n.excerpt ? ` “${n.excerpt}”` : " a clipboard entry"}`;
  }
}

/** Notifications kept per device; older ones drop off. */
export const MAX_NOTIFICATIONS = 100;

/** Shared clipboard entries kept by the host; older ones drop off. */
export const MAX_SHARED_CLIPS = 100;

// ---------- WebSocket: server -> client ----------

export type ServerEvent =
  | {
      type: "session:welcome";
      self: Device;
      token: string;
      online: Device[];
      /** Every device that has joined, with its current name, so renames show on earlier messages too. */
      directory: KnownDevice[];
      messages: Message[];
      /** The groups this device is in. */
      groups: Group[];
      /** How far each member has read each of this device's chats. */
      reads: ChatRead[];
      /** The pinned message and shared name of each of this device's chats that has either. */
      chatMeta: ChatMeta[];
      /** True only for the machine running the LAN server. */
      isHost: boolean;
      /** How many times a page has been opened from the join QR code. */
      qrScans: number;
      /** Clipboard entries shared with every device, newest first. */
      clips: SharedClip[];
      /** This device's notifications, newest first. */
      notifications: AppNotification[];
    }
  /**
   * Answers a fresh browser's hello: it's on a phone the host already knows, so it should be that device. The page
   * keeps this identity and connects again with it; the socket is closed.
   */
  | { type: "session:restore"; deviceId: string; deviceSecret: string; name: string }
  | { type: "presence:update"; online: Device[] }
  /** The answer to a ping: this connection is alive. */
  | { type: "pong" }
  /** To a chat's other members: someone is typing there, or stopped. `draft` only when both sides have live typing on. */
  | { type: "typing"; chatId: string; deviceId: string; typing: boolean; draft?: string; attachments?: string }
  /** To every tab of one device: something new for its Notifications tab. */
  | { type: "notification:created"; notification: AppNotification }
  /** To every tab of one device: it has seen its notifications up to then. */
  | { type: "notifications:read"; upTo: number }
  /** To everyone: a device shared a clipboard entry. */
  | { type: "clip:shared"; clip: SharedClip }
  /** To everyone: a shared clipboard entry was taken back. */
  | { type: "clip:unshared"; id: string }
  /** To its sharer only: another device copied their shared clipboard entry. */
  | { type: "clip:copied"; id: string; copy: ClipCopy }
  /** To everyone: someone opened LANDrop from the join QR code. */
  | { type: "qr:scanned"; scans: number }
  /** To everyone: a device changed its profile photo. */
  | { type: "device:updated"; device: KnownDevice }
  /** To a chat's members: its pinned message or name changed. */
  | { type: "chat:meta"; meta: ChatMeta }
  /** To a chat's members: one of them has read further. */
  | { type: "chat:read"; read: ChatRead }
  /** To a group's members whenever it is created, renamed or gains or loses members. */
  | { type: "group:updated"; group: Group }
  /** To every tab of a device that left a group: forget it. */
  | { type: "group:left"; groupId: string }
  /** To every tab of the device that deleted the chat: drop its messages up to `before`. */
  | { type: "chat:cleared"; chatId: string; before: number }
  | { type: "message:created"; message: Message }
  | { type: "message:updated"; message: Message }
  | { type: "message:deleted"; messageId: string; chatId: string }
  /** To the tab holding a live file: PUT bytes [start, end] (inclusive) of it to routes.streamData(requestId). */
  | { type: "stream:request"; requestId: string; messageId: string; start: number; end: number }
  | { type: "attachment:progress"; messageId: string; bytesReceived: number; bytesPerSecond: number }
  | { type: "error"; message: string };

// ---------- HTTP routes ----------

export const routes = {
  /** GET → { ok, protocolVersion, host, version? }: `version` is the LANDrop app's, when the host app runs it. */
  health: `${API_PREFIX}/health`,
  /** GET → { urls: string[] }: addresses other devices on the network can open to join. */
  join: `${API_PREFIX}/join`,
  /** GET (host machine only) → { devices, messages, files }: totals for the last 24 hours, for the anonymous usage ping. Never content. */
  usage: `${API_PREFIX}/usage`,
  /** POST FeedbackRequest → 204: the host sends it to the developer. 503 when this build cannot. */
  feedback: `${API_PREFIX}/feedback`,
  /** GET → { devices: NetworkDevice[] }: what else is on the host's network, minus devices using LANDrop. Takes a few seconds. */
  network: `${API_PREFIX}/network`,
  /**
   * POST { url } (host only) → { deviceId }: asks the LANDrop at `url` to join this one. Answers once
   * its user accepts, with the device to chat with there; 403 if they decline, 504 if nobody answers.
   */
  invite: `${API_PREFIX}/invite`,
  /** POST IncomingInvite → InviteAnswer: another LANDrop asks this computer's user to join it. */
  inviteIncoming: `${API_PREFIX}/invite/incoming`,
  /** POST PeerEvent, with "authorization: Peer <key>" → 204: news from a joined computer about the chat with it. */
  peerEvents: `${API_PREFIX}/peer/events`,
  /** GET, with "authorization: Peer <key>" (and optionally Range) → the bytes of a file sent to that computer, stored or streamed. */
  peerFile: (id: string) => `${API_PREFIX}/peer/files/${id}`,
  /** POST RenameNetworkDeviceRequest (host only) → 200: names a device the last scan found. */
  networkName: `${API_PREFIX}/network/name`,
  ws: `${API_PREFIX}/ws`,
  messages: `${API_PREFIX}/messages`,
  /** POST CreateGroupRequest → Group. */
  groups: `${API_PREFIX}/groups`,
  /** PATCH UpdateChatMetaRequest → ChatMeta, for any chat the device is in. */
  chatMeta: (chatId: string) => `${API_PREFIX}/chats/${chatId}/meta`,
  /** PATCH UpdateGroupRequest → Group. */
  group: (id: string) => `${API_PREFIX}/groups/${id}`,
  /** POST: this device leaves the group. */
  leaveGroup: (id: string) => `${API_PREFIX}/groups/${id}/leave`,
  /** DELETE: deletes the chat's history for this device only; the others in it keep theirs. */
  chat: (id: string) => `${API_PREFIX}/chats/${id}`,
  /** POST MarkReadRequest: this device has read the chat up to then. */
  chatRead: (id: string) => `${API_PREFIX}/chats/${id}/read`,
  /** GET (with ?token=) → the device's profile photo. PUT a JPEG, PNG or WebP (yours only); DELETE removes it. */
  deviceAvatar: (id: string) => `${API_PREFIX}/devices/${id}/avatar`,
  /** POST MergeDevicesRequest (host only) → { devices: KnownDevice[] }: from now on these are shown as one device. */
  mergeDevices: `${API_PREFIX}/devices/merge`,
  /** POST HandoverRequest → { code }: a one-time code another page of this LANDrop can claim this device with, for a minute. */
  handover: `${API_PREFIX}/handover`,
  /** POST { code } (no session needed: the code is the proof) → HandoverClaimed. */
  handoverClaim: `${API_PREFIX}/handover/claim`,
  /** POST { upTo } → 204: this device has seen its notifications up to then. */
  notificationsRead: `${API_PREFIX}/notifications/read`,
  /** GET → { enabled }: whether this device has Face ID restore set up. */
  passkey: `${API_PREFIX}/passkey`,
  /** POST { purpose } → { challenge, host }: what the passkey must sign, valid for a few minutes. */
  passkeyChallenge: `${API_PREFIX}/passkey/challenge`,
  /** POST PasskeyRegisterRequest → 204: keeps a new passkey's public key for this device. */
  passkeyRegister: `${API_PREFIX}/passkey/register`,
  /** POST PasskeyRestoreRequest → { deviceId, deviceSecret, name }: the device the passkey belongs to, for this page to become. */
  passkeyRestore: `${API_PREFIX}/passkey/restore`,
  /** GET ?dir=… → FolderListing: what's directly inside one subfolder ("" or no dir for the top). */
  folderFiles: (id: string) => `${API_PREFIX}/messages/${id}/folder`,
  /** GET ?path=…&token=… → one file from a shared folder (add &preview=1 to show a photo or video inline). */
  folderFile: (id: string) => `${API_PREFIX}/messages/${id}/folder/file`,
  /** GET → MessageInfo. */
  messageInfo: (id: string) => `${API_PREFIX}/messages/${id}/info`,
  message: (id: string) => `${API_PREFIX}/messages/${id}`,
  /** POST ForwardMessageRequest → the new Message. */
  forward: `${API_PREFIX}/messages/forward`,
  attachmentData: (id: string) => `${API_PREFIX}/messages/${id}/attachment/data`,
  attachmentChecksum: (id: string) => `${API_PREFIX}/messages/${id}/attachment/checksum`,
  attachment: (id: string) => `${API_PREFIX}/messages/${id}/attachment`,
  attachmentPreview: (id: string) => `${API_PREFIX}/messages/${id}/attachment/preview`,
  /** GET ?ids=<id>,<id>…&name=<folder>&token=… → the chosen files' originals as one stored zip, inside `name` if given. */
  zip: `${API_PREFIX}/messages/zip`,
  streamData: (requestId: string) => `${API_PREFIX}/streams/${requestId}`,
  /** POST from the sender's tab, which holds the file again → 204: an offline streamed file is live again. */
  rehost: (id: string) => `${API_PREFIX}/messages/${id}/rehost`,
} as const;
