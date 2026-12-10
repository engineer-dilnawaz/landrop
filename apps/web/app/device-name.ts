/**
 * A best guess at what to call a device, from its browser's user agent. Browsers hide the model
 * on purpose (Android Chrome reports "K" instead of the phone, iOS never says which iPhone), so a
 * brand only appears where the browser gives it away. New devices are asked to confirm the name.
 * The browser stays in the name so Safari and Chrome on one Mac aren't mistaken for one device.
 */
export function guessDeviceName(ua: string, maxTouchPoints = 0): string {
  // iPadOS asks for desktop sites, so an iPad reports itself as a Mac with a touch screen.
  const iPad = /iPad/.test(ua) || (/Macintosh/.test(ua) && maxTouchPoints > 1);
  const samsungInternet = /SamsungBrowser/.test(ua);
  const brand =
    samsungInternet || /\bSM-[A-Z]\d/.test(ua)
      ? "Samsung Galaxy"
      : /MiuiBrowser|\b(Redmi|POCO|Xiaomi)\b/i.test(ua)
        ? "Xiaomi"
        : /HuaweiBrowser|HUAWEI/.test(ua)
          ? "Huawei"
          : /\bPixel\b/.test(ua)
            ? "Google Pixel"
            : undefined;
  const device = iPad
    ? "iPad"
    : /iPhone/.test(ua)
      ? "iPhone"
      : /Android/.test(ua)
        ? (brand ?? (/Mobile/.test(ua) ? "Android phone" : "Android tablet"))
        : /CrOS/.test(ua)
          ? "Chromebook"
          : /Mac OS X/.test(ua)
            ? "Mac"
            : /Windows/.test(ua)
              ? "Windows PC"
              : /Linux/.test(ua)
                ? "Linux PC"
                : "Device";
  // Samsung Internet's name already says it all; "Samsung Galaxy · Samsung Internet" adds nothing.
  // Nor is there a browser to name in the LANDrop Android app, whose WebView ("; wv)") reports Chrome.
  if (samsungInternet || /; wv\)/.test(ua)) return device;
  // Order matters: Edge, Opera and Samsung Internet all also claim to be Chrome, and Chrome claims Safari.
  const browser = /Edg(e|A|iOS)?\//.test(ua)
    ? "Edge"
    : /OPR\/|OPT\//.test(ua)
      ? "Opera"
      : /Firefox\/|FxiOS/.test(ua)
        ? "Firefox"
        : /Chrome\/|CriOS/.test(ua)
          ? "Chrome"
          : /Safari\//.test(ua)
            ? "Safari"
            : undefined;
  return browser ? `${device} · ${browser}` : device;
}

const MOODS = ["Swift", "Sunny", "Brave", "Calm", "Clever", "Lucky", "Cosy", "Bright", "Jolly", "Breezy", "Mighty", "Gentle"];
const DEVICE_WORDS = /iphone|ipad|mac|pc|android|galaxy|pixel|chromebook|device|laptop|phone|tablet|xiaomi|huawei/i;

/**
 * Names to offer someone renaming: this device's own name, the owner's name with it ("Sara's iPhone"),
 * and playful ones from their avatar ("Swift Fox"). The owner is read from the current name when it has
 * one in it; a different `round` deals different playful ones, for a shuffle.
 */
export function suggestNames(current: string, device: string, animal: string, round: number): string[] {
  const owner =
    current.match(/^(\p{L}+)['’]s\b/u)?.[1] ??
    (!DEVICE_WORDS.test(current) && !MOODS.some((m) => current.startsWith(`${m} `)) ? current.match(/^\p{L}{2,}/u)?.[0] : undefined);
  const mood = (i: number) => MOODS[(round * 2 + i) % MOODS.length];
  const ideas = [device, owner && `${owner}’s ${device}`, `${mood(0)} ${animal}`, `${mood(1)} ${animal}`, owner && `${owner} the ${animal}`];
  return [...new Set(ideas.filter((n): n is string => !!n && n !== current))];
}
