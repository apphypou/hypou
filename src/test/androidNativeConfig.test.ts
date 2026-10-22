import { existsSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import capacitorConfig from "../../capacitor.config";

const readSource = (path: string) => readFileSync(join(process.cwd(), path), "utf8");

describe("Android native configuration", () => {
  it("pins the native runtimes to the patched release and blocks proxy document navigation", () => {
    const packageSource = JSON.parse(readSource("package.json")) as {
      dependencies: Record<string, string>;
    };
    const bridge = readSource(
      "node_modules/@capacitor/android/capacitor/src/main/java/com/getcapacitor/Bridge.java",
    );
    for (const platform of ["core", "android", "ios"]) {
      expect(packageSource.dependencies[`@capacitor/${platform}`]).toBe("8.5.2");
    }
    expect(bridge).toMatch(/path\.startsWith\(CAPACITOR_HTTP_INTERCEPTOR_START\)\)\s*\{[^}]*return true;/);
  });

  it("leaves keyboard space to SystemBars without shrinking the window twice", () => {
    expect(capacitorConfig.plugins?.Keyboard?.resizeOnFullScreen).toBe(false);
    expect(capacitorConfig.plugins?.SystemBars?.insetsHandling).not.toBe("disable");
    expect(capacitorConfig.plugins?.Keyboard?.resize).toBe("native");
  });

  it("uses the production Hypou package and Capacitor 8 SDK levels", () => {
    const appGradle = readSource("android/app/build.gradle");
    const variables = readSource("android/variables.gradle");
    const mainActivity = readSource("android/app/src/main/java/app/hypou/mobile/MainActivity.java");

    expect(appGradle).toContain('namespace = "app.hypou.mobile"');
    expect(appGradle).toContain('applicationId "app.hypou.mobile"');
    expect(variables).toContain("minSdkVersion = 24");
    expect(variables).toContain("compileSdkVersion = 36");
    expect(variables).toContain("targetSdkVersion = 36");
    expect(mainActivity).toContain("package app.hypou.mobile;");
  });

  it("prevents Android keyboards from opening a fullscreen extract editor", () => {
    const webView = readSource("android/app/src/main/java/app/hypou/mobile/HypouWebView.java");
    const bridgeLayout = readSource("android/app/src/main/res/layout/capacitor_bridge_layout_main.xml");

    expect(webView).toContain("extends CapacitorWebView");
    expect(webView).toContain("EditorInfo.IME_FLAG_NO_EXTRACT_UI");
    expect(bridgeLayout).toContain("app.hypou.mobile.HypouWebView");
    expect(bridgeLayout).toContain('android:id="@+id/webview"');
  });

  it("does not enable cleartext traffic in the release manifest", () => {
    const manifest = readSource("android/app/src/main/AndroidManifest.xml");

    expect(manifest).not.toContain('android:usesCleartextTraffic="true"');
  });

  it("keeps signing and Firebase files out of version control", () => {
    const gitignore = readSource("android/.gitignore");

    expect(gitignore).toMatch(/^\*\.jks$/m);
    expect(gitignore).toMatch(/^\*\.keystore$/m);
    expect(gitignore).toMatch(/^keystore\.properties$/m);
    expect(gitignore).toMatch(/^google-services\.json$/m);
  });

  it("requires an ignored local key for production AAB signing", () => {
    const appGradle = readSource("android/app/build.gradle");

    expect(appGradle).toContain("keystore.properties");
    expect(appGradle).toContain("bundleRelease");
    expect(appGradle).toContain("Release signing missing");
  });

  it("declares Android media permissions and the native auth callback", () => {
    const manifest = readSource("android/app/src/main/AndroidManifest.xml");

    expect(manifest).toContain("android.permission.CAMERA");
    expect(manifest).toContain("android.permission.RECORD_AUDIO");
    expect(manifest).toContain('android:scheme="hypou"');
    expect(manifest).toContain('android:host="auth-callback"');
  });

  it("keeps camera and microphone hardware optional for Play compatibility", () => {
    const manifest = readSource("android/app/src/main/AndroidManifest.xml");

    expect(manifest).toContain('<uses-feature android:name="android.hardware.camera" android:required="false" />');
    expect(manifest).toContain('<uses-feature android:name="android.hardware.microphone" android:required="false" />');
  });

  it("configures the FCM channel and monochrome notification icon", () => {
    const manifest = readSource("android/app/src/main/AndroidManifest.xml");
    const strings = readSource("android/app/src/main/res/values/strings.xml");

    expect(manifest).toContain("com.google.firebase.messaging.default_notification_channel_id");
    expect(manifest).toContain("@string/default_notification_channel_id");
    expect(manifest).toContain("com.google.firebase.messaging.default_notification_icon");
    expect(manifest).toContain("@drawable/ic_stat_hypou");
    expect(strings).toContain('<string name="default_notification_channel_id">default</string>');
    expect(existsSync(join(process.cwd(), "android/app/src/main/res/drawable/ic_stat_hypou.xml"))).toBe(true);
  });
});
