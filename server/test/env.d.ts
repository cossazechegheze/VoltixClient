// Le cose in più che esistono solo durante i test.
declare namespace Cloudflare {
  interface Env {
    SEGRETO_TOKEN: string;
    MOJANG_SESSION_URL: string;
    TEST_MIGRATIONS: import("cloudflare:test").D1Migration[];
  }
}
