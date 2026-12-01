# Join Other LANDrop Computers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A LANDrop host finds the other LANDrop computers on its Wi-Fi and the Devices tab lets you join one with one click.

**Architecture:** The host's existing Wi-Fi scan also asks each found address for `/api/v1/health` on the host's own port; answers mark the device as a LANDrop computer. The web Devices tab shows those in their own group with a Join button that calls `window.open(url)`; the desktop chat window opens such LAN addresses in a new app window instead of the browser.

**Tech Stack:** TypeScript, Fastify (lan-server), Next.js static web app, Electron, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-01-join-other-landrop-computers-design.md`

## Global Constraints

- No borders or shadows in UI; text contrast ≥ 4.5:1 in both themes (measure it).
- No page freezes; the probe for each address gives up after 1000 ms, all addresses probed at once.
- Only `http:` URLs whose origin passes `isAllowedOrigin` (apps/lan-server/src/origin.ts) open inside the app; everything else keeps going to the default browser.
- The in-app window for another computer gets **no preload** (it is a guest page, like a phone).
- Do not commit or push without the user's explicit yes; no Claude attribution in commit messages.

## Review Focus

- A device that answers on 4545 but isn't LANDrop (other web server, `ok` missing) must not be listed as a LANDrop computer → Task 1 test.
- A LANDrop computer that is asleep / port closed must not slow the scan past ~1 s extra → Task 1 timeout test.
- The other computer's name ending in `.local` shows without it → Task 1 test.
- A malicious page can't use `window.open` to get a preload-equipped window or open a public site in-app → Task 3 (only LAN origins, no preload).
- Older LANDrop versions on the other computer still work: only `/api/v1/health` (`ok`, `host`) is relied on, which exists in every released version → Task 1 uses only those fields.

---

### Task 1: Probe found devices for LANDrop (server)

**Files:**
- Modify: `packages/protocol/src/index.ts` (`NetworkDevice`)
- Modify: `apps/lan-server/src/network.ts` (`scanNetwork`, new `probeLanDrop`)
- Modify: `apps/lan-server/src/app.ts:56,102,228-238` (`scanNetwork` option takes the port)
- Test: `apps/lan-server/test/server.test.ts` (new `describe("finding other LANDrop computers")`)

**Interfaces:**
- Produces: `NetworkDevice.landrop?: { name: string; url: string }` (protocol).
- Produces: `probeLanDrop(address: string, port: number, timeoutMs = 1000): Promise<{ name: string; url: string } | undefined>` in network.ts. `url` is `http://${address}:${port}`; `name` is health's `host` with a trailing `.local` removed.
- Produces: `scanNetwork(port: number): Promise<NetworkDevice[]>`; each device gets `landrop` when the probe answers. `AppOptions.scanNetwork` becomes `(port: number) => Promise<NetworkDevice[]>`; the route passes `(app.server.address() as { port: number }).port`.

- [ ] **Step 1: Write the failing tests** (`import { probeLanDrop } from "../src/network.js"`):
  - `"recognises a LANDrop computer by its health answer and names it"`: start a second `buildApp({ dataDir: <fresh mkdtemp> })` on `127.0.0.1:0`; `expect(await probeLanDrop("127.0.0.1", port)).toEqual({ name: hostname().replace(/\.local$/, ""), url: \`http://127.0.0.1:${port}\` })`.
  - `"ignores a web server that isn't LANDrop"`: `node:http` server answering 200 `{"hello":1}` to everything → `toBeUndefined()`.
  - `"gives up quickly on a computer that doesn't answer"`: `node:http` server that never responds; `probeLanDrop("127.0.0.1", port, 200)` resolves `undefined` and the elapsed time is `< 1000`.
  - `"returns undefined when nothing listens"`: probe a port taken from a server that was then closed → `toBeUndefined()`.

- [ ] **Step 2: Run** `npx vitest run -t "finding other LANDrop computers"` in `apps/lan-server` → FAIL (`probeLanDrop` not exported).

- [ ] **Step 3: Implement** `probeLanDrop` with `fetch(url + routes.health, { signal: AbortSignal.timeout(timeoutMs) })`, any error → `undefined`, require `body.ok === true && typeof body.host === "string"`. In `scanNetwork(port)`, run `nameOf` and `probeLanDrop` together per device. Update the `NetworkDevice` type and the `scanNetwork` option/default (`scanNetwork = scanHostNetwork`) and route call.

- [ ] **Step 4: Run** `npx vitest run && npx tsc --noEmit -p .` in `apps/lan-server` → all pass (existing 91 + 4 new).

### Task 2: "Other LANDrop computers" group in the Devices tab (web)

**Files:**
- Modify: `apps/web/app/device-picker.tsx`

**Interfaces:**
- Consumes: `NetworkDevice.landrop` from Task 1.
- Produces: nothing for other tasks; Join calls `window.open(d.landrop.url, "_blank")`.

- [ ] **Step 1: Implement** `LanDropSection({ devices }: { devices: NetworkDevice[] })` rendered between "On LANDrop" and `NetworkSection`, title **"Other LANDrop computers"** with count, hidden when empty; row: name (`landrop.name`), subtitle `address`, a **Join** chip button (`bg-chip-on text-chip-on-ink`, same as "Scan again"). Pass `network?.filter(d => d.landrop)` to it and `network?.filter(d => !d.landrop)` to `NetworkSection`.

- [ ] **Step 2: Verify** `npx tsc --noEmit && npx eslint app/device-picker.tsx` in `apps/web` → clean. In the browser preview with a test server whose scan returns a LANDrop device, the group shows and Join's contrast measures ≥ 4.5:1 in light and dark.

### Task 3: Open other LANDrop computers inside the app (desktop)

**Files:**
- Modify: `apps/lan-server/package.json` (`exports`: add `"./origin": "./src/origin.ts"`)
- Modify: `apps/desktop/src/main.ts:608-612` (chat window open handler)

**Interfaces:**
- Consumes: `isAllowedOrigin(origin: string | undefined): boolean` from `@landrop/lan-server/origin`.

- [ ] **Step 1: Implement** in the open handler: if `new URL(url).protocol === "http:"` and `isAllowedOrigin(new URL(url).origin)`, open a new `BrowserWindow({ width: 1100, height: 760, title: "LANDrop" })` with **no** `webPreferences.preload`, `trackWindow` it, give it the same rule (its own `setWindowOpenHandler` sending non-LAN links to `shell.openExternal`, LAN ones denied), and `loadURL(url)`. Otherwise keep today's behaviour.

- [ ] **Step 2: Verify** `npm run build --workspace @landrop/desktop && npm run typecheck --workspace @landrop/desktop` → clean. Manual check needs two computers on one Wi-Fi (cannot be done on one Mac): from computer A, Devices → Other LANDrop computers → Join opens B's LANDrop in a new window; a public `https://` link still opens in the browser.

### Task 4: Wrap up

- [ ] Run all: `npm run typecheck && npm test` at the repo root → pass.
- [ ] Report to the user what was verified and that the two-computer check is theirs to run; ask before committing.
