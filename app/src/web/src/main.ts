import "./styles/global.css";
import "./styles/capsule-types.css";
import Home from "./routes/Home.svelte";
import Editor from "./routes/Editor.svelte";
import Capture from "./routes/Capture.svelte";
import Settings from "./routes/Settings.svelte";
import FnsSettings from "./routes/FnsSettings.svelte";
import RecycleBin from "./routes/RecycleBin.svelte";

// crypto.randomUUID() creates a v4 UUID which looks like:
// "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx"
// where x is any hexadecimal digit and y is 8, 9, a, or b
let $uuid: () => string;
try {
  $uuid = crypto.randomUUID.bind(crypto);
} catch {
  $uuid = () =>
    "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      return (c === "x" ? r : (r & 0x3) | 0x8).toString(16);
    });
}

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
  } else if (route === "/settings/fns") {
    current = new FnsSettings({ target: app });
  } else if (route.startsWith("/editor/")) {
    const id = route.split("/editor/")[1];
    current = new Editor({ target: app, props: { capsuleId: id } });
  } else if (route === "/recycle") {
    current = new RecycleBin({ target: app });
  } else if (route === "/capture") {
    const source = params.get("source") || "home";
    const traceId = params.get("traceId") || $uuid();
    current = new Capture({ target: app, props: { source, traceId } });
  } else {
    current = new Home({ target: app });
  }
}

window.addEventListener("hashchange", mount);
mount();
