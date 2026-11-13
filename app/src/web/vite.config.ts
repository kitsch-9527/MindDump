import { defineConfig } from "vite";
import { svelte } from "@sveltejs/vite-plugin-svelte";
import { cpSync, existsSync, rmSync } from "node:fs";
import { fileURLToPath } from "node:url";

/**
 * Vditor 离线资源：vditor 运行时按需 fetch `${cdn}/dist/...`（lute/i18n/icons/
 * highlight/content-theme 等），默认指向外网 CDN，安卓 WebView 离线不可用。
 * 构建后把 node_modules/vditor/dist 整体拷贝到产物 vditor/dist/，
 * 初始化时 cdn: './vditor' → 相对页面解析为 assets/web/vditor/dist/。
 */
function copyVditorAssets() {
  return {
    name: "copy-vditor-assets",
    closeBundle() {
      const src = fileURLToPath(new URL("./node_modules/vditor/dist", import.meta.url));
      const dest = fileURLToPath(new URL("../main/assets/web/vditor/dist", import.meta.url));
      if (!existsSync(src)) return;
      rmSync(dest, { recursive: true, force: true });
      cpSync(src, dest, { recursive: true });
    },
  };
}

export default defineConfig({
  plugins: [
    svelte(),
    copyVditorAssets(),
    {
      name: "asset-origin-compat",
      transformIndexHtml(html: string) {
        // WebView 经 WebViewAssetLoader 以 https 源加载（appassets.androidplatform.net），
        // ES module 正常可用 —— 不再需要旧 file:// 时代的 type="module"→defer 改写；
        // 该改写会让 ES bundle 以普通脚本执行，顶层 function 声明泄漏 window
        //（实测 svelte internal 的 fs() 泄漏为 window.fs，撞 GopherJS lute 的 Node 探测）。
        return html.replace(/\s*crossorigin\s*/gi, " ").replace(/  +/g, " ");
      },
    },
  ],
  base: "./",
  build: {
    outDir: "../main/assets/web",
    emptyOutDir: true,
    rollupOptions: {
      output: {
        entryFileNames: "bundle.js",
        assetFileNames: "bundle.css",
      },
    },
  },
});
