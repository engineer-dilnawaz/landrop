"use client";

import { useEffect, useMemo } from "react";
import { FolderArchive } from "./folder";
import { CloseIcon, FileIcon, FolderIcon, PlayIcon, StreamIcon, TEXT_BUTTON, formatBytes } from "./ui";

/** Photos this big aren't drawn as thumbnails: decoding them would stall the page. */
const MAX_THUMB_BYTES = 30 * 1024 * 1024;

/**
 * What's picked to send, as one row of small cards that scrolls sideways, like WhatsApp's tray: however
 * many there are, the composer stays one card tall. Each card can be removed, or switched between uploading
 * and streaming from this device.
 */
export function PickedTray({
  files,
  streams,
  mustStream,
  setStreams,
  removeFile,
}: {
  files: File[];
  streams: (file: File) => boolean;
  mustStream: (file: File) => boolean;
  setStreams: (file: File, on: boolean) => void;
  removeFile: (index: number) => void;
}) {
  const total = files.reduce((sum, f) => sum + f.size, 0);
  const streaming = files.filter(streams).length;
  return (
    <section aria-label="Picked to send" className="rounded-xl bg-panel px-2 pb-2 pt-1">
      <div className="flex items-center gap-2 pl-1 text-[13px]">
        <span className="min-w-0 flex-1 truncate text-muted">
          {files.length} {files.length === 1 ? "item" : "items"} · {formatBytes(total)}
          {streaming > 0 && ` · ${streaming} streaming`}
        </span>
        {files.length > 1 && (
          // From the end, so each index still points at the file it meant.
          <button onClick={() => files.forEach((_, i) => removeFile(files.length - 1 - i))} className={TEXT_BUTTON}>
            Clear all
          </button>
        )}
      </div>
      <ul className="flex gap-2 overflow-x-auto pt-1 [scrollbar-width:thin]">
        {files.map((f, i) => {
          const folder = f instanceof FolderArchive;
          const name = folder ? f.name.replace(/\.zip$/, "") : f.name;
          const on = streams(f);
          return (
            <li key={`${f.name}-${f.size}-${i}`} className="flex w-20 shrink-0 flex-col gap-0.5">
              <div className="relative size-20 overflow-hidden rounded-lg bg-field">
                <Thumb file={f} folder={folder} />
                <button
                  aria-label={`Remove ${name}`}
                  title="Remove"
                  onClick={() => removeFile(i)}
                  className="absolute right-1 top-1 flex size-6 items-center justify-center rounded-full bg-black/60 text-white hover:bg-black/75"
                >
                  <CloseIcon size={14} />
                </button>
                {/* Stream this one from here instead of uploading it, or the other way round. */}
                <button
                  role="switch"
                  aria-checked={on}
                  aria-label={`Stream ${name} instead of uploading it`}
                  title={
                    mustStream(f)
                      ? "Too big to upload, so it streams from this device"
                      : on
                        ? "Streams from this device. Press to upload it instead"
                        : "Uploads. Press to stream it from this device instead"
                  }
                  disabled={mustStream(f)}
                  onClick={() => setStreams(f, !on)}
                  className={`absolute bottom-1 left-1 flex size-6 items-center justify-center rounded-full text-white ${
                    on ? "bg-accent-fill" : "bg-black/60 hover:bg-black/75"
                  } disabled:opacity-80`}
                >
                  <StreamIcon size={14} />
                </button>
              </div>
              <span className="truncate text-[11px] leading-4" title={name}>
                {name}
              </span>
              <span className="truncate text-[11px] leading-4 text-muted">
                {f instanceof FolderArchive ? `${f.files.length.toLocaleString()} files` : formatBytes(f.size)}
              </span>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

/** A photo's own picture; for anything else, what kind of file it is. */
function Thumb({ file, folder }: { file: File; folder: boolean }) {
  const image = !folder && file.type.startsWith("image/") && file.size <= MAX_THUMB_BYTES;
  const url = useMemo(() => (image ? URL.createObjectURL(file) : undefined), [file, image]);
  useEffect(() => () => void (url && URL.revokeObjectURL(url)), [url]);

  if (image && url) {
    // eslint-disable-next-line @next/next/no-img-element -- a local file, not optimisable by Next
    return <img src={url} alt="" decoding="async" loading="lazy" draggable={false} className="size-full object-cover" />;
  }
  const ext = folder ? "Folder" : (file.name.match(/\.([a-z0-9]{1,5})$/i)?.[1] ?? "File").toUpperCase();
  return (
    <span className="flex size-full flex-col items-center justify-center gap-1 text-muted">
      {folder ? (
        <span className="text-[#ffbc38]">
          <FolderIcon size={26} />
        </span>
      ) : file.type.startsWith("video/") ? (
        <PlayIcon size={24} />
      ) : (
        <FileIcon size={24} />
      )}
      <span className="text-[10px] font-medium tracking-wide">{ext}</span>
    </span>
  );
}
