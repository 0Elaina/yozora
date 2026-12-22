import path from "node:path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig, loadEnv, type Plugin } from "vite";

/** 阻止管理端开发服务代理用户端认证接口，避免误触 C 端会话路径 */
function blockUserAuthProxy(): Plugin {
  return {
    name: "yozora-block-user-auth-proxy",
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const pathname = (req.url ?? "").split("?")[0] ?? "";
        if (
          pathname === "/api/v1/auth" ||
          pathname.startsWith("/api/v1/auth/")
        ) {
          res.statusCode = 404;
          res.setHeader("Content-Type", "application/json; charset=utf-8");
          res.end(
            JSON.stringify({
              code: "NOT_FOUND",
              message: "管理端开发环境禁止代理用户端认证接口",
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
    plugins: [blockUserAuthProxy(), react(), tailwindcss()],
    resolve: {
      alias: {
        "@": path.resolve(import.meta.dirname, "src"),
      },
    },
    server: {
      host: "127.0.0.1",
      port: 5174,
      strictPort: true,
      proxy: {
        "^/api/(?!v1/auth(?:/|$))": {
          target: apiProxyTarget,
          changeOrigin: true,
        },
      },
    },
  };
});
