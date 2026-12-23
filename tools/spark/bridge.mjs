// The pinned upstream package owns profile decoding and analysis. Keep our
// additions limited to locating this checkout's captures and describing it.
import { readdir, stat } from "node:fs/promises";
import { join } from "node:path";
import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { registerTools } from "spark-profiler-mcp/dist/tools/register.js";
import { z } from "zod";
import { selectTarget } from "../target.mjs";

const target = selectTarget("spark");
const roots = [
  ...["config/spark", "spark", "second-client/config/spark", "second-client/spark"].map((path) => join(target.runDirectory, path)),
  join(target.buildDirectory, "spark"),
];
const server = new McpServer({ name: `flans-spark-${target.version}`, version: "1.0.0" });
registerTools(server);

function result(value) {
  return { content: [{ type: "text", text: JSON.stringify(value, null, 2) }] };
}

server.registerTool("spark_environment", {
  description: "Describe this version's pinned spark installation and local capture directories. Does not connect to Minecraft.",
  inputSchema: {},
}, async () => result({
  minecraftVersion: target.version,
  loader: target.loader,
  modVersion: target.modVersion,
  modrinthVersion: target.modrinthVersion,
  url: target.url,
  sha512: target.sha512,
  analysisVersion: "0.1.1",
  directories: roots,
  minecraftServer: `minecraft_${target.version.replaceAll(".", "_")}`,
  capture: "Use the matching Minecraft MCP server after verifying its status. Enter control mode, open_chat, type_text the /sparkc or /spark command, then press_key Enter. Check latest.log for the actual spark response. Stop with profiler stop --save-to-file.",
  sampler: process.platform === "win32" ? "Java sampler; native async/allocation profiling is unavailable on Windows." : "Native async sampler if supported by the installed JVM and OS; otherwise Java sampler.",
  interpretation: "Sampling is statistical. Select the Render thread explicitly for client work. Compare identical warmed-up scenarios; server tuning diagnoses may not apply to a mod development client. GPU frame time is not measured.",
}));

async function scan(directory, files) {
  let entries;
  try {
    entries = await readdir(directory, { withFileTypes: true });
  } catch (error) {
    if (error.code === "ENOENT") return;
    throw error;
  }
  for (const entry of entries) {
    const path = join(directory, entry.name);
    // Do not follow symlinks out of a capture directory.
    if (entry.isDirectory()) await scan(path, files);
    else if (entry.isFile() && /\.(sparkprofile|sparkheap|sparkhealth)$/i.test(entry.name)) {
      const info = await stat(path);
      files.push({ path, bytes: info.size, modified: info.mtime.toISOString() });
    }
  }
}

server.registerTool("spark_files", {
  description: "Find saved spark profiles, heap summaries and health reports of this Minecraft version, newest first. Pass an absolute path to load_profile.",
  inputSchema: { limit: z.number().int().min(1).max(100).default(20) },
}, async ({ limit }) => {
  try {
    const files = [];
    for (const directory of roots) await scan(directory, files);
    files.sort((a, b) => b.modified.localeCompare(a.modified));
    return result({ total: files.length, files: files.slice(0, limit) });
  } catch (error) {
    return { isError: true, content: [{ type: "text", text: error.message }] };
  }
});

await server.connect(new StdioServerTransport());
