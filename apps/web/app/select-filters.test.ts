import { describe, expect, it } from "vitest";
import type { Message } from "@landrop/protocol";
import { selectFilters } from "./select-filters";

let n = 0;
const msg = (attachment?: { mimeType: string; folder?: boolean }, text?: string): Message => ({
  id: `m${++n}`,
  chatId: "group",
  senderId: "a",
  senderName: "A",
  createdAt: n,
  text,
  attachment: attachment && ({ id: `f${n}`, name: "x", size: 10, status: "ready", ...attachment } as unknown as Message["attachment"]),
});

const byKey = (ms: Message[]) => Object.fromEntries(selectFilters(ms).map((f) => [f.key, f.ids]));

describe("selectFilters", () => {
  const photo = msg({ mimeType: "image/jpeg" });
  const big = msg({ mimeType: "image/heic" }); // not previewable, still a photo to the person picking
  const video = msg({ mimeType: "video/mp4" });
  const pdf = msg({ mimeType: "application/pdf" });
  const folder = msg({ mimeType: "application/zip", folder: true });
  const text = msg(undefined, "hi");

  it("sorts every message into the filter a person would look for it under", () => {
    const f = byKey([photo, big, video, pdf, folder, text]);
    expect(f.all).toEqual([photo.id, big.id, video.id, pdf.id, folder.id, text.id]);
    expect(f.media).toEqual([photo.id, big.id, video.id]);
    expect(f.photos).toEqual([photo.id, big.id]);
    expect(f.videos).toEqual([video.id]);
    expect(f.files).toEqual([pdf.id, folder.id]);
  });

  it("offers only filters that pick something, so no chip selects nothing", () => {
    expect(Object.keys(byKey([text]))).toEqual(["all"]);
    expect(Object.keys(byKey([pdf, text]))).toEqual(["all", "files"]);
  });

  it("drops a filter that would pick exactly what another does", () => {
    // Only photos: Media, Photos and All are the same set, so just All remains.
    expect(Object.keys(byKey([photo, big]))).toEqual(["all"]);
    // Photos and text: Media is the same as Photos.
    expect(Object.keys(byKey([photo, text]))).toEqual(["all", "photos"]);
    // As many files as photos is still a different set.
    expect(Object.keys(byKey([photo, pdf]))).toEqual(["all", "photos", "files"]);
  });
});
