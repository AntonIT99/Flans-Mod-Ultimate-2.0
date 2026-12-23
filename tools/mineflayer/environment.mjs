import { existsSync, readFileSync, readdirSync } from "node:fs";
import { resolve } from "node:path";
import protocol from "minecraft-protocol";
import minecraftData from "minecraft-data";
import { root, selectTarget } from "../target.mjs";

export const target = selectTarget("mineflayer");
export const port = Number(process.env.FMU_MINEFLAYER_PORT || target.port);
if (!Number.isInteger(port) || port < 1024 || port > 65535) throw new Error("Invalid FMU_MINEFLAYER_PORT");
const platform = readFileSync(resolve(target.sourceDirectory, "main/java/com/flansmodultimate/platform/network/NetworkPlatform.java"), "utf8");
export const modProtocol = platform.match(/String PROTOCOL = "([^"]+)"/)[1];
export const identity = `FMU Mineflayer ${target.version} ${target.loader}`;

export function verifyStatus(status) {
  const motd = JSON.stringify(status.description);
  if (status.version?.protocol !== minecraftData(target.version).version.version || !motd.includes(identity)) {
    throw new Error(`Wrong test server at 127.0.0.1:${port}: expected ${identity}, received ${status.version?.name} / ${motd}`);
  }
  return { version: target.version, loader: target.loader, host: "127.0.0.1", port, identity, players: status.players };
}

export async function serverStatus() {
  return verifyStatus(await protocol.ping({ host: "127.0.0.1", port, closeTimeout: 5000 }));
}

// Resolve packet identities from this checkout instead of maintaining a stale ID table.
// Forge orders the combined directions by fully qualified name; NeoForge orders each separately.
export function packetTypes() {
  // The shared packets and those of this version's own folder.
  const directory = resolve(root, "src/main/java/com/flansmodultimate/network");
  const versionDirectory = resolve(target.sourceDirectory, "main/java/com/flansmodultimate/network");
  const qualified = new Map();
  function visit(path) {
    for (const entry of readdirSync(path, { withFileTypes: true })) {
      const child = resolve(path, entry.name);
      if (entry.isDirectory()) visit(child);
      else if (entry.name.endsWith(".java")) {
        const source = readFileSync(child, "utf8");
        const packageName = source.match(/^package ([\w.]+);/m)?.[1];
        if (packageName) qualified.set(entry.name.slice(0, -5), `${packageName}.${entry.name.slice(0, -5)}`);
      }
    }
  }
  visit(directory);
  if (existsSync(versionDirectory)) visit(versionDirectory);
  const source = readFileSync(resolve(directory, "PacketHandler.java"), "utf8");
  const names = (direction) => {
    const call = source.match(new RegExp(`add${direction}Packets\\(([^;]+)\\);`))?.[1];
    if (!call) throw new Error(`Cannot read ${direction} packet registration`);
    return [...call.matchAll(/(\w+)\.class/g)].map((match) => {
      const fullName = qualified.get(match[1]);
      if (!fullName) throw new Error(`Unknown registered packet ${match[1]}`);
      return { name: match[1], fullName, direction };
    });
  };
  const compare = (a, b) => a.fullName.toLowerCase() < b.fullName.toLowerCase() ? -1 : a.fullName.toLowerCase() > b.fullName.toLowerCase() ? 1 : 0;
  const client = names("Client").sort(compare);
  const server = names("Server").sort(compare);
  if (target.loader === "forge") return [...client, ...server].sort(compare).map((entry, id) => ({ ...entry, id }));
  return [...client.map((entry, id) => ({ ...entry, id })), ...server.map((entry, id) => ({ ...entry, id }))];
}
