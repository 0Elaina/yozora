import path from "node:path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig, loadEnv, type Plugin } from "vite";

/** 阻止用户端开发服务代理管理端接口，避免本地同域误触管理端会话路径 */
function blockAdminApiProxy(): Plugin {
  return {
    name: "yozora-block-admin-api-proxy",
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const pathname = (req.url ?? "").split("?")[0] ?? "";
        if (
          pathname === "/api/v1/admin" ||
          pathname.startsWith("/api/v1/admin/")
        ) {
          res.statusCode = 404;
          res.setHeader("Content-Type", "application/json; charset=utf-8");
          res.end(
            JSON.stringify({
              code: "NOT_FOUND",
              message: "用户端开发环境禁止代理管理端接口",
            }),
          );
          return;
        }
        next();
      });
    },
  };
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, import.meta.dirname, "");
  const apiProxyTarget = env.VITE_API_PROXY_TARGET || "http://localhost:8080";

  return {
    plugins: [blockAdminApiProxy(), react(), tailwindcss()],
    resolve: {
      alias: {
        "@": path.resolve(import.meta.dirname, "src"),
      },
    },
    server: {
      host: "localhost",
      port: 5173,
      strictPort: true,
      proxy: {
        "^/api/(?!v1/admin(?:/|$))": {
          target: apiProxyTarget,
          changeOrigin: true,
        },
      },
    },
  };
});
