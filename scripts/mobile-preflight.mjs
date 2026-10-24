import { spawnSync } from "node:child_process";
import { ensureMobileNode } from "./mobile-node.mjs";

ensureMobileNode();

if (process.argv.slice(2).some(arg => !["--android", "--skip-remote-db"].includes(arg))) {
  console.error("Unknown mobile preflight option. Supported: --android, --skip-remote-db.");
  process.exit(1);
}
const android = process.argv.includes("--android");
const skipRemoteDb = process.argv.includes("--skip-remote-db");
const steps = [
  ["mobile doctor", "npm", ["run", android ? "mobile:doctor:android" : "mobile:doctor"]],
  ["TypeScript", "npx", ["tsc", "-p", "tsconfig.app.json", "--noEmit"]],
  [
    "targeted tests",
    "npm",
    [
      "test",
      "--",
      "--run",
      "src/test/databaseContracts.test.ts",
      "src/test/matchService.test.ts",
      "src/test/tradeFlow.test.ts",
      "src/test/tradeAccess.test.ts",
      "src/test/profileSave.test.tsx",
      "src/test/matchConversationNavigation.test.ts",
      "src/test/conversationOrdering.test.ts",
      "src/test/conversationPreview.test.ts",
      "src/test/itemService.test.ts",
      "src/test/notifications.test.ts",
      "src/test/ratings.test.ts",
      "src/test/searchService.test.ts",
      "src/test/mobileKeyboardSafeArea.test.tsx",
      "src/test/itemMediaActions.test.tsx",
      "src/test/share.test.ts",
      "src/test/iosSceneLifecycle.test.ts",
      "src/test/mediaFrame.test.ts",
      "src/test/pullToRefresh.test.ts",
      "src/test/messageDeliveryStatus.test.ts",
    ],
  ],
  ...(skipRemoteDb ? [] : [["remote DB contracts", "npm", ["run", "db:contracts"]]]),
];

for (const [label, cmd, args] of steps) {
  console.log(`\n==> ${label}`);
  const result = spawnSync(cmd, args, { stdio: "inherit", env: process.env });
  if (result.status !== 0) {
    console.error(`\nFAIL: ${label}`);
    process.exit(result.status ?? 1);
  }
}

console.log(skipRemoteDb
  ? "\nOK: local-only mobile preflight passed. Remote DB contracts were not run; validate the isolated database separately."
  : "\nOK: mobile preflight passed.");
