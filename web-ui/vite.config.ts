import { reactRouter } from "@react-router/dev/vite";
import tailwindcss from "@tailwindcss/vite";
import { defineConfig, type Connect, type Plugin } from "vite";
import tsconfigPaths from "vite-tsconfig-paths";
import svgr from "vite-plugin-svgr";

// Keep the optional CPU runtime outside both the Android build and the client bundle.
const localChat: Connect.NextHandleFunction = async (req, res) => {
  try {
    const engine = new URL("./standalone/engine.mjs", import.meta.url);
    const { chat } = await import(engine.href);
    await chat(req, res);
  } catch {
    if (res.destroyed) return;
    if (res.headersSent) return res.destroy();
    res.statusCode = 500;
    res.end("Could not run the model. Check the local installation and try again.");
  }
};

const localEngine: Plugin = {
  name: "maginx-local-chat",
  configureServer(server) {
    server.middlewares.use("/api/local/chat", localChat);
  },
  configurePreviewServer(server) {
    server.middlewares.use("/api/local/chat", localChat);
  },
};

export default defineConfig(({ command, mode }) => {
  // Gradle's `build` always targets Ktor. Dev can target a phone explicitly instead.
  const phone = process.env.MAGINX_PHONE_URL;
  const standalone = mode === "standalone" || (command === "serve" && !phone);
  return {
    plugins: [tailwindcss(), reactRouter(), tsconfigPaths(), svgr(), standalone && localEngine],
    define: { __STANDALONE__: JSON.stringify(standalone) },
    optimizeDeps: {
      // These lazy chunks must not trigger a Vite reload mid-answer on first use.
      include: [
        "@tanstack/react-query",
        "i18next",
        "react-i18next",
        "lucide-react",
        "sonner",
        "zustand",
        "class-variance-authority",
        "radix-ui",
        "ky",
        "clsx",
        "tailwind-merge",
        "uuid",
        "use-stick-to-bottom",
        "dayjs",
        "vaul",
        "react-resizable-panels",
        "react-infinite-scroll-component",
        "file-type",
        "streamdown",
        "@streamdown/cjk",
        "remark-gfm",
        "remark-math",
        "rehype-katex",
        "rehype-raw",
        "katex/dist/contrib/mhchem.mjs",
        "shiki",
      ],
    },
    server: {
      host: "0.0.0.0",
      allowedHosts: [".e2b.app"],
      fs: {
        allow: [".", "../app/src/main/res/drawable-nodpi"],
        deny: [".env", ".env.*", "*.{crt,pem}", "**/.git/**", "**/.cache/**"],
      },
      proxy: phone ? { "/api": { target: phone, changeOrigin: true } } : undefined,
    },
    preview: { host: "0.0.0.0", allowedHosts: [".e2b.app"] },
  };
});
