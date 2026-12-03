"use client";

import { useEffect, useState } from "react";
import { Spinner, TEXT_BUTTON, WifiIcon } from "./ui";

/** Android Chrome says whether the phone is on Wi-Fi or mobile data; other browsers don't. */
type NetworkInfo = EventTarget & { type?: string };
const networkInfo = () => (navigator as Navigator & { connection?: NetworkInfo }).connection;

/** Why LANDrop can't be reached, as far as the device can tell. */
function problem(): { title: string; detail: string } {
  if (!navigator.onLine) return { title: "You're offline", detail: "Turn on Wi-Fi and join the same network as the computer running LANDrop." };
  if (networkInfo()?.type === "cellular")
    return { title: "You're on mobile data", detail: "LANDrop works over Wi-Fi. Join the same Wi-Fi as the computer running LANDrop." };
  return {
    title: "Can't reach LANDrop",
    detail: "Check this device is on the same Wi-Fi as the computer running LANDrop, and that LANDrop is open there.",
  };
}

/** "Connecting…" only shows if it takes a moment, so a quick reconnect doesn't flash. */
const CONNECTING_GRACE_MS = 800;

/**
 * Shown across the whole app, on every screen, while LANDrop can't be reached: what's wrong, what to do,
 * and a button to try now. It keeps trying by itself too.
 */
export function ConnectionBar({ connection, onRetry }: { connection: "connecting" | "online" | "offline"; onRetry: () => void }) {
  const [, rerender] = useState(0);
  const [slow, setSlow] = useState(false);

  // The reason can change while the bar is up: Wi-Fi turned off, or the phone moved to mobile data.
  useEffect(() => {
    const update = () => rerender((n) => n + 1);
    window.addEventListener("online", update);
    window.addEventListener("offline", update);
    networkInfo()?.addEventListener("change", update);
    return () => {
      window.removeEventListener("online", update);
      window.removeEventListener("offline", update);
      networkInfo()?.removeEventListener("change", update);
    };
  }, []);

  useEffect(() => {
    if (connection !== "connecting") return;
    const timer = setTimeout(() => setSlow(true), CONNECTING_GRACE_MS);
    return () => {
      clearTimeout(timer);
      setSlow(false);
    };
  }, [connection]);

  if (connection === "online" || (connection === "connecting" && !slow)) return null;
  const offline = connection === "offline";
  const { title, detail } = offline ? problem() : { title: "Connecting…", detail: "Finding LANDrop on this Wi-Fi" };
  return (
    <div role="status" aria-live="polite" className="page-in flex shrink-0 items-center gap-3 bg-bar px-3 py-2.5 pt-[max(0.625rem,env(safe-area-inset-top))] md:px-4">
      <span
        className={`flex size-9 shrink-0 items-center justify-center rounded-xl ${
          offline ? "bg-amber-500/15 text-amber-700 dark:text-amber-400" : "bg-field text-muted"
        }`}
      >
        <WifiIcon size={18} />
      </span>
      <div className="min-w-0 flex-1">
        <p className="text-[14px] font-semibold leading-5">{title}</p>
        <p className="text-[13px] leading-[18px] text-muted">{detail}</p>
        {offline && (
          <p className="mt-0.5 flex items-center gap-1.5 text-[12px] leading-4 text-muted">
            <Spinner size={11} />
            Trying again automatically
          </p>
        )}
      </div>
      {offline && (
        <button onClick={onRetry} className={`${TEXT_BUTTON} shrink-0`}>
          Try again
        </button>
      )}
    </div>
  );
}
