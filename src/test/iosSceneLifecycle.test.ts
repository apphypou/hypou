import { readFileSync } from 'node:fs';
import { expect, it } from 'vitest';
const read = (path: string) => readFileSync(path, 'utf8');
it('adopts the scene lifecycle required to launch with the iOS 27 SDK', () => {
  const info = new DOMParser().parseFromString(read('ios/App/App/Info.plist'), 'application/xml');
  const value = (key: string) => Array.from(info.querySelectorAll('key')).find(node => node.textContent === key)?.nextElementSibling;
  expect(value('UIApplicationSceneManifest')?.tagName).toBe('dict');
  expect(value('UIApplicationSupportsMultipleScenes')?.tagName).toBe('false');
  expect(value('UIWindowSceneSessionRoleApplication')?.children).toHaveLength(1);
  expect(value('UISceneDelegateClassName')?.textContent).toBe('$(PRODUCT_MODULE_NAME).SceneDelegate');
  expect(read('ios/App/App.xcodeproj/project.pbxproj').match(/SceneDelegate.swift in Sources/g)).toHaveLength(2);
});
it('creates the Capacitor window and forwards both cold and warm login/profile links', () => {
  const scene = read('ios/App/App/SceneDelegate.swift');
  for (const call of ['UIWindow(windowScene:', 'CAPBridgeViewController()', 'makeKeyAndVisible()',
    'SceneDelegateProxy.shared.scene(scene, willConnectTo:', 'SceneDelegateProxy.shared.scene(scene, openURLContexts:',
    'SceneDelegateProxy.shared.scene(scene, continue:', 'GIDSignIn.sharedInstance.handle']) expect(scene).toContain(call);
  expect(read('ios/App/App/AppDelegate.swift')).toContain('config.delegateClass = SceneDelegate.self');
});
