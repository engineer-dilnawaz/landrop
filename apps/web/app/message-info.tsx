"use client";

import { useEffect, useState, type ReactNode } from "react";
import { previewKind, type Attachment, type Message, type MessageInfo } from "@landrop/protocol";
import { extension } from "./bubble";
import type { Recipient } from "./receipts";
import { Avatar, DoubleTickIcon, Sheet, formatBytes, formatDay, formatTime } from "./ui";

/**
 * WhatsApp's message info: who has read one of your messages and when, who has it but hasn't read
 * it yet, and who hasn't been online since it was sent.
 */
export function MessageInfoSheet({
  message,
  album,
  previewUrl,
  showReads,
  recipients,
  selfId,
  senderName,
  loadInfo,
  onClose,
}: {
  message: Message;
  /** The album the message stands for, when the info is for a whole album. */
  album?: Message[];
  /** Where its photo or video can be read for its size and length. */
  previewUrl?: string;
  /** Who has seen it: for your own messages, and anyone's in a group. */
  showReads: boolean;
  selfId?: string;
  /** Someone else's message in a group; undefined for your own. */
  senderName?: string;
  /** Kept current as people read and come online, so the sheet updates while it's open. */
  recipients: Recipient[];
  loadInfo: () => Promise<MessageInfo>;
  onClose: () => void;
}) {
  const [info, setInfo] = useState<MessageInfo>();
  const [failed, setFailed] = useState(false);
  const readCount = recipients.filter((r) => r.read).length;

  // Fetched again whenever someone else reads it, for the time they did.
  useEffect(() => {
    let cancelled = false;
    loadInfo()
      .then((next) => !cancelled && setInfo(next))
      .catch(() => !cancelled && setFailed(true));
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps -- loadInfo is a new function each render
  }, [message.id, readCount]);

  const readAt = (r: Recipient) => {
    const times = info?.reads.filter((x) => r.deviceIds.includes(x.deviceId)).map((x) => x.at) ?? [];
    return times.length ? Math.min(...times) : undefined;
  };
  const read = recipients.filter((r) => r.read).sort((a, b) => (readAt(a) ?? 0) - (readAt(b) ?? 0));
  const delivered = recipients.filter((r) => !r.read && r.delivered);
  const waiting = recipients.filter((r) => !r.delivered);

  /** The offline list can be long (every browser that ever joined), so it starts short. */
  const [showAllWaiting, setShowAllWaiting] = useState(false);
  const WAITING_SHOWN = 4;

  const when = (at: number | undefined) => (at === undefined ? "" : `${formatDay(at)}, ${formatTime(at)}`);
  const row = (r: Recipient, detail: string) => (
    <li key={r.key} className="mx-3 flex items-center gap-3.5 rounded-2xl px-3 py-2">
      <Avatar name={r.name} seed={r.deviceIds[0]} />
      <span className="min-w-0 flex-1 truncate text-[15.5px] font-medium">{selfId && r.deviceIds.includes(selfId) ? "You" : r.name}</span>
      {detail && <span className="shrink-0 text-[13px] tabular-nums text-muted">{detail}</span>}
    </li>
  );
  const section = (title: string, hint: string | undefined, people: Recipient[], tick: "read" | "delivered" | undefined, rows: ReactNode) =>
    people.length > 0 && (
      <section className="pb-1">
        <h3 className="flex items-center gap-2 px-6 pb-1 pt-4 text-[11px] font-semibold uppercase tracking-wider text-muted">
          {tick && (
            <span className={tick === "read" ? "text-[#53bdeb]" : ""}>
              <DoubleTickIcon />
            </span>
          )}
          {title}
          <span className="rounded-md bg-field px-1.5 tabular-nums normal-case tracking-normal">{people.length}</span>
        </h3>
        {hint && <p className="px-6 pb-1 text-[13px] leading-snug text-muted">{hint}</p>}
        <ul>{rows}</ul>
      </section>
    );

  const tile = (count: number, label: string, tone?: string) => (
    <div className="rounded-2xl bg-field px-3 py-3 text-center">
      <p className={`text-[22px] font-semibold leading-none tabular-nums ${tone ?? ""}`}>{count}</p>
      <p className="mt-1.5 text-[12px] text-muted">{label}</p>
    </div>
  );

  const shownWaiting = showAllWaiting ? waiting : waiting.slice(0, WAITING_SHOWN);
  const hidden = waiting.length - shownWaiting.length;
  const text = album ? `🖼️ Album · ${album.length} items` : (message.text ?? `📄 ${message.attachment?.name ?? "Attachment"}`);
  const mine = !senderName;
  return (
    <Sheet labelledBy="message-info-title" onClose={onClose}>
      <div className="px-6 pb-2 pt-3">
        <h2 id="message-info-title" className="text-[20px] font-semibold tracking-tight">
          Message info
        </h2>
        {/* The clamp sits on an inner element: on the padded box it would show a sliver of the next line. */}
        <div className={`mt-3 flex ${mine ? "justify-end" : "justify-start"}`}>
          <div
            className={`max-w-[88%] rounded-2xl px-3.5 py-2.5 ${mine ? "bg-bubble-out text-bubble-out-ink" : "bg-bubble-in text-foreground"}`}
          >
            <span className="line-clamp-4 whitespace-pre-wrap break-words text-[14.5px] leading-snug">{text}</span>
          </div>
        </div>
        <p className={`mt-2 text-[12px] text-muted ${mine ? "text-right" : ""}`}>
          {senderName ? `Sent by ${senderName}, ` : "Sent "}
          {when(message.createdAt)}
        </p>
        {album ? <AlbumDetails album={album} /> : message.attachment && <FileDetails attachment={message.attachment} previewUrl={previewUrl} />}
        {showReads && recipients.length > 0 && (
          <div className="mt-4 grid grid-cols-3 gap-2" aria-label="Summary">
            {tile(read.length, "Read", read.length ? "text-[#0e7fb5] dark:text-[#53bdeb]" : "")}
            {tile(delivered.length, "Delivered")}
            {tile(waiting.length, "Waiting")}
          </div>
        )}
      </div>
      {showReads && (
      <div className="max-h-[46dvh] overflow-y-auto pb-1">
        {section("Read by", undefined, read, "read", read.map((r) => row(r, info ? when(readAt(r)) : failed ? "" : "…")))}
        {section("Delivered to", "Has it, hasn’t opened the chat yet.", delivered, "delivered", delivered.map((r) => row(r, "")))}
        {section(
          "Not delivered yet",
          "Offline since it was sent. They get it when they’re back.",
          waiting,
          undefined,
          <>
            {shownWaiting.map((r) => row(r, ""))}
            {(hidden > 0 || showAllWaiting) && waiting.length > WAITING_SHOWN && (
              <li className="px-3">
                <button
                  onClick={() => setShowAllWaiting((all) => !all)}
                  className="mx-3 rounded-xl px-3 py-2 text-[14px] font-medium text-accent transition-colors hover:bg-hover"
                >
                  {showAllWaiting ? "Show fewer" : `Show ${hidden} more`}
                </button>
              </li>
            )}
          </>,
        )}
        {recipients.length === 0 && (
          <p className="px-6 py-8 text-center text-[14px] text-muted">Nobody else is in this chat, apart from your own devices.</p>
        )}
      </div>
      )}
    </Sheet>
  );
}

/** A label and its value, one per line, like a file's Get Info. */
function Details({ rows }: { rows: [string, ReactNode][] }) {
  return (
    <dl className="mt-4 grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 rounded-2xl bg-field px-4 py-3 text-[14px]">
      {rows.map(([label, value]) => (
        <div key={label} className="contents">
          <dt className="text-muted">{label}</dt>
          <dd className="min-w-0 break-words">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

/** "JPG image", "PDF document", "MP4 video": what kind of file it is, in words. */
function typeName(a: Attachment): string {
  if (a.folder) return "Folder";
  if (a.mimeType === "application/pdf") return "PDF document";
  const ext = extension(a.name);
  const kind = { image: "image", video: "video", audio: "audio", text: "text file" }[a.mimeType.split("/")[0]!] ?? "file";
  return ext === "file" ? kind[0]!.toUpperCase() + kind.slice(1) : `${ext.toUpperCase()} ${kind}`;
}

/** Where the file is: kept by the host, streamed from its sender, or not there yet. */
function whereItIs(a: Attachment): string {
  switch (a.status) {
    case "ready":
      return "Kept on the host, checked against the sender's copy";
    case "live":
      return "Streams from the sender's device while it's online";
    case "uploading":
      return "Still sending";
    case "offline":
      return "Its sender is offline";
    default:
      return "Didn't finish sending";
  }
}

const duration = (seconds: number) => {
  const s = Math.round(seconds);
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
};

function FileDetails({ attachment: a, previewUrl }: { attachment: Attachment; previewUrl?: string }) {
  const kind = previewKind(a);
  // A photo's or video's size, and a video's length, read from the file itself.
  const [media, setMedia] = useState<{ width: number; height: number; seconds?: number }>();
  useEffect(() => {
    if (!previewUrl || (kind !== "image" && kind !== "video")) return;
    let live = true;
    if (kind === "image") {
      const img = new Image();
      img.onload = () => live && setMedia({ width: img.naturalWidth, height: img.naturalHeight });
      img.src = previewUrl;
    } else {
      const video = document.createElement("video");
      video.preload = "metadata";
      video.onloadedmetadata = () => live && setMedia({ width: video.videoWidth, height: video.videoHeight, seconds: Number.isFinite(video.duration) ? video.duration : undefined });
      video.src = previewUrl;
      return () => {
        live = false;
        video.removeAttribute("src");
        video.load();
      };
    }
    return () => {
      live = false;
    };
  }, [previewUrl, kind]);

  const rows: [string, ReactNode][] = [
    ["Name", a.folder ? a.name.replace(/\.zip$/, "") : a.name],
    ["Type", typeName(a)],
    [
      "Size",
      <>
        {formatBytes(a.size)} <span className="text-muted">({a.size.toLocaleString()} bytes)</span>
      </>,
    ],
  ];
  if (a.folder) rows.push(["Files", a.folder.files.toLocaleString()]);
  if (media?.width) rows.push(["Dimensions", `${media.width} × ${media.height}`]);
  if (media?.seconds !== undefined) rows.push(["Length", duration(media.seconds)]);
  rows.push(["Where", whereItIs(a)]);
  return <Details rows={rows} />;
}

function AlbumDetails({ album }: { album: Message[] }) {
  const count = (kind: string) => album.filter((m) => (previewKind(m.attachment!) ?? "file") === kind || (kind === "file" && !["image", "video"].includes(previewKind(m.attachment!) ?? ""))).length;
  const parts = [
    [count("image"), "photo"],
    [count("video"), "video"],
    [count("file"), "file"],
  ]
    .filter(([n]) => n)
    .map(([n, word]) => `${n} ${word}${n === 1 ? "" : "s"}`);
  const total = album.reduce((sum, m) => sum + m.attachment!.size, 0);
  const streamed = album.filter((m) => m.attachment!.status === "live").length;
  const rows: [string, ReactNode][] = [
    ["Items", parts.join(", ")],
    ["Size", formatBytes(total)],
    ["Where", streamed === album.length ? "Streams from the sender's device while it's online" : streamed ? `${album.length - streamed} kept on the host, ${streamed} streamed` : "Kept on the host"],
  ];
  return <Details rows={rows} />;
}
