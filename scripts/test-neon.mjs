import { spawn } from "node:child_process";
import { existsSync } from "node:fs";

if (existsSync(".env.local")) process.loadEnvFile(".env.local");
if (!process.env.DATABASE_URL) throw new Error("DATABASE_URL is required for the Neon test");

const test = spawn("mvn", ["-q", "-Dtest=NeonEndToEndTest", "test"], {
  stdio: "inherit",
  env: { ...process.env, RUN_NEON_E2E: "true" },
});
test.on("error", (error) => {
  console.error(error);
  process.exitCode = 1;
});
test.on("exit", (code, signal) => {
  process.exitCode = code ?? (signal ? 1 : 0);
});
