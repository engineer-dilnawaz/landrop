"use client";

import { describeNotification, type AppNotification } from "@landrop/protocol";
import { formatListTime } from "./chat-list";
import { Avatar, BellIcon, ClipboardIcon } from "./ui";

/**
 * The Alerts tab: what happened that isn't in a chat, like a new device joining or someone copying your shared
 * clipboard entry. The host keeps it per device, so a phone that was away sees what it missed. Tapping one opens it.
 */
export function NotificationsPanel({
  notifications,
  nameOf,
  onOpen,
}: {
  notifications: AppNotification[];
  nameOf: (deviceId: string) => string;
  onOpen: (link: string) => void;
}) {
  return (
    <section aria-labelledby="notifications-title" className="flex min-h-0 flex-1 flex-col bg-panel md:bg-app">
      <div className="mx-auto flex min-h-0 w-full max-w-3xl flex-1 flex-col md:pt-4">
        <header className="flex h-16 shrink-0 items-center gap-1 px-2 pt-[env(safe-area-inset-top)] box-content md:box-border md:pt-0">
          <div className="min-w-0 flex-1 pl-3">
            <h1 id="notifications-title" className="text-[20px] font-semibold leading-tight tracking-tight">
              Alerts
            </h1>
            <p className="truncate text-[13px] text-muted">New devices and your shared clipboard</p>
          </div>
        </header>
        {notifications.length === 0 ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-3 px-8 pb-16 text-center text-muted">
            <BellIcon size={40} />
            <p className="text-[15px] font-medium text-foreground">Nothing new</p>
            <p className="max-w-xs text-[14px]">When a device joins, or someone copies what you shared, it shows here.</p>
          </div>
        ) : (
          <ul className="flex-1 overflow-y-auto pb-4">
            {notifications.map((n) => (
              <li key={n.id}>
                <button onClick={() => onOpen(n.link)} className="flex w-full items-center gap-3 px-4 py-3 text-left hover:bg-hover md:rounded-xl">
                  <span className="relative shrink-0">
                    <Avatar name={nameOf(n.deviceId)} seed={n.deviceId} />
                    {n.kind !== "joined" && (
                      <span className="absolute -bottom-1 -right-1 flex size-5 items-center justify-center rounded-full bg-accent-fill text-white">
                        <ClipboardIcon size={12} />
                      </span>
                    )}
                  </span>
                  <span className={`min-w-0 flex-1 text-[15px] leading-snug ${n.read ? "" : "font-semibold"}`}>{describeNotification(n, nameOf)}</span>
                  <span className={`shrink-0 text-[12px] tabular-nums ${n.read ? "text-muted" : "font-medium text-accent"}`}>{formatListTime(n.at)}</span>
                  {!n.read && <span aria-label="New" className="size-2.5 shrink-0 rounded-full bg-accent-fill" />}
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
