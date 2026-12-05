import { describe, expect, it } from "vitest";
import type { HistoryLog } from "@landrop/protocol";
import { historySteps } from "./history-log";

const asked: HistoryLog = { requestId: "r", deviceId: "j", role: "asked", wantFiles: true, askedAt: 1 };
const texts = (log: HistoryLog) => historySteps(log, "John").map((s) => s.text);

// The record must say what's still pending as plainly as what happened, so nobody waits on a step that already failed.
describe("a history request's story", () => {
  it("says what it waits for until John answers", () => {
    expect(texts(asked)).toEqual(["You asked John for your chat history (messages and files)", "Waiting for John to allow it"]);
  });

  it("ends at a decline", () => {
    expect(texts({ ...asked, answeredAt: 2, allowed: false })).toEqual(["You asked John for your chat history (messages and files)", "John declined"]);
  });

  it("counts what came back, files included", () => {
    const log = { ...asked, answeredAt: 2, allowed: true, total: 4, files: 1, doneAt: 3, restored: 4, restoredFiles: 1 };
    expect(texts(log)).toEqual([
      "You asked John for your chat history (messages and files)",
      "John allowed it: 4 messages, 1 file among them to send",
      "4 messages and 1 file restored",
    ]);
  });

  it("tells the giver it's their turn, then when it arrived", () => {
    const gave: HistoryLog = { ...asked, role: "gave" };
    expect(texts(gave).at(-1)).toBe("Waiting for you to allow or decline it in Chats");
    expect(texts({ ...gave, answeredAt: 2, allowed: true, total: 2, files: 0, doneAt: 3 }).at(-1)).toBe("It all reached John");
  });
});
