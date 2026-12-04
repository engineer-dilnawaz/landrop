import { readFileSync, writeFileSync } from "node:fs";
import { readdir, stat } from "node:fs/promises";
import { totalmem } from "node:os";
import { join } from "node:path";
import { app, session } from "electron";

/**
 * How LANDrop itself ran on this computer, for the daily usage ping: memory and CPU only, so versions can be
 * compared on real computers. Numbers only; nothing about what was shared. Sent only while usage sharing is on.
 */
export interface PerfSummary {
  /** How many samples (one every five minutes) these numbers come from. */
  samples: number;
  /** All of LANDrop's processes together, in MB: the typical (median) and the highest sample. */
  memMedian: number;
  memPeak: number;
  /** The highest sample of the server (the app's main process) and of the chat window, in MB. */
  serverPeak: number;
  windowPeak: number;
  /** CPU of all LANDrop's processes together, in percent of one core: the average and the highest sample. */
  cpuAvg: number;
  cpuPeak: number;
  /** Minutes the chat window was open, out of the samples' time. */
  windowMinutes: number;
  /** This computer's memory, in GB: the ones with little are where LANDrop must stay lightest. */
  ramGB: number;
  /** The chat window's browser cache and LANDrop's history folder, in MB. */
  cacheMB: number;
  dataMB: number;
}

interface Kept {
  totals: number[];
  serverPeak: number;
  windowPeak: number;
  cpuSum: number;
  cpuPeak: number;
  windowSamples: number;
}

const SAMPLE_MS = 5 * 60 * 1000;
/** About an hour of use: fewer samples only describe starting up. */
const MIN_SAMPLES = 12;
/** A week of samples: if the ping can't get through for long, the oldest are dropped. */
const MAX_SAMPLES = 7 * 24 * 12;
const MB = 1024; // getAppMetrics counts in KB

const empty = (): Kept => ({ totals: [], serverPeak: 0, windowPeak: 0, cpuSum: 0, cpuPeak: 0, windowSamples: 0 });

/**
 * While usage sharing is on, samples LANDrop's processes every five minutes and keeps the running numbers in `file`, so a day's use
 * still reaches the next ping when the computer sleeps or LANDrop is quit before it. Each sample is one call
 * that Electron answers from what it already tracks: no extra process, under a millisecond.
 */
export function perfRecorder(file: string, enabled: () => boolean, windowOpen: () => boolean) {
  let kept = empty();
  try {
    const saved = JSON.parse(readFileSync(file, "utf8")) as Kept;
    if (Array.isArray(saved?.totals)) kept = { ...empty(), ...saved };
  } catch {
    // Nothing kept yet, or unreadable: start over.
  }
  const save = () => {
    try {
      writeFileSync(file, JSON.stringify(kept));
    } catch {
      // Kept in memory until the next try.
    }
  };

  const sample = () => {
    // Usage sharing is off: nothing is measured.
    if (!enabled()) return;
    let total = 0;
    let cpu = 0;
    let server = 0;
    let window = 0;
    for (const p of app.getAppMetrics()) {
      const mb = p.memory.workingSetSize / MB;
      total += mb;
      cpu += p.cpu.percentCPUUsage;
      if (p.type === "Browser") server = mb;
      if (p.type === "Tab") window = Math.max(window, mb);
    }
    kept.totals = [...kept.totals, Math.round(total)].slice(-MAX_SAMPLES);
    kept.serverPeak = Math.max(kept.serverPeak, Math.round(server));
    kept.windowPeak = Math.max(kept.windowPeak, Math.round(window));
    kept.cpuSum += cpu;
    kept.cpuPeak = Math.max(kept.cpuPeak, Math.round(cpu));
    if (windowOpen()) kept.windowSamples++;
    save();
  };
  // CPU is measured from one call to the next, so the first call only starts the clock.
  app.getAppMetrics();
  setInterval(sample, SAMPLE_MS).unref();

  return {
    /** The numbers since the last reset, or undefined while there are too few to mean anything. */
    async summary(dataDir: string): Promise<PerfSummary | undefined> {
      const n = kept.totals.length;
      if (n < MIN_SAMPLES) return undefined;
      const sorted = [...kept.totals].sort((a, b) => a - b);
      const [cache, data] = await Promise.all([session.defaultSession.getCacheSize().catch(() => 0), folderSize(dataDir)]);
      return {
        samples: n,
        memMedian: sorted[Math.floor(n / 2)]!,
        memPeak: sorted[n - 1]!,
        serverPeak: kept.serverPeak,
        windowPeak: kept.windowPeak,
        cpuAvg: Math.round((kept.cpuSum / n) * 10) / 10,
        cpuPeak: kept.cpuPeak,
        windowMinutes: (kept.windowSamples * SAMPLE_MS) / 60_000,
        ramGB: Math.round(totalmem() / 1024 ** 3),
        cacheMB: Math.round(cache / 1024 ** 2),
        dataMB: Math.round(data / 1024 ** 2),
      };
    },
    /** The summary was sent: start counting afresh. */
    reset() {
      kept = empty();
      save();
    },
  };
}

/** Bytes in a folder and everything under it, read without blocking; unreadable parts count as nothing. */
async function folderSize(dir: string): Promise<number> {
  let total = 0;
  const entries = await readdir(dir, { withFileTypes: true }).catch(() => []);
  for (const e of entries) {
    const path = join(dir, e.name);
    if (e.isDirectory()) total += await folderSize(path);
    else if (e.isFile()) total += await stat(path).then((s) => s.size, () => 0);
  }
  return total;
}
