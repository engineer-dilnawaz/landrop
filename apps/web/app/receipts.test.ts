import type { KnownDevice, Message } from "@landrop/protocol";
import { describe, expect, it } from "vitest";
import { receiptOf } from "./receipts";

const phone: KnownDevice = { id: "0781867dcca69331ca8d27c9ffb8f5fc", name: "Phone", lastSeen: 0, paired: true };
const sent: Message = { id: "m1", chatId: `pair:${phone.id}`, senderId: "a".repeat(32), senderName: "Laptop", createdAt: 1000, text: "Hi" };
const ctx = (read: number) => ({ devices: { [phone.id]: phone }, isOnline: () => false, groups: {}, reads: { [sent.chatId]: { [phone.id]: read } } });

// The paired device says how far it has read; until now a paired chat found nobody to ask and stayed on one grey tick.
describe("ticks in a paired chat", () => {
  it("turn blue once the paired device has read the message", () => {
    expect(receiptOf(sent, ctx(1000))).toBe("read");
  });

  it("stay grey while it hasn't", () => {
    expect(receiptOf(sent, ctx(999))).toBe("sent");
  });
});
