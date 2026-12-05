import { existsSync } from "node:fs";
import { mkdir, mkdtemp, readdir, readFile, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { cleanStart } from "../src/reset.js";

// Pairing replaced the old per-computer links and history layout; nothing from before can be read safely, so the
// first start of this version begins from nothing, once, and never again.
describe("clean start", () => {
  async function oldInstall() {
    const dir = await mkdtemp(join(tmpdir(), "landrop-reset-"));
    await mkdir(join(dir, "networks", "a-b-c"), { recursive: true });
    await writeFile(join(dir, "networks", "a-b-c", "landrop.db"), "old");
    await writeFile(join(dir, "landrop.db"), "older");
    await mkdir(join(dir, "files"));
    await writeFile(join(dir, "files", "a"), "x");
    const appDir = await mkdtemp(join(tmpdir(), "landrop-userdata-"));
    const settings = join(appDir, "settings.json");
    await writeFile(settings, "{}");
    return { dir, settings };
  }

  it("wipes old history and the app's own files on the first start of this version", async () => {
    const { dir, settings } = await oldInstall();
    expect(await cleanStart(dir, [settings, join(dir, "missing.json")])).toBe(true);
    expect(await readdir(dir)).toEqual(["data-version"]);
    expect(await readFile(join(dir, "data-version"), "utf8")).toBe("2");
    expect(existsSync(settings)).toBe(false);
  });

  it("deletes nothing on later starts", async () => {
    const { dir, settings } = await oldInstall();
    await cleanStart(dir, [settings]);
    await writeFile(join(dir, "contacts.db"), "new");
    expect(await cleanStart(dir, [])).toBe(false);
    expect(await readFile(join(dir, "contacts.db"), "utf8")).toBe("new");
  });

  it("marks a fresh install without reporting a wipe", async () => {
    const dir = join(await mkdtemp(join(tmpdir(), "landrop-fresh-")), "never-made");
    expect(await cleanStart(dir, [])).toBe(false);
    expect(await readFile(join(dir, "data-version"), "utf8")).toBe("2");
  });
});

// The person should know why their old chats are gone, but hear it once, in their own window only.
describe("the reset note", () => {
  it("tells this laptop's own window once, after a start that wiped old data", async () => {
    const { startHost } = await import("../src/host.js");
    const { fakeDiscovery } = await import("../src/discovery.js");
    const { connect } = await import("./peers.js");
    const { createServer } = await import("node:http");
    const dir = await mkdtemp(join(tmpdir(), "landrop-reset-"));
    await writeFile(join(dir, "landrop.db"), "older");
    const port = await new Promise<number>((resolve) => {
      const probe = createServer().listen(0, "127.0.0.1", () => {
        const { port } = probe.address() as { port: number };
        probe.close(() => resolve(port));
      });
    });
    const host = await startHost({ dataDir: dir, port, readNetwork: async () => undefined, discovery: fakeDiscovery(fakeDiscovery.bus()) });
    try {
      const base = `http://127.0.0.1:${port}`;
      const first = await connect(base, "Sayyam's Mac");
      const welcome = await first.waitFor("session:welcome");
      expect(welcome.reset).toBe(true);
      first.close();
      const again = await connect(base, "Sayyam's Mac");
      expect((await again.waitFor("session:welcome")).reset).toBeUndefined();
      again.close();
    } finally {
      await host.close();
    }
  });
});
