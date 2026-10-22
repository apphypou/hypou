import { execFileSync, spawnSync } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { ensureMobileNode } from "./mobile-node.mjs";

ensureMobileNode();

const startedAt = Date.now();
const upload = process.argv.includes("--upload");
const keychainValue = (service) => execFileSync(
  "security",
  ["find-generic-password", "-s", service, "-w"],
  { encoding: "utf8", stdio: ["ignore", "pipe", "ignore"] },
).trim();
const keychainAccount = (service) => {
  const result = spawnSync(
    "security",
    ["find-generic-password", "-s", service],
    { encoding: "utf8" },
  );
  const account = `${result.stdout}${result.stderr}`.match(/"acct"<blob>="([^"]+)"/)?.[1];
  if (!account) throw new Error(`FAIL: App Store Connect credential metadata is missing for ${service}.`);
  return account;
};
const run = (cmd, args, opts = {}) => {
  console.log(`$ ${[cmd, ...args].join(" ")}`);
  return execFileSync(cmd, args, {
    stdio: "inherit",
    env: process.env,
    timeout: 300_000,
    ...opts,
  });
};
const node = process.execPath;

const uploadEnv = () => {
  const keyId = process.env.APP_STORE_CONNECT_API_KEY_ID
    || keychainAccount("app.hypou.app-store-connect.api-key");
  const issuerId = process.env.APP_STORE_CONNECT_ISSUER_ID
    || keychainValue("app.hypou.app-store-connect.issuer-id");
  const keyPath = process.env.APP_STORE_CONNECT_API_KEY_PATH
    || join(process.env.HOME, "Downloads", `AuthKey_${keyId}.p8`);

  if (!existsSync(keyPath)) {
    throw new Error("FAIL: App Store Connect API key file was not found outside the repository.");
  }

  return {
    ...process.env,
    APP_STORE_CONNECT_API_KEY_ID: keyId,
    APP_STORE_CONNECT_ISSUER_ID: issuerId,
    APP_STORE_CONNECT_API_KEY_CONTENT: readFileSync(keyPath).toString("base64"),
  };
};

run(node, ["scripts/mobile-doctor.mjs"]);
if (upload) run(node, ["scripts/release-readiness.mjs"]);
run(node, ["scripts/build-mobile.mjs"]);
run(node, ["scripts/sync-ios-web.mjs"]);

if (upload) {
  try {
    run("bundle", ["exec", "fastlane", "ios", "beta"], { env: uploadEnv(), timeout: 1_800_000 });
  } catch {
    run("fastlane", ["ios", "beta"], { env: uploadEnv(), timeout: 1_800_000 });
  }
} else {
  run(node, ["node_modules/@capacitor/cli/bin/capacitor", "open", "ios"]);
}

console.log(`release-ios concluido em ${Math.round((Date.now() - startedAt) / 1000)}s`);
