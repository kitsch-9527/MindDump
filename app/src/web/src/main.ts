import "./styles/capsule-types.css";
import "./styles/global.css";
import { setupHeightFix } from "./heightFix";

// Android WebView file:// bug: height: 100% / 100vh on html resolves to
// 0px.  Force the root element and #app to viewport height immediately,
// and keep them correct after resize / load / layout changes.
setupHeightFix();

import Home from "./routes/Home.svelte";
import Editor from "./routes/Editor.svelte";
import Capture from "./routes/Capture.svelte";
import Settings from "./routes/Settings.svelte";
import SyncSettings from "./routes/SyncSettings.svelte";
import RecycleBin from "./routes/RecycleBin.svelte";

console.log("[MindDump] main.ts loaded, hash:", location.hash);

let current: any = null;

function parseHash(): { route: string; params: URLSearchParams } {
  const raw = location.hash.replace(/^#/, "") || "/home";
  const [path, qs] = raw.split("?");
  return { route: path, params: new URLSearchParams(qs || "") };
}

function mount() {
  const app = document.getElementById("app");
  if (!app) return;
  const { route, params } = parseHash();

  if (current && typeof current.$destroy === "function") {
    current.$destroy();
  }
  app.innerHTML = "";

  if (route === "/home" || route === "/" || route === "") {
    current = new Home({ target: app });
  } else if (route === "/settings") {
    current = new Settings({ target: app });
  } else if (route === "/trash") {
    current = new RecycleBin({ target: app });
  } else if (route === "/settings/sync") {
    current = new SyncSettings({ target: app });
  } else if (route.startsWith("/editor/")) {
    const id = route.split("/editor/")[1];
    current = new Editor({ target: app, props: { capsuleId: id } });
  } else if (route === "/capture") {
    const source = params.get("source") || "home";
    const traceId = params.get("traceId") || crypto.randomUUID();
    current = new Capture({ target: app, props: { source, traceId } });
  } else {
    current = new Home({ target: app });
  }
}

window.addEventListener("hashchange", mount);
mount();
