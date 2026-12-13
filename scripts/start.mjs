import { spawn } from "node:child_process";
import { existsSync } from "node:fs";

if (existsSync(".env.local")) process.loadEnvFile(".env.local");
if (!process.env.DATABASE_URL && !process.env.SPRING_DATASOURCE_URL) {
  throw new Error("Set DATABASE_URL or SPRING_DATASOURCE_URL before starting the app");
}

const app = spawn("java", ["-jar", "target/linecheck.jar"], {
  stdio: "inherit",
  env: process.env,
});
app.on("error", (error) => {
  console.error(error);
  process.exitCode = 1;
});
app.on("exit", (code, signal) => {
  process.exitCode = code ?? (signal ? 1 : 0);
});
process.on("SIGTERM", () => app.kill("SIGTERM"));
process.on("SIGINT", () => app.kill("SIGINT"));
