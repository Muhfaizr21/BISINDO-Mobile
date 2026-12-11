import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const apkPath = path.resolve(__dirname, "../public/bisindo-ai.apk");
const apkUrl =
  process.env.BISINDO_APK_URL ||
  "https://github.com/Muhfaizr21/BISINDO-Mobile/releases/latest/download/bisindo-ai.apk";

const MIN_BYTES = 1024 * 1024;

function isValidApk(filePath) {
  if (!fs.existsSync(filePath)) return false;
  const stat = fs.statSync(filePath);
  if (stat.size < MIN_BYTES) return false;
  const fd = fs.openSync(filePath, "r");
  const header = Buffer.alloc(2);
  fs.readSync(fd, header, 0, 2, 0);
  fs.closeSync(fd);
  return header[0] === 0x50 && header[1] === 0x4b; // ZIP/APK magic bytes 'PK'
}

if (!process.env.FORCE_APK_FETCH && isValidApk(apkPath)) {
  const mb = (fs.statSync(apkPath).size / (1024 * 1024)).toFixed(2);
  console.log(`[prebuild] Using existing public/bisindo-ai.apk (${mb} MB)`);
  process.exit(0);
}

console.log(`[prebuild] Fetching latest bisindo-ai.apk from ${apkUrl} ...`);
const response = await fetch(apkUrl, { redirect: "follow" });
if (!response.ok) {
  throw new Error(
    `[prebuild] Failed to download APK: HTTP ${response.status} ${response.statusText}`,
  );
}

const arrayBuffer = await response.arrayBuffer();
const buffer = Buffer.from(arrayBuffer);
if (buffer.length < MIN_BYTES || buffer[0] !== 0x50 || buffer[1] !== 0x4b) {
  throw new Error(
    `[prebuild] Downloaded file is not a valid APK (${buffer.length} bytes)`,
  );
}

fs.mkdirSync(path.dirname(apkPath), { recursive: true });
fs.writeFileSync(apkPath, buffer);
const mb = (buffer.length / (1024 * 1024)).toFixed(2);
console.log(`[prebuild] Saved public/bisindo-ai.apk (${mb} MB)`);
