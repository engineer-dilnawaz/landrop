"use client";

import { isAvailable, type Message } from "@landrop/protocol";
import type { Progress } from "./landrop";
import { StreamInfo } from "./stream-info";
import { PlayIcon } from "./ui";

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
    <div className="grid w-[min(330px,70vw)] grid-cols-2 gap-[2px] overflow-hidden rounded-(--media-radius)">
      {shown.map((tile, i) => (
        <Tile
          key={tile.message.id}
          tile={tile}
          // Three: the first runs down the left, beside the other two.
          className={tiles.length === 3 && i === 0 ? "row-span-2 aspect-[1/2]" : "aspect-square"}
          more={i === SHOWN - 1 && more > 0 ? more : 0}
          onOpen={() => onOpen(tile.message.id)}
        />
      ))}
      {/* Those not drawn still have a place to scroll to, for search and quotes. */}
      {tiles.slice(SHOWN).map((t) => (
        <span key={t.message.id} id={`message-${t.message.id}`} aria-hidden className="hidden" />
      ))}
    </div>
  );
}

function Tile({ tile, className, more, onOpen }: { tile: AlbumTileData; className: string; more: number; onOpen: () => void }) {
  const a = tile.message.attachment!;
  const showable = isAvailable(a) || tile.local;
  return (
    <div id={`message-${tile.message.id}`} className={`relative min-h-0 overflow-hidden bg-black/20 ${className}`}>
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
