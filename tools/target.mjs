// Every tool serves one Minecraft version per process: the version is its first argument, or FMU_MINECRAFT_VERSION.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";

export const root = fileURLToPath(new URL("../", import.meta.url));
const targets = JSON.parse(readFileSync(new URL("targets.json", import.meta.url), "utf8"));

// The version's settings of one tool, with the folders its Gradle project uses.
export function selectTarget(tool, version = targets[process.argv[2]] ? process.argv[2] : process.env.FMU_MINECRAFT_VERSION) {
  const entry = targets[version];
  if (!entry) throw new Error(`Name the Minecraft version as the first argument: ${Object.keys(targets).join(" or ")}`);
  return {
    version, loader: entry.loader, project: entry.project, ...entry[tool],
    runDirectory: resolve(root, entry.run),
    sourceDirectory: resolve(root, "versions", version, "src"),
    buildDirectory: resolve(root, "versions", version, "build"),
  };
}
