// Checks proxy.mjs against a stand-in for the game: node tools/test-bridge/smoke.mjs
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { mkdtempSync, rmSync } from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createInterface } from "node:readline";
import { fileURLToPath } from "node:url";

const directory = mkdtempSync(join(tmpdir(), "test-bridge-smoke-"));
let version = "1.20.1";
let calls = 0;
const game = createServer(async (request, response) => {
  response.setHeader("Content-Type", "application/json");
  if (request.url === "/health") {
    response.end(JSON.stringify({ ok: true, mod: "testbridge", minecraft: version }));
    return;
  }
  let body = "";
  for await (const chunk of request) body += chunk;
  const { id, method, params } = JSON.parse(body);
  assert.equal(request.headers["mcp-protocol-version"], "2025-11-25");
  let result = { tools: [{ name: "ui_state", description: "State", inputSchema: { type: "object" } }] };
  if (method === "tools/call") {
    calls++;
    result = { content: [{ type: "text", text: JSON.stringify(params) }] };
  }
  response.end(JSON.stringify({ jsonrpc: "2.0", id, result }));
});
const listen = (port) => new Promise((resolve) => game.listen(port, "127.0.0.1", resolve));
const close = () => new Promise((resolve) => { game.closeAllConnections(); game.close(resolve); });

await listen(0);
const { port } = game.address();
await close();

const waiting = new Map();
let announced;
const announcement = new Promise((resolve) => { announced = resolve; });
function start() {
  const child = spawn(process.execPath, [fileURLToPath(new URL("proxy.mjs", import.meta.url)), "1.20.1"],
    { cwd: directory, env: { ...process.env, FMU_BRIDGE_PORT: String(port), FMU_BRIDGE_CACHE: directory }, stdio: ["pipe", "pipe", "inherit"] });
  createInterface({ input: child.stdout }).on("line", (line) => {
    const message = JSON.parse(line);
    if (message.method === "notifications/tools/list_changed") announced();
    else waiting.get(message.id)(message);
  });
  return child;
}
let id = 0;
function ask(child, method, params) {
  return new Promise((resolve) => {
    waiting.set(++id, resolve);
    child.stdin.write(`${JSON.stringify({ jsonrpc: "2.0", id, method, params })}\n`);
  });
}
const names = async (child) => (await ask(child, "tools/list")).result.tools.map((tool) => tool.name);
const use = async (child, name, args = {}) => (await ask(child, "tools/call", { name, arguments: args })).result;

// Windows keeps the folder of a running process, so wait for its end.
const stop = (child) => new Promise((resolve) => { child.once("exit", resolve); child.kill(); });

let proxy = start();
try {
  const hello = await ask(proxy, "initialize", { protocolVersion: "2025-06-18" });
  assert.equal(hello.result.protocolVersion, "2025-06-18");
  assert.deepEqual(await names(proxy), ["bridge_status"], "no game yet, and none before");
  assert((await use(proxy, "bridge_status")).isError);
  assert((await use(proxy, "ui_state")).isError);

  await listen(port);
  await announcement;
  assert.deepEqual(await names(proxy), ["bridge_status", "ui_state"]);
  assert.deepEqual(JSON.parse((await use(proxy, "ui_state", { a: 1 })).content[0].text), { name: "ui_state", arguments: { a: 1 } });
  version = "1.21.1";
  assert.match((await use(proxy, "ui_state")).content[0].text, /belongs to Minecraft 1\.21\.1/);
  assert.equal(calls, 1, "a client of another version must not get input");

  await close();
  await stop(proxy);
  proxy = start();
  assert.deepEqual(await names(proxy), ["bridge_status", "ui_state"], "remembered from the last game");
  console.log("PASS: Test Bridge proxy (offline, announcement, forwarding, wrong version, remembered tools)");
} finally {
  await stop(proxy);
  await close().catch(() => {});
  rmSync(directory, { recursive: true, force: true });
}
