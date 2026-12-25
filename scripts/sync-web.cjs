// Copies the web dashboard (www/) into the Android app assets and refreshes the
// Capacitor config, so `cd android && gradlew.bat assembleRelease` always packages
// the latest dashboard. Run with: node scripts/sync-web.cjs
const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const www = path.join(root, "www");
const assets = path.join(root, "android", "app", "src", "main", "assets");
const pub = path.join(assets, "public");

fs.rmSync(pub, { recursive: true, force: true });
fs.mkdirSync(pub, { recursive: true });
for (const f of fs.readdirSync(www)) {
  const src = path.join(www, f);
  if (fs.statSync(src).isFile()) fs.copyFileSync(src, path.join(pub, f));
}
fs.mkdirSync(assets, { recursive: true });
fs.writeFileSync(path.join(assets, "capacitor.plugins.json"), "[]\n");
fs.writeFileSync(
  path.join(assets, "capacitor.config.json"),
  JSON.stringify({ appId: "com.sujyoth.ultron", appName: "ULTRON", webDir: "www", server: { androidScheme: "https" } }, null, 2) + "\n"
);
console.log("Synced " + fs.readdirSync(pub).length + " web files into android/app/src/main/assets/public");
