# Media albums and "download all"

Date: 2026-12-04
Status: approved by the owner 2026-12-04
Scope: `apps/web` (the chat app) and one new route in `apps/lan-server`. No change to what devices send each other.

## Why

Sending several photos or videos today makes one bubble per file, so ten photos flood the chat. Saving them is
also painful: selecting several and pressing download starts one browser download per file, half a second apart;
browsers often block the repeats and iPhones ask for each one. The owner wants it to work like WhatsApp: one album
bubble, an album view to look through and pick from, and one action to save them all, at full quality, where the
user chooses.

## Goals

1. Photos and videos sent one after another by the same person show as **one album bubble** with a tiled preview.
2. Tapping the album opens an **album view**: a grid of all its items, from which any item opens full screen in the
   existing viewer, and items can be **selected**.
3. **Download all** (in the album view and on the album's long-press menu) and **Download selected** open a
   **save popup**:
   - save **as separate files** or **in one folder** (named after the sender and date, e.g. `Sam · 4 Dec 2026`);
   - **as a zip** checkbox, independent of the two above (a zip of loose files, or a zip holding the folder);
   - **choose where to save**, where the browser allows it (in practice the host's own app window, see Constraints);
   - the choices are **remembered on that device** for next time.
4. **No quality loss, ever:** every save uses the original bytes the sender shared (the attachment route), never a
   preview, and zips are "stored" (uncompressed), so a zipped file is byte-for-byte the original.

## Non-goals

- Changing the protocol or what a message is: an album is a way of *showing* consecutive messages, not a new kind of
  message. Old chats, old phones and joined computers keep working unchanged.
- Captions on albums, reordering, or adding to an album after it's sent.
- Grouping files that aren't photos or videos (PDFs, documents, folders, voice notes stay as their own bubbles).
- The quick filters for marking messages (mark all, photos, videos): next item on the list, built separately.

## Anti-goals (failure even if it "works")

- Any loss of quality: a resized, re-encoded or preview copy saved instead of the original.
- A big video passing through the browser's memory or the server's memory whole (see the memory work of
  2026-12-04: no page freezes, no memory spikes). Saving streams to disk.
- Losing anything a single photo bubble can do today: reply, forward, delete, pin, info, live (streamed) files,
  upload progress, offline/failed states, read ticks, the full-screen viewer.
- A popup that blocks a quick save: one press on Save must do the remembered thing.

## Constraints

- Choosing a save location uses the browser's File System Access API (`showDirectoryPicker`, `showSaveFilePicker`),
  and the phone Share sheet uses `navigator.share({ files })`. **Both need a secure context** (https or localhost).
  LANDrop is served over plain http on LAN addresses and `.local` names, so in practice only the host's own app
  window (which loads `localhost`) has them. Guest computers' browsers, a joined computer's app window, and iPhone
  Safari have neither. LANDrop's Android app saves through the phone's own download manager
  (`android/.../MainActivity.java`), which already streams each file. (Found by the builder check.)
- UI rules for this app: no borders or shadows (flat UI); any highlight or tint keeps text contrast ≥ 4.5:1 in both
  themes, measured; nothing may freeze the page (big lists are sliced, heavy work off the main thread).
- The chat now draws only the newest 60 messages and pages older ones in (uncommitted memory work, to be released
  after the measuring release); grouping must work on what's drawn and not undo that.
- Message rows are memoized (`MessageRow` in `chat-view.tsx`); an album must be memoized the same way so typing
  doesn't redraw it.

## Approaches

**Building the zip** (owner picked 1):
1. **The server streams it.** A new route takes a list of message ids and streams a stored zip of their originals,
   reusing `zipFolder` in `apps/lan-server/src/zip.ts` (already used for shared folders: starts at once, exact
   length known, constant memory). Cost: one route.
2. The browser builds it. No server change, but large videos would pass through browser memory. Rejected (anti-goal).

**Grouping** (proposed by Claude, accepted with the overall approach): at display time, from consecutive messages,
rather than an album id in the protocol. An id would be exact, but needs a protocol change, and wouldn't group
history or messages from older devices. WhatsApp itself groups consecutive media this way.

**Where the location can't be chosen** (the builder check found the Share sheet and pickers need a secure page; the
owner then chose "one zip download" over making LANDrop https first):
- Everywhere except the host's own app window, the popup **defaults to one zip** and says where it goes (Files on
  iPhone, Downloads elsewhere). A zip in "one folder" mode holds that folder.
- Separate files remain a choice there: browser downloads one after another (Safari asks for each), or on the
  Android app, each through the phone's download manager.
- The Share sheet ("Save to Photos") is **not** used: it isn't available over http. It returns with https (roadmap).

## The design

### Which messages form an album

Consecutive messages in a chat form one album when all of these hold (Claude's call, to be checked in use):
- each is a photo or video (`previewKind` is `image` or `video`), not a folder;
- same sender;
- each sent within 60 seconds of the one before;
- none has a reply quote, except the first may (the reply then belongs to the album);
- at least 2 of them. A single photo keeps today's bubble.

The album shows where its first message would, with the last message's time and ticks. A day divider or unread
marker between two messages ends an album.

### Album bubble

- Tiles: 2 items side by side; 3 as one large and two small; 4 or more as a 2×2 grid, the fourth tile showing
  `+N` over it when there are more than 4.
- Each tile shows what a single photo bubble shows today for its item: preview, play icon on videos, upload
  progress, live/stream mark, offline or failed state.
- Tapping a tile opens the album view scrolled to that item (Claude's call: WhatsApp opens the grid, not the
  photo). Long-press opens the album's menu: Download all, Forward all, Delete (own items; asks first, like today),
  Select, Reply (replies to the first item). Info and Pin act on single items, from the album view.

### Album view

A full-screen sheet: header with sender, date and count; a grid of all items in order; **Select** and **Download all**
at the top. In select mode, tapping tiles ticks them and the bar shows **Download N**; a "Select all" toggle is
there too. Tapping a tile outside select mode opens the existing `MediaViewer` limited to the album's items, with
its Save button saving that one original. Long-press on a tile gives that item's own menu (reply, forward, pin,
info, delete), the same as a single bubble today.

### Albums in the chat's existing select mode

(Builder check; Claude's call.) The chat already has a select mode (Copy, Forward, Delete, Download). In it, an album
row has one checkbox: ticking it selects **all** its items, and the counts include each item. Picking single items
inside an album is done in the album view's own select mode. The chat select mode's Download opens the same save
popup, which is therefore **general, not album-only**: its header reads "Save N files" (or "N photos and videos" when
they all are), and the folder name is the sender and date when all items share them, else `LANDrop · <date of the
newest>`. Documents and PDFs in such a selection are saved alongside, the same way.

### Save popup

Opened by Download all, Download N, and the album menu's Download all. Shows the count and total size, then:

```
Save 10 photos and videos · 412 MB
  ○ As separate files
  ● In one folder        "Sam · 4 Dec 2026"
  ☐ As a zip
  Location: Downloads ▸ [Change…]          (only where it can be chosen)
                              [Cancel]  [Save]
```

- Remembered per device (localStorage): files/folder, zip on or off, and the last chosen location where the browser
  can keep a handle to it (Chromium keeps directory handles in IndexedDB; ask again if permission lapsed).
- Items that can't be saved now (still uploading, sender offline for a live file, failed) are left out, and the popup
  says so ("2 aren't available yet").
- Where the location can't be chosen, the Location row is hidden, zip is preselected (unless the user changed it
  there before), and the wording says where things go ("Saved to Files" on iPhone, "Saved to Downloads").

### Saving

- **Location chosen, not zipped:** for each item, fetch the attachment route and pipe the response body into a
  `FileSystemWritableFileStream` (`response.body.pipeTo(writable)`): streamed to disk, never whole in memory. In
  folder mode, first create the folder in the chosen location. A name already there gets ` (2)` added, never
  overwritten.
- **Zip:** one GET to the new server route, saved via `showSaveFilePicker` + piping where available, else as a
  normal download.
- **Elsewhere, separate files:** browser downloads one after another (the existing `savePicked` approach); on the
  Android app each goes to the download manager.
- Progress: a small bar in the popup (bytes saved of total); Cancel stops it. A failure names the item and keeps
  what was saved.

### Server: zip of chosen messages

- `GET /api/v1/messages/zip?ids=<id>,<id>…&name=<folder name>&token=…` (exact shape left to the builder; GET so it
  works as a plain download link).
- Checks the session can read every id (same rule as the attachment route); refuses any it can't, rather than
  skipping silently. Live (streamed) files are **included while their sender is online**: their size is known, and
  their bytes come through `readBytes` exactly as a live shared folder's zip does today (`sendFolderZip`). Items not
  available now (sender offline, still uploading, failed) are left out by the popup before it asks, so the route
  refuses them only if asked anyway. (Builder check; Claude's call.)
- With `name`, entries go inside that folder; without, at the zip's root. Duplicate names inside get ` (2)`.
- Original bytes, stored zip, via `zipFolder` (or a sibling that takes several files), `content-length` set.
- The host's own window gets `cache-control: no-store` like other attachments.

### Where the code goes

- `apps/web/app/chat-view.tsx`: grouping consecutive messages into albums while rendering the drawn page; a memoized
  `AlbumRow` beside `MessageRow`.
- New `apps/web/app/album.tsx`: the album bubble tiles and the album view.
- New `apps/web/app/save-media.tsx`: the save popup and the saving code.
- `apps/web/app/landrop.tsx`: wiring (opening the album view, menus, the existing selection's Download using the new
  popup instead of one link per file).
- `apps/lan-server/src/app.ts` and `zip.ts`: the zip route. `packages/protocol`: the route's path.

## Left to the builder

- Exact tile sizes, spacing, and how the album view animates in, following the existing WhatsApp-style look.
- The zip route's exact URL and parameter shape.
- How grouping is computed so it stays cheap while typing (memoize on the drawn messages).
- Tests: the server route (permissions, live files refused, names, byte-identical contents) in
  `apps/lan-server/test/server.test.ts`; grouping rules as a pure function with its own tests if the web app gains a
  test setup, otherwise checked in the browser.
