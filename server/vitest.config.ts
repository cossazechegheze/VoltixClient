// Configurazione dei test: i test girano dentro una copia "finta" di Cloudflare (Miniflare),
// con un database D1 vuoto creato apposta per ogni file di test.
import { cloudflareTest, readD1Migrations } from "@cloudflare/vitest-plugin";
import { defineConfig } from "vitest/config";
import { join } from "node:path";

export default defineConfig(async () => {
  // Leggiamo le migrazioni (le tabelle del database) per applicarle nei test.
  const migrazioni = await readD1Migrations(join(import.meta.dirname, "migrations"));
  return {
    plugins: [
      cloudflareTest({
        wrangler: { configPath: "./wrangler.jsonc" },
        miniflare: {
          bindings: {
            TEST_MIGRATIONS: migrazioni,
            SEGRETO_TOKEN: "segreto-di-prova",
            MOJANG_SESSION_URL: "https://mojang-finto.test",
            PRIMO_DEVELOPER: " Primo.Developer@Esempio.it ",
          },
        },
      }),
    ],
    test: {
      setupFiles: ["./test/prepara.ts"],
    },
  };
});
