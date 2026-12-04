import type { Message } from "@landrop/protocol";

/** A quick way to pick many messages at once while selecting: everything, or one kind. */
export interface SelectFilter {
  key: "all" | "media" | "photos" | "videos" | "files";
  label: string;
  ids: string[];
}

const isPhoto = (m: Message) => !!m.attachment && !m.attachment.folder && m.attachment.mimeType.toLowerCase().startsWith("image/");
const isVideo = (m: Message) => !!m.attachment && !m.attachment.folder && m.attachment.mimeType.toLowerCase().startsWith("video/");

/**
 * The filters worth offering for these messages, in the order shown. One that picks nothing, or exactly
 * what an earlier one picks, is left out, so every chip does something different.
 */
export function selectFilters(messages: Message[]): SelectFilter[] {
  const ids = (keep: (m: Message) => boolean) => messages.filter(keep).map((m) => m.id);
  const candidates: SelectFilter[] = [
    { key: "all", label: "All", ids: ids(() => true) },
    { key: "media", label: "Photos & videos", ids: ids((m) => isPhoto(m) || isVideo(m)) },
    { key: "photos", label: "Photos", ids: ids(isPhoto) },
    { key: "videos", label: "Videos", ids: ids(isVideo) },
    { key: "files", label: "Files", ids: ids((m) => !!m.attachment && !isPhoto(m) && !isVideo(m)) },
  ];
  const same = (a: SelectFilter, b: SelectFilter) => a.ids.length === b.ids.length && a.ids.every((id, i) => id === b.ids[i]);
  // Decided most specific first, so "Photos" beats "Photos & videos" when there are no videos; shown in the order above.
  const kept: SelectFilter[] = [];
  for (const key of ["all", "photos", "videos", "files", "media"] as const) {
    const f = candidates.find((c) => c.key === key)!;
    if (f.ids.length && !kept.some((k) => same(k, f))) kept.push(f);
  }
  return candidates.filter((c) => kept.includes(c));
}
