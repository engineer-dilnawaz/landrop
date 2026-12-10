/**
 * The avatars a person can pick: flat, friendly animals and birds drawn on a 64×64 square. The same
 * markup is shown in the app and turned into the picture other devices see, so they always match.
 * A device that hasn't picked one gets one of these from its id, so nobody is left with just initials.
 */

const INK = "#27272a";

const bg = (colour: string) => `<rect width="64" height="64" fill="${colour}"/>`;
const head = (colour: string, cy = 37, r = 18) => `<circle cx="32" cy="${cy}" r="${r}" fill="${colour}"/>`;
const eyes = (y = 36, gap = 8.5) =>
  `<circle cx="${32 - gap}" cy="${y}" r="2.7" fill="${INK}"/><circle cx="${32 + gap}" cy="${y}" r="2.7" fill="${INK}"/>` +
  `<circle cx="${32 - gap + 0.9}" cy="${y - 0.9}" r="0.9" fill="#fff"/><circle cx="${32 + gap + 0.9}" cy="${y - 0.9}" r="0.9" fill="#fff"/>`;
const blush = (y = 42, gap = 13.5, colour = "#fb7185") =>
  `<circle cx="${32 - gap}" cy="${y}" r="3" fill="${colour}" opacity=".35"/><circle cx="${32 + gap}" cy="${y}" r="3" fill="${colour}" opacity=".35"/>`;
/** A small "w" mouth under the nose at (32, y). */
const mouth = (y: number) =>
  `<path d="M32 ${y - 2}v2M28.8 ${y}q3.2 3 3.2 0 0 3 3.2 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/>`;
const nose = (y: number, colour = INK, rx = 3.2, ry = 2.3) => `<ellipse cx="32" cy="${y}" rx="${rx}" ry="${ry}" fill="${colour}"/>`;
const circle = (cx: number, cy: number, r: number, fill: string) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${fill}"/>`;

export const AVATARS = [
  {
    id: "panda",
    label: "Panda",
    kind: "wild",
    markup:
      bg("#d1fae5") + circle(17, 20, 7, INK) + circle(47, 20, 7, INK) + head("#ffffff", 37, 19) +
      `<ellipse cx="23" cy="35" rx="5.5" ry="7" fill="${INK}" transform="rotate(-20 23 35)"/><ellipse cx="41" cy="35" rx="5.5" ry="7" fill="${INK}" transform="rotate(20 41 35)"/>` +
      circle(23.5, 35, 2.4, "#fff") + circle(40.5, 35, 2.4, "#fff") + circle(24, 35.3, 1.2, INK) + circle(41, 35.3, 1.2, INK) +
      nose(43, INK, 3.4, 2.4) + `<path d="M28.8 46.5q3.2 3 6.4 0" fill="none" stroke="${INK}" stroke-width="1.7" stroke-linecap="round"/>` + blush(44.5, 15, "#fda4af"),
  },
  {
    id: "fox",
    label: "Fox",
    kind: "wild",
    markup:
      bg("#fed7aa") + `<path d="M13 32 14 8l17 14Z" fill="#ea580c"/><path d="M51 32 50 8 33 22Z" fill="#ea580c"/><path d="M17 26l1-11 8 7Z" fill="#431407"/><path d="M47 26l-1-11-8 7Z" fill="#431407"/>` +
      `<path d="M12 36c0-12 9-18 20-18s20 6 20 18c0 10-9 19-20 19S12 46 12 36Z" fill="#f97316"/>` +
      `<path d="M12 38c6 2 12 8 20 8s14-6 20-8c-2 10-10 17-20 17S14 48 12 38Z" fill="#fff"/>` + eyes(34, 9) + nose(44.5, INK, 3, 2.2) + mouth(49),
  },
  {
    id: "cat",
    label: "Cat",
    kind: "home",
    markup:
      bg("#fde68a") + `<path d="M14 30 12 9l17 9Z" fill="#f59e0b"/><path d="M50 30 52 9 35 18Z" fill="#f59e0b"/><path d="M17 25 16 14l8 4Z" fill="#fda4af"/><path d="M47 25 48 14l-8 4Z" fill="#fda4af"/>` +
      head("#f59e0b") + `<path d="M32 19v5M26.5 20.5l1.2 4M37.5 20.5l-1.2 4" stroke="#b45309" stroke-width="1.8" stroke-linecap="round"/>` +
      `<ellipse cx="32" cy="43" rx="7.5" ry="5.5" fill="#fff7ed"/>` + eyes(36) + `<path d="M30 40.2h4l-2 2.4Z" fill="#f472b6"/>` +
      `<path d="M29.5 44.5q2.5 2.5 2.5 0 0 2.5 2.5 0" fill="none" stroke="${INK}" stroke-width="1.5" stroke-linecap="round"/>` +
      `<path d="M21 41h-6M21 44l-5 2M43 41h6M43 44l5 2" stroke="#fff" stroke-width="1.2" stroke-linecap="round"/>`,
  },
  {
    id: "deer",
    label: "Deer",
    kind: "wild",
    markup:
      bg("#fef3c7") + `<path d="M23 20 19 7M19.5 11.5 14 9M22 15l-5-1M41 20l4-13M44.5 11.5 50 9M42 15l5-1" stroke="#a16207" stroke-width="2.6" stroke-linecap="round" fill="none"/>` +
      `<ellipse cx="13" cy="29" rx="7" ry="4.5" fill="#c2814b" transform="rotate(-25 13 29)"/><ellipse cx="51" cy="29" rx="7" ry="4.5" fill="#c2814b" transform="rotate(25 51 29)"/>` +
      `<ellipse cx="14" cy="29" rx="4" ry="2.2" fill="#fda4af" transform="rotate(-25 14 29)"/><ellipse cx="50" cy="29" rx="4" ry="2.2" fill="#fda4af" transform="rotate(25 50 29)"/>` +
      `<ellipse cx="32" cy="38" rx="17" ry="19" fill="#c2814b"/>` + circle(26, 26, 1.6, "#fff") + circle(32, 23.5, 1.6, "#fff") + circle(38, 26, 1.6, "#fff") +
      `<ellipse cx="32" cy="47" rx="8" ry="6" fill="#f5deb3"/>` + eyes(37) + nose(45, "#431407") + `<path d="M29 49q3 2.5 6 0" fill="none" stroke="${INK}" stroke-width="1.5" stroke-linecap="round"/>`,
  },
  {
    id: "dog",
    label: "Dog",
    kind: "home",
    markup:
      bg("#bae6fd") + `<ellipse cx="15" cy="34" rx="6.5" ry="12" fill="#a16207" transform="rotate(12 15 34)"/><ellipse cx="49" cy="34" rx="6.5" ry="12" fill="#a16207" transform="rotate(-12 49 34)"/>` +
      head("#e8b36f") + `<ellipse cx="39" cy="32" rx="6" ry="7" fill="#a16207" opacity=".85"/>` +
      `<ellipse cx="32" cy="43.5" rx="9" ry="6.5" fill="#fff7ed"/>` + eyes(35.5) + nose(40.5, INK, 3.6, 2.6) +
      `<path d="M32 43v2.5M27.5 45q4.5 4 4.5 0 0 4 4.5 0" fill="none" stroke="${INK}" stroke-width="1.5" stroke-linecap="round"/><path d="M30 47.5h4v3a2 2 0 0 1-4 0Z" fill="#fb7185"/>`,
  },
  {
    id: "bear",
    label: "Bear",
    kind: "wild",
    markup:
      bg("#bfdbfe") + circle(16, 20, 7.5, "#92400e") + circle(48, 20, 7.5, "#92400e") + circle(16, 20, 4, "#d6a37a") + circle(48, 20, 4, "#d6a37a") +
      head("#b45309") + `<ellipse cx="32" cy="43.5" rx="8.5" ry="6.5" fill="#f3d9b8"/>` + eyes(35.5) + nose(41) + mouth(46),
  },
  {
    id: "rabbit",
    label: "Rabbit",
    kind: "home",
    markup:
      bg("#fbcfe8") + `<ellipse cx="23" cy="16" rx="5.5" ry="13" fill="#fff" transform="rotate(-6 23 16)"/><ellipse cx="41" cy="16" rx="5.5" ry="13" fill="#fff" transform="rotate(6 41 16)"/>` +
      `<ellipse cx="23" cy="17" rx="2.6" ry="9" fill="#f9a8d4" transform="rotate(-6 23 17)"/><ellipse cx="41" cy="17" rx="2.6" ry="9" fill="#f9a8d4" transform="rotate(6 41 17)"/>` +
      head("#ffffff", 40, 17) + eyes(39, 8) + blush(45, 12.5, "#f9a8d4") + `<path d="M30 43.5h4l-2 2.2Z" fill="#f472b6"/>` + mouth(48.5),
  },
  {
    id: "koala",
    label: "Koala",
    kind: "wild",
    markup:
      bg("#c7d2fe") + circle(14, 26, 10, "#9ca3af") + circle(50, 26, 10, "#9ca3af") + circle(14, 26, 6, "#f4f4f5") + circle(50, 26, 6, "#f4f4f5") +
      head("#a1a1aa", 38, 18) + eyes(35, 9) + `<ellipse cx="32" cy="41" rx="4.5" ry="6.5" fill="#3f3f46"/>` +
      `<path d="M28.5 49q3.5 3 7 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>`,
  },
  {
    id: "tiger",
    label: "Tiger",
    kind: "wild",
    markup:
      bg("#fde68a") + circle(17, 21, 6.5, "#f97316") + circle(47, 21, 6.5, "#f97316") + circle(17, 21, 3.2, "#fff7ed") + circle(47, 21, 3.2, "#fff7ed") +
      head("#fb923c") + `<path d="M32 19v6M26 20.5l2 5M38 20.5l-2 5M14.5 34l5 1.5M14 40l5 .5M49.5 34l-5 1.5M50 40l-5 .5" stroke="#1f2937" stroke-width="2" stroke-linecap="round"/>` +
      `<ellipse cx="32" cy="43.5" rx="8.5" ry="6" fill="#fff7ed"/>` + eyes(35) + `<path d="M29.5 40.5h5l-2.5 3Z" fill="#fb7185"/>` + mouth(48),
  },
  {
    id: "lion",
    label: "Lion",
    kind: "wild",
    markup:
      bg("#fed7aa") + circle(32, 35, 25, "#b45309") + circle(17, 20, 5, "#fbbf24") + circle(47, 20, 5, "#fbbf24") + head("#fbbf24", 37, 16.5) +
      `<ellipse cx="32" cy="43.5" rx="8" ry="6" fill="#fef3c7"/>` + eyes(35, 7.5) + `<path d="M29.5 40h5l-2.5 3Z" fill="#78350f"/>` + mouth(47.5),
  },
  {
    id: "pig",
    label: "Pig",
    kind: "home",
    markup:
      bg("#fecdd3") + `<path d="M14 28 12 12l14 6Z" fill="#fb7185"/><path d="M50 28 52 12 38 18Z" fill="#fb7185"/>` + head("#fda4af") +
      `<ellipse cx="32" cy="43" rx="9" ry="6.5" fill="#fb7185"/><ellipse cx="28.5" cy="43" rx="1.6" ry="2.4" fill="#9f1239"/><ellipse cx="35.5" cy="43" rx="1.6" ry="2.4" fill="#9f1239"/>` +
      eyes(33.5, 9) + blush(40, 14.5, "#f43f5e"),
  },
  {
    id: "frog",
    label: "Frog",
    kind: "water",
    markup:
      bg("#bbf7d0") + `<ellipse cx="32" cy="40" rx="21" ry="17" fill="#4ade80"/>` + circle(21, 24, 8, "#4ade80") + circle(43, 24, 8, "#4ade80") +
      circle(21, 24, 5.5, "#fff") + circle(43, 24, 5.5, "#fff") + circle(21.8, 24.5, 2.8, INK) + circle(43.8, 24.5, 2.8, INK) +
      `<path d="M20 44q12 10 24 0" fill="none" stroke="#166534" stroke-width="2.2" stroke-linecap="round"/>` + circle(29, 37, 1, "#166534") + circle(35, 37, 1, "#166534") + blush(43, 17, "#f43f5e"),
  },
  {
    id: "monkey",
    label: "Monkey",
    kind: "wild",
    markup:
      bg("#fde68a") + circle(13, 36, 7, "#92400e") + circle(51, 36, 7, "#92400e") + circle(13, 36, 4, "#fcd9b6") + circle(51, 36, 4, "#fcd9b6") +
      head("#92400e", 35, 19) + `<path d="M20 36c0-5 5-7 8-5 2 1.5 6 1.5 8 0 3-2 8 0 8 5 0 10-8 16-12 16s-12-6-12-16Z" fill="#fcd9b6"/>` +
      eyes(37, 6.5) + circle(30, 43, 0.9, "#92400e") + circle(34, 43, 0.9, "#92400e") +
      `<path d="M28.5 47q3.5 3 7 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>`,
  },
  {
    id: "owl",
    label: "Owl",
    kind: "birds",
    markup:
      bg("#ddd6fe") + `<path d="M15 24 13 8l14 8Z" fill="#92400e"/><path d="M49 24 51 8 37 16Z" fill="#92400e"/>` + head("#a16207", 37, 19) +
      circle(23, 34, 9.5, "#fde68a") + circle(41, 34, 9.5, "#fde68a") + circle(23, 34, 6, "#fff") + circle(41, 34, 6, "#fff") +
      circle(24, 34.5, 3.2, INK) + circle(40, 34.5, 3.2, INK) + circle(25, 33.5, 1, "#fff") + circle(41, 33.5, 1, "#fff") +
      `<path d="M29 40h6l-3 6Z" fill="#f97316"/>`,
  },
  {
    id: "penguin",
    label: "Penguin",
    kind: "birds",
    markup:
      bg("#bae6fd") + head(INK, 37, 19) +
      `<path d="M16 38c0-8 6-12 10-12 3 0 4 2 6 2s3-2 6-2c4 0 10 4 10 12 0 9-8 15-16 15s-16-6-16-15Z" fill="#fff"/>` +
      eyes(36, 8) + `<path d="M28.5 41h7l-3.5 5Z" fill="#fb923c"/>` + blush(42.5, 14, "#fda4af"),
  },
  {
    id: "chick",
    label: "Chick",
    kind: "birds",
    markup:
      bg("#fef9c3") + `<path d="M32 18q-3-6 1-8 0 4 4 4-2 2-5 4Z" fill="#facc15"/>` + head("#fde047", 38, 19) + eyes(36, 8) +
      `<path d="M28.5 40.5h7l-3.5 4.5Z" fill="#fb923c"/>` + blush(43, 14, "#fb923c"),
  },
  {
    id: "hamster",
    label: "Hamster",
    kind: "home",
    markup:
      bg("#fed7aa") + circle(17, 21, 6, "#d6a06a") + circle(47, 21, 6, "#d6a06a") + circle(17, 21, 3.3, "#fda4af") + circle(47, 21, 3.3, "#fda4af") +
      `<ellipse cx="32" cy="38" rx="21" ry="18" fill="#e8b97e"/>` +
      `<path d="M13 42c4-5 9-6 19-6s15 1 19 6c-3 9-10 12-19 12S16 51 13 42Z" fill="#fff7ed"/>` +
      `<path d="M32 20c6 0 10 4 10 8-4-3-6-2-10-2s-6-1-10 2c0-4 4-8 10-8Z" fill="#c98a4b"/>` +
      eyes(35, 8.5) + nose(41, "#f472b6", 2.2, 1.6) + `<path d="M28.8 44.5q3.2 3 6.4 0" fill="none" stroke="${INK}" stroke-width="1.5" stroke-linecap="round"/>` +
      `<rect x="30.4" y="46.5" width="3.2" height="3" rx=".8" fill="#fff"/>`,
  },
  {
    id: "elephant",
    label: "Elephant",
    kind: "wild",
    markup:
      bg("#e0e7ff") + circle(13, 33, 11.5, "#a5b4c8") + circle(51, 33, 11.5, "#a5b4c8") + `<circle cx="13" cy="33" r="7" fill="#fda4af" opacity=".6"/><circle cx="51" cy="33" r="7" fill="#fda4af" opacity=".6"/>` +
      head("#b8c4d6", 35, 18) + `<path d="M26 42c0 11 2 15 8 15 3 0 4-3 2-4-3 0-4-2-4-11Z" fill="#b8c4d6"/>` +
      `<path d="M28 47h4M29 51h4" stroke="#8b9bb4" stroke-width="1.2" stroke-linecap="round"/>` + eyes(33, 9),
  },
  {
    id: "wolf",
    label: "Wolf",
    kind: "wild",
    markup:
      bg("#cbd5e1") + `<path d="M14 32 13 8l17 12Z" fill="#64748b"/><path d="M50 32 51 8 34 20Z" fill="#64748b"/><path d="M18 26l-.5-11 8 7Z" fill="#f1f5f9"/><path d="M46 26l.5-11-8 7Z" fill="#f1f5f9"/>` +
      `<path d="M12 36c0-11 9-18 20-18s20 7 20 18c0 11-9 19-20 19S12 47 12 36Z" fill="#94a3b8"/>` +
      `<path d="M32 36c-6 0-12 3-12 9 0 5 5 8 12 8s12-3 12-8c0-6-6-9-12-9Z" fill="#f1f5f9"/>` + eyes(33, 9) + nose(42, INK, 3.4, 2.4) + mouth(47.5),
  },
  {
    id: "raccoon",
    label: "Raccoon",
    kind: "wild",
    markup:
      bg("#e9d5ff") + circle(16, 21, 6.5, "#52525b") + circle(48, 21, 6.5, "#52525b") + circle(16, 21, 3, "#d4d4d8") + circle(48, 21, 3, "#d4d4d8") +
      head("#a1a1aa") + `<path d="M13 34c3-4 8-5 12-3l7 2 7-2c4-2 9-1 12 3-1 6-6 8-11 7l-8-2-8 2c-5 1-10-1-11-7Z" fill="#3f3f46"/>` +
      `<ellipse cx="32" cy="45" rx="8" ry="6" fill="#f4f4f5"/>` +
      circle(23, 35, 2.6, "#fff") + circle(41, 35, 2.6, "#fff") + circle(23.5, 35.2, 1.3, INK) + circle(41.5, 35.2, 1.3, INK) +
      nose(42.5, INK, 3, 2.1) + mouth(47.5),
  },
  {
    id: "parrot",
    label: "Parrot",
    kind: "birds",
    markup:
      bg("#a7f3d0") + `<path d="M27 21q0-10 6-13-1 6 2 8 3-5 9-5-4 4-5 10Z" fill="#facc15"/>` + head("#ef4444", 37, 18) +
      circle(23, 35, 6.5, "#fff") + circle(41, 35, 6.5, "#fff") + eyes(35, 9) +
      `<path d="M26 41q6-4 12 0 1 7-6 12-7-5-6-12Z" fill="#fbbf24"/><path d="M29.5 47q2.5 2 5 0-.5 3.5-2.5 4.5-2-1-2.5-4.5Z" fill="#78350f"/>` +
      `<path d="M15 44q2 7 7 10M49 44q-2 7-7 10" stroke="#2563eb" stroke-width="3" stroke-linecap="round" fill="none"/>`,
  },
  {
    id: "flamingo",
    label: "Flamingo",
    kind: "birds",
    markup:
      bg("#fce7f3") + `<path d="M30 20q-2-8 2-11 0 5 3 6Z" fill="#f472b6"/>` + head("#f9a8d4", 37, 17) + eyes(35, 8) + blush(42, 12.5, "#ec4899") +
      `<path d="M26 40h12q0 6-4 10-2 2-4 0-4-4-4-10Z" fill="#fff"/><path d="M29.2 46.5h5.6q-.8 3-2.8 4.6-2-1.6-2.8-4.6Z" fill="${INK}"/>`,
  },
  {
    id: "duck",
    label: "Duck",
    kind: "birds",
    markup:
      bg("#bfdbfe") + `<path d="M8 64c2-11 11-13 24-13s22 2 24 13Z" fill="#92400e"/>` + head("#16a34a", 36, 18) + `<path d="M19 50.5q13 5 26 0" stroke="#fff" stroke-width="2.4" fill="none" stroke-linecap="round"/>` +
      circle(23.5, 33.5, 3.4, "#fff") + circle(40.5, 33.5, 3.4, "#fff") + eyes(34, 8.5) +
      `<ellipse cx="32" cy="43" rx="9.5" ry="4.8" fill="#facc15"/><path d="M24 43h16" stroke="#ca8a04" stroke-width="1.2" stroke-linecap="round"/>`,
  },
  {
    id: "eagle",
    label: "Eagle",
    kind: "birds",
    markup:
      bg("#bae6fd") + `<path d="M6 64c2-13 11-17 26-17s24 4 26 17Z" fill="#78350f"/>` + head("#ffffff", 34, 17) +
      `<path d="M19 29l9 3M45 29l-9 3" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/>` + eyes(35, 8) +
      `<path d="M27 40h10q3 0 3 4 0 5-6 8 1-3-1-4h-3q-3-2-3-8Z" fill="#facc15"/>`,
  },
  {
    id: "toucan",
    label: "Toucan",
    kind: "birds",
    markup:
      bg("#fef08a") + head(INK, 35, 18) + `<ellipse cx="32" cy="33" rx="12" ry="7" fill="#fff"/>` +
      circle(23.5, 33, 4, "#38bdf8") + circle(40.5, 33, 4, "#38bdf8") + eyes(33, 8.5) +
      `<path d="M22 39q10-4 20 0 2 10-10 19-12-9-10-19Z" fill="#f97316"/><path d="M22 39q10-4 20 0l-.4 3.2q-9.6-3.4-19.2 0Z" fill="#facc15"/>` +
      `<path d="M29 54q3 4 6 0-1 2.5-3 4-2-1.5-3-4Z" fill="${INK}"/>`,
  },
  {
    id: "puffin",
    label: "Puffin",
    kind: "birds",
    markup:
      bg("#cffafe") + head(INK, 36, 19) + `<ellipse cx="32" cy="38" rx="14" ry="12" fill="#fff"/>` + eyes(35, 7.5) +
      `<path d="M24 32l3-2M40 32l-3-2" stroke="#ef4444" stroke-width="1.6" stroke-linecap="round"/>` +
      `<path d="M27 40h10l-1.4 6q-3.6 5-7.2 0Z" fill="#f97316"/><path d="M27 40h10l-.4 2H27.4Z" fill="#64748b"/><path d="M29 45h6" stroke="#facc15" stroke-width="1.3" stroke-linecap="round"/>`,
  },
  {
    id: "peacock",
    label: "Peacock",
    kind: "birds",
    markup:
      bg("#ccfbf1") + circle(32, 42, 27, "#059669") +
      [[9, 40], [13, 25], [23, 16], [41, 16], [51, 25], [55, 40]].map(([x, y]) => circle(x, y, 4, "#fbbf24") + circle(x, y, 2, "#1d4ed8")).join("") +
      head("#2563eb", 38, 16) + `<path d="M32 22v-6M28 22.5l-2-5M36 22.5l2-5" stroke="#1d4ed8" stroke-width="1.4" stroke-linecap="round"/>` +
      circle(32, 15.5, 2, "#0ea5e9") + circle(26, 17, 2, "#0ea5e9") + circle(38, 17, 2, "#0ea5e9") +
      `<path d="M20 34q4-3 8 0M36 34q4-3 8 0" stroke="#fff" stroke-width="2" fill="none" stroke-linecap="round"/>` + eyes(37.5, 8) +
      `<path d="M30 42h4l-2 4Z" fill="#e7e5e4"/>`,
  },
  {
    id: "hen",
    label: "Hen",
    kind: "birds",
    markup:
      bg("#fee2e2") + circle(27, 20, 4.5, "#ef4444") + circle(32, 17, 5, "#ef4444") + circle(37, 20, 4.5, "#ef4444") + head("#ffffff", 37, 18) +
      eyes(35, 8) + `<path d="M28.5 40h7l-3.5 4.5Z" fill="#f59e0b"/><ellipse cx="32" cy="48" rx="2.4" ry="3.3" fill="#ef4444"/>` + blush(42, 13, "#fb7185"),
  },
  {
    id: "cow",
    label: "Cow",
    kind: "home",
    markup:
      bg("#d9f99d") + `<path d="M21 21q-7-2-7-10 4 5 10 6Z" fill="#e7e5e4"/><path d="M43 21q7-2 7-10-4 5-10 6Z" fill="#e7e5e4"/>` +
      `<ellipse cx="13" cy="30" rx="7" ry="4" fill="#fff" transform="rotate(-20 13 30)"/><ellipse cx="51" cy="30" rx="7" ry="4" fill="#fff" transform="rotate(20 51 30)"/>` +
      `<ellipse cx="14" cy="30" rx="4" ry="2" fill="#fda4af" transform="rotate(-20 14 30)"/><ellipse cx="50" cy="30" rx="4" ry="2" fill="#fda4af" transform="rotate(20 50 30)"/>` +
      `<ellipse cx="32" cy="36" rx="16" ry="18" fill="#fff"/><path d="M36 19c6 0 12 4 12 11-4 1-9-1-11-5Z" fill="${INK}"/>` + eyes(34, 8) +
      `<ellipse cx="32" cy="47" rx="12" ry="7.5" fill="#fbcfe8"/><ellipse cx="27.5" cy="47" rx="1.8" ry="2.6" fill="#9d174d"/><ellipse cx="36.5" cy="47" rx="1.8" ry="2.6" fill="#9d174d"/>`,
  },
  {
    id: "sheep",
    label: "Sheep",
    kind: "home",
    markup:
      bg("#bae6fd") + [[20, 24, 8], [32, 19, 9], [44, 24, 8], [15, 35, 7], [49, 35, 7], [32, 28, 10]].map(([x, y, r]) => circle(x, y, r, "#fff")).join("") +
      `<ellipse cx="14" cy="38" rx="6" ry="3.2" fill="#e7cfb4" transform="rotate(-20 14 38)"/><ellipse cx="50" cy="38" rx="6" ry="3.2" fill="#e7cfb4" transform="rotate(20 50 38)"/>` +
      `<ellipse cx="32" cy="41" rx="12" ry="14" fill="#f5e6d3"/>` + circle(26, 28, 5, "#fff") + circle(32, 26, 5.5, "#fff") + circle(38, 28, 5, "#fff") +
      eyes(39, 6.5) + nose(46, "#a16207", 2.4, 1.7) + mouth(50.5) + blush(45, 9.5),
  },
  {
    id: "giraffe",
    label: "Giraffe",
    kind: "wild",
    markup:
      bg("#fef9c3") + `<path d="M25 21v-9M39 21v-9" stroke="#b45309" stroke-width="3" stroke-linecap="round"/>` + circle(25, 11, 3.2, "#78350f") + circle(39, 11, 3.2, "#78350f") +
      `<ellipse cx="15" cy="27" rx="6.5" ry="3.5" fill="#fbbf24" transform="rotate(-20 15 27)"/><ellipse cx="49" cy="27" rx="6.5" ry="3.5" fill="#fbbf24" transform="rotate(20 49 27)"/>` +
      `<ellipse cx="32" cy="35" rx="15" ry="16" fill="#fbbf24"/>` + circle(23, 25, 3, "#d97706") + circle(41, 27, 2.6, "#d97706") + circle(36, 21, 2, "#d97706") + circle(20, 33, 2, "#d97706") +
      `<ellipse cx="32" cy="46" rx="11.5" ry="8" fill="#fde68a"/>` + eyes(33.5, 7.5) +
      circle(28, 45, 1.3, "#92400e") + circle(36, 45, 1.3, "#92400e") + `<path d="M29 49.5q3 2.5 6 0" fill="none" stroke="${INK}" stroke-width="1.5" stroke-linecap="round"/>`,
  },
  {
    id: "zebra",
    label: "Zebra",
    kind: "wild",
    markup:
      bg("#e9d5ff") + `<path d="M17 28 16 10l11 10Z" fill="#fff"/><path d="M47 28 48 10 37 20Z" fill="#fff"/><path d="M16.6 16 16 10l5 4.5Z" fill="${INK}"/><path d="M47.4 16 48 10l-5 4.5Z" fill="${INK}"/>` +
      `<path d="M25 21q7-12 14 0Z" fill="${INK}"/><ellipse cx="32" cy="36" rx="16" ry="18" fill="#fff"/>` +
      `<path d="M17 30q5 1 7 4M16 38q5 0 7 3M47 30q-5 1-7 4M48 38q-5 0-7 3M28 19q2 4 1 8M36 19q-2 4-1 8M32 18v6" stroke="${INK}" stroke-width="2.4" stroke-linecap="round" fill="none"/>` +
      eyes(34, 8) + `<ellipse cx="32" cy="47" rx="10" ry="7" fill="#3f3f46"/>` + circle(28, 46, 1.4, "#a1a1aa") + circle(36, 46, 1.4, "#a1a1aa"),
  },
  {
    id: "sloth",
    label: "Sloth",
    kind: "wild",
    markup:
      bg("#d9f99d") + head("#a8a29e", 36, 19) + `<ellipse cx="32" cy="38" rx="15" ry="12" fill="#f5f5f4"/>` +
      `<ellipse cx="23" cy="37" rx="6.5" ry="3.8" fill="#78716c" transform="rotate(20 23 37)"/><ellipse cx="41" cy="37" rx="6.5" ry="3.8" fill="#78716c" transform="rotate(-20 41 37)"/>` +
      circle(23.5, 36.5, 3.6, "#fff") + circle(40.5, 36.5, 3.6, "#fff") + eyes(36.5, 8.5) + nose(42, INK, 3, 2.1) + `<path d="M28.5 46q3.5 3 7 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>`,
  },
  {
    id: "hedgehog",
    label: "Hedgehog",
    kind: "wild",
    markup:
      bg("#fecaca") + `<path d="M7 42 11 29 7 21l9-2 1-10 9 3 6-7 6 7 9-3 1 10 9 2-4 8 4 13Z" fill="#78350f"/>` +
      `<ellipse cx="32" cy="42" rx="16" ry="13" fill="#f5deb3"/>` + eyes(39, 7) + nose(47, INK, 2.6, 2) + blush(44, 11.5),
  },
  {
    id: "otter",
    label: "Otter",
    kind: "water",
    markup:
      bg("#bfdbfe") + circle(17, 23, 4.5, "#92400e") + circle(47, 23, 4.5, "#92400e") + head("#a16207", 36, 18) +
      `<ellipse cx="32" cy="42" rx="12" ry="9" fill="#e7c9a0"/>` + eyes(33, 8) + nose(39.5, INK, 3.4, 2.3) + mouth(44.5) +
      `<path d="M21 41h-6M21 44l-5 1.5M43 41h6M43 44l5 1.5" stroke="#78350f" stroke-width="1.1" stroke-linecap="round"/>`,
  },
  {
    id: "seal",
    label: "Seal",
    kind: "water",
    markup:
      bg("#a5f3fc") + head("#94a3b8", 36, 19) + eyes(33, 9) + circle(28.5, 43, 4.6, "#cbd5e1") + circle(35.5, 43, 4.6, "#cbd5e1") + nose(39.5, INK, 3, 2) +
      circle(26.5, 42.5, 0.7, "#475569") + circle(28.5, 44.5, 0.7, "#475569") + circle(37.5, 42.5, 0.7, "#475569") + circle(35.5, 44.5, 0.7, "#475569") + blush(40, 15),
  },
  {
    id: "whale",
    label: "Whale",
    kind: "water",
    markup:
      bg("#bae6fd") + `<path d="M32 22v-7M32 15q-4-4-8-2M32 15q4-4 8-2" stroke="#3b82f6" stroke-width="2.2" fill="none" stroke-linecap="round"/>` +
      `<path d="M8 41c0-13 11-19 24-19s24 6 24 19c0 8-9 14-24 14S8 49 8 41Z" fill="#3b82f6"/>` +
      `<path d="M11 45c6 4 13 5 21 5s15-1 21-5c-2 6-9 10-21 10s-19-4-21-10Z" fill="#dbeafe"/>` +
      eyes(37, 10) + `<path d="M28.5 43q3.5 3 7 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>` + blush(42, 15),
  },
  {
    id: "octopus",
    label: "Octopus",
    kind: "water",
    markup:
      bg("#fae8ff") + `<path d="M17 40q-3 9-9 11M24 44q-1 9-6 13M32 45v13M40 44q1 9 6 13M47 40q3 9 9 11" stroke="#a855f7" stroke-width="5.5" stroke-linecap="round" fill="none"/>` +
      `<ellipse cx="32" cy="31" rx="17" ry="17" fill="#a855f7"/>` + circle(24, 21, 2, "#d8b4fe") + circle(40, 19, 1.5, "#d8b4fe") +
      eyes(33, 7.5) + `<path d="M29 39q3 2.5 6 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>` + blush(37.5, 12, "#f472b6"),
  },
  {
    id: "turtle",
    label: "Turtle",
    kind: "water",
    markup:
      bg("#ccfbf1") + `<path d="M6 58c0-18 12-30 26-30s26 12 26 30Z" fill="#15803d"/>` +
      `<path d="M14 50l8-6 10 2 10-2 8 6M22 44l-2-8M42 44l2-8M32 46v12" stroke="#166534" stroke-width="2" fill="none" stroke-linecap="round"/>` +
      circle(32, 33, 14, "#86efac") + eyes(32, 6.5) + `<path d="M29 38q3 2.5 6 0" fill="none" stroke="${INK}" stroke-width="1.6" stroke-linecap="round"/>` + blush(36, 10),
  },
  {
    id: "hippo",
    label: "Hippo",
    kind: "wild",
    markup:
      bg("#ede9fe") + circle(19, 19, 4.5, "#8b5cf6") + circle(45, 19, 4.5, "#8b5cf6") + circle(19, 19, 2.2, "#f9a8d4") + circle(45, 19, 2.2, "#f9a8d4") +
      `<ellipse cx="32" cy="31" rx="15" ry="13" fill="#a78bfa"/>` + eyes(28, 6.5) +
      `<ellipse cx="32" cy="45" rx="19" ry="12" fill="#c4b5fd"/><ellipse cx="25" cy="41" rx="2" ry="3" fill="#6d28d9"/><ellipse cx="39" cy="41" rx="2" ry="3" fill="#6d28d9"/>` +
      `<rect x="26" y="51" width="3.5" height="4" rx="1" fill="#fff"/><rect x="34.5" y="51" width="3.5" height="4" rx="1" fill="#fff"/>` + blush(47, 15.5, "#f472b6"),
  },
] as const;

export type AvatarId = (typeof AVATARS)[number]["id"];
export type AvatarKind = (typeof AVATARS)[number]["kind"];

/** The collection's filters, in order; `words` are other things people search for to find them. */
export const AVATAR_KINDS: { id: AvatarKind; label: string; words: string }[] = [
  { id: "birds", label: "Birds", words: "birds feathers" },
  { id: "wild", label: "Wild", words: "wild jungle safari forest" },
  { id: "home", label: "Pets & farm", words: "pets farm home" },
  { id: "water", label: "Water", words: "water sea ocean river" },
];

/** The avatars of one kind (or all) whose name or kind has the search in it. */
export function findAvatars(query: string, kind?: AvatarKind) {
  const q = query.trim().toLowerCase();
  return AVATARS.filter((a) => {
    if (kind && a.kind !== kind) return false;
    if (!q) return true;
    const k = AVATAR_KINDS.find((k) => k.id === a.kind)!;
    return `${a.label} ${k.label} ${k.words}`.toLowerCase().includes(q);
  });
}

/**
 * A few avatars to offer without opening the whole collection: any your name mentions ("Fox's laptop"),
 * the one you'd have by default, then a handful that change each day so the rest of the collection gets seen.
 */
export function suggestedAvatars(count: number, name = "", seed = ""): AvatarId[] {
  const picks = new Set<AvatarId>();
  const words: string[] = name.toLowerCase().match(/\p{L}+/gu) ?? [];
  for (const a of AVATARS) if (words.includes(a.id)) picks.add(a.id);
  if (seed) picks.add(defaultAvatar(seed));
  const today = new Date().toDateString() + seed;
  const shuffled = [...AVATARS].sort((a, b) => hashOf(today + a.id) - hashOf(today + b.id));
  for (const a of shuffled) picks.add(a.id);
  return [...picks].slice(0, count);
}

/** A device's avatar when it hasn't chosen: one of the set, picked from its id so it stays the same everywhere. */
export function defaultAvatar(seed: string): AvatarId {
  return AVATARS[hashOf(seed) % DEFAULT_POOL].id;
}

/** Only the first twenty are dealt out as defaults, so adding avatars never changes anyone's. */
const DEFAULT_POOL = 20;

function hashOf(text: string): number {
  let hash = 0;
  for (let i = 0; i < text.length; i++) hash = (hash * 31 + text.charCodeAt(i)) >>> 0;
  return hash;
}

const markupOf = (id: AvatarId) => AVATARS.find((a) => a.id === id)!.markup;

/** An avatar's artwork, sized by its parent. */
export function AvatarArt({ id, className }: { id: AvatarId; className?: string }) {
  return <svg viewBox="0 0 64 64" aria-hidden className={className} dangerouslySetInnerHTML={{ __html: markupOf(id) }} />;
}

const PICTURE_SIZE = 256;

/** The picture other devices get for a chosen avatar: the artwork as a square JPEG, like any profile photo. */
export async function avatarPicture(id: AvatarId): Promise<Blob> {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" width="${PICTURE_SIZE}" height="${PICTURE_SIZE}">${markupOf(id)}</svg>`;
  const url = URL.createObjectURL(new Blob([svg], { type: "image/svg+xml" }));
  try {
    const image = new Image();
    image.src = url;
    await image.decode();
    return await toJpeg(image, 0, 0, PICTURE_SIZE, PICTURE_SIZE);
  } finally {
    URL.revokeObjectURL(url);
  }
}

/** The middle square of a photo, 256px across as a JPEG: small enough to show everywhere instantly. */
/** The square of a photo starting at (sx, sy), `side` pixels wide, as an avatar picture. */
export async function cropPhoto(file: File, sx: number, sy: number, side: number): Promise<Blob> {
  const image = await createImageBitmap(file);
  try {
    return await toJpeg(image, sx, sy, side, side);
  } finally {
    image.close();
  }
}

async function toJpeg(source: CanvasImageSource, sx: number, sy: number, sw: number, sh: number): Promise<Blob> {
  const canvas = document.createElement("canvas");
  canvas.width = canvas.height = PICTURE_SIZE;
  const context = canvas.getContext("2d")!;
  context.imageSmoothingQuality = "high";
  context.drawImage(source, sx, sy, sw, sh, 0, 0, PICTURE_SIZE, PICTURE_SIZE);
  return new Promise((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error("Couldn't make the picture"))), "image/jpeg", 0.9),
  );
}
