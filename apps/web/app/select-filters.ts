import type { Message } from "@landrop/protocol";

export type FilterKey = "all" | "photos" | "videos" | "files";

/** A quick way to pick many messages at once while selecting: everything, or one kind. */
export interface SelectFilter {
  key: FilterKey;
  label: string;
  ids: string[];
}

const isPhoto = (m: Message) => !!m.attachment && !m.attachment.folder && m.attachment.mimeType.toLowerCase().startsWith("image/");
const isVideo = (m: Message) => !!m.attachment && !m.attachment.folder && m.attachment.mimeType.toLowerCase().startsWith("video/");

/**
 * The filters worth offering for these messages, in the order shown. A kind that has nothing, or that is
 * everything (a chat of only photos), is left out, so every chip does something different.
 */
export function selectFilters(messages: Message[]): SelectFilter[] {
  const ids = (keep: (m: Message) => boolean) => messages.filter(keep).map((m) => m.id);
  const all: SelectFilter = { key: "all", label: "All", ids: ids(() => true) };
  const kinds: SelectFilter[] = [
    { key: "photos", label: "Photos", ids: ids(isPhoto) },
    { key: "videos", label: "Videos", ids: ids(isVideo) },
    { key: "files", label: "Files", ids: ids((m) => !!m.attachment && !isPhoto(m) && !isVideo(m)) },
  ];
  return [all, ...kinds.filter((k) => k.ids.length && k.ids.length < all.ids.length)];
}

/**
 * Which chips are on for what's picked. The kinds are on when what's picked is exactly those kinds together;
 * otherwise All is, so one chip is always on while picking.
 */
export function activeFilters(filters: SelectFilter[], picked: Set<string>): Set<FilterKey> {
  const all = filters.find((f) => f.key === "all");
  if (all && picked.size === all.ids.length && all.ids.every((id) => picked.has(id))) return new Set(["all"]);
  const on = filters.filter((f) => f.key !== "all" && f.ids.every((id) => picked.has(id)));
  // Kinds don't overlap, so their sizes add up to what they pick together.
  const covered = on.reduce((n, f) => n + f.ids.length, 0);
  return on.length && covered === picked.size ? new Set(on.map((f) => f.key)) : new Set(["all"]);
}

/**
 * What's picked after pressing a chip. A kind is added to, or taken from, the kinds that are on; taking
 * the last one away, or pressing All, picks everything.
 */
export function pickWith(filters: SelectFilter[], picked: Set<string>, key: FilterKey): string[] {
  const everything = filters.find((f) => f.key === "all")?.ids ?? [];
  if (key === "all") return everything;
  const on = activeFilters(filters, picked);
  on.delete("all");
  if (on.has(key)) on.delete(key);
  else on.add(key);
  return on.size ? filters.filter((f) => on.has(f.key)).flatMap((f) => f.ids) : everything;
}
