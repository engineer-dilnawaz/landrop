// After the export, writes a .gz beside each text file. The LAN server hands these to phones, which only
// ask for gzip over plain HTTP, so the page downloads at about a third of its size with nothing to compress per request.
import { readdirSync, readFileSync, statSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { gzipSync } from "node:zlib";

const TEXT = /\.(js|css|html|json|svg|txt|webmanifest|map)$/;
let before = 0;
let after = 0;
const walk = (dir) => {
  for (const name of readdirSync(dir)) {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) walk(path);
    else if (TEXT.test(name)) {
      const raw = readFileSync(path);
      if (raw.length < 1024) continue; // not worth a second file
      const zipped = gzipSync(raw, { level: 9 });
      writeFileSync(`${path}.gz`, zipped);
      before += raw.length;
      after += zipped.length;
    }
  }
};
walk(fileURLToPath(new URL("../out", import.meta.url)));
console.log(`gzip: ${(before / 1024).toFixed(0)} KB -> ${(after / 1024).toFixed(0)} KB`);
