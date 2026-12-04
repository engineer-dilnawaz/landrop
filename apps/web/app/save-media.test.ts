import { createServer } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { MAX_ZIP_ITEMS, type Message } from "@landrop/protocol";
import { SaveError, folderNameFor, loadChoice, pickSavable, saveChoice, saveToDirectory, uniqueName, zipTooBig } from "./save-media";

const day1 = new Date(2026, 11, 4, 10).getTime();
const day2 = new Date(2026, 11, 5, 9).getTime();
let n = 0;
const message = (sender: string, at: number, extra: Partial<Message> = {}): Message => ({ id: `m${n++}`, chatId: "c", senderId: sender, senderName: sender, createdAt: at, ...extra });
const withFile = (status: "ready" | "uploading" | "live" | "offline" | "failed") =>
  message("sam", day1, { attachment: { name: "a.jpg", size: 10, mimeType: "image/jpeg", status } });
const names: Record<string, string> = { sam: "Sam", ali: "Ali" };
const nameOf = (id: string | undefined, fallback: string) => (id && names[id]) || fallback;

describe("saving several files", () => {
  // Two phones both call their photos IMG_0001.jpg: saving both must keep both, never overwrite one.
  it("gives a name already taken a number before its extension, ignoring case", () => {
    expect(uniqueName("IMG_0001.jpg", new Set(["img_0001.jpg"]))).toBe("IMG_0001 (2).jpg");
    expect(uniqueName("IMG_0001.jpg", new Set(["img_0001.jpg", "img_0001 (2).jpg"]))).toBe("IMG_0001 (3).jpg");
    expect(uniqueName("README", new Set(["readme"]))).toBe("README (2)");
    expect(uniqueName("new.jpg", new Set(["img_0001.jpg"]))).toBe("new.jpg");
  });

  it("names the folder after the sender and day when they all share them, else LANDrop and the newest day", () => {
    expect(folderNameFor([message("sam", day1), message("sam", day1 + 60_000)], nameOf)).toBe("Sam · 4 Dec 2026");
    expect(folderNameFor([message("sam", day1), message("ali", day2)], nameOf)).toBe("LANDrop · 5 Dec 2026");
    expect(folderNameFor([message("sam", day2), message("sam", day1)], nameOf)).toBe("LANDrop · 5 Dec 2026");
  });

  // Items that can't be saved now are left out and counted, so the popup can say so instead of failing part-way.
  it("leaves out what isn't available yet and counts it; messages without files aren't counted", () => {
    const ready = withFile("ready");
    const live = withFile("live");
    expect(pickSavable([ready, withFile("uploading"), withFile("offline"), withFile("failed"), live, message("sam", day1, { text: "hi" })])).toEqual({
      savable: [ready, live],
      unavailable: 3,
      folders: 0,
    });
  });

  // A folder is saved from its own bubble; saved here it would come out as one unusable file.
  it("leaves out shared folders and counts them apart", () => {
    const ready = withFile("ready");
    const folder = message("sam", day1, { attachment: { name: "Trip.zip", size: 10, mimeType: "application/zip", status: "ready", folder: { files: 3 } } });
    expect(pickSavable([ready, folder])).toEqual({ savable: [ready], unavailable: 0, folders: 1 });
  });

  // A device named "Sam/Work" mustn't make the folder name a path the disk refuses.
  it("keeps a sender's name from turning the folder name into a path", () => {
    expect(folderNameFor([message("sam", day1)], () => "Sam/Work: \\home")).toBe("Sam_Work_ _home · 4 Dec 2026");
  });

    it("refuses a zip bigger than the server takes", () => {
    expect(zipTooBig(MAX_ZIP_ITEMS)).toBe(false);
    expect(zipTooBig(MAX_ZIP_ITEMS + 1)).toBe(true);
  });

  describe("remembered choice", () => {
    beforeEach(() => {
      const store = new Map<string, string>();
      globalThis.localStorage = {
        getItem: (k: string) => store.get(k) ?? null,
        setItem: (k: string, v: string) => void store.set(k, v),
        removeItem: (k: string) => void store.delete(k),
      } as Storage;
    });

    // Where a location can't be chosen, one zip is the only way that isn't a download per file.
    it("starts as separate files, zipped only where no location can be chosen", () => {
      expect(loadChoice(false)).toEqual({ layout: "files", zip: true });
      expect(loadChoice(true)).toEqual({ layout: "files", zip: false });
    });

    it("keeps what was picked last time on this device", () => {
      saveChoice({ layout: "folder", zip: false });
      expect(loadChoice(false)).toEqual({ layout: "folder", zip: false });
    });

    it("starts over when what was kept is unreadable", () => {
      localStorage.setItem("landrop.save", "{nope");
      expect(loadChoice(true)).toEqual({ layout: "files", zip: false });
    });
  });
});

/** A folder in memory with the browser's folder API: what was written, by name. */
class FakeDir {
  files = new Map<string, Uint8Array>();
  dirs = new Map<string, FakeDir>();
  async getDirectoryHandle(name: string) {
    if (!this.dirs.has(name)) this.dirs.set(name, new FakeDir());
    return this.dirs.get(name)!;
  }
  async getFileHandle(name: string) {
    return {
      createWritable: async () => {
        const parts: Uint8Array[] = [];
        this.files.set(name, new Uint8Array());
        return new WritableStream<Uint8Array>({
          write: (chunk) => void parts.push(chunk),
          close: () => void this.files.set(name, Buffer.concat(parts)),
        });
      },
    };
  }
  async removeEntry(name: string) {
    this.files.delete(name);
  }
  async *keys() {
    yield* this.files.keys();
    yield* this.dirs.keys();
  }
}

describe("saving into a folder on this computer", () => {
  const server = createServer((req, res) => {
    if (req.url === "/broken") {
      // Half a file, then the connection drops: like a host that went away.
      res.writeHead(200, { "content-length": "1000" });
      res.write(Buffer.alloc(400, 1));
      setTimeout(() => res.destroy(), 20);
      return;
    }
    res.end(Buffer.from(decodeURIComponent(req.url!.slice(1))));
  });
  let base = "";
  beforeAll(async () => {
    await new Promise<void>((r) => server.listen(0, "127.0.0.1", r));
    base = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  });
  afterAll(() => void server.close());
  const file = (name: string, body: string) => ({ name, url: `${base}/${encodeURIComponent(body)}`, size: body.length });

  it("writes each file exactly as sent, into the named folder, never over one already there", async () => {
    const dir = new FakeDir();
    const folder = await dir.getDirectoryHandle("Sam · 4 Dec 2026");
    folder.files.set("IMG_0001.jpg", new Uint8Array([9]));
    let bytes = 0;
    await saveToDirectory(dir as never, [file("IMG_0001.jpg", "first"), file("IMG_0001.jpg", "second")], "Sam · 4 Dec 2026", new AbortController().signal, (b) => (bytes += b));
    expect(Object.fromEntries([...folder.files].map(([k, v]) => [k, Buffer.from(v).toString()]))).toEqual({
      "IMG_0001.jpg": "\t",
      "IMG_0001 (2).jpg": "first",
      "IMG_0001 (3).jpg": "second",
    });
    expect(bytes).toBe(11);
  });

  // A half-written file would look saved; it's removed, and what was saved before it stays.
  it("stops at a file that fails part-way, naming it, removing its part and keeping the ones before", async () => {
    const dir = new FakeDir();
    const saving = saveToDirectory(dir as never, [file("a.jpg", "aaa"), { name: "b.mp4", url: `${base}/broken`, size: 1000 }, file("c.jpg", "ccc")], undefined, new AbortController().signal, () => {});
    await expect(saving).rejects.toMatchObject({ file: "b.mp4" });
    expect([...dir.files.keys()]).toEqual(["a.jpg"]);
  });

  it("stops when cancelled, leaving no part of the file it was on", async () => {
    const dir = new FakeDir();
    const cancel = new AbortController();
    cancel.abort();
    await expect(saveToDirectory(dir as never, [file("a.jpg", "aaa")], undefined, cancel.signal, () => {})).rejects.toBeInstanceOf(SaveError);
    expect(dir.files.size).toBe(0);
  });
});
