import { routes, type NetworkDevice } from "@landrop/protocol";
import { afterEach, describe, expect, it } from "vitest";
import { fakeDiscovery } from "../src/discovery.js";
import { laptop, pairDirectly, type Laptop } from "./peers.js";

const open: Laptop[] = [];
afterEach(async () => {
  for (const l of open.splice(0)) await l.close();
});
async function two() {
  const bus = fakeDiscovery.bus();
  const me = await laptop(bus, "Sayyam's Mac");
  const john = await laptop(bus, "John's MacBook");
  open.push(me, john);
  return { me, john };
}
const PHOTO = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.from("john's own photo")]);
const setPhoto = (l: Laptop, data: Buffer) =>
  fetch(l.base + routes.deviceAvatar(l.window.self), { method: "PUT", headers: { authorization: `Bearer ${l.window.token}`, "content-type": "image/png" }, body: new Uint8Array(data) });
const johnIn = async (me: Laptop, john: Laptop) =>
  ((await (await me.window.api("GET", routes.network)).json()) as { devices: NetworkDevice[] }).devices.find((d) => d.landrop?.id === john.id)!;
const photoOf = (me: Laptop, id: string, v?: number) => fetch(me.base + routes.deviceAvatar(id) + `?token=${me.window.token}&v=${v}`);

describe("a laptop's photo on other LANDrops", () => {
  it("the photo John set on his laptop is the one my Devices list shows, byte for byte", async () => {
    const { me, john } = await two();
    expect((await setPhoto(john, PHOTO)).status).toBe(200);
    const listed = await johnIn(me, john);
    expect(listed.landrop?.avatarAt).toBeGreaterThan(0);
    const res = await photoOf(me, john.id, listed.landrop?.avatarAt);
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toBe("image/png");
    expect(Buffer.from(await res.arrayBuffer())).toEqual(PHOTO);
  });

  it("when John removes his photo, my laptop stops showing it", async () => {
    const { me, john } = await two();
    await setPhoto(john, PHOTO);
    expect((await johnIn(me, john)).landrop?.avatarAt).toBeGreaterThan(0);
    await fetch(john.base + routes.deviceAvatar(john.window.self), { method: "DELETE", headers: { authorization: `Bearer ${john.window.token}` } });
    expect((await johnIn(me, john)).landrop?.avatarAt).toBeUndefined();
    expect((await photoOf(me, john.id)).status).toBe(404);
  });

  it("a paired laptop's chat carries its photo version, so the chat shows the same face", async () => {
    const { me, john } = await two();
    pairDirectly(me, john);
    await setPhoto(john, PHOTO);
    const updated = await me.window.waitFor("device:updated", (e) => e.device.id === john.id && !!e.device.avatarAt);
    expect((await photoOf(me, john.id, updated.device.avatarAt)).status).toBe(200);
  });

  it("with no photo, my laptop draws John the same default face his own laptop draws him, even once he's away", async () => {
    const { me, john } = await two();
    expect((await johnIn(me, john)).landrop?.face).toBe(john.window.self);
    // We pair the usual way: I ask, John allows, and we both say the digits match.
    const api = async (l: Laptop, path: string, body: unknown) => {
      const res = await l.window.api("POST", path, body);
      expect(res.ok).toBe(true);
      return (res.status === 204 ? {} : res.json()) as Promise<{ requestId: string }>;
    };
    const { requestId } = await api(me, routes.pairStart, { deviceId: john.id, mode: "compare" });
    await john.window.waitFor("pair:incoming", (e) => e.requestId === requestId);
    await api(john, routes.pairAnswer, { requestId, allow: true });
    await me.window.waitFor("pair:code", (e) => e.requestId === requestId);
    await api(me, routes.pairAnswer, { requestId, match: true });
    await api(john, routes.pairAnswer, { requestId, match: true });
    await me.window.waitFor("pair:done", (e) => e.requestId === requestId);
    await john.app.close();
    await john.discovery.stop();
    const away = await me.window.waitFor("device:updated", (e) => e.device.id === john.id && !e.device.here);
    expect(away.device.face).toBe(john.window.self);
  });

  it("a paired laptop's photo stays with me while John is away, until he removes it", async () => {
    const bus = fakeDiscovery.bus();
    const me = await laptop(bus, "Sayyam's Mac");
    const john = await laptop(bus, "John's MacBook");
    open.push(me);
    pairDirectly(me, john);
    await setPhoto(john, PHOTO);
    const shown = await me.window.waitFor("device:updated", (e) => e.device.id === john.id && !!e.device.avatarAt);
    expect((await photoOf(me, john.id, shown.device.avatarAt)).status).toBe(200);
    await john.close();
    const away = await me.window.waitFor("device:updated", (e) => e.device.id === john.id && !e.device.here);
    expect(away.device.avatarAt).toBeGreaterThan(0);
    const res = await photoOf(me, john.id, away.device.avatarAt);
    expect(res.status).toBe(200);
    expect(Buffer.from(await res.arrayBuffer())).toEqual(PHOTO);
  });

  it("when a paired John removes his photo, my kept copy goes too", async () => {
    const { me, john } = await two();
    pairDirectly(me, john);
    await setPhoto(john, PHOTO);
    await me.window.waitFor("device:updated", (e) => e.device.id === john.id && !!e.device.avatarAt);
    await fetch(john.base + routes.deviceAvatar(john.window.self), { method: "DELETE", headers: { authorization: `Bearer ${john.window.token}` } });
    await me.window.waitFor("device:updated", (e) => e.device.id === john.id && !e.device.avatarAt);
    expect((await photoOf(me, john.id)).status).toBe(404);
  });
});
