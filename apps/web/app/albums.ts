import { previewKind, type Message } from "@landrop/protocol";

/** Photos and videos sent within this long of the previous one join its album. */
export const ALBUM_GAP_MS = 60_000;

/**
 * Text typed with picked photos is sent just after them; within this long of the album's last item it's
 * drawn as the album's caption, like WhatsApp. Anything later is a message of its own.
 */
export const CAPTION_GAP_MS = 10_000;

/** A photo or video that can sit in an album: not a folder, one the chat can show as a picture, and with no text of its own to lose. */
export function isAlbumMedia(m: Message): boolean {
  const a = m.attachment;
  if (!a || a.folder || m.text) return false;
  const kind = previewKind(a);
  return kind === "image" || kind === "video";
}

/** One thing drawn in the chat: a message, or an album of consecutive photos and videos. */
export type ChatItem =
  | { kind: "message"; message: Message; index: number }
  | { kind: "album"; messages: Message[]; caption?: Message; index: number };

/** Whether `next` belongs in the album that `prev` ends. */
const joins = (prev: Message, next: Message) =>
  isAlbumMedia(next) &&
  !next.replyTo &&
  next.senderId === prev.senderId &&
  next.createdAt - prev.createdAt <= ALBUM_GAP_MS &&
  new Date(prev.createdAt).toDateString() === new Date(next.createdAt).toDateString();

/** Whether `next` is text sent with the album that `last` ends: same sender, moments later, quoting nothing. */
const isCaption = (last: Message, next: Message) =>
  !!next.text &&
  !next.attachment &&
  !next.replyTo &&
  next.senderId === last.senderId &&
  next.createdAt - last.createdAt <= CAPTION_GAP_MS &&
  new Date(last.createdAt).toDateString() === new Date(next.createdAt).toDateString();

/**
 * Groups runs of two or more photos and videos from the same sender, each within a minute of the one
 * before, on the same day; only the first may quote a reply. `index` is where each item starts in `messages`.
 */
export function groupAlbums(messages: Message[]): ChatItem[] {
  const items: ChatItem[] = [];
  for (let i = 0; i < messages.length; ) {
    let end = i + 1;
    if (isAlbumMedia(messages[i]!)) while (end < messages.length && joins(messages[end - 1]!, messages[end]!)) end++;
    if (end - i > 1) {
      const last = messages[end - 1]!;
      const next = messages[end];
      const caption = next && isCaption(last, next) ? next : undefined;
      items.push({ kind: "album", messages: messages.slice(i, end), caption, index: i });
      i = caption ? end + 1 : end;
    } else {
      items.push({ kind: "message", message: messages[i]!, index: i });
      i = end;
    }
  }
  return items;
}
