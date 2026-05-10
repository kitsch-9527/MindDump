import "./styles/global.css";
import "./styles/capsule-types.css";
import Home from "./routes/Home.svelte";
import Editor from "./routes/Editor.svelte";
import Capture from "./routes/Capture.svelte";
import Settings from "./routes/Settings.svelte";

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
