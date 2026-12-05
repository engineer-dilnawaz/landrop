import { describe, expect, it } from "vitest";
import { bonjourDiscovery, fakeDiscovery, type Seen } from "../src/discovery.js";

const until = async (check: () => boolean, ms = 4000) => {
  const end = Date.now() + ms;
  while (!check() && Date.now() < end) await new Promise((r) => setTimeout(r, 25));
  return check();
};

describe("finding paired devices by announcement", () => {
  // Addresses change with every router restart; what a device announces is how it's found again.
  it("hears other devices announce, again when one comes back on a new port, and never itself", async () => {
    const bus = fakeDiscovery.bus();
    const mine = fakeDiscovery(bus);
    const theirs = fakeDiscovery(bus);
    const heard: Seen[] = [];
    mine.onSeen((d) => heard.push(d));
    mine.announce({ id: "a".repeat(32), name: "Mine", port: 1000, v: 10 });
    theirs.announce({ id: "b".repeat(32), name: "John", port: 2000, v: 10 });
    theirs.announce({ id: "b".repeat(32), name: "John", port: 3000, v: 10 });
    expect(heard.map((d) => [d.id, d.url])).toEqual([
      ["b".repeat(32), "http://127.0.0.1:2000"],
      ["b".repeat(32), "http://127.0.0.1:3000"],
    ]);
    await mine.stop();
    await theirs.stop();
  });

  // Bonjour remembers what's been announced, so a LANDrop opened later still finds the others.
  it("hears devices that announced before it started listening", async () => {
    const bus = fakeDiscovery.bus();
    const theirs = fakeDiscovery(bus);
    theirs.announce({ id: "b".repeat(32), name: "John", port: 2000, v: 10 });
    const mine = fakeDiscovery(bus);
    const heard: Seen[] = [];
    mine.onSeen((d) => heard.push(d));
    expect(heard.map((d) => d.url)).toEqual(["http://127.0.0.1:2000"]);
  });

  it("hears a real Bonjour announcement on this computer", async () => {
    const listener = bonjourDiscovery();
    const speaker = bonjourDiscovery();
    const heard: Seen[] = [];
    listener.onSeen((d) => heard.push(d));
    const id = "c".repeat(32);
    speaker.announce({ id, name: "Test LANDrop", port: 45999, v: 10 });
    const found = await until(() => heard.some((d) => d.id === id));
    await listener.stop();
    await speaker.stop();
    if (!found) console.warn("Bonjour announcement not heard: multicast may be blocked on this machine");
    expect(found).toBe(true);
    expect(heard.find((d) => d.id === id)).toMatchObject({ name: "Test LANDrop", v: 10 });
    expect(heard.find((d) => d.id === id)!.url).toMatch(/^http:\/\/[\d.]+:45999$/);
  });

  // A laptop that crashed sends no goodbye, so Bonjour still lists it after this LANDrop found it gone. Back the
  // same as before, it announced nothing new to Bonjour, and stayed Away here until this LANDrop restarted.
  it("hears a laptop again when it comes back after it was forgotten for not answering", async () => {
    const listener = bonjourDiscovery();
    const before = bonjourDiscovery();
    const heard: Seen[] = [];
    listener.onSeen((d) => heard.push(d));
    const id = "d".repeat(32);
    const info = { id, name: "Crashed LANDrop", port: 45998, v: 10 };
    before.announce(info);
    const found = await until(() => heard.some((d) => d.id === id));
    listener.forget(id);
    const count = heard.length;
    const after = bonjourDiscovery();
    after.announce(info);
    const again = await until(() => heard.slice(count).some((d) => d.id === id && !d.gone));
    await listener.stop();
    await before.stop();
    await after.stop();
    expect(found).toBe(true);
    expect(again).toBe(true);
  });
});
