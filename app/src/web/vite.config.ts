import { defineConfig } from "vite";
import { svelte } from "@sveltejs/vite-plugin-svelte";

export default defineConfig({
  plugins: [
    svelte(),
    {
      name: "fix-file-uri-compat",
      transformIndexHtml(html: string) {
        return html
          .replace(/\s*crossorigin\s*/gi, " ")
          .replace(/type="module"/g, "defer")
          .replace(/  +/g, " ");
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
