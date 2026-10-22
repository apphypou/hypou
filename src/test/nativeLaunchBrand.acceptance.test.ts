import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const source = (path: string) => readFileSync(join(process.cwd(), path), "utf8");

describe("abertura nativa", () => {
  it("mostra o ícone Hypou centralizado no fundo preto do iOS", () => {
    const storyboard = source("ios/App/App/Base.lproj/LaunchScreen.storyboard");
    expect(storyboard).toContain('image="LaunchLogo"');
    expect(storyboard).toContain('firstItem="hypou-logo" firstAttribute="centerX"');
    expect(storyboard).toContain('firstItem="hypou-logo" firstAttribute="centerY"');
    expect(storyboard).toContain('red="0" green="0" blue="0"');
  });

  it("mostra o ícone Hypou no fundo preto do Android", () => {
    const styles = source("android/app/src/main/res/values/styles.xml");
    expect(styles).toContain('name="windowSplashScreenBackground">@color/hypou_splash_background');
    expect(styles).toContain('name="windowSplashScreenAnimatedIcon">@mipmap/ic_launcher_foreground');
    expect(source("android/app/src/main/res/values/colors.xml")).toContain("#000000");
  });

  it("mantém o splash preto até a interface carregar", () => {
    const capacitorConfig = source("capacitor.config.ts");
    const iosSync = source("scripts/sync-ios-web.mjs");
    expect(capacitorConfig).toMatch(/SplashScreen:\s*\{[^}]*backgroundColor:\s*'#000000'/);
    expect(iosSync).toMatch(/SplashScreen:\s*\{[^}]*backgroundColor:\s*"#000000"/);
  });
});
