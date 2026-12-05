// Draws the avatars (app/avatars.tsx) as PNGs for the Android app, so its faces match the laptops'.
// Run after changing an avatar: npx tsx scripts/android-avatars.mts
import { mkdirSync } from "node:fs";
import sharp from "sharp";
import { AVATARS } from "../app/avatars.tsx";

const out = new URL("../../../android/app/src/main/res/drawable-nodpi/", import.meta.url);
mkdirSync(out, { recursive: true });
for (const a of AVATARS) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" width="256" height="256">${a.markup}</svg>`;
  await sharp(Buffer.from(svg)).png({ compressionLevel: 9 }).toFile(new URL(`avatar_${a.id}.png`, out).pathname);
}
console.log(AVATARS.map((a) => a.id).join(","));
