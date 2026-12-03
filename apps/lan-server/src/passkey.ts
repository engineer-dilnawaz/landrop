import { createHash, createPublicKey, verify } from "node:crypto";

/**
 * Face ID restore checks. Passkeys only work on an HTTPS website, so the phone makes and uses them on
 * LANDrop's website; this server never trusts the website, only the phone's own signatures, checked here
 * against the public key it kept when the passkey was made. Nothing about the passkey is stored online.
 */
export const PASSKEY_SITE = "https://landdrop.vercel.app";
const RP_ID = new URL(PASSKEY_SITE).hostname;

/** Bit flags in the authenticator data: the user was there (tapped) and verified (Face ID, fingerprint or passcode). */
const USER_PRESENT = 0x01;
const USER_VERIFIED = 0x04;

interface ClientData {
  type: string;
  challenge: string;
  origin: string;
}

function clientDataOf(clientDataJSON: string): ClientData {
  const data = JSON.parse(Buffer.from(clientDataJSON, "base64url").toString("utf8")) as Partial<ClientData>;
  if (typeof data.type !== "string" || typeof data.challenge !== "string" || typeof data.origin !== "string") throw new Error("Unreadable passkey answer");
  return data as ClientData;
}

/** The answer is from LANDrop's website, for this kind of request and this server's challenge. */
function checkClientData(clientDataJSON: string, type: string, challenge: string): void {
  const data = clientDataOf(clientDataJSON);
  if (data.type !== type) throw new Error("Wrong kind of passkey answer");
  if (data.challenge !== challenge) throw new Error("The passkey answered a different request");
  if (data.origin !== PASSKEY_SITE) throw new Error("The passkey answer came from another website");
}

/**
 * A new passkey's public key (SPKI, base64url), once its answer checks out. The phone's own key pair is
 * the guarantee: later answers must be signed with the private half, which never leaves the phone.
 */
export function verifyRegistration(answer: { clientDataJSON: string; publicKey: string }, challenge: string): string {
  checkClientData(answer.clientDataJSON, "webauthn.create", challenge);
  const key = createPublicKey({ key: Buffer.from(answer.publicKey, "base64url"), format: "der", type: "spki" });
  if (key.asymmetricKeyType !== "ec" || key.asymmetricKeyDetails?.namedCurve !== "prime256v1") throw new Error("Unsupported passkey");
  return answer.publicKey;
}

/** Throws unless the phone signed this server's challenge with the passkey's key, after Face ID or similar. */
export function verifyAssertion(
  answer: { clientDataJSON: string; authenticatorData: string; signature: string },
  challenge: string,
  publicKey: string,
): void {
  checkClientData(answer.clientDataJSON, "webauthn.get", challenge);
  const authData = Buffer.from(answer.authenticatorData, "base64url");
  if (authData.length < 37 || !authData.subarray(0, 32).equals(createHash("sha256").update(RP_ID).digest())) throw new Error("The passkey is for another website");
  const flags = authData[32];
  if (!(flags & USER_PRESENT) || !(flags & USER_VERIFIED)) throw new Error("Face ID wasn't confirmed");
  const signed = Buffer.concat([authData, createHash("sha256").update(Buffer.from(answer.clientDataJSON, "base64url")).digest()]);
  const key = createPublicKey({ key: Buffer.from(publicKey, "base64url"), format: "der", type: "spki" });
  if (!verify("sha256", signed, { key, dsaEncoding: "der" }, Buffer.from(answer.signature, "base64url"))) throw new Error("The passkey's signature doesn't match");
}
