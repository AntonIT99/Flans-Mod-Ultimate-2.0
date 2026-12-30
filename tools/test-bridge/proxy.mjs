// Connects an agent to the Test Bridge of a running client. The bridge serves MCP itself, but only while the game runs, and an
// agent reads its servers once, when a session starts. This process is always there: it passes every request on to the game,
// remembers the tools of the last game for sessions that start without one, and announces them when a game comes up.
//   node tools/test-bridge/proxy.mjs <Minecraft version>
// FMU_BRIDGE_PORT picks another client, such as the second one, and FMU_BRIDGE_TOKEN carries the token of -PbridgeToken.
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { createInterface } from "node:readline";
import { selectTarget } from "../target.mjs";

const target = selectTarget("testBridge");
const port = Number(process.env.FMU_BRIDGE_PORT || target.port);
const base = `http://127.0.0.1:${port}`;
const cache = join(process.env.FMU_BRIDGE_CACHE || target.buildDirectory, "test-bridge-tools.json");
const PROTOCOLS = ["2025-11-25", "2025-06-18"];
const POLL_MILLIS = 5000;
// Opening a world takes minutes on a slow start; the bridge ends every request itself long before this.
const CALL_MILLIS = 600000;
const HEALTH_MILLIS = 5000;
const STATUS = {
  name: "bridge_status",
  description: `Whether the Minecraft ${target.version} test client answers on port ${port}, with its version and process id. Works without a game, unlike every other tool here.`,
  inputSchema: { type: "object", properties: {} },
  annotations: { readOnlyHint: true },
};
const headers = { "Content-Type": "application/json", Accept: "application/json, text/event-stream", "MCP-Protocol-Version": PROTOCOLS[0] };
if (process.env.FMU_BRIDGE_TOKEN) headers["X-TestBridge-Token"] = process.env.FMU_BRIDGE_TOKEN;

let gameTools = readCache();
let online = false;
let nextId = 1;

function readCache() {
  try {
    return JSON.parse(readFileSync(cache, "utf8"));
  } catch {
    return [];
  }
}

function send(message) {
  process.stdout.write(`${JSON.stringify({ jsonrpc: "2.0", ...message })}\n`);
}

async function health() {
  const response = await fetch(`${base}/health`, { headers, signal: AbortSignal.timeout(HEALTH_MILLIS) });
  const state = await response.json();
  if (!response.ok) throw new Error(state.error ?? `HTTP ${response.status}`);
  if (state.mod !== "testbridge") throw new Error(`Port ${port} belongs to something else than the Test Bridge`);
  if (state.minecraft !== target.version) throw new Error(`Port ${port} belongs to Minecraft ${state.minecraft}, not ${target.version}`);
  return state;
}

async function ask(method, params, timeout = CALL_MILLIS) {
  const response = await fetch(`${base}/mcp`, {
    method: "POST", headers, signal: AbortSignal.timeout(timeout),
    body: JSON.stringify({ jsonrpc: "2.0", id: nextId++, method, params }),
  });
  return response.json();
}

async function refreshTools() {
  await health();
  const { result, error } = await ask("tools/list", {}, HEALTH_MILLIS);
  if (error) throw new Error(error.message);
  const changed = JSON.stringify(result.tools) !== JSON.stringify(gameTools);
  gameTools = result.tools;
  online = true;
  if (changed) {
    mkdirSync(join(cache, ".."), { recursive: true });
    writeFileSync(cache, JSON.stringify(gameTools, null, 1));
  }
  return changed;
}

function failure(text) {
  return { result: { content: [{ type: "text", text }], isError: true } };
}

async function callTool(params) {
  if (params?.name === STATUS.name) {
    try {
      return { result: { content: [{ type: "text", text: JSON.stringify({ ...(await health()), port }) }] } };
    } catch (error) {
      return failure(offline(error));
    }
  }
  try {
    // Another client may have taken the port since the last call, and input must not go to a stranger's game.
    await health();
  } catch (error) {
    online = false;
    return failure(offline(error));
  }
  try {
    const { result, error } = await ask("tools/call", params);
    return error ? { error } : { result };
  } catch (error) {
    online = false;
    return failure(`The game stopped answering during ${params?.name}: ${reason(error)}. The action may have happened; check before repeating it.`);
  }
}

function reason(error) {
  return error.cause?.code ?? error.message;
}

function offline(error) {
  return `No usable Minecraft ${target.version} test client on port ${port} (${reason(error)}). Start one as docs/test-bridge.md describes and wait for its title screen.`;
}

async function answer({ method, params }) {
  switch (method) {
    case "initialize":
      return { result: {
        protocolVersion: PROTOCOLS.includes(params?.protocolVersion) ? params.protocolVersion : PROTOCOLS[0],
        capabilities: { tools: { listChanged: true } },
        serverInfo: { name: `Test Bridge ${target.version}`, version: "1.0.0" },
        instructions: "Plays and inspects a Minecraft test client; docs/test-bridge.md is the guide. Call bridge_status first. "
          + "Read ui_state before clicking and pass its snapshot. Release every key and button you hold.",
      } };
    case "ping":
      return { result: {} };
    case "tools/list":
      await refreshTools().catch(() => { online = false; });
      return { result: { tools: [STATUS, ...gameTools] } };
    case "tools/call":
      return callTool(params);
    default:
      return { error: { code: -32601, message: `Method not found: ${method}` } };
  }
}

setInterval(async () => {
  if (online) return;
  try {
    if (await refreshTools()) send({ method: "notifications/tools/list_changed" });
  } catch {
    // No game yet.
  }
}, POLL_MILLIS).unref();

const input = createInterface({ input: process.stdin });
input.on("line", async (line) => {
  let message;
  try {
    message = JSON.parse(line);
  } catch {
    send({ id: null, error: { code: -32700, message: "Not valid JSON" } });
    return;
  }
  if (message.id === undefined || !message.method) return;
  try {
    send({ id: message.id, ...(await answer(message)) });
  } catch (error) {
    send({ id: message.id, error: { code: -32603, message: error.message } });
  }
});
