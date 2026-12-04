# Media Albums and Saving Several Files Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Consecutive photos and videos show as one album bubble; an album view lets you look through and pick them; a save popup saves any set of files as separate files, one folder, or a zip, at original quality, where the user chooses when the browser allows it.

**Architecture:** Albums are computed at display time from consecutive messages (no protocol change). The server gains one route that streams a stored zip of chosen messages, reusing `zipFolder`. The web app gains a pure grouping function, album tiles inside the existing `Bubble`, an album view sheet, and a save popup that streams to disk through the File System Access API where available and falls back to a zip download elsewhere.

**Tech Stack:** TypeScript, Next.js (static export) + React 19 in `apps/web`, Fastify in `apps/lan-server`, Vitest, Zod (`packages/protocol`).

**Spec:** `docs/superpowers/specs/2026-12-04-media-albums-design.md`

## Global Constraints

- No quality loss: every save uses `routes.attachment(id)` (original bytes); zips are stored (uncompressed) via `zipFolder`.
- No borders or shadows in the app UI; text contrast ≥ 4.5:1 in both themes for any highlight or tint, measured.
- Nothing freezes the page; nothing holds a whole file in memory: saving pipes `response.body` into a file stream.
- An album is ≥ 2 consecutive photo/video messages (`previewKind` `image` or `video`, not a folder) from the same sender, each ≤ 60 s after the previous; only the first may carry a reply quote; a day change ends an album.
- The save popup's choices (`files` | `folder`, zip on/off) are remembered per device in localStorage; the chosen directory handle in IndexedDB where the browser supports handles.
- Choosing a location only where `"showDirectoryPicker" in window` (in practice the host's own app window). Elsewhere: zip preselected, Location row hidden, wording says "Files" on iPhone, "Downloads" elsewhere.
- A name already present gets ` (2)`, ` (3)`… before the extension; never overwrite.
- Folder name: `<sender> · <d Mon yyyy>` when all items share sender and day, else `LANDrop · <d Mon yyyy of the newest>`.
- Live (streamed) files are included while their sender is online; unavailable items (`!isAvailable`) are left out and counted in the popup.
- The host's own window gets `cache-control: no-store` on the zip, like other attachments.
- Commits: no Claude attribution lines (owner rule). Never push without the owner's yes.

## Review Focus

- An album with one item still uploading, failed, or whose live sender went offline: the tile shows that state, and Download all leaves it out and says "1 isn't available yet" → Task 5 test `pickSavable`.
- Two phones sending `IMG_0001.jpg`: saved side by side as `IMG_0001.jpg` and `IMG_0001 (2).jpg`, in a folder and in a zip → Task 1 test, Task 5 test `uniqueName`.
- A live file whose sender disconnects half-way through a zip: the download fails (aborted), never ends as a short zip that looks complete → Task 1 test.
- An album cut by the 60-message page edge: the drawn part still shows as an album (or a single bubble if one item), and merges when the older page loads → Task 2 test.
- Selecting more than 300 items for one zip: the popup says to pick fewer instead of sending a URL the server rejects → Task 5 test.

---

### Task 0: Branches (needs the owner's go-ahead to commit)

The five memory fixes are uncommitted on `main`, and this work changes the same chat files. `main` must stay at the measuring commit until that release is pushed.

- [ ] **Step 1:** `git switch -c perf-fixes` and commit the seven changed files there (subject in the repo's style, e.g. "Lighter on memory and CPU: …"). `main` is untouched.
- [ ] **Step 2:** `git switch -c media-albums` from `perf-fixes`. All tasks below commit here.

---

### Task 1: Server zip of chosen messages

**Files:**
- Modify: `packages/protocol/src/index.ts` (`routes`)
- Modify: `apps/lan-server/src/app.ts` (new GET route next to `routes.attachment`)
- Test: `apps/lan-server/test/server.test.ts` (new `describe("zip of chosen files")`)

**Interfaces:**
- Produces: `routes.zip` = `` `${API_PREFIX}/zip` ``. `GET routes.zip?ids=<id>,<id>…&name=<folder>&token=<token>` → `200 application/zip`, `content-disposition: attachment; filename="<name or LANDrop>.zip"`, exact `content-length`. Errors: `400` no ids or more than `MAX_ZIP_ITEMS = 300` (exported from protocol); `404` any id the session can't see; `409`/`410` any id not available (from `store.availableAttachment`).

- [ ] **Step 1: Write the failing tests**

```ts
it("zips the chosen files byte for byte, inside the named folder, with duplicate names kept apart", async () => {
  const phone = await join_("Phone");
  const a = randomBytes(3000), b = randomBytes(5000);
  const m1 = await attach(phone, a, "IMG_0001.jpg", "image/jpeg"); await upload(phone, m1.id, a); await api(phone, "POST", routes.attachmentChecksum(m1.id), { sha256: sha256(a) });
  const m2 = await attach(phone, b, "IMG_0001.jpg", "image/jpeg"); await upload(phone, m2.id, b); await api(phone, "POST", routes.attachmentChecksum(m2.id), { sha256: sha256(b) });
  const res = await fetch(`${base}${routes.zip}?ids=${m1.id},${m2.id}&name=${encodeURIComponent("Sam · 4 Dec 2026")}&token=${phone.token}`);
  expect(res.status).toBe(200);
  const zip = Buffer.from(await res.arrayBuffer());
  expect(Number(res.headers.get("content-length"))).toBe(zip.length);
  // Unzip with the system `unzip -Z1` / extract into a temp dir (as the folder-zip tests do) and compare:
  expect(entries).toEqual(["Sam · 4 Dec 2026/IMG_0001.jpg", "Sam · 4 Dec 2026/IMG_0001 (2).jpg"]);
  expect(extracted["Sam · 4 Dec 2026/IMG_0001.jpg"].equals(a)).toBe(true);
  expect(extracted["Sam · 4 Dec 2026/IMG_0001 (2).jpg"].equals(b)).toBe(true);
});
it("refuses a file the device can't see instead of leaving it out silently", …) // private-chat file from trio() → 404
it("refuses more than 300 files in one zip", …) // 301 ids → 400
it("includes a live file while its sender is online", …) // goLive + serveLive, bytes equal liveBytes(0, size-1)
it("fails the download, never a short zip, when a live sender disconnects part-way", …) // sender closes socket mid-stream → fetch body read rejects
it("tells this computer's own window not to keep a copy", …) // isHost → cache-control no-store
```

Follow the existing folder-zip tests in this file for how zips are unpacked and for `goLive`/`serveLive`.

- [ ] **Step 2:** Run `npx vitest run -t "zip of chosen files"` in `apps/lan-server`. Expected: FAIL (`routes.zip` undefined).
- [ ] **Step 3: Implement the route.** Parse `ids` (split on `,`, dedupe, 1…`MAX_ZIP_ITEMS`), `authenticate(request, true)`, `store.availableAttachment(id, device.id)` for each (throws the right status). Build `FolderFile[]` with `path = name ? \`${name}/${unique}\` : unique` where `unique` adds ` (n)` before the extension for repeats. Call `zipFolder(files, async () => concat())` where `concat` is an async generator yielding `readBytes(id, attachment, 0, attachment.size - 1)` for each in order (zero-size files yield nothing). Headers as in Interfaces plus `x-content-type-options: nosniff` and `cache-control: no-store` for the host (`isHost`).
- [ ] **Step 4:** Run the new tests, then the whole suite: `npx vitest run`. Expected: all pass (167 + 6).
- [ ] **Step 5: Commit** — `git add packages/protocol/src/index.ts apps/lan-server/src/app.ts apps/lan-server/test/server.test.ts && git commit -m "Zip several shared files at once, at full quality, inside a named folder"`

---

### Task 2: Grouping messages into albums

**Files:**
- Create: `apps/web/app/albums.ts`
- Create: `apps/web/app/albums.test.ts`
- Modify: `apps/web/package.json` (add `"test": "vitest run"`; vitest is already in the root `node_modules`)

**Interfaces:**
- Produces:
  - `export const ALBUM_GAP_MS = 60_000;`
  - `export function isAlbumMedia(m: Message): boolean` — has attachment, not a folder, `previewKind` is `image` or `video`.
  - `export type ChatItem = { kind: "message"; message: Message; index: number } | { kind: "album"; messages: Message[]; index: number };` — `index` is the position of the (first) message in the list passed in.
  - `export function groupAlbums(messages: Message[]): ChatItem[]`

- [ ] **Step 1: Write the failing tests** (`albums.test.ts`), with a `media(sender, at, opts?)` helper building `Message`s:

```ts
it("groups photos and videos sent one after another by the same person", () => expect(kinds(groupAlbums([p("a", 0), v("a", 5_000), p("a", 9_000)]))).toEqual([["album", 3]]));
it("leaves a single photo as its own bubble", () => expect(kinds(groupAlbums([p("a", 0)]))).toEqual([["message"]]));
it("starts a new album after more than 60 seconds", () => expect(kinds(groupAlbums([p("a", 0), p("a", 60_001), p("a", 61_000)]))).toEqual([["message"], ["album", 2]]));
it("doesn't mix senders", …)                         // a,a,b,b → album 2, album 2
it("ends an album at a text, a file or a folder", …)  // p,p,text,p,p → album, message, album
it("lets only the first carry a reply quote", …)      // p(reply),p → [album 2]; p,p,p(reply),p → [album 2, album 2] (a reply starts a new album)
it("ends an album at a new day", …)                   // 23:59:30 and 00:00:10 → two messages
it("groups what is drawn when an album is cut by the page edge", …) // groupAlbums(list.slice(1)) of a 3-album → album of 2
```

- [ ] **Step 2:** `npm test --workspace @landrop/web`. Expected: FAIL (module not found).
- [ ] **Step 3: Implement** `groupAlbums` as one pass; "new day" uses the same `toDateString()` comparison `chat-view.tsx` uses for day dividers.
- [ ] **Step 4:** `npm test --workspace @landrop/web` → PASS; `npx tsc --noEmit` and `npx eslint app/albums.ts app/albums.test.ts` in `apps/web` → clean.
- [ ] **Step 5: Commit** — "Group photos and videos sent together into albums"

---

### Task 3: The album bubble in the chat

**Files:**
- Create: `apps/web/app/album.tsx` (tiles; the album view comes in Task 4)
- Modify: `apps/web/app/bubble.tsx` (optional `album` prop; export `UploadRing` and `Meta` for the tiles)
- Modify: `apps/web/app/chat-view.tsx` (render `groupAlbums(messages.slice(first))` with a memoized `AlbumRow` beside `MessageRow`)

**Interfaces:**
- Consumes: `groupAlbums`, `ChatItem` (Task 2). Download all calls today's `savePicked` until Task 5 swaps in `SaveSheet`.
- Produces:
  - `Bubble` prop `album?: { messages: Message[]; tiles: AlbumTileData[]; onOpen: (id: string) => void }` — when present, `message` is the album's first message (its reply quote and sender name show), time and ticks are the last message's (`receipt` passed for the last), and the body is `<AlbumTiles>` instead of single media. Swipe-to-reply replies to the first message.
  - `export interface AlbumTileData { message: Message; src: string; kind: "image" | "video"; progress?: Progress }` and `export function AlbumTiles(props: { tiles: AlbumTileData[]; onOpen: (id: string) => void }): JSX.Element` in `album.tsx`. Layout: 2 → side by side; 3 → one large left, two stacked right; ≥4 → 2×2, the 4th shows `+N` (N = count − 3) over it. Each tile shows play icon (video), `UploadRing` while uploading, the live/offline/failed marks a single photo bubble shows.
  - `ChatView` prop `onOpenAlbum: (ids: string[], startId: string) => void`.
  - In select mode, an album row has one checkbox; toggling calls `selection.onToggleMany(messages)` (new, on the `selection` prop) which selects all if any is unselected, else clears all.
  - Long-press on an album: `onLongPressAlbum(messages)` → in `landrop.tsx`, open `MessageSheet` for the first message with album actions: **Download all** (save popup with all items), **Forward all**, **Delete** (own items, asks first), **Select** (chat select mode with all its ids), **Reply** (to the first). Info and Pin are hidden here (per item, in the album view). `MessageSheet` gains an optional `album?: Message[]` prop that switches its labels and handlers to these.

- [ ] **Step 1:** Implement `AlbumTiles`, the `Bubble` `album` prop, `AlbumRow` (memo, handlers through the existing `rowActions` pattern), and the select/long-press wiring.
- [ ] **Step 2: Verify in the browser** (dev app on a scratch data folder, `LANDROP_DATA_DIR`): send 1, 2, 3, 5 photos and 2 videos from a guest; check the four layouts, `+2` on five, ticks/time from the last, reply quote on the first, an uploading tile's ring, tapping a tile calls `onOpenAlbum` with that id. Long-press selects the whole album; the chat select checkbox toggles all.
- [ ] **Step 3: Verify typing doesn't redraw albums:** with React DevTools' highlight or a render counter in dev, a typing event redraws no `AlbumRow`.
- [ ] **Step 4:** `npx tsc --noEmit`, `npx eslint app` in `apps/web` → clean. Commit — "Photos and videos sent together show as one album"

---

### Task 4: The album view

**Files:**
- Modify: `apps/web/app/album.tsx` (`AlbumView`)
- Modify: `apps/web/app/landrop.tsx` (state `album?: { ids: string[]; startId: string }`; render `AlbumView`; `MediaViewer` gains an optional `ids` filter)
- Modify: `apps/web/app/media-viewer.tsx` only if needed to accept a subset (it already takes `items`)

**Interfaces:**
- Consumes: `AlbumTileData` (Task 3); `SaveSheet` from Task 5 (until Task 5 lands, Download buttons call a stub `onSave`).
- Produces: `export function AlbumView(props: { title: string; subtitle: string; tiles: AlbumTileData[]; startId: string; onOpenItem: (id: string) => void; onItemMenu: (m: Message) => void; onSave: (messages: Message[]) => void; onClose: () => void })`
  - Header: sender, date, count; buttons **Select** and **Download all**. Grid of all tiles, scrolled so `startId` is in view.
  - Select mode: tapping ticks; bar shows **Select all** / **Download N**; Escape or Cancel leaves it.
  - Outside select mode, tapping a tile → `onOpenItem(id)` (landrop opens `MediaViewer` with only the album's items, starting there; its Save saves that one original). Long-press a tile → `onItemMenu(m)` → the existing `MessageSheet` for that one message (reply, forward, pin, info, delete).

- [ ] **Step 1:** Implement `AlbumView` and the landrop wiring; Escape closes the viewer first, then the album view.
- [ ] **Step 2: Verify in the browser:** open an album of 5; Select 2 → "Download 2"; Select all; open item 3 → viewer pages only through the album; long-press a tile → its own menu; Pin and Info work from there. Measure contrast of the selected-tile tint and the bar text in light and dark (≥ 4.5:1).
- [ ] **Step 3:** typecheck + lint clean. Commit — "Look through an album and pick from it"

---

### Task 5: The save popup and saving

**Files:**
- Create: `apps/web/app/save-media.tsx`
- Create: `apps/web/app/save-media.test.ts`
- Modify: `apps/web/app/landrop.tsx` (`savePicked` opens the popup; `AlbumView.onSave` opens it; pass `urls`/zip URL builder)

**Interfaces:**
- Consumes: `routes.zip`, `MAX_ZIP_ITEMS` (Task 1).
- Produces (pure, tested):
  - `export function uniqueName(name: string, taken: Set<string>): string` — `"a.jpg"` → `"a (2).jpg"` → `"a (3).jpg"`; no extension → `"a (2)"`; case-insensitive (`taken` holds lowercased names).
  - `export function folderNameFor(messages: Message[], nameOf: (id: string | undefined, fallback: string) => string): string` — per Global Constraints.
  - `export function pickSavable(messages: Message[]): { savable: Message[]; unavailable: number }` — `isAvailable(attachment)`; messages without attachments are dropped without counting.
  - `export type SaveChoice = { layout: "files" | "folder"; zip: boolean }`; `export function loadChoice(canPick: boolean): SaveChoice` / `saveChoice(c: SaveChoice)` — key `landrop.save`; default `{ layout: "files", zip: !canPick }`.
  - `export function zipTooBig(count: number): boolean` — `count > MAX_ZIP_ITEMS`.
- Produces (UI): `export function SaveSheet(props: { messages: Message[]; nameOf; downloadUrl: (id: string) => string; zipUrl: (ids: string[], name?: string) => string; onClose: () => void })`
  - Shows "Save N files · <total size>" (or "N photos and videos" when all are), the two layout radios, the zip checkbox, Location (only when `"showDirectoryPicker" in window`; "Change…" calls `showDirectoryPicker({ mode: "readwrite" })`, handle kept in IndexedDB `landrop`/`handles`/`saveDir`; if `queryPermission` isn't `granted`, `requestPermission` on Save), "N aren't available yet" when `unavailable > 0`, and "Pick 300 or fewer to zip" disabling Save when zip is on and `zipTooBig`.
  - Save, location available, no zip: create the folder (`getDirectoryHandle(name, { create: true })`) in folder mode; for each file `getFileHandle(uniqueName(...), { create: true })` → `createWritable()` → `(await fetch(downloadUrl(id))).body.pipeTo(writable)`. Names already in the directory are read first (`for await (const name of dir.keys())`) into `taken`.
  - Save, location available, zip: `showSaveFilePicker({ suggestedName: "<name>.zip" })` → pipe `fetch(zipUrl(...))`.
  - Save, no location: zip → anchor download of `zipUrl(...)`; files → anchor downloads 500 ms apart (today's `savePicked` behaviour; on the Android app each goes to the download manager).
  - Progress bar (bytes written / total) and Cancel (an `AbortController` passed to every `fetch`/`pipeTo`). A failure names the item and keeps what's saved.

- [ ] **Step 1: Write the failing tests** for the pure functions:

```ts
expect(uniqueName("IMG_0001.jpg", new Set(["img_0001.jpg"]))).toBe("IMG_0001 (2).jpg");
expect(uniqueName("IMG_0001.jpg", new Set(["img_0001.jpg", "img_0001 (2).jpg"]))).toBe("IMG_0001 (3).jpg");
expect(uniqueName("README", new Set(["readme"]))).toBe("README (2)");
expect(folderNameFor([photo("sam", day1), photo("sam", day1)], nameOf)).toBe("Sam · 4 Dec 2026");
expect(folderNameFor([photo("sam", day1), photo("ali", day2)], nameOf)).toBe("LANDrop · 5 Dec 2026");
expect(pickSavable([ready, uploading, offlineLive, failed, text])).toEqual({ savable: [ready], unavailable: 3 });
expect(loadChoice(false)).toEqual({ layout: "files", zip: true });   // nothing saved yet, can't pick
expect(loadChoice(true)).toEqual({ layout: "files", zip: false });
expect(zipTooBig(300)).toBe(false); expect(zipTooBig(301)).toBe(true);
```

- [ ] **Step 2:** `npm test --workspace @landrop/web` → FAIL. **Step 3:** implement. **Step 4:** → PASS.
- [ ] **Step 5: Implement `SaveSheet`** and the landrop wiring (selection's Download and the album's Download all / Download N open it).
- [ ] **Step 6: Verify in the host's own window** (dev app, `showDirectoryPicker` present): save 5 as files into a chosen folder → 5 files byte-identical to the originals (`shasum` vs the server's `files/`); again → names get ` (2)`; folder mode → folder `<sender> · <date>`; zip → one `.zip` that `unzip -t` passes, contents identical; restart the app → last choice and folder remembered. Watch memory with a 300 MB video in the set: the window's footprint must not grow by the file's size.
- [ ] **Step 7: Verify as a guest browser** (browser pane on the host's LAN address, no `showDirectoryPicker`): Location row hidden, zip preselected, Save downloads one zip; files mode downloads them one by one.
- [ ] **Step 8:** typecheck + lint + tests clean. Commit — "Save several files at once: as files, in a folder or as a zip, where you choose"

---

### Task 6: Release note and final check

**Files:**
- Modify: `apps/web/app/whats-new.ts` (entry for the version after the measuring release and the memory fixes; the owner confirms the number at release time)

- [ ] **Step 1:** Add a `whats-new.ts` feature: title "Albums, and saving many at once"; description of grouping and the save popup; `tryIt`: "Send a few photos together, then tap the album and press Download all."
- [ ] **Step 2:** Full checks: `npx vitest run` (lan-server), `npm test --workspace @landrop/web`, `npx tsc --noEmit` + `npx eslint app` (web), `npx tsc -p .` (desktop), `npm run build --workspace @landrop/web`.
- [ ] **Step 3:** Commit — "What's new: albums and saving many at once". Do not push; the owner decides release order (measuring → memory fixes → albums).
