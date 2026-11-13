import { writable } from "svelte/store";

export interface RouteState {
  route: string;
  params: URLSearchParams;
}

export function parseHash(): RouteState {
  const raw = location.hash.replace(/^#/, "") || "/home";
  const [path, qs] = raw.split("?");
  return { route: path, params: new URLSearchParams(qs || "") };
}

/** β1：路由真相单一来源；main.ts 根据它做保活容器的显隐切换。 */
export const routeState = writable<RouteState>(parseHash());

export function navigate(hash: string): void {
  if (location.hash === hash) {
    routeState.set(parseHash());
    return;
  }
  location.hash = hash;
}

window.addEventListener("hashchange", () => {
  routeState.set(parseHash());
});
