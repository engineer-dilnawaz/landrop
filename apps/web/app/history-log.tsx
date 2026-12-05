"use client";

import { useEffect, useState } from "react";
import type { HistoryLog } from "@landrop/protocol";
import { Sheet, Spinner, TEXT_BUTTON } from "./ui";

const when = (at: number) => new Date(at).toLocaleString([], { dateStyle: "medium", timeStyle: "short" });
const count = (n: number, one: string, many: string) => `${n.toLocaleString()} ${n === 1 ? one : many}`;
const messagesAndFiles = (messages: number, files: number | undefined) =>
  files ? `${count(messages, "message", "messages")}, ${count(files, "file", "files")} among them` : count(messages, "message", "messages");

/** One step of the story: what happened and when, or what it's waiting for. */
interface Step {
  text: string;
  at?: number;
}

/** The story of one history request, as this laptop saw it, oldest step first. */
export function historySteps(log: HistoryLog, name: string): Step[] {
  const what = log.wantFiles ? "messages and files" : "messages only";
  if (log.role === "asked") {
    const steps: Step[] = [{ text: `You asked ${name} for your chat history (${what})`, at: log.askedAt }];
    if (log.answeredAt === undefined) return [...steps, { text: `Waiting for ${name} to allow it` }];
    if (!log.allowed) return [...steps, { text: `${name} declined`, at: log.answeredAt }];
    steps.push({ text: `${name} allowed it: ${messagesAndFiles(log.total ?? 0, log.files)} to send`, at: log.answeredAt });
    if (log.doneAt === undefined) return [...steps, { text: `Coming in: ${count(log.restored ?? 0, "message", "messages")} so far` }];
    const files = log.restoredFiles ? ` and ${count(log.restoredFiles, "file", "files")}` : "";
    const back = log.restored ? `${count(log.restored, "message", "messages")}${files} restored` : "Nothing was missing here, so nothing new was added";
    return [...steps, { text: back, at: log.doneAt }];
  }
  const steps: Step[] = [{ text: `${name} asked for your chat history with them (${what})`, at: log.askedAt }];
  if (log.answeredAt === undefined) return [...steps, { text: "Waiting for you to allow or decline it in Chats" }];
  if (!log.allowed) return [...steps, { text: "You declined", at: log.answeredAt }];
  steps.push({ text: `You allowed it: ${messagesAndFiles(log.total ?? 0, log.files)}`, at: log.answeredAt });
  if (log.doneAt === undefined) return [...steps, { text: `Sending to ${name} when it’s reachable` }];
  return [...steps, { text: `It all reached ${name}`, at: log.doneAt }];
}

/** A history request's record, opened from its alert. */
export function HistoryLogSheet({
  requestId,
  load,
  nameOf,
  onClose,
}: {
  requestId: string;
  load: (requestId: string) => Promise<HistoryLog>;
  nameOf: (deviceId: string) => string;
  onClose: () => void;
}) {
  const [log, setLog] = useState<HistoryLog>();
  const [error, setError] = useState<string>();
  useEffect(() => {
    load(requestId).then(setLog, (err: Error) => setError(err.message));
    // eslint-disable-next-line react-hooks/exhaustive-deps -- load is a new function each render; read once per request
  }, [requestId]);
  const name = log ? nameOf(log.deviceId) : "";
  return (
    <Sheet labelledBy="history-log-title" onClose={onClose}>
      <div className="px-6 pb-2 pt-3">
        <h2 id="history-log-title" className="text-[20px] font-medium tracking-tight">
          {log ? (log.role === "asked" ? `Your history from ${name}` : `${name}’s request for history`) : "History request"}
        </h2>
        {error ? (
          <p className="mt-3 text-[14px] text-muted">{error}</p>
        ) : !log ? (
          <p className="mt-3 flex items-center gap-2.5 text-[14px] text-muted">
            <Spinner size={14} /> Loading…
          </p>
        ) : (
          <ol className="mt-3 flex flex-col gap-3">
            {historySteps(log, name).map((step, i) => (
              <li key={i} className="flex gap-3">
                <span aria-hidden className={`mt-1.5 size-2 shrink-0 rounded-full ${step.at === undefined ? "bg-muted" : "bg-accent-fill"}`} />
                <div className="min-w-0">
                  <p className="text-[15px]">{step.text}</p>
                  {step.at !== undefined && <p className="text-[13px] text-muted">{when(step.at)}</p>}
                </div>
              </li>
            ))}
          </ol>
        )}
        <div className="mt-4 flex justify-end">
          <button type="button" onClick={onClose} className={TEXT_BUTTON}>
            Done
          </button>
        </div>
      </div>
    </Sheet>
  );
}
