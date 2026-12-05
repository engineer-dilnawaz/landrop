import { randomBytes } from "node:crypto";
import { mkdtemp } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import WebSocket from "ws";
import { PROTOCOL_VERSION, type ServerEvent } from "@landrop/protocol";
import { buildApp } from "../src/app.js";
import { ContactsStore } from "../src/contacts.js";
import { fakeDiscovery } from "../src/discovery.js";

/** A page connected to a LANDrop: its own window, or a guest's browser. */
export interface Window {
  token: string;
  events: ServerEvent[];
  waitFor<T extends ServerEvent["type"]>(type: T, match?: (e: Extract<ServerEvent, { type: T }>) => boolean, ms?: number): Promise<Extract<ServerEvent, { type: T }>>;
  api(method: string, path: string, body?: unknown): Promise<Response>;
  close(): void;
}

export async function connect(base: string, name: string): Promise<Window> {
  const socket = new WebSocket(base.replace("http", "ws") + "/api/v1/ws");
  const events: ServerEvent[] = [];
  const listeners = new Set<() => void>();
  socket.on("message", (raw) => {
    events.push(JSON.parse(raw.toString()));
    listeners.forEach((l) => l());
  });
  const waitFor: Window["waitFor"] = (type, match = () => true, ms = 4000) =>
    new Promise((resolve, reject) => {
      const check = () => {
        const found = events.find((e) => e.type === type && match(e as never));
        if (!found) return false;
        listeners.delete(check);
        clearTimeout(timer);
        resolve(found as never);
        return true;
      };
      const timer = setTimeout(() => {
        listeners.delete(check);
        reject(new Error(`Timed out waiting for ${type} on ${name}'s window`));
      }, ms);
      if (!check()) listeners.add(check);
    });
  await new Promise<void>((r) => socket.once("open", () => r()));
  socket.send(
    JSON.stringify({
      type: "hello",
      protocolVersion: PROTOCOL_VERSION,
      name,
      deviceId: randomBytes(16).toString("hex"),
      deviceSecret: randomBytes(32).toString("hex"),
      tabId: randomBytes(16).toString("hex"),
    }),
  );
  const { token } = await waitFor("session:welcome");
  return {
    token,
    events,
    waitFor,
    api: (method, path, body) =>
      fetch(base + path, {
        method,
        headers: { authorization: `Bearer ${token}`, ...(body !== undefined && { "content-type": "application/json" }) },
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    close: () => socket.close(),
  };
}

/**
 * A LANDrop on a laptop, on this machine's loopback, finding the others on the same `bus` as if by Bonjour. Every
 * connection from 127.0.0.1 is its own window unless `guests` is turned on.
 */
export async function laptop(bus: ReturnType<typeof fakeDiscovery.bus>, name: string, dir?: string) {
  const dataDir = dir ?? (await mkdtemp(join(tmpdir(), "landrop-laptop-")));
  const contacts = await ContactsStore.open(dataDir);
  const discovery = fakeDiscovery(bus);
  const flags = { guests: false };
  const app = await buildApp({ dataDir: join(dataDir, "networks", "home"), networkId: "home", isHost: () => !flags.guests, paired: { contacts, discovery } });
  await app.listen({ host: "127.0.0.1", port: 0 });
  const base = `http://127.0.0.1:${(app.server.address() as { port: number }).port}`;
  const window = await connect(base, name);
  return {
    name,
    base,
    dataDir,
    app,
    contacts,
    discovery,
    flags,
    window,
    id: contacts.identity().id,
    async close() {
      window.close();
      await app.close();
      await discovery.stop();
      contacts.close();
    },
  };
}
export type Laptop = Awaited<ReturnType<typeof laptop>>;
