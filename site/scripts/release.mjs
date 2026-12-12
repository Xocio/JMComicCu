// Usage: node scripts/release.mjs <apk path> [--upload]
// Reads the latest version from CHANGELOG.md, writes .vitepress/release.json and optionally uploads the APK to R2.
import { createHash } from "node:crypto";
import { readFileSync, writeFileSync, statSync } from "node:fs";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { resolve } from "node:path";

const [apk, flag] = process.argv.slice(2);
if (!apk) throw new Error("Usage: node scripts/release.mjs <apk path> [--upload]");

const root = fileURLToPath(new URL("..", import.meta.url));
const changelog = readFileSync(new URL("../../CHANGELOG.md", import.meta.url), "utf8");
const section = changelog.split(/^## v/m)[1];
const version = process.env.VERSION || /^(\d+\.\d+\.\d+)/.exec(section ?? "")?.[1];
if (!version) throw new Error("CHANGELOG.md has no version section");

const date = new Date().toISOString().slice(0, 10);
const file = `JMComicCu-${version}.apk`;
const release = {
  version: `v${version}`,
  date,
  size: statSync(apk).size,
  app: {
    file,
    sha256: createHash("sha256").update(readFileSync(apk)).digest("hex"),
    version: `v${version}`,
    date,
  },
};
writeFileSync(new URL("../.vitepress/release.json", import.meta.url), JSON.stringify(release, null, 2) + "\n");
console.log(`release.json written for ${file}`);

if (flag === "--upload") {
  const result = spawnSync(
    "npx",
    [
      "--yes", "wrangler@4", "r2", "object", "put", `jmcomiccu-apk/${file}`, "--file", resolve(apk), "--remote",
      "--content-type", "application/vnd.android.package-archive",
      "--cache-control", "public, max-age=31536000, immutable",
    ],
    { cwd: root, stdio: "inherit" },
  );
  process.exit(result.status ?? 1);
}
