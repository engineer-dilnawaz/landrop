import { randomUUID } from "node:crypto";
import { GROUP_CHAT_ID, routes, type LoungeMessage, type Message } from "@landrop/protocol";
import { afterEach, describe, expect, it } from "vitest";
import { fakeDiscovery } from "../src/discovery.js";
import { laptop, type Laptop } from "./peers.js";

const open: Laptop[] = [];
afterEach(async () => {
  for (const l of open.splice(0)) await l.close().catch(() => {});
});
async function onWifi(bus: ReturnType<typeof fakeDiscovery.bus>, name: string) {
  const l = await laptop(bus, name);
  open.push(l);
  return l;
}
const say = async (from: Laptop, text: string) => {
  const res = await from.window.api("POST", routes.messages, { chatId: GROUP_CHAT_ID, text });
  expect(res.status).toBe(201);
  return (await res.json()) as Message;
};
const until = async (check: () => Promise<boolean>, ms = 4000) => {
  for (const end = Date.now() + ms; Date.now() < end; await new Promise((r) => setTimeout(r, 25))) if (await check()) return;
  throw new Error("Timed out");
};
const kept = async (l: Laptop) => ((await (await fetch(l.base + routes.lounge)).json()) as { messages: LoungeMessage[] }).messages;

// The Wi-Fi Lounge belongs to no one: every LANDrop on the Wi-Fi keeps its own copy of it, so it's there
// whichever laptop is on, and nobody's laptop can take it away from the others.
describe("the Wi-Fi Lounge between LANDrops", () => {
  it("reaches every LANDrop on the Wi-Fi, as said, with who said it", async () => {
    const bus = fakeDiscovery.bus();
    const me = await onWifi(bus, "Sayyam's Mac");
    const john = await onWifi(bus, "John's MacBook");
    const sent = await say(me, "Lunch at one?");
    const arrived = await john.window.waitFor("message:created", (e) => e.message.id === sent.id);
    expect(arrived.message).toMatchObject({ chatId: GROUP_CHAT_ID, senderId: sent.senderId, senderName: "Sayyam's Mac", text: "Lunch at one?" });
  });

  // A laptop that was off missed what was said meanwhile: it catches up as soon as it finds another LANDrop.
  it("catches up a LANDrop that arrives later, without doubling anything", async () => {
    const bus = fakeDiscovery.bus();
    const me = await onWifi(bus, "Sayyam's Mac");
    const john = await onWifi(bus, "John's MacBook");
    const sent = await say(me, "Said before Paul came");
    await john.window.waitFor("message:created", (e) => e.message.id === sent.id);
    const paul = await onWifi(bus, "Paul's laptop");
    // Both laptops are found by him and both had it: he keeps it once.
    await until(async () => (await kept(paul)).some((m) => m.id === sent.id));
    await new Promise((r) => setTimeout(r, 200));
    expect((await kept(paul)).filter((m) => m.id === sent.id)).toHaveLength(1);
  });

  // Anyone on the Wi-Fi can hand a message over, so one claiming to be from a device signed in here is refused.
  it("refuses a message that claims to be from someone on this laptop", async () => {
    const bus = fakeDiscovery.bus();
    const john = await onWifi(bus, "John's MacBook");
    const fake: LoungeMessage = { id: randomUUID(), senderId: john.window.self, senderName: "John's MacBook", createdAt: Date.now(), text: "I owe everyone lunch" };
    const res = await fetch(john.base + routes.lounge, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ messages: [fake] }) });
    expect(res.status).toBe(204);
    expect((await kept(john)).some((m) => m.id === fake.id)).toBe(false);
  });

  // Deleting in the Lounge is only for the one deleting: it's everyone's copy, not theirs to take back.
  it("deletes a Lounge message only for the device that deletes it", async () => {
    const bus = fakeDiscovery.bus();
    const me = await onWifi(bus, "Sayyam's Mac");
    const john = await onWifi(bus, "John's MacBook");
    const sent = await say(me, "Delete me if you like");
    await john.window.waitFor("message:created", (e) => e.message.id === sent.id);
    expect((await john.window.api("DELETE", routes.message(sent.id))).status).toBe(204);
    await john.window.waitFor("message:hidden", (e) => e.messageId === sent.id);
    // Gone from John's chat when it's read again, still on John's laptop for anyone else, and on mine as it was.
    const history = (await (await john.window.api("GET", `${routes.messages}?limit=50`)).json()) as { messages?: Message[] } | Message[];
    const messages = Array.isArray(history) ? history : (history.messages ?? []);
    expect(messages.some((m) => m.id === sent.id)).toBe(false);
    expect((await kept(me)).some((m) => m.id === sent.id)).toBe(true);
    expect(me.window.events.some((e) => e.type === "message:deleted" || e.type === "message:hidden")).toBe(false);
    // Even its sender only deletes their own copy.
    expect((await me.window.api("DELETE", routes.message(sent.id))).status).toBe(204);
    expect((await kept(john)).some((m) => m.id === sent.id)).toBe(true);
  });
});
