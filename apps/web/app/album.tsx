"use client";

import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { isAvailable, type Message } from "@landrop/protocol";
import { LONG_PRESS_MS } from "./bubble";
import type { Progress } from "./landrop";
import { StreamInfo } from "./stream-info";
import { BackIcon, CloseIcon, FILLED_BUTTON, PlayIcon, TEXT_BUTTON, TickIcon, useEscape } from "./ui";

/** One photo or video in an album, with what it needs to be drawn. */
export interface AlbumTileData {
  message: Message;
  /** Its preview: from the host, or from this device while your own uploads. */
  src: string;
  kind: "image" | "video";
  /** Your own, still uploading: how far it has got. */
  progress?: Progress;
  /** Shown from this device while it uploads. */
  local: boolean;
  own: boolean;
  senderName: string;
}

/** Tiles drawn in the chat: the rest of a big album shows as "+N" on the last. */
const SHOWN = 4;

/**
 * An album's tiles inside its bubble, like WhatsApp: two side by side, three as one large and two small,
 * four or more as a 2×2 grid with "+N" over the fourth. Pressing any tile opens the album at it.
 */
export function AlbumTiles({ tiles, onOpen }: { tiles: AlbumTileData[]; onOpen: (id: string) => void }) {
  const shown = tiles.slice(0, SHOWN);
  const more = tiles.length - SHOWN;
  return (
    <div className="relative grid w-[min(330px,70vw)] grid-cols-2 gap-[2px] overflow-hidden rounded-(--media-radius)">
      {shown.map((tile, i) => (
        <Tile
          key={tile.message.id}
          tile={tile}
          // Three: the first runs down the left, beside the other two.
          className={tiles.length === 3 && i === 0 ? "row-span-2 aspect-[1/2]" : "aspect-square"}
          more={i === SHOWN - 1 && more > 0 ? more : 0}
          onOpen={() => onOpen(tile.message.id)}
          // The first is where the bubble itself is.
          anchor={i > 0}
        />
      ))}
      {/* Those not drawn still have a place to scroll to, for search and quotes. */}
      {tiles.slice(SHOWN).map((t) => (
        <span key={t.message.id} id={`message-${t.message.id}`} aria-hidden className="pointer-events-none absolute bottom-0 right-0 size-px" />
      ))}
    </div>
  );
}

function Tile({ tile, className, more, onOpen, anchor = false }: { tile: AlbumTileData; className: string; more: number; onOpen: () => void; anchor?: boolean }) {
  const a = tile.message.attachment!;
  const showable = isAvailable(a) || tile.local;
  return (
    // In the chat, each tile is where search and quotes scroll to.
    <div id={anchor ? `message-${tile.message.id}` : undefined} className={`relative min-h-0 overflow-hidden bg-black/20 ${className}`}>
      {showable ? (
        <button onClick={onOpen} aria-label={`Open ${a.name}`} className="block size-full cursor-zoom-in">
          {tile.kind === "image" ? (
            // eslint-disable-next-line @next/next/no-img-element -- served by the LAN host, not optimisable by Next
            <img src={tile.src} alt={a.name} loading="lazy" draggable={false} className="size-full object-cover" />
          ) : (
            <>
              {/* A still frame; "#t=0.1" makes iOS Safari show it instead of a blank box. */}
              <video src={`${tile.src}#t=0.1`} muted playsInline preload="metadata" className="pointer-events-none size-full object-cover" />
              <span className="absolute inset-0 flex items-center justify-center">
                <span className="flex size-10 items-center justify-center rounded-full bg-black/45 pl-0.5 text-white backdrop-blur-sm">
                  <PlayIcon size={22} />
                </span>
              </span>
            </>
          )}
        </button>
      ) : (
        <span className="flex size-full items-center justify-center p-2 text-center text-[12px] leading-4 text-white">
          {a.status === "offline" ? "Offline" : a.status === "failed" ? "Didn't finish sending" : "Sending…"}
        </span>
      )}
      {more > 0 && (
        <span className="pointer-events-none absolute inset-0 flex items-center justify-center bg-black/55 text-[28px] font-medium text-white">+{more}</span>
      )}
      {a.status === "live" && <StreamInfo name={a.name} own={tile.own} senderName={tile.senderName} look="media" />}
      {a.status === "uploading" && tile.local && <TileProgress size={a.size} progress={tile.progress} />}
    </div>
  );
}

/** How much of your own photo or video the host has, along the tile's bottom. */
function TileProgress({ size, progress }: { size: number; progress?: Progress }) {
  const percent = size > 0 ? Math.min(100, Math.floor(((progress?.bytesReceived ?? 0) / size) * 100)) : 0;
  return (
    <span
      role="progressbar"
      aria-label="Uploading"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={percent}
      className="pointer-events-none absolute inset-x-0 bottom-0 h-1 bg-black/40"
    >
      <span className="block h-full bg-white transition-[width] duration-300" style={{ width: `${percent}%` }} />
    </span>
  );
}

/**
 * An album full screen: every item in a grid. Tapping one opens it in the photo viewer; holding one gives
 * its own menu. Select picks some to download; Download all saves the lot.
 */
export function AlbumView({
  title,
  subtitle,
  tiles,
  startId,
  onOpenItem,
  onItemMenu,
  onSave,
  onClose,
}: {
  title: string;
  subtitle: string;
  tiles: AlbumTileData[];
  /** Scrolled into view on opening: the tile pressed in the chat. */
  startId: string;
  onOpenItem: (id: string) => void;
  onItemMenu: (message: Message) => void;
  onSave: (messages: Message[]) => void;
  onClose: () => void;
}) {
  const [picked, setPicked] = useState<ReadonlySet<string>>();
  const grid = useRef<HTMLUListElement>(null);
  const press = useRef<{ timer: ReturnType<typeof setTimeout>; held: boolean }>(undefined);
  // Escape leaves picking first, then the album.
  useEscape(() => (picked ? setPicked(undefined) : onClose()));
  useEffect(() => {
    grid.current?.querySelector(`[data-id="${CSS.escape(startId)}"]`)?.scrollIntoView({ block: "center" });
  }, [startId]);

  const savable = tiles.filter((t) => isAvailable(t.message.attachment!)).map((t) => t.message);
  const toggle = (id: string) =>
    setPicked((current) => {
      const next = new Set(current);
      if (!next.delete(id)) next.add(id);
      return next;
    });
  const allPicked = !!picked && picked.size === tiles.length;
  const chosen = tiles.filter((t) => picked?.has(t.message.id)).map((t) => t.message);

  return createPortal(
    <div role="dialog" aria-modal="true" aria-label={`Album: ${title}`} className="fixed inset-0 z-50 flex flex-col bg-panel text-foreground">
      <header className="flex items-center gap-1 bg-bar px-2 pb-2 pt-[max(0.5rem,env(safe-area-inset-top))] md:px-6 md:pb-3 md:pt-3">
        {picked ? (
          <>
            <button onClick={() => setPicked(undefined)} className="flex size-10 shrink-0 items-center justify-center rounded-full hover:bg-hover" aria-label="Stop selecting" title="Cancel">
              <CloseIcon />
            </button>
            <p className="min-w-0 flex-1 truncate px-1 text-[17px] font-medium">{picked.size} selected</p>
            <button onClick={() => setPicked(allPicked ? new Set() : new Set(tiles.map((t) => t.message.id)))} className={TEXT_BUTTON}>
              {allPicked ? "Select none" : "Select all"}
            </button>
            <button onClick={() => onSave(chosen)} disabled={!chosen.some((m) => isAvailable(m.attachment!))} className={FILLED_BUTTON}>
              Download {picked.size}
            </button>
          </>
        ) : (
          <>
            <button onClick={onClose} className="flex size-10 shrink-0 items-center justify-center rounded-full hover:bg-hover" aria-label="Back to the chat" title="Back">
              <BackIcon />
            </button>
            <div className="min-w-0 flex-1 px-1">
              <p className="truncate text-[17px] font-medium">{title}</p>
              <p className="truncate text-[13px] text-muted">{subtitle}</p>
            </div>
            <button onClick={() => setPicked(new Set())} className={TEXT_BUTTON}>
              Select
            </button>
            {/* Every item goes to the popup, so it can say which aren't available yet. */}
            <button onClick={() => onSave(tiles.map((t) => t.message))} disabled={!savable.length} className={FILLED_BUTTON}>
              Download all
            </button>
          </>
        )}
      </header>
      <ul ref={grid} className="grid min-h-0 flex-1 auto-rows-min grid-cols-3 gap-0.5 overflow-y-auto p-0.5 pb-[env(safe-area-inset-bottom)] sm:grid-cols-4 md:grid-cols-5">
        {tiles.map((tile) => {
          const id = tile.message.id;
          const on = !!picked?.has(id);
          return (
            <li
              key={id}
              data-id={id}
              className="relative aspect-square select-none [-webkit-touch-callout:none]"
              // Press and hold, or right-click: this item's own menu (reply, forward, pin, info, delete).
              onPointerDown={() => {
                const p = { held: false, timer: setTimeout(() => {
                  p.held = true;
                  navigator.vibrate?.(10);
                  onItemMenu(tile.message);
                }, LONG_PRESS_MS) };
                press.current = p;
              }}
              onPointerUp={() => clearTimeout(press.current?.timer)}
              onPointerLeave={() => clearTimeout(press.current?.timer)}
              onContextMenu={(e) => {
                e.preventDefault();
                if (!press.current?.held) onItemMenu(tile.message);
              }}
              onClickCapture={(e) => {
                // The end of a long press isn't also a tap.
                if (press.current?.held) {
                  e.stopPropagation();
                  e.preventDefault();
                  press.current = undefined;
                  return;
                }
                if (picked) {
                  e.stopPropagation();
                  e.preventDefault();
                  toggle(id);
                }
              }}
            >
              <div className={`size-full transition-transform ${on ? "scale-[0.88]" : ""}`}>
                <Tile tile={tile} className="size-full" more={0} onOpen={() => onOpenItem(id)} />
              </div>
              {picked && (
                <span
                  aria-hidden
                  className={`pointer-events-none absolute right-1.5 top-1.5 flex size-6 items-center justify-center rounded-full ${on ? "bg-accent-fill text-white" : "bg-black/40 text-transparent"}`}
                >
                  <TickIcon />
                </span>
              )}
            </li>
          );
        })}
      </ul>
    </div>,
    document.body,
  );
}
