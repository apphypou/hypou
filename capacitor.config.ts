import type { CapacitorConfig } from '@capacitor/cli';
import { KeyboardResize } from '@capacitor/keyboard';

const devServerUrl = process.env.HYPOU_CAP_SERVER_URL;

const config: CapacitorConfig = {
  appId: 'app.hypou.mobile',
  appName: 'Hypou',
  webDir: 'dist',
  server: {
    errorPath: 'webview-update.html',
    ...(devServerUrl ? { url: devServerUrl, cleartext: true } : {}),
  },
  plugins: {
    SplashScreen: {
      launchAutoHide: false,
      launchShowDuration: 3000,
      backgroundColor: '#000000',
      showSpinner: false,
    },
    StatusBar: {
      style: 'DARK',
      backgroundColor: '#1C1C1C',
    },
    SystemBars: {
      style: 'DARK',
      // Android reserves system bars natively from the first frame.
      ...(process.env.HYPOU_MOBILE_PLATFORM === 'android' ? {} : { initialViewportFitValueHint: 'cover' }),
    },
    Keyboard: {
      resize: KeyboardResize.Native,
      // Capacitor 8 SystemBars already applies IME insets on Android.
      // A second window resize leaves a keyboard-sized blank area.
      resizeOnFullScreen: false,
    },
  },
};

export default config;
