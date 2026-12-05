"use client";

import { useState } from "react";
import { codeDigits, triesLeftText } from "./pair-code";
import { Digits, type Pairing } from "./pair-sheet";
import { FILLED_BUTTON, formatBytes, TEXT_BUTTON } from "./ui";

const CARD = "mx-3 mb-2 rounded-2xl bg-field px-4 py-3.5";

/** Another laptop asks to pair: Allow or Decline, then the digits to compare or the code to type. Sits atop the chats. */
export function PairCard({
  pairing,
  onAllow,
  onMatch,
  onDigits,
}: {
  pairing: Pairing;
  onAllow: (allow: boolean) => void;
  onMatch: (match: boolean) => void;
  onDigits: (digits: string) => void;
}) {
  const [code, setCode] = useState("");
  const { name, mode, digits, triesLeft } = pairing;
  return (
    <section aria-label={`${name} wants to pair`} className={CARD}>
      <p className="text-[15px]">
        <span className="font-semibold">{name}</span> wants to pair
      </p>
      {!pairing.allowed ? (
        <>
          <p className="mt-0.5 text-[13.5px] text-muted">
            {mode === "compare" ? "You'll both check that the same 6 digits show." : `You'll type the 6 digits shown on ${name}.`}
          </p>
          <div className="mt-2.5 flex justify-end gap-2">
            <button type="button" onClick={() => onAllow(false)} className={TEXT_BUTTON}>
              Decline
            </button>
            <button type="button" onClick={() => onAllow(true)} className={FILLED_BUTTON}>
              Allow
            </button>
          </div>
        </>
      ) : !digits ? (
        <p className="mt-0.5 text-[13.5px] text-muted">Getting the code…</p>
      ) : mode === "compare" ? (
        <>
          <p className="mt-0.5 text-[13.5px] text-muted">Do these digits match the ones on {name}?</p>
          <Digits digits={digits} />
          {pairing.confirmed ? (
            <p className="text-center text-[13.5px]">Waiting for {name} to check too…</p>
          ) : (
            <div className="flex justify-end gap-2">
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
          <label htmlFor={`code-${pairing.requestId}`} className="mt-0.5 block text-[13.5px] text-muted">
            Type the 6 digits shown on {name}
          </label>
          <input
            id={`code-${pairing.requestId}`}
            autoFocus
            inputMode="numeric"
            autoComplete="one-time-code"
            value={code}
            onChange={(e) => setCode(codeDigits(e.target.value))}
            className="mt-2 h-12 w-full rounded-xl bg-panel px-4 text-center font-mono text-[24px] tracking-[0.3em] text-foreground outline-none"
          />
          {triesLeft !== undefined && (
            <p role="alert" className="mt-1.5 text-[13.5px]">
              {triesLeftText(triesLeft)}
            </p>
          )}
          <div className="mt-2.5 flex justify-end">
            <button type="submit" disabled={code.length !== 6} className={FILLED_BUTTON}>
              Pair
            </button>
          </div>
        </form>
      )}
    </section>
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
