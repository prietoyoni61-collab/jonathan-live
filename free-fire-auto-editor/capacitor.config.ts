import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.freefireautoeditor.app",
  appName: "FF Auto Editor",
  webDir: "dist",
  backgroundColor: "#080d1b",
  android: { allowMixedContent: false },
};

export default config;