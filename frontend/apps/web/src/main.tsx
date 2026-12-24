import { QueryClientProvider } from "@tanstack/react-query";
import {
  AppToaster,
  ThemeProvider,
} from "@yozora/ui/components/theme-provider";
import { TooltipProvider } from "@yozora/ui/components/tooltip";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { RouterProvider } from "react-router";
import { webRouter } from "./app/router";
import "./index.css";
import { bootstrapWebAuth, webQueryClient } from "./lib/client";

void bootstrapWebAuth();

const rootElement = document.getElementById("root");
if (!rootElement) {
  throw new Error("未找到根节点 #root");
}

createRoot(rootElement).render(
  <StrictMode>
    <ThemeProvider defaultTheme="dark" storageKey="yozora-web-theme">
      <TooltipProvider>
        <QueryClientProvider client={webQueryClient}>
          <RouterProvider router={webRouter} />
          <AppToaster position="top-center" />
        </QueryClientProvider>
      </TooltipProvider>
    </ThemeProvider>
  </StrictMode>,
);
