import { describe, expect, it } from "vitest";
import { guessDeviceName } from "./device-name";

describe("guessDeviceName", () => {
  // In the LANDrop Android app the page runs in Android's WebView, which reports Chrome; the name must not say Chrome.
  it("leaves the browser out inside the Android app", () => {
    const app =
      "Mozilla/5.0 (Linux; Android 16; sdk_gphone64_arm64 Build/BP22.250325.006; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/140.0.7339.207 Mobile Safari/537.36";
    expect(guessDeviceName(app)).toBe("Android phone");
  });

  // Chrome itself keeps its name, so Chrome and the app on one phone aren't mistaken for one device.
  it("still names Chrome on an Android phone", () => {
    const chrome = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36";
    expect(guessDeviceName(chrome)).toBe("Android phone · Chrome");
  });
});
