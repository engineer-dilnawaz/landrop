/**
 * The pictures a group can have: flat drawings on a 64×64 square, in the avatars' style. A group keeps only the
 * id, so every member draws the same one. `words` are what a group's name may say that suggests it.
 */

const INK = "#1f2937";
const bg = (colour: string) => `<rect width="64" height="64" fill="${colour}"/>`;
const circle = (cx: number, cy: number, r: number, fill: string) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${fill}"/>`;

export const GROUP_ICONS = [
  {
    id: "people",
    label: "Group",
    words: "group team crew gang everyone",
    markup:
      bg("#c7d2fe") + circle(20, 26, 7, "#818cf8") + `<path d="M8 50c0-8 5-13 12-13s12 5 12 13Z" fill="#818cf8"/>` +
      circle(44, 26, 7, "#818cf8") + `<path d="M32 50c0-8 5-13 12-13s12 5 12 13Z" fill="#818cf8"/>` +
      circle(32, 30, 8.5, "#4f46e5") + `<path d="M17 58c0-10 7-16 15-16s15 6 15 16Z" fill="#4f46e5"/>`,
  },
  {
    id: "family",
    label: "Family",
    words: "family mum mom dad parents kids fam brothers sisters cousins",
    markup:
      bg("#fecdd3") + `<path d="M32 52 15 36a10 10 0 0 1 17-13 10 10 0 0 1 17 13Z" fill="#f43f5e"/>` +
      `<path d="M23.5 36 32 28.5l8.5 7.5v8H23.5Z" fill="#fff"/><rect x="30" y="39" width="4" height="5" fill="#f43f5e"/>`,
  },
  {
    id: "home",
    label: "Home",
    words: "home house flat flatmates roommates neighbours",
    markup:
      bg("#fed7aa") + `<rect x="40" y="16" width="5" height="10" fill="#9a3412"/><path d="M9 32 32 13l23 19Z" fill="#ea580c"/>` +
      `<rect x="15" y="30" width="34" height="22" fill="#fff7ed"/><rect x="28" y="38" width="8" height="14" rx="1.5" fill="#9a3412"/>` +
      `<rect x="19" y="35" width="6" height="6" rx="1" fill="#38bdf8"/><rect x="39" y="35" width="6" height="6" rx="1" fill="#38bdf8"/>`,
  },
  {
    id: "work",
    label: "Work",
    words: "work office job colleagues business meeting project",
    markup:
      bg("#bfdbfe") + `<path d="M25 23v-4a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v4" fill="none" stroke="#78350f" stroke-width="3.5"/>` +
      `<rect x="11" y="22" width="42" height="29" rx="5" fill="#92400e"/><rect x="11" y="33" width="42" height="4" fill="#78350f"/>` +
      `<rect x="28" y="31" width="8" height="8" rx="1.5" fill="#fbbf24"/>`,
  },
  {
    id: "chat",
    label: "Friends",
    words: "friends chat besties buddies mates talk",
    markup:
      bg("#bbf7d0") + `<path d="M9 18a6 6 0 0 1 6-6h20a6 6 0 0 1 6 6v11a6 6 0 0 1-6 6H20l-7 6v-6.5A6 6 0 0 1 9 29Z" fill="#16a34a"/>` +
      `<path d="M55 31a6 6 0 0 0-6-6H30a6 6 0 0 0-6 6v10a6 6 0 0 0 6 6h14l7 6v-6.6a6 6 0 0 0 4-5.4Z" fill="#fff"/>` +
      circle(33, 36, 2.2, "#16a34a") + circle(39.5, 36, 2.2, "#16a34a") + circle(46, 36, 2.2, "#16a34a"),
  },
  {
    id: "games",
    label: "Games",
    words: "games gaming play xbox playstation fifa squad",
    markup:
      bg("#ddd6fe") + `<path d="M15 23h34c6 0 9 6 10 14s-1 14-6 14c-4 0-6-4-9-8H20c-3 4-5 8-9 8-5 0-7-6-6-14s4-14 10-14Z" fill="#7c3aed"/>` +
      `<path d="M17 33h3.5v-3.5h3V33H27v3h-3.5v3.5h-3V36H17Z" fill="#fff"/>` +
      circle(43, 31, 2.5, "#fbbf24") + circle(48, 35.5, 2.5, "#f472b6") + circle(43, 40, 2.5, "#34d399") + circle(38, 35.5, 2.5, "#38bdf8"),
  },
  {
    id: "music",
    label: "Music",
    words: "music band songs playlist concert choir",
    markup:
      bg("#fbcfe8") + `<path d="M25 46V20l23-6v27" fill="none" stroke="#be185d" stroke-width="4" stroke-linejoin="round"/>` +
      `<path d="M25 26l23-6" stroke="#be185d" stroke-width="4"/>` +
      `<ellipse cx="20" cy="46" rx="6.5" ry="5" fill="#be185d" transform="rotate(-20 20 46)"/><ellipse cx="43" cy="41" rx="6.5" ry="5" fill="#be185d" transform="rotate(-20 43 41)"/>`,
  },
  {
    id: "study",
    label: "Study",
    words: "study school class uni university college homework exam books",
    markup:
      bg("#fef3c7") + `<rect x="12" y="41" width="40" height="10" rx="2" fill="#2563eb"/><rect x="15" y="31" width="36" height="10" rx="2" fill="#16a34a"/>` +
      `<rect x="13" y="21" width="34" height="10" rx="2" fill="#dc2626"/><path d="M44 46h6M45 36h4M39 26h6" stroke="#fff" stroke-width="2" stroke-linecap="round"/>` +
      `<path d="M30 21q0-6 5-8" stroke="#16a34a" stroke-width="2" fill="none" stroke-linecap="round"/>`,
  },
  {
    id: "travel",
    label: "Trip",
    words: "trip travel holiday flight vacation tour journey",
    markup:
      bg("#bae6fd") + `<path d="M8 22a5 5 0 0 1 9-3 4 4 0 0 1 6 3Z" fill="#fff"/><path d="M41 52a5 5 0 0 1 9-3 4 4 0 0 1 6 3Z" fill="#fff"/>` +
      `<g transform="rotate(45 32 32)"><rect x="29" y="9" width="6" height="44" rx="3" fill="#fff"/><path d="M32 25 11 38v4l21-6 21 6v-4Z" fill="#fff"/>` +
      `<path d="M32 45l-8 5v3l8-2 8 2v-3Z" fill="#fff"/><rect x="30.5" y="13" width="3" height="5" rx="1.5" fill="#0284c7"/></g>`,
  },
  {
    id: "sport",
    label: "Sport",
    words: "sport football soccer match team cricket league",
    markup:
      bg("#a7f3d0") + circle(32, 32, 20, "#fff") + `<path d="M32 24l7 5-2.7 8h-8.6L25 29Z" fill="${INK}"/>` +
      `<path d="M32 24v-8M39 29l8-3M36.3 37l5 7M27.7 37l-5 7M25 29l-8-3" stroke="${INK}" stroke-width="2"/>` +
      `<path d="M28 12.4 32 16l4-3.6 1 0M47 26l4.5 2.5M41.3 44l1 7M22.7 44l-1 7M17 26l-4.5 2.5" stroke="${INK}" stroke-width="2" fill="none" stroke-linecap="round"/>`,
  },
  {
    id: "food",
    label: "Food",
    words: "food dinner lunch pizza eat recipes cooking brunch",
    markup:
      bg("#fef9c3") + `<path d="M32 54 12 17q20-8 40 0Z" fill="#fbbf24"/><path d="M12 17q20-8 40 0l-2 4.5q-18-7-36 0Z" fill="#b45309"/>` +
      circle(26, 27, 3.6, "#dc2626") + circle(37.5, 28, 3.6, "#dc2626") + circle(31, 39, 3.2, "#dc2626") + circle(33, 47, 1.6, "#16a34a") + circle(24, 34, 1.4, "#16a34a"),
  },
  {
    id: "coffee",
    label: "Coffee",
    words: "coffee cafe tea break chill hangout",
    markup:
      bg("#e7e5e4") + `<path d="M23 20q-3-4 0-8M30 20q-3-4 0-8M37 20q-3-4 0-8" stroke="#a8a29e" stroke-width="2.2" fill="none" stroke-linecap="round"/>` +
      `<path d="M44 30h3a6 6 0 0 1 0 12h-3" fill="none" stroke="#c2410c" stroke-width="4"/>` +
      `<path d="M14 25h30v17a10 10 0 0 1-10 10H24a10 10 0 0 1-10-10Z" fill="#ea580c"/><rect x="14" y="25" width="30" height="4" fill="#78350f"/>` +
      `<path d="M29 43l-4-4a2.3 2.3 0 0 1 4-2.4 2.3 2.3 0 0 1 4 2.4Z" fill="#fff"/>`,
  },
  {
    id: "party",
    label: "Party",
    words: "party birthday celebration bday wedding event",
    markup:
      bg("#fae8ff") + `<path d="M22 33q3 10 10 21M42 31q-3 10-10 23M32 29v25" stroke="#a1a1aa" stroke-width="1.3" fill="none"/>` +
      `<ellipse cx="21" cy="23" rx="8" ry="10" fill="#f43f5e"/><ellipse cx="43" cy="21" rx="8" ry="10" fill="#3b82f6"/><ellipse cx="32" cy="19" rx="8" ry="10" fill="#facc15"/>` +
      `<ellipse cx="18" cy="19" rx="1.8" ry="3" fill="#fff" opacity=".6"/><ellipse cx="29" cy="15" rx="1.8" ry="3" fill="#fff" opacity=".6"/><ellipse cx="40" cy="17" rx="1.8" ry="3" fill="#fff" opacity=".6"/>`,
  },
  {
    id: "code",
    label: "Code",
    words: "code dev developers engineering tech it programming hackathon",
    markup:
      bg("#cbd5e1") + `<rect x="12" y="14" width="40" height="28" rx="3" fill="#1e293b"/><path d="M6 45h52l-3 6H9Z" fill="#64748b"/>` +
      `<path d="M25 22l-5 6 5 6M39 22l5 6-5 6M34.5 20l-5 16" stroke="#4ade80" stroke-width="2.4" fill="none" stroke-linecap="round" stroke-linejoin="round"/>`,
  },
  {
    id: "camera",
    label: "Photos",
    words: "photos pictures camera photography memories pics",
    markup:
      bg("#ccfbf1") + `<path d="M22 21l3-6h14l3 6Z" fill="#0f766e"/><rect x="9" y="20" width="46" height="32" rx="6" fill="#0f766e"/>` +
      circle(32, 36, 11, "#fff") + circle(32, 36, 7, "#134e4a") + circle(34.5, 33.5, 2, "#fff") + circle(47, 26, 2.2, "#fbbf24"),
  },
  {
    id: "movies",
    label: "Movies",
    words: "movies movie film cinema series tv netflix watch",
    markup:
      bg("#fecaca") + `<rect x="10" y="27" width="44" height="25" rx="3" fill="#1f2937"/>` +
      `<g transform="rotate(-12 10 25)"><rect x="10" y="16" width="44" height="8" rx="2" fill="#1f2937"/><path d="M18 16l-4 8M28 16l-4 8M38 16l-4 8M48 16l-4 8" stroke="#fff" stroke-width="3"/></g>` +
      `<path d="M16 35h20M16 41h14M16 46h24" stroke="#fff" stroke-width="2.2" stroke-linecap="round" opacity=".7"/>`,
  },
  {
    id: "ideas",
    label: "Ideas",
    words: "ideas brainstorm plans thoughts",
    markup:
      bg("#e0e7ff") + `<path d="M10 26H6M58 26h-4M14 12l-3-3M50 12l3-3" stroke="#ca8a04" stroke-width="2.4" stroke-linecap="round"/>` +
      `<path d="M32 10a15 15 0 0 1 9 27c-2 2-3 4-3 7H26c0-3-1-5-3-7a15 15 0 0 1 9-27Z" fill="#facc15"/>` +
      `<rect x="26" y="45" width="12" height="4" rx="1" fill="#71717a"/><rect x="27.5" y="50" width="9" height="4" rx="1.5" fill="#52525b"/>` +
      `<path d="M25 23a8 8 0 0 1 6-6" stroke="#fff" stroke-width="2.4" fill="none" stroke-linecap="round"/>`,
  },
  {
    id: "nature",
    label: "Outdoors",
    words: "outdoors nature hiking garden park camping walk",
    markup:
      bg("#d9f99d") + `<ellipse cx="32" cy="54" rx="18" ry="3" fill="#84cc16"/><rect x="29" y="36" width="6" height="18" rx="2" fill="#92400e"/>` +
      circle(32, 21, 11, "#16a34a") + circle(21.5, 30, 9, "#16a34a") + circle(42.5, 30, 9, "#16a34a") + circle(32, 33, 10, "#15803d"),
  },
  {
    id: "star",
    label: "Favourites",
    words: "favourites favorites star best vip important",
    markup:
      bg("#fde68a") + `<path d="M32 9l7 14 15.5 2.3-11.2 11 2.6 15.4L32 44.4l-13.9 7.3 2.6-15.4-11.2-11L25 23Z" fill="#f59e0b"/>` +
      circle(27.5, 32, 2, INK) + circle(36.5, 32, 2, INK) + `<path d="M29.5 37q2.5 2.2 5 0" stroke="${INK}" stroke-width="1.6" fill="none" stroke-linecap="round"/>`,
  },
  {
    id: "pets",
    label: "Pets",
    words: "pets dog dogs cat cats puppy animals",
    markup:
      bg("#ffedd5") + `<path d="M32 33c7 0 13 6 13 12 0 5-4 7-8 6-3-1-4-2-5-2s-2 1-5 2c-4 1-8-1-8-6 0-6 6-12 13-12Z" fill="#9a3412"/>` +
      `<ellipse cx="18" cy="29" rx="4.5" ry="6" fill="#9a3412" transform="rotate(-20 18 29)"/><ellipse cx="26.5" cy="19.5" rx="4.5" ry="6" fill="#9a3412"/>` +
      `<ellipse cx="37.5" cy="19.5" rx="4.5" ry="6" fill="#9a3412"/><ellipse cx="46" cy="29" rx="4.5" ry="6" fill="#9a3412" transform="rotate(20 46 29)"/>`,
  },
  {
    id: "shopping",
    label: "Shopping",
    words: "shopping shop groceries buy deals market",
    markup:
      bg("#ffe4e6") + `<path d="M24 28v-6a8 8 0 0 1 16 0v6" stroke="#9f1239" stroke-width="3.5" fill="none" stroke-linecap="round"/>` +
      `<path d="M14 24h36l-3 30H17Z" fill="#e11d48"/>` + circle(24, 31, 2, "#9f1239") + circle(40, 31, 2, "#9f1239"),
  },
  {
    id: "rocket",
    label: "Launch",
    words: "launch startup rocket goals side project",
    markup:
      bg("#1e3a8a") + circle(12, 14, 1.2, "#fff") + circle(52, 20, 1.4, "#fff") + circle(48, 50, 1, "#fff") + circle(14, 44, 1, "#fff") +
      `<path d="M26 40h12l-2 9-4 7-4-7Z" fill="#f97316"/><path d="M29 40h6l-1 6-2 4-2-4Z" fill="#facc15"/>` +
      `<path d="M22 31l-7 10v6l8-4ZM42 31l7 10v6l-8-4Z" fill="#ef4444"/><path d="M32 7c8 6 11 16 10 33H22C21 23 24 13 32 7Z" fill="#fff"/>` +
      circle(32, 23, 5.5, "#1e3a8a") + circle(32, 23, 3.8, "#38bdf8"),
  },
  {
    id: "beach",
    label: "Holiday",
    words: "holiday beach summer sea weekend sun",
    markup:
      bg("#fde68a") + circle(41, 22, 9, "#f97316") +
      `<path d="M0 40q8-4 16 0t16 0 16 0 16 0v24H0Z" fill="#0ea5e9"/><path d="M0 50q8-4 16 0t16 0 16 0 16 0v14H0Z" fill="#0369a1"/>`,
  },
  {
    id: "fitness",
    label: "Fitness",
    words: "fitness gym workout running training yoga health",
    markup:
      bg("#e5e7eb") + `<rect x="18" y="29" width="28" height="6" rx="2" fill="#6b7280"/>` +
      `<rect x="9" y="20" width="7" height="24" rx="2.5" fill="#111827"/><rect x="48" y="20" width="7" height="24" rx="2.5" fill="#111827"/>` +
      `<rect x="4" y="25" width="5" height="14" rx="2" fill="#374151"/><rect x="55" y="25" width="5" height="14" rx="2" fill="#374151"/>`,
  },
] as const;

export type GroupIconId = (typeof GROUP_ICONS)[number]["id"];
export const DEFAULT_GROUP_ICON: GroupIconId = "people";

/** A group's icon, or the default for none, or one from a newer LANDrop this version doesn't draw. */
export function groupIcon(id?: string) {
  return GROUP_ICONS.find((i) => i.id === id) ?? GROUP_ICONS[0];
}

/** The icon a group's name suggests ("Family dinner" → family), or undefined if it suggests none. */
export function iconForName(name: string): GroupIconId | undefined {
  const words = name.toLowerCase().match(/\p{L}+/gu) ?? [];
  return GROUP_ICONS.find((i) => words.some((w) => i.words.split(" ").includes(w)))?.id;
}

/** A group's icon artwork, sized by its parent. */
export function GroupIconArt({ id, className }: { id?: string; className?: string }) {
  return <svg viewBox="0 0 64 64" aria-hidden className={className} dangerouslySetInnerHTML={{ __html: groupIcon(id).markup }} />;
}
