import "./styles/capsule-types.css";
import Home from "./routes/Home.svelte";
import Editor from "./routes/Editor.svelte";
import Capture from "./routes/Capture.svelte";

console.log("[MindDump] main.ts loaded, hash:", location.hash);

let current: any = null;

function parseHash(): { route: string; params: URLSearchParams } {
  const raw = location.hash.replace(/^#/, "") || "/home";
  const [path, qs] = raw.split("?");
  console.log("[MindDump] parseHash ->", { raw, path });
  return { route: path, params: new URLSearchParams(qs || "") };
}

function mount() {
  const app = document.getElementById("app");
  console.log("[MindDump] mount() called, #app:", !!app);
  if (!app) return;
  const { route, params } = parseHash();

  if (current && typeof current.$destroy === "function") {
    current.$destroy();
  }
  app.innerHTML = "";

  if (route === "/home" || route === "/" || route === "") {
    console.log("[MindDump] mounting Home component");
    current = new Home({ target: app });
  } else if (route.startsWith("/editor/")) {
    const id = route.split("/editor/")[1];
    console.log("[MindDump] mounting Editor component for", id);
    current = new Editor({ target: app, props: { capsuleId: id } });
  } else if (route === "/capture") {
    const source = params.get("source") || "home";
    const traceId = params.get("traceId") || crypto.randomUUID();
    console.log("[MindDump] mounting Capture component");
    current = new Capture({ target: app, props: { source, traceId } });
  } else {
    console.log("[MindDump] fallback to Home");
    current = new Home({ target: app });
  }
    console.log("[MindDump] mount complete, #app innerHTML length:", app.innerHTML.length);
  console.log("[MindDump] viewport:", window.innerWidth, "x", window.innerHeight);
  const rect = app.getBoundingClientRect();
  console.log("[MindDump] #app rect:", JSON.stringify({top: rect.top, left: rect.left, width: rect.width, height: rect.height}));
  // Check computed styles
  const style = getComputedStyle(app.parentElement || document.body);
  console.log("[MindDump] body bg:", getComputedStyle(document.body).backgroundColor);
  console.log("[MindDump] body color:", getComputedStyle(document.body).color);
}

window.addEventListener("hashchange", mount);
console.log("[MindDump] about to call mount()");
mount();
console.log("[MindDump] after mount()");
