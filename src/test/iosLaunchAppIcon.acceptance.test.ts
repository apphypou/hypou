import { readFileSync } from "node:fs";
import { join } from "node:path";
import { createHash } from "node:crypto";
import { describe, expect, it } from "vitest";

const root = process.cwd();
const read = (path: string) => readFileSync(join(root, path));

describe("abertura iOS com o ícone do app", () => {
  it("exibe a mesma arte do AppIcon centralizada", () => {
    const storyboard = read("ios/App/App/Base.lproj/LaunchScreen.storyboard").toString();
    const contents = JSON.parse(read("ios/App/App/Assets.xcassets/LaunchLogo.imageset/Contents.json").toString());
    const launchImage = read(`ios/App/App/Assets.xcassets/LaunchLogo.imageset/${contents.images[0].filename}`);
    const appIcon = read("ios/App/App/Assets.xcassets/AppIcon.appiconset/AppIcon-512@2x.png");
    const hash = (bytes: Buffer) => createHash("sha256").update(bytes).digest("hex");

    expect(hash(launchImage)).toBe(hash(appIcon));
    expect(storyboard).toContain('image="LaunchLogo"');
    expect(storyboard).toContain('firstItem="hypou-logo" firstAttribute="centerX"');
    expect(storyboard).toContain('firstItem="hypou-logo" firstAttribute="centerY"');
    expect(storyboard).not.toContain('<label');
  });
});
