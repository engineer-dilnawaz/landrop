import { describe, expect, it } from "vitest";
import type { Message } from "@landrop/protocol";
import { activeFilters, pickWith, selectFilters } from "./select-filters";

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

const photo = msg({ mimeType: "image/jpeg" });
const big = msg({ mimeType: "image/heic" }); // not previewable, still a photo to the person picking
const video = msg({ mimeType: "video/mp4" });
const pdf = msg({ mimeType: "application/pdf" });
const folder = msg({ mimeType: "application/zip", folder: true });
const text = msg(undefined, "hi");
const chat = [photo, big, video, pdf, folder, text];
const filters = selectFilters(chat);
const on = (ids: string[]) => [...activeFilters(filters, new Set(ids))].sort();
const press = (ids: string[], key: Parameters<typeof pickWith>[2]) => pickWith(filters, new Set(ids), key).sort();

describe("selectFilters", () => {
  it("sorts every message into the kind a person would look for it under", () => {
    const f = Object.fromEntries(filters.map((x) => [x.key, x.ids]));
    expect(f).toEqual({
      all: chat.map((m) => m.id),
      photos: [photo.id, big.id],
      videos: [video.id],
      files: [pdf.id, folder.id],
    });
  });

  it("offers only kinds that pick something less than everything", () => {
    expect(selectFilters([text]).map((f) => f.key)).toEqual(["all"]);
    expect(selectFilters([photo, big]).map((f) => f.key)).toEqual(["all"]);
    expect(selectFilters([pdf, text]).map((f) => f.key)).toEqual(["all", "files"]);
  });
});

describe("picking by kind", () => {
  it("always has one chip on: All, unless what's picked is exactly some kinds", () => {
    expect(on([text.id])).toEqual(["all"]); // one message held: no kind matches
    expect(on([])).toEqual(["all"]);
    expect(on(chat.map((m) => m.id))).toEqual(["all"]);
    expect(on([photo.id, big.id])).toEqual(["photos"]);
    expect(on([photo.id, big.id, pdf.id, folder.id])).toEqual(["files", "photos"]);
    expect(on([photo.id, big.id, text.id])).toEqual(["all"]); // photos plus something else
  });

  it("combines kinds: pressing one adds it, pressing it again takes it away", () => {
    const photos = press([text.id], "photos");
    expect(photos).toEqual([photo.id, big.id].sort());
    const photosAndFiles = press(photos, "files");
    expect(photosAndFiles).toEqual([photo.id, big.id, pdf.id, folder.id].sort());
    expect(press(photosAndFiles, "photos")).toEqual([pdf.id, folder.id].sort());
  });

  it("falls back to All when the last kind is taken away, and All picks everything", () => {
    const everything = chat.map((m) => m.id).sort();
    expect(press([video.id], "videos")).toEqual(everything);
    expect(press([text.id], "all")).toEqual(everything);
  });
});
