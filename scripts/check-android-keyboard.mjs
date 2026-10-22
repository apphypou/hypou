// Run with a debug APK, the device unlocked, and an input focused in Hypou.
// Usage: node scripts/check-android-keyboard.mjs DEVICE_SERIAL
import { execFileSync } from "node:child_process";
import { existsSync } from "node:fs";
import { join } from "node:path";

const serial = process.argv[2];
if (!serial) throw new Error("Provide the connected Android device serial from adb devices.");
const sdk = process.env.ANDROID_HOME || process.env.ANDROID_SDK_ROOT
  || "/Volumes/ADATA SC735/Android/sdk";
const adb = existsSync(join(sdk, "platform-tools/adb")) ? join(sdk, "platform-tools/adb") : "adb";
const run = (...args) => execFileSync(adb, ["-s", serial, ...args], {
  encoding: "utf8", timeout: 15000, maxBuffer: 4 * 1024 * 1024,
}).trim();
const pid = run("shell", "pidof", "app.hypou.mobile").split(/\s+/)[0];
if (!pid) throw new Error("Open Hypou on the connected device.");
const port = run("forward", "tcp:0", `localabstract:webview_devtools_remote_${pid}`);

try {
  const response = await fetch(`http://127.0.0.1:${port}/json/list`, { signal: AbortSignal.timeout(10000) });
  const pages = await response.json();
  const page = pages.find(p => p.url.startsWith("https://localhost/"));
  if (!page) throw new Error("A locally bundled, debuggable Hypou WebView is required.");
  const view = JSON.parse(page.description);
  const windows = run("shell", "dumpsys", "window");
  const source = windows.split("\n").find(line =>
    /(?:type=ITYPE_IME|type=ime)\b/.test(line) && /visible=true\b/.test(line) && /frame=/.test(line));
  const frame = source?.match(/(?:visibleFrame|frame)=\[\d+,(\d+)\]\[\d+,(\d+)\]/);
  if (!frame || !view.visible) throw new Error("Unlock the device and open a keyboard in Hypou.");
  const keyboardTop = Number(frame[1]);
  const webViewBottom = view.screenY + view.height;
  const gapPixels = keyboardTop - webViewBottom;
  console.log(JSON.stringify({ path: new URL(page.url).pathname, keyboardTop, webViewBottom, gapPixels }));
  if (Math.abs(gapPixels) > 2) {
    console.error(`FAIL: WebView and keyboard edges differ by ${gapPixels}px.`);
    process.exitCode = 1;
  } else {
    console.log("PASS: no native gap or keyboard overlap (tolerance 2px).");
  }
} finally {
  run("forward", "--remove", `tcp:${port}`);
}
