#!/usr/bin/env node
/**
 * Updates the DOWNLOAD TABLE in README.md with a new release row (newest first).
 * Usage:
 *   node scripts/update-readme.mjs --version 0.1.0 --date 2026-12-08 --size "12.4 MB" --sha256 <hex> --url <url> --notes "Initial release"
 */
import fs from "node:fs";
import path from "node:path";

const args = process.argv.slice(2);
const getArg = (name, def = "") => {
  const idx = args.indexOf(`--${name}`);
  return idx >= 0 && args[idx + 1] ? args[idx + 1] : def;
};

const version = getArg("version");
const date = getArg("date", new Date().toISOString().slice(0, 10));
const size = getArg("size");
const sha256 = getArg("sha256");
const url = getArg("url");
const notes = getArg("notes", "Release build");

if (!version || !size || !sha256 || !url) {
  console.error("Missing required flags: --version --size --sha256 --url");
  process.exit(1);
}

const readmePath = path.resolve("README.md");
let content = fs.readFileSync(readmePath, "utf8");

const startMarker = "<!-- DOWNLOAD_TABLE_START -->";
const endMarker = "<!-- DOWNLOAD_TABLE_END -->";
const startIdx = content.indexOf(startMarker);
const endIdx = content.indexOf(endMarker);

if (startIdx === -1 || endIdx === -1) {
  console.error("Download table markers not found in README.md");
  process.exit(1);
}

const section = content.slice(startIdx + startMarker.length, endIdx).trim();
const lines = section.split("\n").filter((l) => l.trim().length > 0);
const header = lines.slice(0, 2);
const existingRows = lines.slice(2).filter((row) => !row.startsWith(`| v${version} |`));

const newRow = `| v${version} | ${date} | ${size} | \`${sha256.slice(0, 12)}…\` | [FultosAgent-v${version}.apk](${url}) | ${notes} |`;
const updatedBlock = [startMarker, ...header, newRow, ...existingRows, endMarker].join("\n");

content = content.slice(0, startIdx) + updatedBlock + content.slice(endIdx + endMarker.length);
fs.writeFileSync(readmePath, content, "utf8");
console.log(`Updated README.md download table with v${version}`);
