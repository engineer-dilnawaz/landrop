import { describe, expect, it } from "vitest";
import { codeDigits, pairFailedText, triesLeftText } from "./pair-code";

describe("typing the pairing code", () => {
  // The code is exactly what the other screen shows: anything else typed or pasted is dropped, not a wrong try.
  it("keeps digits only, at most 6, whatever is typed or pasted", () => {
    expect(codeDigits("12 34-56")).toBe("123456");
    expect(codeDigits("1234567")).toBe("123456");
    expect(codeDigits("abc")).toBe("");
    expect(codeDigits("０１２")).toBe("");
  });

  it("says how many tries are left after a wrong code", () => {
    expect(triesLeftText(2)).toBe("That code doesn't match. 2 tries left.");
    expect(triesLeftText(1)).toBe("That code doesn't match. 1 try left.");
  });
});

describe("when pairing stops", () => {
  it("says why, naming the other laptop", () => {
    expect(pairFailedText("declined", "John's MacBook")).toBe("John's MacBook declined");
    expect(pairFailedText("mismatch", "John's MacBook")).toBe("The codes didn't match, so nothing was paired");
    expect(pairFailedText("tries", "John's MacBook")).toBe("Too many wrong codes, so pairing stopped");
    expect(pairFailedText("outdated", "John's MacBook")).toBe("John's MacBook needs the latest LANDrop. Update it there, then try again.");
    // Also when it goes away mid-way: the person typing the code needs to know why the box vanished.
    expect(pairFailedText("unreachable", "John's MacBook")).toBe("Lost John's MacBook: it went offline or left this Wi-Fi, so pairing stopped.");
    expect(pairFailedText("cancelled", "John's MacBook")).toBe("Pairing with John's MacBook was cancelled");
  });
});
