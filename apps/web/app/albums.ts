import { previewKind, type Message } from "@landrop/protocol";

/** Photos and videos sent within this long of the previous one join its album. */
export const ALBUM_GAP_MS = 60_000;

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
  | { kind: "album"; messages: Message[]; index: number };

/** Whether `next` belongs in the album that `prev` ends. */
const joins = (prev: Message, next: Message) =>
  isAlbumMedia(next) &&
  !next.replyTo &&
  next.senderId === prev.senderId &&
  next.createdAt - prev.createdAt <= ALBUM_GAP_MS &&
  new Date(prev.createdAt).toDateString() === new Date(next.createdAt).toDateString();

/**
 * Groups runs of two or more photos and videos from the same sender, each within a minute of the one
 * before, on the same day; only the first may quote a reply. `index` is where each item starts in `messages`.
 */
export function groupAlbums(messages: Message[]): ChatItem[] {
  const items: ChatItem[] = [];
  for (let i = 0; i < messages.length; ) {
    let end = i + 1;
    if (isAlbumMedia(messages[i]!)) while (end < messages.length && joins(messages[end - 1]!, messages[end]!)) end++;
    items.push(end - i > 1 ? { kind: "album", messages: messages.slice(i, end), index: i } : { kind: "message", message: messages[i]!, index: i });
    i = end;
  }
  return items;
}
