import { createHash, createPrivateKey, generateKeyPairSync, type KeyObject } from "node:crypto";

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
