import type { ServerEvent } from "@landrop/protocol";

export type PairFailReason = Extract<ServerEvent, { type: "pair:failed" }>["reason"];

/** What can go in the code box: the digits typed or pasted, up to 6; anything else is dropped. */
export const codeDigits = (input: string): string => input.replace(/[^0-9]/g, "").slice(0, 6);

export const triesLeftText = (n: number): string => `That code doesn't match. ${n} ${n === 1 ? "try" : "tries"} left.`;

/** Why a pairing stopped, for the toast. */
export function pairFailedText(reason: PairFailReason, name: string): string {
  switch (reason) {
    case "declined":
      return `${name} declined`;
    case "mismatch":
      return "The codes didn't match, so nothing was paired";
    case "tries":
      return "Too many wrong codes, so pairing stopped";
    case "expired":
      return "The pairing request ran out of time";
    case "cancelled":
      return `Pairing with ${name} was cancelled`;
    case "outdated":
      return `${name} needs the latest LANDrop. Update it there, then try again.`;
    case "unreachable":
      return `Lost ${name}: it went offline or left this Wi-Fi, so pairing stopped.`;
  }
}
