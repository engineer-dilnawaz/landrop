"use client";

import { useState } from "react";
import { codeDigits, triesLeftText } from "./pair-code";
import { Digits, type Pairing } from "./pair-sheet";
import { FILLED_BUTTON, formatBytes, Sheet, Spinner, TEXT_BUTTON } from "./ui";

const CARD = "mx-3 mb-2 rounded-2xl bg-field px-4 py-3.5";

/**
 * Another laptop asks to pair, as a popup: Allow or Decline, then the digits to compare or the code to type. Later (or
 * closing it) only hides it: the request still waits, and its alert in Alerts opens it again.
 */
export function PairRequestSheet({
  pairing,
  onAllow,
  onMatch,
  onDigits,
  onLater,
}: {
  pairing: Pairing;
  onAllow: (allow: boolean) => void;
  onMatch: (match: boolean) => void;
  onDigits: (digits: string) => void;
  onLater: () => void;
}) {
  const [code, setCode] = useState("");
  const { name, mode, digits, triesLeft } = pairing;
  const later = (
    <button type="button" onClick={onLater} className={TEXT_BUTTON}>
      Later
    </button>
  );
  return (
    <Sheet labelledBy="pair-request-title" onClose={onLater}>
      <div className="px-6 pb-2 pt-3">
        <h2 id="pair-request-title" className="text-[20px] font-medium tracking-tight">
          {name} wants to pair
        </h2>
        {!pairing.allowed ? (
          <>
            <p className="mt-1 text-[14px] text-muted">
              {mode === "compare" ? "You’ll both check that the same 6 digits show." : `You’ll type the 6 digits shown on ${name}.`}
            </p>
            <div className="mt-4 flex justify-end gap-2">
              {later}
              <button type="button" onClick={() => onAllow(false)} className={TEXT_BUTTON}>
                Decline
              </button>
              <button type="button" onClick={() => onAllow(true)} className={FILLED_BUTTON}>
                Allow
              </button>
            </div>
          </>
        ) : !pairing.ready ? (
          <>
            <p className="mt-4 flex items-center gap-2.5 text-[15px] text-muted">
              <Spinner size={14} /> Getting the code…
            </p>
            <div className="mt-4 flex justify-end">{later}</div>
          </>
        ) : mode === "compare" && digits ? (
          <>
            <p className="mt-1 text-[14px] text-muted">Do these digits match the ones on {name}?</p>
            <Digits digits={digits} />
            {pairing.confirmed ? (
              <p className="text-center text-[14px] text-muted">Waiting for {name} to check too…</p>
            ) : (
              <div className="mt-4 flex justify-end gap-2">
                {later}
                <button type="button" onClick={() => onMatch(false)} className={TEXT_BUTTON}>
                  They don’t
                </button>
                <button type="button" onClick={() => onMatch(true)} className={FILLED_BUTTON}>
                  They match
                </button>
              </div>
            )}
          </>
        ) : (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (code.length === 6) onDigits(code);
              setCode("");
            }}
          >
            <label htmlFor={`code-${pairing.requestId}`} className="mt-1 block text-[14px] text-muted">
              Type the 6 digits shown on {name}
            </label>
            <input
              id={`code-${pairing.requestId}`}
              autoFocus
              inputMode="numeric"
              autoComplete="one-time-code"
              value={code}
              onChange={(e) => setCode(codeDigits(e.target.value))}
              className="mt-3 h-12 w-full rounded-xl bg-field px-4 text-center font-mono text-[24px] tracking-[0.3em] text-foreground outline-none"
            />
            {triesLeft !== undefined && (
              <p role="alert" className="mt-1.5 text-[13.5px]">
                {triesLeftText(triesLeft)}
              </p>
            )}
            <div className="mt-4 flex justify-end gap-2">
              {later}
              <button type="submit" disabled={code.length !== 6} className={FILLED_BUTTON}>
                Pair
              </button>
            </div>
          </form>
        )}
      </div>
    </Sheet>
  );
}

/** A paired laptop asks for this laptop's copy of the chat: nothing is sent until Allow. */
export function HistoryCard({
  name,
  total,
  bytes,
  onAnswer,
}: {
  name: string;
  total: number;
  bytes: number;
  onAnswer: (allowed: boolean) => void;
}) {
  return (
    <section aria-label={`${name} asks for your chat history`} className={CARD}>
      <p className="text-[15px]">
        <span className="font-semibold">{name}</span> asks for your chat history with them
      </p>
      <p className="mt-0.5 text-[13.5px] text-muted">
        {total.toLocaleString()} {total === 1 ? "message" : "messages"}
        {bytes > 0 && `, ${formatBytes(bytes)} of files`}. Only this one chat is sent.
      </p>
      <div className="mt-2.5 flex justify-end gap-2">
        <button type="button" onClick={() => onAnswer(false)} className={TEXT_BUTTON}>
          Decline
        </button>
        <button type="button" onClick={() => onAnswer(true)} className={FILLED_BUTTON}>
          Allow
        </button>
      </div>
    </section>
  );
}
