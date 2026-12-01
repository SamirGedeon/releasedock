import { defineConfig } from "@playwright/test";
export default defineConfig({
  testDir: "./tests/browser",
  workers: 1,
  reporter: "list",
  use: {
    baseURL: "http://localhost:8094",
    headless: true,
    launchOptions: {
      executablePath: process.env.PLAYWRIGHT_CHROMIUM_PATH || undefined,
    },
  },
  webServer: process.env.PLAYWRIGHT_EXTERNAL_SERVER
    ? undefined
    : {
        command:
          "java -jar target/releasedock-1.0.0.jar --spring.datasource.url=jdbc:h2:file:./var/e2e",
        url: "http://localhost:8094/api/health",
        reuseExistingServer: false,
      },
});
