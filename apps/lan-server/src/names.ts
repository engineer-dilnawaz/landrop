import dgram from "node:dgram";
import net from "node:net";

/**
 * Asking devices for their own names, for the "Not on LANDrop" list. Most phones don't tell the
 * router their name, but Apple devices, printers and TVs answer Bonjour and Windows PCs answer
 * NetBIOS. One socket per protocol asks every address at once and collects answers until `timeoutMs`.
 * On macOS both need LANDrop's Local Network access; without it nothing answers and names stay empty.
 */

/** Where Bonjour questions go: the standard multicast group. Tests point it at a local responder. */
const MDNS = { address: "224.0.0.251", port: 5353 };
const NETBIOS_PORT = 137;

/**
 * Each address's Bonjour host name ("Dilnawazs-iPhone"), from a reverse lookup sent the "legacy
 * unicast" way: from an ordinary port, so devices answer straight back without LANDrop holding 5353.
 */
export async function bonjourNames(addresses: string[], timeoutMs: number, target = MDNS): Promise<Map<string, string>> {
  const reversedToAddress = new Map(addresses.map((a) => [`${a.split(".").reverse().join(".")}.in-addr.arpa`, a]));
  return collect(timeoutMs, (socket, names) => {
    socket.on("message", (reply) => {
      for (const [owner, host] of ptrAnswers(reply)) {
        const address = reversedToAddress.get(owner.toLowerCase());
        const name = host.replace(/\.local\.?$/i, "").replace(/\.$/, "");
        if (address && name && !names.has(address)) names.set(address, name);
      }
    });
    addresses.forEach((address, i) => {
      const reversed = `${address.split(".").reverse().join(".")}.in-addr.arpa`;
      socket.send(dnsQuery(i, reversed), target.port, target.address, () => {});
    });
  });
}

/** Each Windows PC's computer name ("DESKTOP-4F2K9"), from a NetBIOS node status request. */
export async function netbiosNames(addresses: string[], timeoutMs: number, port = NETBIOS_PORT): Promise<Map<string, string>> {
  return collect(timeoutMs, (socket, names) => {
    socket.on("message", (reply, from) => {
      const name = netbiosWorkstation(reply);
      if (name && !names.has(from.address)) names.set(from.address, name);
    });
    addresses.forEach((address, i) => socket.send(nodeStatusQuery(i), port, address, () => {}));
  });
}

/** Opens a socket, lets `ask` send and listen, and returns what it heard by the deadline. */
function collect(timeoutMs: number, ask: (socket: dgram.Socket, names: Map<string, string>) => void): Promise<Map<string, string>> {
  const names = new Map<string, string>();
  const socket = dgram.createSocket("udp4");
  socket.on("error", () => {}); // unreachable hosts and refused ports are expected
  return new Promise((resolve) => {
    socket.bind(0, () => {
      ask(socket, names);
      setTimeout(() => {
        socket.close();
        resolve(names);
      }, timeoutMs);
    });
  });
}

function encodeName(name: string): Buffer {
  const parts = name.split(".").map((label) => Buffer.concat([Buffer.from([label.length]), Buffer.from(label, "latin1")]));
  return Buffer.concat([...parts, Buffer.from([0])]);
}

/** A PTR question, with the "unicast response please" bit set. */
function dnsQuery(id: number, name: string): Buffer {
  const header = Buffer.alloc(12);
  header.writeUInt16BE(id & 0xffff, 0);
  header.writeUInt16BE(1, 4); // one question
  const tail = Buffer.alloc(4);
  tail.writeUInt16BE(12, 0); // PTR
  tail.writeUInt16BE(0x8001, 2); // IN, unicast response
  return Buffer.concat([header, encodeName(name), tail]);
}

/** Reads a possibly compressed DNS name at `offset`; returns it and where the record continues. */
function readName(packet: Buffer, offset: number): [string, number] {
  const labels: string[] = [];
  let next = -1;
  for (let hops = 0; hops < 32; hops++) {
    const length = packet[offset];
    if (length === undefined) throw new RangeError("truncated name");
    if (length === 0) return [labels.join("."), next === -1 ? offset + 1 : next];
    if ((length & 0xc0) === 0xc0) {
      if (next === -1) next = offset + 2;
      offset = packet.readUInt16BE(offset) & 0x3fff;
      continue;
    }
    if (offset + 1 + length > packet.length) throw new RangeError("truncated label");
    labels.push(packet.toString("latin1", offset + 1, offset + 1 + length));
    offset += 1 + length;
  }
  throw new RangeError("name loops");
}

/** Every PTR record in a DNS reply, as [owner name, target name]; nothing for a malformed packet. */
function ptrAnswers(packet: Buffer): [string, string][] {
  try {
    const questions = packet.readUInt16BE(4);
    const records = packet.readUInt16BE(6) + packet.readUInt16BE(8) + packet.readUInt16BE(10);
    let offset = 12;
    for (let i = 0; i < questions; i++) offset = readName(packet, offset)[1] + 4;
    const found: [string, string][] = [];
    for (let i = 0; i < records; i++) {
      const [owner, at] = readName(packet, offset);
      const type = packet.readUInt16BE(at);
      const length = packet.readUInt16BE(at + 8);
      if (type === 12) found.push([owner, readName(packet, at + 10)[0]]);
      offset = at + 10 + length;
    }
    return found;
  } catch {
    return [];
  }
}

/** A NetBIOS node status question for "*", the name every NetBIOS host answers to. */
function nodeStatusQuery(id: number): Buffer {
  const header = Buffer.alloc(12);
  header.writeUInt16BE(id & 0xffff, 0);
  header.writeUInt16BE(1, 4);
  const raw = Buffer.alloc(16);
  raw[0] = 0x2a; // "*", padded with zeros
  const encoded = Buffer.alloc(32);
  for (let i = 0; i < 16; i++) {
    encoded[2 * i] = 0x41 + (raw[i] >> 4);
    encoded[2 * i + 1] = 0x41 + (raw[i] & 0x0f);
  }
  const tail = Buffer.alloc(4);
  tail.writeUInt16BE(0x21, 0); // NBSTAT
  tail.writeUInt16BE(1, 2); // IN
  return Buffer.concat([header, Buffer.from([32]), encoded, Buffer.from([0]), tail]);
}

/** The computer's own name from a node status reply: the first unique name with suffix 0x00. */
function netbiosWorkstation(packet: Buffer): string | undefined {
  try {
    if (packet.readUInt16BE(6) < 1) return undefined;
    const [, at] = readName(packet, 12);
    const count = packet[at + 10];
    for (let i = 0; i < count; i++) {
      const entry = at + 11 + i * 18;
      if (entry + 18 > packet.length) return undefined;
      const suffix = packet[entry + 15];
      const group = (packet.readUInt16BE(entry + 16) & 0x8000) !== 0;
      if (suffix === 0x00 && !group) return packet.toString("latin1", entry, entry + 15).trim() || undefined;
    }
    return undefined;
  } catch {
    return undefined;
  }
}

/** How many knocks are in flight at once: a GUI app on macOS may only hold 256 open files. */
const KNOCK_CONCURRENCY = 96;

/**
 * Which addresses have a device on them, found by opening a TCP connection to `port`: "open" when
 * something listens (another LANDrop on 4545), "refused" when a device is there but nothing listens.
 * An empty address stays silent and is left out after `timeoutMs`. Used when the system won't show
 * LANDrop its table of nearby devices.
 */
export async function knockTcp(addresses: string[], port: number, timeoutMs: number): Promise<Map<string, "open" | "refused">> {
  const found = new Map<string, "open" | "refused">();
  const queue = [...addresses];
  const knock = (address: string) =>
    new Promise<void>((resolve) => {
      const socket = net.connect({ host: address, port });
      const done = (result?: "open" | "refused") => {
        if (result) found.set(address, result);
        socket.destroy();
        clearTimeout(timer);
        resolve();
      };
      const timer = setTimeout(() => done(), timeoutMs);
      socket.once("connect", () => done("open"));
      socket.once("error", (err: NodeJS.ErrnoException) => done(err.code === "ECONNREFUSED" ? "refused" : undefined));
    });
  const worker = async () => {
    for (let address = queue.shift(); address; address = queue.shift()) await knock(address);
  };
  await Promise.all(Array.from({ length: Math.min(KNOCK_CONCURRENCY, addresses.length) }, worker));
  return found;
}
