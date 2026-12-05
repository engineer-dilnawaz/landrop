import { describe, expect, it } from "vitest";
import { commit, digits, newIdentity, nonce, sign, verify } from "../src/pair-crypto.js";

const a = newIdentity();
const b = newIdentity();

describe("pairing codes", () => {
  it("are the same 6 digits on both screens", () => {
    const [na, nb] = [nonce(), nonce()];
    const code = digits(a.publicKey, b.publicKey, na, nb);
    expect(code).toMatch(/^[0-9]{6}$/);
    expect(digits(a.publicKey, b.publicKey, na, nb)).toBe(code);
  });

  // The whole point of comparing codes: a device in the middle pairs with each side under its own key, so each
  // side computes from a different key pair and the two screens disagree.
  it("differ when someone in the middle swapped a key", () => {
    let same = 0;
    for (let i = 0; i < 50; i++) {
      const m = newIdentity();
      const [na, nb, nm1, nm2] = [nonce(), nonce(), nonce(), nonce()];
      if (digits(a.publicKey, m.publicKey, na, nm1) === digits(m.publicKey, b.publicKey, nm2, nb)) same++;
    }
    expect(same).toBe(0);
  });

  // The asked side commits before seeing the asker's value; revealing a different value must be caught.
  it("catch a reveal that doesn't match its commitment", () => {
    const n = nonce();
    expect(commit(b.publicKey, n)).toBe(commit(b.publicKey, n));
    expect(commit(b.publicKey, nonce())).not.toBe(commit(b.publicKey, n));
    expect(commit(b.publicKey, n)).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(nonce()).toMatch(/^[A-Za-z0-9_-]{22}$/);
  });
});

describe("signed requests between paired devices", () => {
  const request = { method: "POST", path: "/api/v1/peer/events", body: '{"type":"read"}', at: 1_764_900_000_000, nonce: "n1" };
  const signature = sign(a.privateKey, request);

  it("check out for the request that was signed", () => {
    expect(verify(a.publicKey, request, signature)).toBe(true);
  });

  it("fail for any other request or signer", () => {
    expect(verify(b.publicKey, request, signature)).toBe(false);
    for (const change of [{ method: "GET" }, { path: "/api/v1/peer/files/x" }, { body: "{}" }, { at: request.at + 1 }, { nonce: "n2" }]) {
      expect(verify(a.publicKey, { ...request, ...change }, signature)).toBe(false);
    }
    expect(verify(a.publicKey, request, "not-a-signature")).toBe(false);
  });
});
