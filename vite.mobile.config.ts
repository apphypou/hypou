import { defineConfig } from "vite";
import react from "@vitejs/plugin-react-swc";
import path from "path";
import tailwindcss from "tailwindcss";

export default defineConfig({
  define: {
    __HYPOU_MOBILE_BUILD__: JSON.stringify(true),
  },
  plugins: [
    react(),
    ...(process.env.HYPOU_MOBILE_PLATFORM === "android" ? [{
      name: "hypou-android-native-insets",
      // Without viewport-fit=cover, Capacitor SystemBars reserves the Android system bars in the native window.
      transformIndexHtml: (html: string) => html.replace(", viewport-fit=cover", ""),
    }] : []),
  ],
  resolve: {
    alias: {
      "@": path.resolve(__dirname, "./src"),
    },
    dedupe: ["react", "react-dom"],
  },
  css: {
    postcss: {
      plugins: [tailwindcss()],
    },
  },
  build: {
    target: "es2020",
    cssCodeSplit: true,
    sourcemap: false,
    emptyOutDir: true,
    reportCompressedSize: false,
  },
});
