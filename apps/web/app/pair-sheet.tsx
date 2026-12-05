"use client";

import { useState } from "react";
import type { PairMode } from "@landrop/protocol";
import { FILLED_BUTTON, Segmented, Sheet, Spinner, TEXT_BUTTON } from "./ui";

/** A pairing in progress on this laptop, as its window shows it. */
export interface Pairing {
  requestId: string;
  /** The other laptop's name. */
  name: string;
  mode: PairMode;
  /** This laptop asked; otherwise the other one did. */
  asker: boolean;
  digits?: string;
  /** Wrong codes typed so far leave this many tries. */
  triesLeft?: number;
  /** This side said the digits match and waits for the other. */
  confirmed?: boolean;
  /** This side tapped Allow on an incoming request. */
  allowed?: boolean;
}

/** The six digits, large, in two groups of three so they're easy to compare and read out. */
export function Digits({ digits }: { digits: string }) {
  return (
    <p aria-label={`Code ${digits.split("").join(" ")}`} className="my-4 text-center font-mono text-[40px] font-medium tracking-[0.18em] tabular-nums">
      {digits.slice(0, 3)} {digits.slice(3)}
    </p>
  );
}

/**
 * Pairing with another laptop, from this one: how to confirm, then waiting, then the code. Closing it before the end
 * cancels the request on both laptops.
 */
export function PairSheet({
  name,
  pairing,
  onStart,
  onMatch,
  onClose,
}: {
  name: string;
  pairing?: Pairing;
  onStart: (mode: PairMode) => Promise<void>;
  onMatch: (match: boolean) => void;
  onClose: () => void;
}) {
  const [mode, setMode] = useState<PairMode>("compare");
  const [starting, setStarting] = useState(false);
  return (
    <Sheet labelledBy="pair-title" onClose={onClose}>
      <div className="px-6 pb-2 pt-3">
        <h2 id="pair-title" className="text-[20px] font-medium tracking-tight">
          Pair with {name}
        </h2>
        {!pairing ? (
          <>
            <p className="mt-1 text-[14px] text-muted">Paired laptops chat any time, at any address, even after a while apart.</p>
            <p id="pair-mode" className="mt-4 text-[14px] font-medium">
              How do you want to confirm?
            </p>
            <Segmented
              label="pair-mode"
              options={[
                ["compare", "Compare codes"],
                ["type", "Type the code"],
              ]}
              value={mode}
              onChange={setMode}
            />
            <p className="mt-2 text-[13.5px] text-muted">
              {mode === "compare" ? `Both screens show the same 6 digits. Check they match.` : `This screen shows 6 digits. Type them on ${name}.`}
            </p>
          </>
        ) : !pairing.digits ? (
          <p className="mt-4 flex items-center gap-2.5 text-[15px] text-muted">
            <Spinner size={14} /> Waiting for {name} to allow it…
          </p>
        ) : pairing.mode === "type" ? (
          <>
            <p className="mt-1 text-[14px] text-muted">Type this code on {name}:</p>
            <Digits digits={pairing.digits} />
          </>
        ) : (
          <>
            <p className="mt-1 text-[14px] text-muted">Do these digits match the ones on {name}?</p>
            <Digits digits={pairing.digits} />
            {pairing.confirmed && <p className="text-center text-[14px] text-muted">Waiting for {name} to check too…</p>}
          </>
        )}
        <div className="mt-4 flex items-center justify-end gap-2">
          <button type="button" onClick={onClose} className={TEXT_BUTTON}>
            Cancel
          </button>
          {!pairing && (
            <button
              type="button"
              disabled={starting}
              onClick={() => {
                setStarting(true);
                void onStart(mode).finally(() => setStarting(false));
              }}
              className={FILLED_BUTTON}
            >
              {starting ? "Asking…" : "Pair"}
            </button>
          )}
          {pairing?.digits && pairing.mode === "compare" && !pairing.confirmed && (
            <>
              <button type="button" onClick={() => onMatch(false)} className={TEXT_BUTTON}>
                They don’t
              </button>
              <button type="button" onClick={() => onMatch(true)} className={FILLED_BUTTON}>
                They match
              </button>
            </>
          )}
        </div>
      </div>
    </Sheet>
  );
}
