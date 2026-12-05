import { createHash, createPrivateKey, createPublicKey, generateKeyPairSync, randomBytes, sign as signData, verify as verifyData, type KeyObject } from "node:crypto";

/**
 * A device's long-term identity: a P-256 key pair. P-256 because every Android version LANDrop supports has it built
 * in (X25519 and Ed25519 only arrive in Android 13), and Node's crypto has it too.
 */
export interface Identity {
  id: string;
  /** The uncompressed public point, base64url: what other devices pair with and check signatures against. */
  publicKey: string;
  privateKey: KeyObject;
}

/** A device's id: the start of its public key's SHA-256, so nobody can claim an id without its key. */
export function deviceIdOf(publicKey: string): string {
  return createHash("sha256").update(Buffer.from(publicKey, "base64url")).digest("hex").slice(0, 32);
}

const rawPublicKey = (key: KeyObject): string => {
  const { x, y } = key.export({ format: "jwk" });
  return Buffer.concat([Buffer.from([4]), Buffer.from(x!, "base64url"), Buffer.from(y!, "base64url")]).toString("base64url");
};

export function newIdentity(): Identity {
  const { publicKey, privateKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  const raw = rawPublicKey(publicKey);
  return { id: deviceIdOf(raw), publicKey: raw, privateKey };
}

/** The private key as stored (PKCS#8, base64url), and back. */
export const exportPrivateKey = (key: KeyObject): string => key.export({ format: "der", type: "pkcs8" }).toString("base64url");
export function importIdentity(privateKey: string): Identity {
  const key = createPrivateKey({ key: Buffer.from(privateKey, "base64url"), format: "der", type: "pkcs8" });
  const raw = rawPublicKey(key);
  return { id: deviceIdOf(raw), publicKey: raw, privateKey: key };
}

// ---------- Pairing codes ----------

const hash = (...parts: string[]) => {
  const h = createHash("sha256");
  // Lengths go in too, so no two different lists of parts hash alike.
  for (const part of parts) h.update(`${part.length}:${part}`);
  return h.digest();
};

/** A pairing side's random value: 16 bytes, base64url. */
export const nonce = (): string => randomBytes(16).toString("base64url");

/** Binds the asked side to its random value before it sees the asker's. */
export const commit = (publicKey: string, value: string): string => hash("landrop-commit", publicKey, value).toString("base64url");

/**
 * The 6 digits both people check: from both keys and both random values, in asker-then-asked order. A device in
 * the middle pairs with each side under its own key, so the two sides' digits only agree by a one-in-a-million
 * chance, and the commitment stops it from trying values until they do.
 */
export function digits(askerKey: string, askedKey: string, askerNonce: string, askedNonce: string): string {
  return String(hash("landrop-digits", askerKey, askedKey, askerNonce, askedNonce).readUInt32BE(0) % 1_000_000).padStart(6, "0");
}

// ---------- Signed requests ----------

export interface SignedRequest {
  method: string;
  path: string;
  body: string;
  at: number;
  nonce: string;
}

const signedBytes = (r: SignedRequest) => hash("landrop-request", r.method.toUpperCase(), r.path, hash(r.body).toString("hex"), String(r.at), r.nonce);

export function sign(privateKey: KeyObject, request: SignedRequest): string {
  return signData("sha256", signedBytes(request), { key: privateKey, dsaEncoding: "ieee-p1363" }).toString("base64url");
}

export function verify(publicKey: string, request: SignedRequest, signature: string): boolean {
  try {
    const raw = Buffer.from(publicKey, "base64url");
    const key = createPublicKey({
      key: { kty: "EC", crv: "P-256", x: raw.subarray(1, 33).toString("base64url"), y: raw.subarray(33, 65).toString("base64url") },
      format: "jwk",
    });
    return verifyData("sha256", signedBytes(request), { key, dsaEncoding: "ieee-p1363" }, Buffer.from(signature, "base64url"));
  } catch {
    return false;
  }
}

/** The headers that prove a request comes from this device: who, when, a one-time value and the signature. */
export function signedHeaders(identity: Identity, method: string, path: string, body: string): Record<string, string> {
  const at = Date.now();
  const once = nonce();
  return {
    authorization: `Peer ${identity.id}`,
    "x-landrop-at": String(at),
    "x-landrop-nonce": once,
    "x-landrop-sig": sign(identity.privateKey, { method, path, body, at, nonce: once }),
  };
}
