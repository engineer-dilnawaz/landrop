import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { PairCommitSchema, PairConfirmSchema, PairRevealSchema, PairStartSchema, PeerEventSchema, isPairChat, pairChatId } from "@landrop/protocol";

// These files are the wire format every LANDrop speaks, the Android app included: if one stops parsing,
// devices already out there stop understanding each other.
const fixture = (name: string): unknown => JSON.parse(readFileSync(join(__dirname, "../../../packages/protocol/fixtures/pairing", `${name}.json`), "utf8"));

describe("the pairing wire format", () => {
  it.each([
    ["pair-start", PairStartSchema],
    ["pair-commit", PairCommitSchema],
    ["pair-reveal", PairRevealSchema],
    ["pair-confirm", PairConfirmSchema],
    ["peer-event-message", PeerEventSchema],
    ["history-batch", PeerEventSchema],
  ] as const)("%s parses", (name, schema) => {
    const parsed = schema.safeParse(fixture(name));
    expect(parsed.error?.issues).toBeUndefined();
  });

  it("leaves the version check to the server, but needs a public key", () => {
    const start = fixture("pair-start") as Record<string, unknown>;
    expect(PairStartSchema.safeParse({ ...start, v: 9 }).success).toBe(true);
    const { publicKey: _, ...withoutKey } = start;
    expect(PairStartSchema.safeParse(withoutKey).success).toBe(false);
  });

  it("names a paired chat after the other device, apart from every other chat", () => {
    expect(pairChatId("fedcba9876543210fedcba9876543210")).toBe("pair:fedcba9876543210fedcba9876543210");
    expect(isPairChat("pair:fedcba9876543210fedcba9876543210")).toBe(true);
    expect(isPairChat("dm:0123456789abcdef0123456789abcdef:fedcba9876543210fedcba9876543210")).toBe(false);
    expect(isPairChat("pair:../x")).toBe(false);
  });
});
