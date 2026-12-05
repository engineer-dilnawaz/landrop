import { mkdir, readdir, readFile, rm, writeFile } from "node:fs/promises";
import { join } from "node:path";

/** Bumped when LANDrop's data can't be carried over: the next start clears everything once. */
const DATA_VERSION = "2";
const MARKER = "data-version";

/**
 * Clears the data folder's contents (never the folder itself) and the app's own files in `extraFiles` when they come
 * from an older LANDrop, then marks the folder as this version's. True only when something old was wiped: a fresh
 * install starts empty without being told it was reset.
 */
export async function cleanStart(dataDir: string, extraFiles: string[]): Promise<boolean> {
  await mkdir(dataDir, { recursive: true });
  const marker = await readFile(join(dataDir, MARKER), "utf8").catch(() => undefined);
  if (marker === DATA_VERSION) return false;
  const entries = await readdir(dataDir);
  await Promise.all([
    ...entries.map((name) => rm(join(dataDir, name), { recursive: true, force: true })),
    ...extraFiles.map((file) => rm(file, { force: true })),
  ]);
  await writeFile(join(dataDir, MARKER), DATA_VERSION);
  return entries.length > 0;
}
